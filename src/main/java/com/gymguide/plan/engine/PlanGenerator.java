package com.gymguide.plan.engine;

import com.gymguide.catalog.Catalog;
import com.gymguide.catalog.ExerciseDef;
import com.gymguide.plan.domain.Enums.Experience;
import com.gymguide.plan.domain.Enums.Goal;
import com.gymguide.plan.domain.Enums.Mechanic;
import com.gymguide.plan.domain.Enums.Muscle;
import com.gymguide.plan.domain.Enums.Pattern;
import com.gymguide.plan.domain.Enums.Role;
import com.gymguide.plan.domain.PlanModel.PlanDay;
import com.gymguide.plan.domain.PlanModel.PlannedExercise;
import com.gymguide.plan.domain.PlanModel.VolumeRow;
import com.gymguide.plan.domain.PlanModel.WeekPlan;
import com.gymguide.plan.engine.rx.Prescription;
import com.gymguide.plan.engine.rx.PrescriptionPolicy;
import com.gymguide.plan.engine.split.SplitRegistry;
import com.gymguide.plan.engine.split.SplitStrategy;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Builds a 7-day plan from a profile: split → sessions → exercises → prescriptions → time budget. */
@Component
public class PlanGenerator {

    static final int MIN_EXERCISES = 3;
    private static final Set<String> UNILATERAL = Set.of("db_row", "split_squat", "db_lunge", "walking_lunge");
    private static final List<Muscle> TRACKED = List.of(Muscle.CHEST, Muscle.BACK, Muscle.SHOULDERS, Muscle.QUADS,
            Muscle.HAMSTRINGS, Muscle.GLUTES, Muscle.BICEPS, Muscle.TRICEPS, Muscle.CALVES, Muscle.CORE);
    private static final Set<Muscle> SMALL = Set.of(Muscle.BICEPS, Muscle.TRICEPS, Muscle.CALVES, Muscle.CORE);

    private final Catalog catalog;
    private final SplitRegistry splits;

    public PlanGenerator(Catalog catalog, SplitRegistry splits) {
        this.catalog = catalog;
        this.splits = splits;
    }

    public WeekPlan generate(ProfileSnapshot p, LocalDate weekStart) {
        int days = p.trainingDays();
        SplitStrategy strategy = splits.get(p.split());
        List<DayFocus> focuses = new ArrayList<>(strategy.focuses(days, p));
        if (p.primaryGoal() == Goal.ENDURANCE && days >= 3) focuses.set(days - 1, DayFocus.CONDITIONING);

        Session session = new Session(p);
        Map<DayFocus, Integer> occurrences = new EnumMap<>(DayFocus.class);
        List<DayOfWeek> trainingDays = new ArrayList<>(p.schedule().keySet());
        List<PlanDay> out = new ArrayList<>(7);
        for (int i = 0; i < 7; i++) {
            DayOfWeek dow = DayOfWeek.MONDAY.plus(i);
            LocalDate date = weekStart.plusDays(i);
            String name = dow.getDisplayName(TextStyle.FULL, Locale.ENGLISH);
            int t = trainingDays.indexOf(dow);
            if (t < 0) {
                out.add(new PlanDay(i, date, name, true, "REST", "Rest & recover",
                        "Walk, stretch, sleep well", List.of(), 0, 0, null, null, List.of()));
                continue;
            }
            DayFocus focus = focuses.get(t);
            int variant = occurrences.merge(focus, 1, Integer::sum) - 1;
            out.add(session.build(i, date, name, focus, p.schedule().get(dow), variant));
        }

        List<VolumeRow> volume = volume(p, out);
        int cardio = out.stream().flatMap(d -> d.exercises().stream())
                .filter(e -> e.cardioMinutes() != null && !e.optional()).mapToInt(PlannedExercise::cardioMinutes).sum();
        return new WeekPlan(weekStart, strategy.label(days), days, out, volume, cardio,
                notes(p, volume, cardio, session.skippedSlots), p.hrMax(), CardioPlanner.zone2(p), CardioPlanner.intervals(p));
    }

    /** Prescribes a specific exercise in a given role — used for swaps. */
    public PlannedExercise prescribe(ProfileSnapshot p, ExerciseDef ex, Role role, int slot) {
        return new Session(p).exercise(ex, role, slot, null);
    }

