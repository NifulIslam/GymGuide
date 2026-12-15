package com.gymguide.plan.engine.rx;

import com.gymguide.plan.domain.Enums.Goal;
import com.gymguide.plan.domain.Enums.Role;

/**
 * Strategy: base prescription per exercise role for a training goal.
 * Values follow the ACSM 2026 position stand (heavy ≥80% 1RM for strength, ≥10 weekly sets for
 * hypertrophy, sets ended 1–3 reps short of failure) and common rest-interval evidence.
 */
public interface GoalScheme {

    Prescription prescribe(Role role);

    static GoalScheme of(Goal goal) {
        return switch (goal) {
            case STRENGTH -> role -> switch (role) {
                case MAIN -> new Prescription(3, 3, 5, 180, 2, "Heavy · ~85% of your max");
                case COMPOUND -> new Prescription(3, 6, 8, 150, 2, "Moderately heavy");
                case ISOLATION -> new Prescription(2, 8, 12, 90, 2, "Controlled");
                case CORE -> new Prescription(3, 8, 12, 60, 2, "Brace hard");
                case CARDIO -> new Prescription(1, 1, 1, 0, 0, "Easy");
            };
            case HYPERTROPHY -> role -> switch (role) {
                case MAIN -> new Prescription(3, 6, 10, 150, 2, "Challenging");
                case COMPOUND -> new Prescription(3, 8, 12, 120, 2, "Challenging");
                case ISOLATION -> new Prescription(3, 10, 15, 75, 1, "Close to failure");
                case CORE -> new Prescription(3, 10, 15, 60, 2, "Controlled");
                case CARDIO -> new Prescription(1, 1, 1, 0, 0, "Easy");
            };
            case FAT_LOSS -> role -> switch (role) {
                case MAIN -> new Prescription(3, 6, 10, 120, 2, "Keep it heavy to hold muscle");
                case COMPOUND -> new Prescription(3, 8, 12, 90, 2, "Challenging");
                case ISOLATION -> new Prescription(2, 12, 15, 60, 2, "Steady pace");
                case CORE -> new Prescription(3, 12, 15, 45, 2, "Controlled");
                case CARDIO -> new Prescription(1, 1, 1, 0, 0, "Intervals");
            };
            case ENDURANCE -> role -> switch (role) {
                case MAIN -> new Prescription(3, 10, 15, 90, 3, "Moderate");
                case COMPOUND -> new Prescription(2, 12, 15, 60, 3, "Moderate");
                case ISOLATION -> new Prescription(2, 15, 20, 45, 2, "Light, high reps");
                case CORE -> new Prescription(3, 15, 20, 45, 2, "Steady");
                case CARDIO -> new Prescription(1, 1, 1, 0, 0, "Zone 2");
            };
            case GENERAL -> role -> switch (role) {
                case MAIN -> new Prescription(3, 6, 10, 120, 2, "Challenging");
                case COMPOUND -> new Prescription(3, 8, 12, 90, 2, "Moderate");
                case ISOLATION -> new Prescription(2, 10, 15, 60, 2, "Controlled");
                case CORE -> new Prescription(3, 10, 15, 45, 2, "Controlled");
                case CARDIO -> new Prescription(1, 1, 1, 0, 0, "Easy");
            };
        };
    }
}
