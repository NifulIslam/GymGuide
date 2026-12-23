package com.gymguide.custom;

import java.util.List;

/**
 * One user's personal version of a catalog exercise. Every field is optional: null means "use the catalog default".
 * Stored as encrypted JSON.
 */
public record CustomContent(
        String name,
        List<String> steps,
        List<String> cues,
        List<String> mistakes,
        String notes,
        boolean hideDefaultImages,
        Integer sets,
        Integer repsMin,
        Integer repsMax,
        Integer restSec) {

    public boolean hasPrescription() {
        return sets != null || repsMin != null || restSec != null;
    }

    public boolean isEmpty() {
        return name == null && steps == null && cues == null && mistakes == null && notes == null
                && !hideDefaultImages && !hasPrescription();
    }
}