    public List<ExerciseDef> alternatives(ProfileSnapshot p, String exerciseId, Set<String> exclude) {
        ExerciseDef current = catalog.exercise(exerciseId).orElseThrow();
        return new ExerciseSelector(catalog, p).candidates(current.pattern(), exclude);
    }

    /** One week's session builder; carries the per-profile policy and selector. */
    private final class Session {
        private final ProfileSnapshot p;
        private final PrescriptionPolicy policy;
        private final ExerciseSelector selector;
        int skippedSlots;

        Session(ProfileSnapshot p) {
            this.p = p;
            this.policy = new PrescriptionPolicy(p);
            this.selector = new ExerciseSelector(catalog, p);
        }

        PlanDay build(int index, LocalDate date, String dow, DayFocus focus, int minutes, int variant) {
            int overhead = minutes >= 75 ? 13 : 8;
            boolean conditioning = focus == DayFocus.CONDITIONING;
            int finisher = conditioning ? 0 : CardioPlanner.finisherMinutes(p, minutes);
            int conditioningBlock = conditioning ? Math.max(12, (int) Math.round((minutes - overhead) * (minutes <= 45 ? 0.5 : 0.6))) : 0;
            int remaining = (minutes - overhead - finisher - conditioningBlock) * 60;

            List<PlannedExercise> list = new ArrayList<>();
            Set<String> used = new HashSet<>();
            int mainLimit = p.primaryGoal() == Goal.STRENGTH && minutes >= 60 ? 2 : 1;
            int mains = 0;

            for (DayFocus.Slot slot : focus.slots) {
                if (slot.pattern() == Pattern.CARDIO) {
                    var cardio = selector.select(slot, used, variant, false);
                    if (cardio.isPresent()) {
                        CardioPlanner.Block b = CardioPlanner.conditioning(p, conditioningBlock);
                        list.add(cardio(cardio.get(), list.size(), b, false));
                        used.add(cardio.get().id());
                    }
                    continue;
                }
                boolean wantMain = mains < mainLimit && slot.prefer() == Mechanic.COMPOUND;
                var pick = selector.select(slot, used, variant, wantMain);
                if (pick.isEmpty()) {
                    skippedSlots++;
                    continue;
                }
                ExerciseDef ex = pick.get();
                Role role = roleFor(ex, wantMain);
                PlannedExercise pe = exercise(ex, role, list.size(), null);
                int reserve = Math.max(0, MIN_EXERCISES - list.size() - 1) * 240;
                if (pe.estSeconds() > remaining - reserve) {
                    if (list.size() >= MIN_EXERCISES) continue;
                    pe = exercise(ex, role, list.size(), 2);
                    if (pe.estSeconds() > remaining && list.size() >= 2) continue;
                }
                list.add(pe);
                used.add(ex.id());
                remaining -= pe.estSeconds();
                if (role == Role.MAIN) mains++;
            }

            // spend leftover time on one extra set per exercise, in priority order
            for (int i = 0; i < list.size() && remaining > 0; i++) {
                PlannedExercise e = list.get(i);
                if (e.cardioMinutes() != null) continue;
                int cap = e.role() == Role.ISOLATION || e.role() == Role.CORE ? 4 : 5;
                if (e.sets() >= cap) continue;
                PlannedExercise bigger = exercise(catalog.exercise(e.exerciseId()).orElseThrow(), e.role(), e.slot(), e.sets() + 1);
                int cost = bigger.estSeconds() - e.estSeconds();
                if (cost <= remaining) {
                    list.set(i, bigger);
                    remaining -= cost;
                }
            }

            if (finisher > 0) {
                selector.select(new DayFocus.Slot(Pattern.CARDIO, null), used, variant, false)
                        .ifPresent(c -> list.add(cardio(c, list.size(), CardioPlanner.finisher(p, finisher), false)));
            } else if (!conditioning && remaining >= 12 * 60) {
                int extra = Math.min(20, remaining / 60 - 2);
                int[] z2 = CardioPlanner.zone2(p);
                selector.select(new DayFocus.Slot(Pattern.CARDIO, null), used, variant, false)
                        .ifPresent(c -> list.add(cardio(c, list.size(),
                                new CardioPlanner.Block(extra, "Optional easy zone 2 to use the rest of your time", z2[0], z2[1]), true)));
            }

            int est = overhead + (int) Math.round(list.stream().mapToInt(PlannedExercise::estSeconds).sum() / 60.0);
            String warmup = (minutes >= 75 ? "8" : "5") + " min easy cardio and dynamic mobility, then 2–3 lighter ramp-up sets before your first lift.";
            String cooldown = (minutes >= 75 ? "5" : "3") + " min easy walking and light stretching for the muscles you trained.";
            return new PlanDay(index, date, dow, false, focus.name(), focus.title, focus.subtitle, focus.muscles,
                    minutes, est, warmup, cooldown, list);
        }

