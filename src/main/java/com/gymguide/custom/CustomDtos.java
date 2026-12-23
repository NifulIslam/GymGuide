package com.gymguide.custom;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class CustomDtos {

    private CustomDtos() {
    }

    /** null = keep the catalog default for that field. An empty list means "none". */
    public record CustomRequest(
            @Size(max = 80, message = "Name is too long (80 characters max)") String name,
            @Size(max = 15, message = "Up to 15 steps") List<@Size(max = 300, message = "Each step must be under 300 characters") String> steps,
            @Size(max = 12, message = "Up to 12 do's") List<@Size(max = 200, message = "Each do must be under 200 characters") String> cues,
            @Size(max = 12, message = "Up to 12 don'ts") List<@Size(max = 200, message = "Each don't must be under 200 characters") String> mistakes,
            @Size(max = 1000, message = "Notes are too long (1000 characters max)") String notes,
            boolean hideDefaultImages,
            @Min(value = 1, message = "At least 1 set") @Max(value = 10, message = "At most 10 sets") Integer sets,
            @Min(value = 1, message = "At least 1 rep") @Max(value = 100, message = "At most 100 reps") Integer repsMin,
            @Min(value = 1, message = "At least 1 rep") @Max(value = 100, message = "At most 100 reps") Integer repsMax,
            @Min(value = 0, message = "Rest can't be negative") @Max(value = 600, message = "Rest is at most 10 minutes") Integer restSec) {
    }

    public record CustomView(
            String exerciseId,
            String name,
            List<String> steps,
            List<String> cues,
            List<String> mistakes,
            String notes,
            boolean hideDefaultImages,
            Integer sets,
            Integer repsMin,
            Integer repsMax,
            Integer restSec,
            List<UUID> photos,
            Instant updatedAt) {
    }
}
