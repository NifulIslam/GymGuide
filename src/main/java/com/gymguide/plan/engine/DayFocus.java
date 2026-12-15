package com.gymguide.plan.engine;

import com.gymguide.plan.domain.Enums.Mechanic;
import com.gymguide.plan.domain.Enums.Pattern;

import java.util.List;

import static com.gymguide.plan.domain.Enums.Pattern.*;

/** A session template: ordered movement slots, big compound lifts first. */
public enum DayFocus {

    FULL_A("Full body A", "Squat · Press · Pull", List.of("Legs", "Chest", "Back", "Shoulders"),
            c(SQUAT), c(HORIZONTAL_PUSH), c(VERTICAL_PULL), c(HINGE), s(LATERAL_DELT), s(BICEPS), s(TRICEPS), s(CALVES), s(CORE)),
    FULL_B("Full body B", "Hinge · Incline · Row", List.of("Legs", "Chest", "Back", "Shoulders"),
            c(HINGE), c(INCLINE_PUSH), c(HORIZONTAL_PULL), c(LUNGE), c(VERTICAL_PUSH), s(REAR_DELT), s(TRICEPS), s(BICEPS), s(CORE)),
    UPPER_A("Upper body A", "Horizontal press focus", List.of("Chest", "Back", "Shoulders", "Arms"),
            c(HORIZONTAL_PUSH), c(VERTICAL_PULL), c(VERTICAL_PUSH), c(HORIZONTAL_PULL), s(LATERAL_DELT), s(TRICEPS), s(BICEPS), s(REAR_DELT), s(CHEST_ISO)),
    UPPER_B("Upper body B", "Incline & row focus", List.of("Chest", "Back", "Shoulders", "Arms"),
            c(INCLINE_PUSH), c(HORIZONTAL_PULL), c(VERTICAL_PUSH), c(VERTICAL_PULL), s(CHEST_ISO), s(BICEPS), s(TRICEPS), s(LATERAL_DELT)),
    LOWER_A("Lower body A", "Squat focus", List.of("Quads", "Hamstrings", "Glutes", "Calves"),
            c(SQUAT), c(HINGE), c(LUNGE), s(QUAD_ISO), s(HAM_ISO), s(CALVES), s(CORE)),
    LOWER_B("Lower body B", "Hinge & glute focus", List.of("Hamstrings", "Glutes", "Quads", "Calves"),
            c(HINGE), c(SQUAT), c(GLUTE), s(HAM_ISO), s(QUAD_ISO), s(CALVES), s(CORE)),
    PUSH("Push", "Chest · Shoulders · Triceps", List.of("Chest", "Shoulders", "Triceps"),
            c(HORIZONTAL_PUSH), c(VERTICAL_PUSH), c(INCLINE_PUSH), s(LATERAL_DELT), s(TRICEPS), s(CHEST_ISO), s(TRICEPS)),
    PULL("Pull", "Back · Rear delts · Biceps", List.of("Back", "Rear delts", "Biceps"),
            c(VERTICAL_PULL), c(HORIZONTAL_PULL), c(HORIZONTAL_PULL), s(REAR_DELT), s(BICEPS), s(BICEPS), s(CORE)),
    LEGS("Legs", "Quads · Hamstrings · Glutes", List.of("Quads", "Hamstrings", "Glutes", "Calves"),
            c(SQUAT), c(HINGE), c(LUNGE), s(QUAD_ISO), s(HAM_ISO), s(GLUTE), s(CALVES), s(CORE)),
    CHEST_TRICEPS("Chest + Triceps", "Pressing power & arm size", List.of("Chest", "Triceps"),
            c(HORIZONTAL_PUSH), c(INCLINE_PUSH), s(CHEST_ISO), s(TRICEPS), s(TRICEPS), s(CHEST_ISO), s(CORE)),
    BACK_BICEPS("Back + Biceps", "Width, thickness & curls", List.of("Back", "Biceps"),
            c(VERTICAL_PULL), c(HORIZONTAL_PULL), c(HORIZONTAL_PULL), s(BICEPS), s(REAR_DELT), s(BICEPS), s(CORE)),
    LEGS_CORE("Legs + Core", "Lower body strength & trunk", List.of("Quads", "Hamstrings", "Glutes", "Core"),
            c(SQUAT), c(HINGE), c(LUNGE), s(HAM_ISO), s(CALVES), s(CORE), s(CORE)),
    SHOULDERS_ARMS("Shoulders + Arms", "Delts, biceps & triceps", List.of("Shoulders", "Biceps", "Triceps"),
            c(VERTICAL_PUSH), s(LATERAL_DELT), s(BICEPS), s(TRICEPS), s(REAR_DELT), s(BICEPS), s(TRICEPS)),
    CHEST_BACK("Chest + Back", "Antagonist push / pull", List.of("Chest", "Back"),
            c(HORIZONTAL_PUSH), c(VERTICAL_PULL), c(INCLINE_PUSH), c(HORIZONTAL_PULL), s(CHEST_ISO), s(REAR_DELT)),
    LEGS_SHOULDERS("Legs + Shoulders", "Squat, hinge & overhead", List.of("Legs", "Shoulders"),
            c(SQUAT), c(VERTICAL_PUSH), c(HINGE), s(LATERAL_DELT), c(LUNGE), s(CALVES), s(REAR_DELT)),
    CONDITIONING("Conditioning", "Aerobic engine & core", List.of("Cardio", "Core", "Glutes"),
            s(CARDIO), s(CORE), s(GLUTE), s(CORE));

    public record Slot(Pattern pattern, Mechanic prefer) {
    }

    public final String title;
    public final String subtitle;
    public final List<String> muscles;
    public final List<Slot> slots;

    DayFocus(String title, String subtitle, List<String> muscles, Slot... slots) {
        this.title = title;
        this.subtitle = subtitle;
        this.muscles = muscles;
        this.slots = List.of(slots);
    }

    private static Slot c(Pattern p) {
        return new Slot(p, Mechanic.COMPOUND);
    }

    private static Slot s(Pattern p) {
        return new Slot(p, null);
    }
}