        Role roleFor(ExerciseDef ex, boolean wantMain) {
            if (ex.pattern() == Pattern.CORE) return Role.CORE;
            if (ex.mechanic() == Mechanic.CARDIO) return Role.CARDIO;
            if (ex.mechanic() == Mechanic.COMPOUND) return wantMain ? Role.MAIN : Role.COMPOUND;
            return Role.ISOLATION;
        }

        PlannedExercise exercise(ExerciseDef ex, Role role, int slot, Integer setsOverride) {
            if (role == Role.CARDIO) {
                int[] z2 = CardioPlanner.zone2(p);
                return cardio(ex, slot, new CardioPlanner.Block(10, "Steady zone 2", z2[0], z2[1]), false);
            }
            Prescription rx = policy.prescribe(role);
            if (setsOverride != null) rx = rx.withSets(setsOverride);
            boolean timed = "TIME".equals(ex.load());
            int repsMin = rx.repsMin();
            int repsMax = rx.repsMax();
            String label;
            if (timed) {
                int[] hold = switch (p.experience()) {
                    case BEGINNER -> new int[]{20, 30};
                    case INTERMEDIATE -> new int[]{30, 45};
                    case ADVANCED -> new int[]{45, 60};
                };
                repsMin = hold[0];
                repsMax = hold[1];
                label = repsMin + "–" + repsMax + " s hold";
            } else {
                label = repsMin + "–" + repsMax + " reps" + (UNILATERAL.contains(ex.id()) ? " each side" : "");
            }
            String intensity = rx.intensity();
            if ("BW".equals(ex.load()) && (ex.id().equals("pullup") || ex.id().equals("chinup") || ex.id().equals("dips"))
                    && p.experience() == Experience.BEGINNER) {
                intensity = "Use the assisted machine or a band if you can't reach the rep range";
            }
            double work = timed ? (repsMin + repsMax) / 2.0 + 10 : Math.max(20, Math.min(75, rx.avgReps() * 3.2)) + 15;
            if (UNILATERAL.contains(ex.id())) work *= 1.7;
            int seconds = (int) Math.round(60 + (role == Role.MAIN ? 180 : 0) + rx.sets() * work + (rx.sets() - 1) * rx.restSec());
            Double kg = LoadEstimator.estimate(ex, p, rx);
            return new PlannedExercise(slot, ex.id(), ex.name(), role, ex.pattern().name(), rx.sets(), repsMin, repsMax,
                    label, rx.restSec(), rx.rir(), intensity, kg, kg == null ? null : LoadEstimator.unit(ex.load()),
                    seconds, null, null, null, null, false);
        }

        PlannedExercise cardio(ExerciseDef ex, int slot, CardioPlanner.Block b, boolean optional) {
            return new PlannedExercise(slot, ex.id(), ex.name(), Role.CARDIO, Pattern.CARDIO.name(), 1, 0, 0,
                    b.minutes() + " min", 0, 0, b.protocol(), null, null, b.minutes() * 60 + 60,
                    b.minutes(), b.protocol(), b.hrLow(), b.hrHigh(), optional);
        }
    }

    // ---------------------------------------------------------------- weekly analysis

