package com.gymguide.plan.engine;

import com.gymguide.plan.domain.Enums.Experience;
import com.gymguide.plan.domain.Enums.Goal;
import com.gymguide.plan.domain.Enums.Sex;
import com.gymguide.plan.domain.Enums.SplitType;

import java.time.DayOfWeek;
import java.util.Set;
import java.util.SortedMap;

/** Everything the planner needs to know about a person, decoupled from persistence. */
public record ProfileSnapshot(
        double heightCm,
        double weightKg,
        int age,
        Sex sex,
        Experience experience,
        Goal primaryGoal,
        Goal secondaryGoal,
        SplitType split,
        SortedMap<DayOfWeek, Integer> schedule,
        Set<String> equipment,
        int seed) {

    public double bmi() {
        double m = heightCm / 100.0;
        return weightKg / (m * m);
    }

    /** Joint-friendly cardio for higher BMI or older lifters. */
    public boolean lowImpactOnly() {
        return bmi() >= 30 || age >= 60;
    }

    public boolean hasGoal(Goal g) {
        return primaryGoal == g || secondaryGoal == g;
    }

    public int trainingDays() {
        return schedule.size();
    }

    public int hrMax() {
        return (int) Math.round(208 - 0.7 * age); // Tanaka et al., 2001
    }
}
