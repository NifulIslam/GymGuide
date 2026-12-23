package com.gymguide.plan;

import com.gymguide.catalog.Catalog;
import com.gymguide.catalog.ExerciseDef;
import com.gymguide.common.ApiException;
import com.gymguide.custom.CustomContent;
import com.gymguide.custom.CustomizationService;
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
import com.gymguide.plan.engine.LiftProgression;
import com.gymguide.plan.engine.LoadEstimator;
import com.gymguide.plan.engine.PlanGenerator;
import com.gymguide.plan.engine.ProfileSnapshot;
import com.gymguide.plan.engine.ScheduleAdjuster;
import com.gymguide.plan.engine.WeightUnits;
import com.gymguide.plan.store.CatchUpItem;
import com.gymguide.plan.store.CatchUpRepository;
import com.gymguide.plan.store.DayProgress;
import com.gymguide.plan.store.DayProgressRepository;
import com.gymguide.plan.store.ExerciseLog;
import com.gymguide.plan.store.ExerciseLogRepository;
import com.gymguide.plan.store.LiftProgress;
import com.gymguide.plan.store.LiftProgressRepository;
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
    static final String PLANNER_REVISION = "2026.12-r2";
    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);

    private final UserRepository users;
    private final WorkoutPlanRepository plans;
    private final DayProgressRepository progress;
    private final ExerciseLogRepository logs;
    private final PlanGenerator generator;
    private final Catalog catalog;
    private final CustomizationService custom;
    private final LiftProgressRepository lifts;
    private final CatchUpRepository catchUps;
    private final JsonMapper json;
    private final Clock clock;

    public PlanService(UserRepository users, WorkoutPlanRepository plans, DayProgressRepository progress,
                       ExerciseLogRepository logs, PlanGenerator generator, Catalog catalog,
                       CustomizationService custom, LiftProgressRepository lifts, CatchUpRepository catchUps,
                       JsonMapper json, Clock clock) {
        this.users = users;
        this.plans = plans;
        this.progress = progress;
        this.logs = logs;
        this.generator = generator;
        this.catalog = catalog;
        this.custom = custom;
        this.lifts = lifts;
        this.catchUps = catchUps;
        this.json = json;
        this.clock = clock;
    }

    /** Context for one request: the user, their local "today" and this week's plan. */
    private record Ctx(UserAccount user, ProfileSnapshot profile, LocalDate today, WorkoutPlanEntity entity, WeekPlan plan) {
    }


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
        Map<String, CustomContent> mine = custom.overrides(userId);
        return generator.alternatives(c.profile(), current.exerciseId(), exclude).stream()
                .map(e -> new Alternative(e.id(), displayName(e.name(), mine.get(e.id())),
                        e.images().isEmpty() ? null : e.images().getFirst(), e.load()))
                .toList();
    }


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
        PlannedExercise planned = exercise(day, slot);
        PlannedExercise pe = withLift(c, personalize(planned, custom.overrides(userId).get(planned.exerciseId())));
        DayProgress p = progressFor(c, day, true);
        if (p.getStatus() == DayProgress.Status.COMPLETED) {
            throw ApiException.conflict("day_completed", "This day is already complete. Reset it to redo.");
        }
        if (req.action() == Action.DONE) {
            p.mark(slot, DayProgress.DONE);
            List<SetEntry> sets = req.sets() == null ? List.of() : req.sets();
            if (pe.role() != Role.CARDIO && !sets.isEmpty()) saveLog(c, day, pe, sets);
            else if (pe.role() != Role.CARDIO) recordLift(c, pe, false);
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


    private Ctx context(UUID userId) {
        UserAccount u = loadUser(userId);
        if (!u.isOnboarded()) throw new ApiException(HttpStatus.CONFLICT, "not_onboarded", "Finish setting up your profile first.");
        ZoneId zone = ZoneId.of(u.getTimezone() == null ? "UTC" : u.getTimezone());
        LocalDate today = LocalDate.now(clock.withZone(zone));
        LocalDate weekStart = today.with(DayOfWeek.MONDAY);
        ProfileSnapshot snap = ProfileService.snapshot(u);
        String hash = hash(snap);
        String structure = structureHash(snap);

        WorkoutPlanEntity entity = plans.findByUserIdAndWeekStart(userId, weekStart).orElse(null);
        WeekPlan plan;
        if (entity == null || !hash.equals(entity.getInputsHash())) {
            WeekPlan generated = generator.generate(snap, weekStart);
            boolean scheduleOnly = entity != null && structure.equals(entity.getStructureHash());
            if (scheduleOnly) {
                WeekPlan old = json.readValue(entity.getPlanJson(), WeekPlan.class);
                Map<LocalDate, DayProgress> byDate = progress.findByUserIdAndDayDateBetween(userId, weekStart, weekStart.plusDays(6))
                        .stream().collect(Collectors.toMap(DayProgress::getDayDate, p -> p));
                var adjusted = ScheduleAdjuster.adjust(old, snap, generated, byDate, catalog);
                plan = adjusted.plan();
                remapProgress(userId, old, plan, byDate);
                stashUnplaced(userId, weekStart, adjusted);
            } else {
                plan = generated;
            }
            if (entity == null) entity = new WorkoutPlanEntity(userId, weekStart);
            entity.replace(hash, structure, json.writeValueAsString(plan));
            plans.save(entity);
        } else {
            plan = json.readValue(entity.getPlanJson(), WeekPlan.class);
        }
        seedCatchUp(userId, weekStart);
        advanceLifts(userId, weekStart);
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

        Map<String, CustomContent> mine = custom.overrides(c.user().getId());
        List<DayView> days = new ArrayList<>();
        for (PlanDay d : plan.days()) {
            DayProgress p = byDate.get(d.date());
            if (p != null) p.resize(d.exercises().size());
            DayStatus status = status(d, p, c.today());
            List<ExerciseView> ex = new ArrayList<>();
            int extraSeconds = 0;
            for (int i = 0; i < d.exercises().size(); i++) {
                PlannedExercise planned = d.exercises().get(i);
                PlannedExercise pe = withLift(c, personalize(planned, mine.get(planned.exerciseId())));
                extraSeconds += pe.estSeconds() - planned.estSeconds();
                String state = p == null ? "PENDING" : switch (p.state(i)) {
                    case DayProgress.DONE -> "DONE";
                    case DayProgress.SKIPPED -> "SKIPPED";
                    default -> "PENDING";
                };
                ex.add(enrich(pe, state, latest.get(pe.exerciseId()), c.user().getWeightUnit()));
            }
            int estimated = Math.max(0, d.estimatedMinutes() + Math.round(extraSeconds / 60f));
            days.add(new DayView(d.index(), d.date(), d.dayOfWeek(), d.rest(), d.focus(), d.title(), d.subtitle(),
                    d.muscles(), d.minutes(), estimated, d.warmup(), d.cooldown(), status,
                    !d.rest() && !d.date().isAfter(c.today()), p == null ? null : p.getCompletedAt(), ex));
        }
        return new WeekView(start, c.today(), c.user().getTimezone(), plan.splitLabel(), plan.trainingDays(),
                c.entity().getVersion(), days, plan.volume(), plan.cardioMinutes(), plan.notes(), plan.hrMax(),
                plan.zone2(), plan.intervals(), stats(c, byDate), c.user().getWeightUnit(), catchUpViews(c));
    }

    static DayStatus status(PlanDay d, DayProgress p, LocalDate today) {
        if (d.rest()) return DayStatus.REST;
        if (p != null && p.getStatus() == DayProgress.Status.COMPLETED) return DayStatus.DONE;
        if (d.date().isAfter(today)) return DayStatus.UPCOMING;
        if (p != null) return DayStatus.IN_PROGRESS;
        return d.date().isEqual(today) ? DayStatus.TODAY : DayStatus.MISSED;
    }

    private ExerciseView enrich(PlannedExercise pe, String state, ExerciseLog last, String unit) {
        if (pe.role() == Role.CARDIO) return new ExerciseView(pe, state, null, null, null);
        ExerciseDef def = catalog.exercise(pe.exerciseId()).orElseThrow();
        String load = pe.startKg() == null ? null : WeightUnits.format(pe.startKg(), unit);
        String note = pe.startKg() == null
                ? "Aim for " + pe.repsMax() + ". Add a rep next week only after every set hits this target. Weight changes after 4 weeks."
                : "Aim for " + pe.sets() + " × " + pe.repsMax() + " at " + load + ". Reps go up first; the weight stays for 4 weeks.";
        String lastText = last == null ? null
                : "Last time (" + SHORT.format(last.getPerformedOn()) + "): " + describe(last.getSetsDesc(), "TIME".equals(def.load()), unit);
        return new ExerciseView(pe, state, pe.startKg(), note, lastText);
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
        recordLift(c, pe, hitTop);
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

    static String displayName(String catalogName, CustomContent mine) {
        return mine != null && mine.name() != null ? mine.name() : catalogName;
    }

    /** Applies the user's own name / sets / reps / rest for an exercise on top of the generated prescription. */
    static PlannedExercise personalize(PlannedExercise pe, CustomContent mine) {
        if (mine == null) return pe;
        String name = displayName(pe.name(), mine);
        boolean rx = pe.role() != Role.CARDIO && mine.hasPrescription();
        if (!rx && name.equals(pe.name())) return pe;
        int sets = rx && mine.sets() != null ? mine.sets() : pe.sets();
        int repsMin = rx && mine.repsMin() != null ? mine.repsMin() : pe.repsMin();
        int repsMax = rx && mine.repsMax() != null ? mine.repsMax() : pe.repsMax();
        int rest = rx && mine.restSec() != null ? mine.restSec() : pe.restSec();
        String label = rx ? repsLabel(pe.repsLabel(), repsMin, repsMax) : pe.repsLabel();
        int est = pe.estSeconds();
        if (rx && pe.sets() > 0) {
            int perSet = Math.max(20, (pe.estSeconds() - 60) / pe.sets() - pe.restSec());
            est = 60 + (perSet + rest) * sets;
        }
        return new PlannedExercise(pe.slot(), pe.exerciseId(), name, pe.role(), pe.pattern(), sets, repsMin, repsMax,
                label, rest, pe.rir(), pe.intensity(), pe.startKg(), pe.loadUnit(), est, pe.cardioMinutes(),
                pe.cardioProtocol(), pe.hrLow(), pe.hrHigh(), pe.optional());
    }

    static String repsLabel(String original, int min, int max) {
        String range = min == max ? String.valueOf(min) : min + "–" + max;
        if (original != null && original.endsWith(" s hold")) return range + " s hold";
        return range + " reps" + (original != null && original.endsWith(" each side") ? " each side" : "");
    }

    private void advanceLifts(UUID userId, LocalDate weekStart) {
        for (LiftProgress row : lifts.findByUserId(userId)) {
            ExerciseDef def = catalog.exercise(row.getExerciseId()).orElse(null);
            var step = LiftProgression.advance(row.state(), def, weekStart);
            row.apply(step.state());
            lifts.save(row);
        }
    }

    private PlannedExercise withLift(Ctx c, PlannedExercise pe) {
        if (pe.role() == Role.CARDIO) return pe;
        LiftProgress row = lifts.findByUserIdAndExerciseId(c.user().getId(), pe.exerciseId()).orElse(null);
        LiftProgression.State state;
        if (row == null) {
            state = LiftProgression.seed(pe.startKg(), pe.sets(), pe.repsMin(), pe.repsMax(), c.plan().weekStart());
            lifts.save(new LiftProgress(c.user().getId(), pe.exerciseId(), state));
        } else {
            state = row.state();
        }
        String label = repsLabel(pe.repsLabel(), state.targetReps(), state.targetReps());
        Double kg = state.weightKg() != null ? state.weightKg() : pe.startKg();
        return new PlannedExercise(pe.slot(), pe.exerciseId(), pe.name(), pe.role(), pe.pattern(), state.sets(),
                state.targetReps(), state.targetReps(), label, pe.restSec(), pe.rir(), pe.intensity(), kg, pe.loadUnit(),
                pe.estSeconds(), pe.cardioMinutes(), pe.cardioProtocol(), pe.hrLow(), pe.hrHigh(), pe.optional());
    }

    private void recordLift(Ctx c, PlannedExercise pe, boolean hit) {
        LiftProgress row = lifts.findByUserIdAndExerciseId(c.user().getId(), pe.exerciseId())
                .orElseGet(() -> new LiftProgress(c.user().getId(), pe.exerciseId(),
                        LiftProgression.seed(pe.startKg(), pe.sets(), pe.repsMin(), pe.repsMax(), c.plan().weekStart())));
        row.apply(LiftProgression.record(row.state(), hit, c.plan().weekStart()));
        lifts.save(row);
    }

    private void seedCatchUp(UUID userId, LocalDate weekStart) {
        LocalDate prev = weekStart.minusWeeks(1);
        WorkoutPlanEntity previous = plans.findByUserIdAndWeekStart(userId, prev).orElse(null);
        if (previous == null) return;
        WeekPlan old = json.readValue(previous.getPlanJson(), WeekPlan.class);
        Map<LocalDate, DayProgress> byDate = progress.findByUserIdAndDayDateBetween(userId, prev, prev.plusDays(6))
                .stream().collect(Collectors.toMap(DayProgress::getDayDate, p -> p));
        for (PlanDay day : old.days()) {
            if (day.rest()) continue;
            DayProgress p = byDate.get(day.date());
            for (int i = 0; i < day.exercises().size(); i++) {
                PlannedExercise ex = day.exercises().get(i);
                if (ex.optional()) continue;
                char state = p == null || i >= p.getSlotStates().length() ? DayProgress.PENDING : p.state(i);
                if (state == DayProgress.DONE) continue;
                rememberCatchUp(userId, weekStart, day.date(), ex);
            }
        }
    }

    private void stashUnplaced(UUID userId, LocalDate weekStart, ScheduleAdjuster.Result adjusted) {
        for (int i = 0; i < adjusted.unplaced().size(); i++) {
            rememberCatchUp(userId, weekStart, adjusted.unplacedFrom().get(i), adjusted.unplaced().get(i));
        }
    }

    private void rememberCatchUp(UUID userId, LocalDate weekStart, LocalDate from, PlannedExercise ex) {
        if (catchUps.existsByUserIdAndWeekStartAndFromDateAndExerciseId(userId, weekStart, from, ex.exerciseId())) return;
        catchUps.save(new CatchUpItem(userId, weekStart, from, ex.exerciseId(), json.writeValueAsString(ex)));
    }

    private List<PlanDtos.CatchUpView> catchUpViews(Ctx c) {
        List<PlanDtos.CatchUpView> out = new ArrayList<>();
        for (CatchUpItem item : catchUps.findByUserIdAndWeekStartOrderByFromDateAsc(c.user().getId(), c.plan().weekStart())) {
            PlannedExercise pe = withLift(c, json.readValue(item.getPlanJson(), PlannedExercise.class));
            out.add(new PlanDtos.CatchUpView(item.getId().toString(), item.getFromDate(), item.getStatus(),
                    enrich(pe, item.getStatus(), null, c.user().getWeightUnit())));
        }
        return out;
    }

    @Transactional
    public WeekView logCatchUp(UUID userId, UUID id, LogRequest req) {
        Ctx c = context(userId);
        CatchUpItem item = catchUps.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound("No such catch-up exercise."));
        if (!"PENDING".equals(item.getStatus())) throw ApiException.conflict("already_logged", "That catch-up is already logged.");
        PlannedExercise pe = withLift(c, json.readValue(item.getPlanJson(), PlannedExercise.class));
        if (req.action() == Action.DONE) {
            item.setStatus("DONE");
            List<SetEntry> sets = req.sets() == null ? List.of() : req.sets();
            if (pe.role() != Role.CARDIO && !sets.isEmpty()) saveLog(c, null, pe, sets);
            else if (pe.role() != Role.CARDIO) recordLift(c, pe, false);
        } else {
            item.setStatus("SKIPPED");
        }
        catchUps.save(item);
        return view(c);
    }

    private void remapProgress(UUID userId, WeekPlan old, WeekPlan plan, Map<LocalDate, DayProgress> byDate) {
        for (int i = 0; i < plan.days().size(); i++) {
            PlanDay day = plan.days().get(i);
            DayProgress p = byDate.get(day.date());
            if (p == null || day.rest()) continue;
            p.replaceStates(ScheduleAdjuster.remap(day, old.days().get(i), p));
            progress.save(p);
        }
    }

    private UserAccount loadUser(UUID id) {
        return users.findById(id).orElseThrow(() -> ApiException.unauthorized("Account not found."));
    }

    static String structureHash(ProfileSnapshot s) {
        String canonical = String.join("|", PLANNER_REVISION, String.valueOf(s.heightCm()), String.valueOf(s.weightKg()),
                String.valueOf(s.age()), s.sex().name(), s.experience().name(), s.primaryGoal().name(),
                String.valueOf(s.secondaryGoal()), s.split().name(),
                s.equipment().stream().sorted().collect(Collectors.joining(",")), String.valueOf(s.seed()));
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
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

    private static String describe(String setsDesc, boolean timed, String unit) {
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
            return w.equals("-") ? r + (timed ? "" : " reps") : WeightUnits.format(Double.parseDouble(w), unit) + " × " + r;
        }
        List<String> pairs = new ArrayList<>();
        for (int i = 0; i < weights.size(); i++) {
            String w = weights.get(i);
            pairs.add((w.equals("-") ? "-" : WeightUnits.format(Double.parseDouble(w), unit)) + "×" + reps.get(i));
        }
        return String.join(", ", pairs);
    }
}