    List<VolumeRow> volume(ProfileSnapshot p, List<PlanDay> days) {
        Map<Muscle, Double> sets = new EnumMap<>(Muscle.class);
        for (PlanDay d : days) {
            for (PlannedExercise e : d.exercises()) {
                if (e.role() == Role.CARDIO) continue;
                ExerciseDef def = catalog.exercise(e.exerciseId()).orElseThrow();
                def.primary().forEach(m -> sets.merge(m, (double) e.sets(), Double::sum));
                def.secondary().forEach(m -> sets.merge(m, e.sets() * 0.5, Double::sum));
            }
        }
        int[] band = targetBand(p);
        List<VolumeRow> rows = new ArrayList<>();
        for (Muscle m : TRACKED) {
            int min = SMALL.contains(m) ? Math.max(4, band[0] - 4) : band[0];
            int max = SMALL.contains(m) ? Math.max(min + 4, band[1] - 4) : band[1];
            double v = Math.round(sets.getOrDefault(m, 0.0) * 2) / 2.0;
            String status = v < min ? "LOW" : v > max ? "HIGH" : "OPTIMAL";
            rows.add(new VolumeRow(m.name(), v, min, max, status));
        }
        return rows;
    }

    static int[] targetBand(ProfileSnapshot p) {
        int[] band = switch (p.primaryGoal()) {
            case HYPERTROPHY -> new int[]{10, 20};
            case STRENGTH -> new int[]{6, 12};
            case FAT_LOSS -> new int[]{8, 16};
            case ENDURANCE -> new int[]{6, 12};
            case GENERAL -> new int[]{6, 14};
        };
        if (p.secondaryGoal() == Goal.HYPERTROPHY) band = new int[]{Math.max(band[0], 10), Math.max(band[1], 18)};
        if (p.experience() == Experience.BEGINNER) band = new int[]{Math.max(4, band[0] - 2), band[1] - 4};
        return band;
    }

    List<String> notes(ProfileSnapshot p, List<VolumeRow> volume, int cardioMinutes, int skipped) {
        List<String> n = new ArrayList<>();
        int rest = 7 - p.trainingDays();
        n.add(p.trainingDays() + " training days and " + rest + " rest day" + (rest == 1 ? "" : "s")
                + " — muscles need 48–72 h to recover between hard sessions.");
        n.add(switch (p.primaryGoal()) {
            case STRENGTH -> "Main lifts open each session at heavy loads (3–6 reps). The 2026 ACSM position stand found strength improves most with heavy loads (≥80% of max), 2–3+ sets, lifted early in the session, at least twice a week.";
            case HYPERTROPHY -> "Volume is aimed at 10–20 hard sets per muscle each week — the 2026 ACSM review links 10+ weekly sets with greater muscle growth.";
            case FAT_LOSS -> "Lifting stays fairly heavy to protect muscle while you lose fat, and sessions end with a cardio finisher. The fat loss itself comes mostly from a calorie deficit — meal planning is coming soon.";
            case ENDURANCE -> "Higher reps, shorter rests and zone-2 cardio build fatigue resistance. Heart-rate zones are personalised from your age.";
            case GENERAL -> "A balanced mix of strength, muscle and conditioning work.";
        });
        if (p.secondaryGoal() != null && p.secondaryGoal() != p.primaryGoal()) {
            n.add("Secondary goal (" + p.secondaryGoal().label.toLowerCase(Locale.ENGLISH) + "): " + switch (p.secondaryGoal()) {
                case STRENGTH -> "the first lift of each day is programmed heavy (4–6 reps).";
                case HYPERTROPHY -> "accessories use higher-rep, close-to-failure sets for extra muscle.";
                case FAT_LOSS -> "a short cardio finisher and tighter rest on accessories.";
                case ENDURANCE -> "high-rep accessories and a steady cardio finisher.";
                case GENERAL -> "keeps things balanced.";
            });
        }
        n.add("End each set with the listed reps in reserve (RIR) — the last rep should be hard, but training to failure isn't required.");
        n.add("Progression: when every set reaches the top of the rep range, the next session's weight goes up (≈2.5 kg upper body, 5 kg lower body).");
        long low = volume.stream().filter(v -> v.status().equals("LOW") && !SMALL.contains(Muscle.valueOf(v.muscle()))).count();
        if (low > 0) n.add("Some muscles fall below the target range. More days, longer sessions or more equipment will raise weekly volume.");
        n.add("Planned cardio: " + cardioMinutes + " min this week. Health guidelines recommend 150–300 min of moderate activity weekly — daily walking counts.");
        if (p.lowImpactOnly()) n.add("Cardio picks are low-impact to be kinder on your joints.");
        if (p.age() < 18) n.add("Under 18: prioritise technique and avoid maximal single-rep lifts.");
        if (skipped > 0) n.add("A few movements were skipped because they need equipment you haven't selected.");
        return n;
    }
}
