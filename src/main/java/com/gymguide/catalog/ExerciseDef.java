package com.gymguide.catalog;

import com.gymguide.plan.domain.Enums.Mechanic;
import com.gymguide.plan.domain.Enums.Muscle;
import com.gymguide.plan.domain.Enums.Pattern;

import java.util.List;
import java.util.Set;

/**
 * One catalog exercise.
 * requires: alternative equipment sets; the exercise is available when ANY set is fully owned ([] = bodyweight).
 * load: BB | DB | KB | MC | CB | BW | TIME | CARDIO. ratio: beginner ~10RM as a fraction of bodyweight.
 */
public record ExerciseDef(
        String id,
        String name,
        Pattern pattern,
        List<Muscle> primary,
        List<Muscle> secondary,
        Mechanic mechanic,
        List<List<String>> requires,
        String load,
        double ratio,
        String level,
        String impact,
        List<String> steps,
        List<String> cues,
        List<String> mistakes,
        List<String> images,
        String source) {

    public boolean availableWith(Set<String> equipment) {
        return requires.stream().anyMatch(equipment::containsAll);
    }

    public boolean isBodyweightOnly() {
        return requires.stream().anyMatch(List::isEmpty);
    }

    public boolean isHighImpact() {
        return "HIGH".equals(impact);
    }

    public boolean isIntermediate() {
        return "INTERMEDIATE".equals(level);
    }

    public boolean isLowerBody() {
        return switch (pattern) {
            case SQUAT, HINGE, LUNGE, QUAD_ISO, HAM_ISO, GLUTE, CALVES -> true;
            default -> false;
        };
    }
}
