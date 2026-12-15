package com.gymguide.plan.domain;

/** Vocabulary shared by the catalog, the profile and the planner. */
public final class Enums {

    private Enums() {
    }

    public enum Goal {
        STRENGTH("Get stronger"),
        HYPERTROPHY("Build muscle"),
        FAT_LOSS("Lose fat"),
        ENDURANCE("Endurance"),
        GENERAL("General fitness");

        public final String label;

        Goal(String label) {
            this.label = label;
        }
    }

    public enum Experience {
        BEGINNER, INTERMEDIATE, ADVANCED
    }

    public enum Sex {
        MALE, FEMALE, OTHER
    }

    public enum SplitType {
        AUTO("Smart pick"),
        FULL_BODY("Full body"),
        UPPER_LOWER("Upper / Lower"),
        PUSH_PULL_LEGS("Push / Pull / Legs"),
        MUSCLE_PAIRS("Two muscle groups per day");

        public final String label;

        SplitType(String label) {
            this.label = label;
        }
    }

    public enum Mechanic {
        COMPOUND, ISOLATION, CARDIO
    }

    public enum Muscle {
        CHEST, BACK, SHOULDERS, BICEPS, TRICEPS, QUADS, HAMSTRINGS, GLUTES, CALVES, CORE, CARDIO
    }

    public enum Pattern {
        HORIZONTAL_PUSH, INCLINE_PUSH, VERTICAL_PUSH, VERTICAL_PULL, HORIZONTAL_PULL,
        CHEST_ISO, LATERAL_DELT, REAR_DELT, BICEPS, TRICEPS,
        SQUAT, HINGE, LUNGE, QUAD_ISO, HAM_ISO, GLUTE, CALVES, CORE, CARDIO
    }

    /** Role of an exercise inside a session; drives the prescription. */
    public enum Role {
        MAIN, COMPOUND, ISOLATION, CORE, CARDIO
    }
}
