package com.gymguide.plan;

import com.gymguide.catalog.Catalog;
import com.gymguide.catalog.ExerciseDef;
import com.gymguide.common.ApiException;
import com.gymguide.plan.PlanDtos.Action;
import com.gymguide.plan.PlanDtos.Alternative;
import com.gymguide.plan.PlanDtos.DayStatus;
import com.gymguide.plan.PlanDtos.DayView;
import com.gymguide.plan.PlanDtos.ExerciseView;
import com.gymguide.plan.PlanDtos.LogRequest;
import com.gymguide.plan.PlanDtos.SetEntry;
import com.gymguide.plan.PlanDtos.Stats;
import com.gymguide.plan.PlanDtos.WeekBar;
import com.gymguide.plan.PlanDtos.WeekView;
import com.gymguide.plan.domain.Enums.Mechanic;
import com.gymguide.plan.domain.Enums.Pattern;
import com.gymguide.plan.domain.Enums.Role;
import com.gymguide.plan.domain.PlanModel.PlanDay;
import com.gymguide.plan.domain.PlanModel.PlannedExercise;
import com.gymguide.plan.domain.PlanModel.WeekPlan;
import com.gymguide.plan.engine.LoadEstimator;
import com.gymguide.plan.engine.PlanGenerator;
import com.gymguide.plan.engine.ProfileSnapshot;
import com.gymguide.plan.store.DayProgress;
import com.gymguide.plan.store.DayProgressRepository;
import com.gymguide.plan.store.ExerciseLog;
import com.gymguide.plan.store.ExerciseLogRepository;
import com.gymguide.plan.store.WorkoutPlanEntity;
import com.gymguide.plan.store.WorkoutPlanRepository;
import com.gymguide.profile.ProfileService;
import com.gymguide.user.UserAccount;
import com.gymguide.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class PlanService {

    /** Bump when catalog or planner rules change so stored plans regenerate. */
    static final String PLANNER_REVISION = "2026.12-r1";
    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);

    private final UserRepository users;
    private final WorkoutPlanRepository plans;
    private final DayProgressRepository progress;
    private final ExerciseLogRepository logs;
    private final PlanGenerator generator;
    private final Catalog catalog;
    private final JsonMapper json;
    private final Clock clock;

    public PlanService(UserRepository users, WorkoutPlanRepository plans, DayProgressRepository progress,
                       ExerciseLogRepository logs, PlanGenerator generator, Catalog catalog, JsonMapper json, Clock clock) {
        this.users = users;
        this.plans = plans;
        this.progress = progress;
        this.logs = logs;
        this.generator = generator;
        this.catalog = catalog;
        this.json = json;
        this.clock = clock;
    }

    /** Context for one request: the user, their local "today" and this week's plan. */
    private record Ctx(UserAccount user, ProfileSnapshot profile, LocalDate today, WorkoutPlanEntity entity, WeekPlan plan) {
    }

    // ------------------------------------------------------------------ queries

    @Transactional
    public WeekView currentWeek(UUID userId) {
        return view(context(userId));
    }

    @Transactional
    public List<Alternative> alternatives(UUID userId, int dayIndex, int slot) {
        Ctx c = context(userId);
        PlanDay day = day(c, dayIndex);
        PlannedExercise current = exercise(day, slot);
        Set<String> exclude = day.exercises().stream().map(PlannedExercise::exerciseId).collect(Collectors.toSet());
        return generator.alternatives(c.profile(), current.exerciseId(), exclude).stream()
                .map(e -> new Alternative(e.id(), e.name(), e.images().isEmpty() ? null : e.images().getFirst(), e.load()))
                .toList();
    }

    // ------------------------------------------------------------------ commands

    @Transactional
    public WeekView start(UUID userId, int dayIndex) {
        Ctx c = context(userId);
        PlanDay day = playableDay(c, dayIndex);
        progressFor(c, day, true);
        return view(c);
    }

    @Transactional
    public WeekView log(UUID userId, int dayIndex, int slot, LogRequest req) {
        Ctx c = context(userId);
        PlanDay day = playableDay(c, dayIndex);
        PlannedExercise pe = exercise(day, slot);
        DayProgress p = progressFor(c, day, true);
        if (p.getStatus() == DayProgress.Status.COMPLETED) {
            throw ApiException.conflict("day_completed", "This day is already complete. Reset it to redo.");
        }
        if (req.action() == Action.DONE) {
            p.mark(slot, DayProgress.DONE);
            List<SetEntry> sets = req.sets() == null ? List.of() : req.sets();
            if (pe.role() != Role.CARDIO && !sets.isEmpty()) saveLog(c, day, pe, sets);
        } else {
            p.mark(slot, DayProgress.SKIPPED);
        }
        boolean allResolved = true;
        for (int i = 0; i < day.exercises().size(); i++) {
            if (p.state(i) == DayProgress.PENDING && !day.exercises().get(i).optional()) allResolved = false;
        }
        if (allResolved) p.complete();
        progress.save(p);
        return view(c);
    }

    @Transactional
    public WeekView complete(UUID userId, int dayIndex) {
        Ctx c = context(userId);
        PlanDay day = playableDay(c, dayIndex);
        DayProgress p = progressFor(c, day, true);
        if (p.getStatus() != DayProgress.Status.COMPLETED) {
            p.complete();
            progress.save(p);
        }
        return view(c);
    }

    @Transactional
    public WeekView reset(UUID userId, int dayIndex) {
        Ctx c = context(userId);
        PlanDay day = playableDay(c, dayIndex);
        progress.findByUserIdAndDayDate(userId, day.date()).ifPresent(progress::delete);
        return view(c);
    }

    @Transactional
    public WeekView swap(UUID userId, int dayIndex, int slot, String exerciseId) {
        Ctx c = context(userId);
        PlanDay day = day(c, dayIndex);
        if (day.rest()) throw ApiException.badRequest("rest_day", "Rest days have no exercises.");
        PlannedExercise current = exercise(day, slot);
        var p = progress.findByUserIdAndDayDate(userId, day.date());
        if (p.isPresent() && (p.get().getStatus() == DayProgress.Status.COMPLETED || p.get().state(slot) != DayProgress.PENDING)) {
            throw ApiException.conflict("not_swappable", "Only exercises you haven't done yet can be swapped.");
        }
        Set<String> exclude = day.exercises().stream().map(PlannedExercise::exerciseId).collect(Collectors.toSet());
        boolean allowed = generator.alternatives(c.profile(), current.exerciseId(), exclude).stream()
                .anyMatch(e -> e.id().equals(exerciseId));
        if (!allowed) throw ApiException.badRequest("invalid_swap", "That exercise can't replace this one with your equipment.");
        ExerciseDef def = catalog.exercise(exerciseId).orElseThrow();

        PlannedExercise replacement;
        if (current.role() == Role.CARDIO) {
            replacement = new PlannedExercise(current.slot(), def.id(), def.name(), Role.CARDIO, current.pattern(), 1, 0, 0,
                    current.repsLabel(), 0, 0, current.intensity(), null, null, current.estSeconds(),
                    current.cardioMinutes(), current.cardioProtocol(), current.hrLow(), current.hrHigh(), current.optional());
        } else {
            Role role = def.pattern() == Pattern.CORE ? Role.CORE
                    : def.mechanic() == Mechanic.COMPOUND ? (current.role() == Role.MAIN ? Role.MAIN : Role.COMPOUND)
                    : Role.ISOLATION;
            PlannedExercise fresh = generator.prescribe(c.profile(), def, role, slot);
            replacement = fresh.sets() == current.sets() ? fresh : withSets(fresh, current.sets(), c.profile(), def, role, slot);
        }
        List<PlannedExercise> list = new ArrayList<>(day.exercises());
        list.set(slot, replacement);
        int est = day.estimatedMinutes() + Math.round((replacement.estSeconds() - current.estSeconds()) / 60f);
        List<PlanDay> days = new ArrayList<>(c.plan().days());
        days.set(dayIndex, day.withExercises(list, est));
        WeekPlan updated = c.plan().withDays(days);
        c.entity().updateJson(json.writeValueAsString(updated));
        plans.save(c.entity());
        return view(new Ctx(c.user(), c.profile(), c.today(), c.entity(), updated));
    }

    @Transactional
    public WeekView regenerate(UUID userId) {
        UserAccount u = loadUser(userId);
        u.bumpPlanSeed();
        users.save(u);
        return currentWeek(userId);
    }

    // ------------------------------------------------------------------ internals

    private Ctx context(UUID userId) {
        UserAccount u = loadUser(userId);
        if (!u.isOnboarded()) throw new ApiException(HttpStatus.CONFLICT, "not_onboarded", "Finish setting up your profile first.");
        ZoneId zone = ZoneId.of(u.getTimezone() == null ? "UTC" : u.getTimezone());
        LocalDate today = LocalDate.now(clock.withZone(zone));
        LocalDate weekStart = today.with(DayOfWeek.MONDAY);
        ProfileSnapshot snap = ProfileService.snapshot(u);
        String hash = hash(snap);

        WorkoutPlanEntity entity = plans.findByUserIdAndWeekStart(userId, weekStart).orElse(null);
        WeekPlan plan;
        if (entity == null || !hash.equals(entity.getInputsHash())) {
            plan = generator.generate(snap, weekStart);
            if (entity == null) entity = new WorkoutPlanEntity(userId, weekStart);
            entity.replace(hash, json.writeValueAsString(plan));
            plans.save(entity);
        } else {
            plan = json.readValue(entity.getPlanJson(), WeekPlan.class);
        }
        return new Ctx(u, snap, today, entity, plan);
    }

    private WeekView view(Ctx c) {
        WeekPlan plan = c.plan();
        LocalDate start = plan.weekStart();
        Map<LocalDate, DayProgress> byDate = progress.findByUserIdAndDayDateBetween(c.user().getId(), start, start.plusDays(6))
                .stream().collect(Collectors.toMap(DayProgress::getDayDate, p -> p));
        Set<String> ids = plan.days().stream().flatMap(d -> d.exercises().stream()).map(PlannedExercise::exerciseId)
                .collect(Collectors.toSet());
        Map<String, ExerciseLog> latest = new HashMap<>();
        if (!ids.isEmpty()) {
            for (ExerciseLog l : logs.findByUserIdAndExerciseIdInAndPerformedOnAfterOrderByCreatedAtDesc(
                    c.user().getId(), ids, c.today().minusDays(120))) {
                latest.putIfAbsent(l.getExerciseId(), l);
            }
        }

        List<DayView> days = new ArrayList<>();
        for (PlanDay d : plan.days()) {
            DayProgress p = byDate.get(d.date());
            if (p != null) p.resize(d.exercises().size());
            DayStatus status = status(d, p, c.today());
            List<ExerciseView> ex = new ArrayList<>();
            for (int i = 0; i < d.exercises().size(); i++) {
                PlannedExercise pe = d.exercises().get(i);
                String state = p == null ? "PENDING" : switch (p.state(i)) {
                    case DayProgress.DONE -> "DONE";
                    case DayProgress.SKIPPED -> "SKIPPED";
                    default -> "PENDING";
                };
                ex.add(enrich(pe, state, latest.get(pe.exerciseId())));
            }
            days.add(new DayView(d.index(), d.date(), d.dayOfWeek(), d.rest(), d.focus(), d.title(), d.subtitle(),
                    d.muscles(), d.minutes(), d.estimatedMinutes(), d.warmup(), d.cooldown(), status,
                    !d.rest() && !d.date().isAfter(c.today()), p == null ? null : p.getCompletedAt(), ex));
        }
        return new WeekView(start, c.today(), c.user().getTimezone(), plan.splitLabel(), plan.trainingDays(),
                c.entity().getVersion(), days, plan.volume(), plan.cardioMinutes(), plan.notes(), plan.hrMax(),
                plan.zone2(), plan.intervals(), stats(c, byDate));
    }

    static DayStatus status(PlanDay d, DayProgress p, LocalDate today) {
        if (d.rest()) return DayStatus.REST;
        if (p != null && p.getStatus() == DayProgress.Status.COMPLETED) return DayStatus.DONE;
        if (d.date().isAfter(today)) return DayStatus.UPCOMING;
        if (p != null) return DayStatus.IN_PROGRESS;
        return d.date().isEqual(today) ? DayStatus.TODAY : DayStatus.MISSED;
    }

    private ExerciseView enrich(PlannedExercise pe, String state, ExerciseLog last) {
        if (pe.role() == Role.CARDIO) return new ExerciseView(pe, state, null, null, null);
        ExerciseDef def = catalog.exercise(pe.exerciseId()).orElseThrow();
        String unit = pe.loadUnit() == null ? "" : " kg";
        if (last == null) {
            String first = pe.startKg() == null
                    ? "First time: pick a variation that lets you finish with " + pe.rir() + " reps in reserve."
                    : "First time: start around " + fmt(pe.startKg()) + unit + " and adjust so you finish with " + pe.rir() + " reps in reserve.";
            return new ExerciseView(pe, state, pe.startKg(), first, null);
        }
        String lastText = "Last time (" + SHORT.format(last.getPerformedOn()) + "): " + describe(last.getSetsDesc(), "TIME".equals(def.load()));
        if (last.getTopWeight() == null || pe.startKg() == null) {
            String p = last.isHitTop() ? "You hit the top of the range — add reps, slow the lowering or pick a harder variation."
                    : "Aim to beat last time by a rep on at least one set.";
            return new ExerciseView(pe, state, null, p, lastText);
        }
        double top = last.getTopWeight();
        if (last.isHitTop()) {
            double next = LoadEstimator.increment(def, top);
            return new ExerciseView(pe, state, next,
                    "Every set hit the top of the range last time — move up to " + fmt(next) + unit + ".", lastText);
        }
        return new ExerciseView(pe, state, top,
                "Stay at " + fmt(top) + unit + " until every set reaches " + pe.repsMax() + " reps.", lastText);
    }

    private void saveLog(Ctx c, PlanDay day, PlannedExercise pe, List<SetEntry> sets) {
        Double top = null;
        double volume = 0;
        boolean hitTop = sets.size() >= pe.sets();
        List<String> parts = new ArrayList<>();
        for (SetEntry s : sets) {
            if (s.weightKg() != null && s.weightKg() > 0) {
                top = top == null ? s.weightKg() : Math.max(top, s.weightKg());
                volume += s.weightKg() * s.reps();
            }
            if (s.reps() < pe.repsMax()) hitTop = false;
            parts.add((s.weightKg() == null ? "-" : fmt(s.weightKg())) + "x" + s.reps());
        }
        logs.save(new ExerciseLog(c.user().getId(), pe.exerciseId(), c.today(), String.join(",", parts), top, volume, hitTop));
    }

    private Stats stats(Ctx c, Map<LocalDate, DayProgress> thisWeek) {
        LocalDate start = c.plan().weekStart();
        int completed = (int) thisWeek.values().stream().filter(p -> p.getStatus() == DayProgress.Status.COMPLETED).count();
        int sets = 0;
        double vol = 0;
        for (ExerciseLog l : logs.findByUserIdAndPerformedOnBetween(c.user().getId(), start, start.plusDays(6))) {
            sets += l.setCount();
            vol += l.getTotalVolume();
        }
        LocalDate from = start.minusWeeks(11);
        Map<LocalDate, Integer> perWeek = new TreeMap<>();
        for (int i = 0; i < 12; i++) perWeek.put(from.plusWeeks(i), 0);
        for (DayProgress p : progress.findByUserIdAndDayDateBetween(c.user().getId(), from, start.plusDays(6))) {
            if (p.getStatus() == DayProgress.Status.COMPLETED) perWeek.merge(p.getDayDate().with(DayOfWeek.MONDAY), 1, Integer::sum);
        }
        List<WeekBar> history = perWeek.entrySet().stream().skip(4).map(e -> new WeekBar(e.getKey(), e.getValue())).toList();
        int streak = 0;
        LocalDate w = completed >= 2 ? start : start.minusWeeks(1);
        while (perWeek.getOrDefault(w, 0) >= 2) {
            streak++;
            w = w.minusWeeks(1);
        }
        return new Stats(completed, c.plan().trainingDays(), sets, Math.round(vol), streak, history);
    }

    private DayProgress progressFor(Ctx c, PlanDay day, boolean create) {
        var existing = progress.findByUserIdAndDayDate(c.user().getId(), day.date());
        if (existing.isPresent()) {
            DayProgress p = existing.get();
            p.resize(day.exercises().size());
            return p;
        }
        if (!create) return null;
        return progress.save(new DayProgress(c.user().getId(), day.date(), day.exercises().size()));
    }

    private PlanDay day(Ctx c, int index) {
        if (index < 0 || index >= c.plan().days().size()) throw ApiException.notFound("No such day.");
        return c.plan().days().get(index);
    }

    private PlanDay playableDay(Ctx c, int index) {
        PlanDay d = day(c, index);
        if (d.rest()) throw ApiException.badRequest("rest_day", "That's a rest day.");
        if (d.date().isAfter(c.today())) throw ApiException.badRequest("not_yet", "You can start this day on " + SHORT.format(d.date()) + ".");
        return d;
    }

    private static PlannedExercise exercise(PlanDay day, int slot) {
        if (slot < 0 || slot >= day.exercises().size()) throw ApiException.notFound("No such exercise.");
        return day.exercises().get(slot);
    }

    private PlannedExercise withSets(PlannedExercise fresh, int sets, ProfileSnapshot p, ExerciseDef def, Role role, int slot) {
        int perSet = fresh.sets() <= 1 ? fresh.estSeconds() : (fresh.estSeconds() - 60) / fresh.sets();
        return new PlannedExercise(fresh.slot(), fresh.exerciseId(), fresh.name(), fresh.role(), fresh.pattern(), sets,
                fresh.repsMin(), fresh.repsMax(), fresh.repsLabel(), fresh.restSec(), fresh.rir(), fresh.intensity(),
                fresh.startKg(), fresh.loadUnit(), 60 + perSet * sets, fresh.cardioMinutes(), fresh.cardioProtocol(),
                fresh.hrLow(), fresh.hrHigh(), fresh.optional());
    }

    private UserAccount loadUser(UUID id) {
        return users.findById(id).orElseThrow(() -> ApiException.unauthorized("Account not found."));
    }

    static String hash(ProfileSnapshot s) {
        String canonical = String.join("|", PLANNER_REVISION, String.valueOf(s.heightCm()), String.valueOf(s.weightKg()),
                String.valueOf(s.age()), s.sex().name(), s.experience().name(), s.primaryGoal().name(),
                String.valueOf(s.secondaryGoal()), s.split().name(), s.schedule().toString(),
                s.equipment().stream().sorted().collect(Collectors.joining(",")), String.valueOf(s.seed()));
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static String fmt(double kg) {
        return kg == Math.rint(kg) ? String.valueOf((long) kg) : String.valueOf(kg);
    }

    private static String describe(String setsDesc, boolean timed) {
        List<String> weights = new ArrayList<>();
        List<String> reps = new ArrayList<>();
        Set<String> distinct = new HashSet<>();
        for (String s : setsDesc.split(",")) {
            String[] wr = s.split("x");
            weights.add(wr[0]);
            reps.add(wr[1]);
            distinct.add(wr[0]);
        }
        String r = String.join(", ", reps) + (timed ? " s" : "");
        if (distinct.size() == 1) {
            String w = weights.getFirst();
            return w.equals("-") ? r + (timed ? "" : " reps") : w + " kg × " + r;
        }
        List<String> pairs = new ArrayList<>();
        for (int i = 0; i < weights.size(); i++) pairs.add(weights.get(i) + "×" + reps.get(i));
        return String.join(", ", pairs);
    }
}
