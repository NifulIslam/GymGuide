package com.gymguide.plan.engine;

import com.gymguide.catalog.Catalog;
import com.gymguide.catalog.ExerciseDef;
import com.gymguide.plan.domain.Enums.Muscle;
import com.gymguide.plan.domain.PlanModel.PlanDay;
import com.gymguide.plan.domain.PlanModel.PlannedExercise;
import com.gymguide.plan.domain.PlanModel.WeekPlan;
import com.gymguide.plan.store.DayProgress;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * When only the weekly schedule changes, keep this week's sessions and spread
 * unfinished work from dropped days across the days that remain. Goal changes
 * are handled by a full rebuild instead.
 */
public final class ScheduleAdjuster {

    private static final int MAX_EXTRA = 2;
    private static final int EXTRA_MINUTES = 15;

    private ScheduleAdjuster() {
    }

    public record Result(WeekPlan plan, List<PlannedExercise> unplaced, List<LocalDate> unplacedFrom) {
    }

    public static Result adjust(WeekPlan old, ProfileSnapshot profile, WeekPlan generated,
                                Map<LocalDate, DayProgress> progress, Catalog catalog) {
        List<PlanDay> days = new ArrayList<>();
        List<Carry> carried = new ArrayList<>();

        for (int i = 0; i < 7; i++) {
            PlanDay prev = old.days().get(i);
            PlanDay fresh = generated.days().get(i);
            DayOfWeek dow = DayOfWeek.MONDAY.plus(i);
            boolean train = profile.schedule().containsKey(dow);
            DayProgress p = progress.get(prev.date());

            if (!train) {
                days.add(rest(prev));
                if (!prev.rest()) collectUnfinished(prev, p, carried);
                continue;
            }
            if (!prev.rest()) {
                int minutes = profile.schedule().get(dow);
                days.add(new PlanDay(prev.index(), prev.date(), prev.dayOfWeek(), false, prev.focus(), prev.title(),
                        prev.subtitle(), prev.muscles(), minutes, prev.estimatedMinutes(), prev.warmup(), prev.cooldown(),
                        reindex(prev.exercises())));
            } else {
                days.add(fresh);
            }
        }

        List<PlannedExercise> leftover = new ArrayList<>();
        List<LocalDate> leftoverFrom = new ArrayList<>();
        for (Carry c : carried) {
            int target = bestDay(days, progress, c.exercise(), catalog);
            if (target < 0) {
                leftover.add(c.exercise());
                leftoverFrom.add(c.from());
                continue;
            }
            PlanDay day = days.get(target);
            List<PlannedExercise> list = new ArrayList<>(day.exercises());
            PlannedExercise moved = withSlot(c.exercise(), list.size());
            list.add(moved);
            int est = day.estimatedMinutes() + Math.max(1, Math.round(moved.estSeconds() / 60f));
            days.set(target, day.withExercises(list, est));
        }

        WeekPlan plan = new WeekPlan(old.weekStart(), generated.splitLabel(), profile.trainingDays(), days,
                generated.volume(), generated.cardioMinutes(), generated.notes(), generated.hrMax(),
                generated.zone2(), generated.intervals());
        return new Result(plan, leftover, leftoverFrom);
    }

    /** Rebuild slot states by exercise id so moved or kept work keeps its checkmarks. */
    public static String remap(PlanDay day, PlanDay previous, DayProgress progress) {
        char[] next = new char[day.exercises().size()];
        java.util.Arrays.fill(next, DayProgress.PENDING);
        if (previous == null || progress == null) return new String(next);
        for (int i = 0; i < day.exercises().size(); i++) {
            String id = day.exercises().get(i).exerciseId();
            for (int j = 0; j < previous.exercises().size() && j < progress.getSlotStates().length(); j++) {
                if (previous.exercises().get(j).exerciseId().equals(id)) {
                    next[i] = progress.state(j);
                    break;
                }
            }
        }
        return new String(next);
    }

    private record Carry(PlannedExercise exercise, LocalDate from) {
    }

    private static void collectUnfinished(PlanDay day, DayProgress progress, List<Carry> out) {
        for (int i = 0; i < day.exercises().size(); i++) {
            PlannedExercise ex = day.exercises().get(i);
            if (ex.optional()) continue;
            char state = progress == null || i >= progress.getSlotStates().length() ? DayProgress.PENDING : progress.state(i);
            if (state != DayProgress.DONE) out.add(new Carry(ex, day.date()));
        }
    }

    private static int bestDay(List<PlanDay> days, Map<LocalDate, DayProgress> progress, PlannedExercise ex, Catalog catalog) {
        int best = -1;
        double bestScore = Double.POSITIVE_INFINITY;
        Set<Muscle> want = muscles(ex, catalog);
        for (int i = 0; i < days.size(); i++) {
            PlanDay d = days.get(i);
            if (d.rest()) continue;
            DayProgress p = progress.get(d.date());
            if (p != null && p.getStatus() == DayProgress.Status.COMPLETED) continue;
            if (d.exercises().stream().anyMatch(e -> e.exerciseId().equals(ex.exerciseId()))) continue;
            int extras = Math.max(0, d.exercises().size() - 6);
            if (extras >= MAX_EXTRA) continue;
            int projected = d.estimatedMinutes() + Math.max(1, Math.round(ex.estSeconds() / 60f));
            if (projected > d.minutes() + EXTRA_MINUTES) continue;
            double overlap = overlap(d, want, catalog);
            double score = d.exercises().size() * 10 + d.estimatedMinutes() - overlap * 8;
            if (score < bestScore) {
                bestScore = score;
                best = i;
            }
        }
        return best;
    }

    private static double overlap(PlanDay day, Set<Muscle> want, Catalog catalog) {
        if (want.isEmpty()) return 0;
        Set<Muscle> have = new HashSet<>();
        for (PlannedExercise e : day.exercises()) have.addAll(muscles(e, catalog));
        long hit = want.stream().filter(have::contains).count();
        return hit;
    }

    private static Set<Muscle> muscles(PlannedExercise ex, Catalog catalog) {
        return catalog.exercise(ex.exerciseId()).map(ExerciseDef::primary).map(Set::copyOf).orElse(Set.of());
    }

    private static PlanDay rest(PlanDay prev) {
        return new PlanDay(prev.index(), prev.date(), prev.dayOfWeek(), true, "REST", "Rest & recover",
                "Walk, stretch, sleep well", List.of(), 0, 0, null, null, List.of());
    }

    private static List<PlannedExercise> reindex(List<PlannedExercise> list) {
        List<PlannedExercise> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) out.add(withSlot(list.get(i), i));
        return out;
    }

    private static PlannedExercise withSlot(PlannedExercise e, int slot) {
        return new PlannedExercise(slot, e.exerciseId(), e.name(), e.role(), e.pattern(), e.sets(), e.repsMin(), e.repsMax(),
                e.repsLabel(), e.restSec(), e.rir(), e.intensity(), e.startKg(), e.loadUnit(), e.estSeconds(),
                e.cardioMinutes(), e.cardioProtocol(), e.hrLow(), e.hrHigh(), e.optional());
    }
}
