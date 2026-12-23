package com.gymguide.plan.engine;

import com.gymguide.catalog.ExerciseDef;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Gradual overload. Weight stays put for 4 weeks. Successful weeks add one rep,
 * then one set (reps return to the bottom of the range). After 4 weeks at the top,
 * weight goes up one step and reps and sets reset.
 */
public final class LiftProgression {

    public static final int WEEKS_BEFORE_WEIGHT = 4;
    public static final int EXTRA_SETS = 2;

    private LiftProgression() {
    }

    public record State(
            Double weightKg,
            int sets,
            int targetReps,
            int repsMin,
            int repsMax,
            int baselineSets,
            LocalDate weightWeek,
            LocalDate progressedWeek,
            LocalDate lastSessionWeek,
            boolean lastHit) {
    }

    public record Step(State state, String note) {
    }

    public static State seed(Double weightKg, int sets, int repsMin, int repsMax, LocalDate weekStart) {
        int target = Math.max(1, repsMin);
        return new State(weightKg, sets, target, repsMin, Math.max(repsMin, repsMax), sets, weekStart, weekStart, null, false);
    }

    /** Apply at most one step when a new week starts, based on last week's result. */
    public static Step advance(State s, ExerciseDef ex, LocalDate weekStart) {
        if (s.progressedWeek() != null && !s.progressedWeek().isBefore(weekStart)) {
            return new Step(s, holdNote(s, weekStart));
        }
        boolean trainedLastWeek = s.lastSessionWeek() != null && s.lastSessionWeek().isBefore(weekStart)
                && !s.lastSessionWeek().isBefore(weekStart.minusWeeks(1));
        if (!trainedLastWeek || !s.lastHit()) {
            State held = copy(s, s.weightKg(), s.sets(), s.targetReps(), s.weightWeek(), weekStart, s.lastSessionWeek(), s.lastHit());
            return new Step(held, trainedLastWeek
                    ? "Same targets as last week — hit every set at " + s.targetReps() + " before anything goes up."
                    : holdNote(s, weekStart));
        }
        if (s.targetReps() < s.repsMax()) {
            int reps = s.targetReps() + 1;
            State next = copy(s, s.weightKg(), s.sets(), reps, s.weightWeek(), weekStart, s.lastSessionWeek(), false);
            return new Step(next, "You hit every set last week. This week: " + s.sets() + " × " + reps + ". Weight stays the same.");
        }
        if (s.sets() < s.baselineSets() + EXTRA_SETS) {
            int sets = s.sets() + 1;
            State next = copy(s, s.weightKg(), sets, s.repsMin(), s.weightWeek(), weekStart, s.lastSessionWeek(), false);
            return new Step(next, "Reps are at the top of the range. This week: " + sets + " sets, back to " + s.repsMin() + " reps. Weight stays the same.");
        }
        long weeks = ChronoUnit.WEEKS.between(s.weightWeek(), weekStart);
        if (weeks < WEEKS_BEFORE_WEIGHT || s.weightKg() == null || ex == null) {
            State held = copy(s, s.weightKg(), s.sets(), s.targetReps(), s.weightWeek(), weekStart, s.lastSessionWeek(), false);
            long left = Math.max(1, WEEKS_BEFORE_WEIGHT - weeks);
            return new Step(held, "Holding this weight for " + left + " more week" + (left == 1 ? "" : "s") + ". Keep hitting " + s.sets() + " × " + s.targetReps() + ".");
        }
        double nextKg = LoadEstimator.increment(ex, s.weightKg());
        State next = copy(s, nextKg, s.baselineSets(), s.repsMin(), weekStart, weekStart, s.lastSessionWeek(), false);
        return new Step(next, "Four weeks on this weight and the work is done. Move up one step, back to "
                + s.baselineSets() + " × " + s.repsMin() + ".");
    }

    public static State record(State s, boolean hit, LocalDate sessionWeek) {
        return copy(s, s.weightKg(), s.sets(), s.targetReps(), s.weightWeek(), s.progressedWeek(), sessionWeek, hit);
    }

    private static String holdNote(State s, LocalDate weekStart) {
        long weeks = Math.max(0, ChronoUnit.WEEKS.between(s.weightWeek(), weekStart));
        if (s.weightKg() == null) return "Add a rep when every set feels solid. Weight changes only after 4 weeks.";
        return "Week " + Math.min(WEEKS_BEFORE_WEIGHT, weeks + 1) + " of " + WEEKS_BEFORE_WEIGHT
                + " on this weight. Build reps, then a set. The load moves only after week 4.";
    }

    private static State copy(State s, Double kg, int sets, int reps, LocalDate weightWeek,
                              LocalDate progressed, LocalDate lastSession, boolean hit) {
        return new State(kg, sets, reps, s.repsMin(), s.repsMax(), s.baselineSets(), weightWeek, progressed, lastSession, hit);
    }
}
