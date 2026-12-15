package com.gymguide.plan.engine;

import com.gymguide.catalog.ExerciseDef;
import com.gymguide.plan.domain.Enums.Sex;
import com.gymguide.plan.engine.rx.Prescription;

/**
 * Conservative first-session load estimate. It's a starting point only: the
 * session player asks people to adjust until the last rep leaves the prescribed reps in reserve,
 * and logged sets then drive progression.
 */
public final class LoadEstimator {

    private static final int[] KETTLEBELLS = {4, 6, 8, 10, 12, 14, 16, 20, 24, 28, 32, 40, 48};

    private LoadEstimator() {
    }

    public static String unit(String load) {
        return switch (load) {
            case "BB" -> "kg total";
            case "DB" -> "kg per hand";
            case "KB" -> "kg bell";
            case "MC", "CB" -> "kg on the stack";
            default -> null;
        };
    }

    public static Double estimate(ExerciseDef ex, ProfileSnapshot p, Prescription rx) {
        if (ex.ratio() <= 0 || unit(ex.load()) == null) return null;
        double exp = switch (p.experience()) {
            case BEGINNER -> 1.0;
            case INTERMEDIATE -> 1.35;
            case ADVANCED -> 1.7;
        };
        boolean lower = ex.isLowerBody();
        double sex = p.sex() == Sex.FEMALE ? (lower ? 0.75 : 0.6) : p.sex() == Sex.OTHER ? (lower ? 0.88 : 0.8) : 1.0;
        double age = p.age() >= 65 ? 0.75 : p.age() >= 50 ? 0.85 : p.age() < 18 ? 0.8 : 1.0;
        // ~3.3% per rep away from a 10-rep effort (Epley-style), plus a little extra margin for reps in reserve
        double reps = Math.max(1, Math.min(1.25, 1 + (10 - rx.avgReps()) * 0.033)) * (1 - Math.max(0, rx.rir() - 2) * 0.04);
        double kg = ex.ratio() * p.weightKg() * exp * sex * age * reps;
        return round(ex.load(), kg);
    }

    public static double round(String load, double kg) {
        return switch (load) {
            case "BB" -> Math.max(20, Math.round(kg / 2.5) * 2.5);
            case "DB" -> kg <= 10 ? Math.max(2, Math.round(kg)) : Math.round(kg / 2) * 2;
            case "KB" -> nearestBell(kg);
            case "CB" -> Math.max(2.5, Math.round(kg / 2.5) * 2.5);
            default -> Math.max(5, Math.round(kg / 5) * 5);
        };
    }

    /** Next sensible jump once every set reaches the top of the rep range. */
    public static double increment(ExerciseDef ex, double current) {
        return switch (ex.load()) {
            case "BB" -> current + (ex.isLowerBody() ? 5 : 2.5);
            case "DB" -> current + (current < 10 ? 1 : 2);
            case "KB" -> nextBell(current);
            case "CB" -> current + 2.5;
            default -> current + 5;
        };
    }

    private static double nearestBell(double kg) {
        int best = KETTLEBELLS[0];
        for (int b : KETTLEBELLS) if (Math.abs(b - kg) < Math.abs(best - kg)) best = b;
        return Math.max(8, best);
    }

    private static double nextBell(double kg) {
        for (int b : KETTLEBELLS) if (b > kg) return b;
        return kg + 8;
    }
}
