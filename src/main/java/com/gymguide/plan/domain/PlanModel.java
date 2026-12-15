package com.gymguide.plan.domain;

import com.gymguide.plan.domain.Enums.Role;

import java.time.LocalDate;
import java.util.List;

/** Immutable plan documents. Persisted as JSON and returned (enriched) to the client. */
public final class PlanModel {

    private PlanModel() {
    }

    public record WeekPlan(
            LocalDate weekStart,
            String splitLabel,
            int trainingDays,
            List<PlanDay> days,
            List<VolumeRow> volume,
            int cardioMinutes,
            List<String> notes,
            int hrMax,
            int[] zone2,
            int[] intervals) {

        public WeekPlan withDays(List<PlanDay> newDays) {
            return new WeekPlan(weekStart, splitLabel, trainingDays, newDays, volume, cardioMinutes, notes, hrMax, zone2, intervals);
        }
    }

    public record PlanDay(
            int index,
            LocalDate date,
            String dayOfWeek,
            boolean rest,
            String focus,
            String title,
            String subtitle,
            List<String> muscles,
            int minutes,
            int estimatedMinutes,
            String warmup,
            String cooldown,
            List<PlannedExercise> exercises) {

        public PlanDay withExercises(List<PlannedExercise> list, int estimated) {
            return new PlanDay(index, date, dayOfWeek, rest, focus, title, subtitle, muscles, minutes, estimated, warmup, cooldown, list);
        }
    }

    public record PlannedExercise(
            int slot,
            String exerciseId,
            String name,
            Role role,
            String pattern,
            int sets,
            int repsMin,
            int repsMax,
            String repsLabel,
            int restSec,
            int rir,
            String intensity,
            Double startKg,
            String loadUnit,
            int estSeconds,
            Integer cardioMinutes,
            String cardioProtocol,
            Integer hrLow,
            Integer hrHigh,
            boolean optional) {
    }

    public record VolumeRow(String muscle, double sets, int targetMin, int targetMax, String status) {
    }
}
