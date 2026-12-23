package com.gymguide.plan;

import com.gymguide.plan.domain.PlanModel.PlannedExercise;
import com.gymguide.plan.domain.PlanModel.VolumeRow;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class PlanDtos {

    private PlanDtos() {
    }

    public enum DayStatus { REST, DONE, IN_PROGRESS, TODAY, MISSED, UPCOMING }

    public record WeekView(LocalDate weekStart, LocalDate today, String timezone, String splitLabel, int trainingDays,
                           int planVersion, List<DayView> days, List<VolumeRow> volume, int cardioMinutes,
                           List<String> notes, int hrMax, int[] zone2, int[] intervals, Stats stats,
                           String weightUnit, List<CatchUpView> catchUp) {
    }

    public record CatchUpView(String id, LocalDate fromDate, String state, ExerciseView exercise) {
    }

    public record DayView(int index, LocalDate date, String dayOfWeek, boolean rest, String focus, String title,
                          String subtitle, List<String> muscles, int minutes, int estimatedMinutes, String warmup,
                          String cooldown, DayStatus status, boolean playable, Instant completedAt,
                          List<ExerciseView> exercises) {
    }

    /** state: PENDING | DONE | SKIPPED */
    public record ExerciseView(PlannedExercise plan, String state, Double suggestedKg, String progression, String last) {
    }

    public record Stats(int completedThisWeek, int plannedThisWeek, int setsThisWeek, long volumeKgThisWeek,
                        int streakWeeks, List<WeekBar> history) {
    }

    public record WeekBar(LocalDate weekStart, int completed) {
    }

    public enum Action { DONE, SKIP }

    public record SetEntry(
            @DecimalMin(value = "0", message = "Weight can't be negative") @DecimalMax(value = "1000", message = "Weight looks too high") Double weightKg,
            @Min(value = 0, message = "Reps can't be negative") @Max(value = 600, message = "Reps look too high") int reps) {
    }

    public record LogRequest(@NotNull Action action, @Size(max = 12, message = "Too many sets") List<@Valid SetEntry> sets) {
    }

    public record SwapRequest(@NotBlank @Size(max = 40) String exerciseId) {
    }

    public record Alternative(String id, String name, String image, String load) {
    }
}
