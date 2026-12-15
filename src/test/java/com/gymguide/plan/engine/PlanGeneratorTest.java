package com.gymguide.plan.engine;

import com.gymguide.catalog.Catalog;
import com.gymguide.catalog.ExerciseDef;
import com.gymguide.plan.domain.Enums.Experience;
import com.gymguide.plan.domain.Enums.Goal;
import com.gymguide.plan.domain.Enums.Role;
import com.gymguide.plan.domain.Enums.Sex;
import com.gymguide.plan.domain.Enums.SplitType;
import com.gymguide.plan.domain.PlanModel.PlanDay;
import com.gymguide.plan.domain.PlanModel.PlannedExercise;
import com.gymguide.plan.domain.PlanModel.VolumeRow;
import com.gymguide.plan.domain.PlanModel.WeekPlan;
import com.gymguide.plan.engine.split.SplitRegistry;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class PlanGeneratorTest {

    static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);
    static final Set<String> FULL_GYM = Set.of("barbell", "rack", "bench", "dumbbells", "kettlebells", "cable",
            "lat_pulldown", "row_machine", "chest_press", "pec_deck", "shoulder_press", "smith", "leg_press",
            "hack_squat", "leg_extension", "leg_curl", "calf_machine", "abductor", "preacher", "pullup_bar",
            "dip_station", "medicine_ball", "ab_wheel", "treadmill", "bike", "elliptical", "rower", "stair");

    static Catalog catalog;
    static PlanGenerator generator;

    @BeforeAll
    static void setUp() {
        catalog = new Catalog(JsonMapper.builder().build());
        generator = new PlanGenerator(catalog, new SplitRegistry());
    }

    static SortedMap<DayOfWeek, Integer> days(int count, int minutes) {
        DayOfWeek[] order = {DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY, DayOfWeek.TUESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.SATURDAY};
        SortedMap<DayOfWeek, Integer> m = new TreeMap<>();
        for (int i = 0; i < count; i++) m.put(order[i], minutes);
        return m;
    }

    static ProfileSnapshot profile(Goal primary, Goal secondary, SplitType split, SortedMap<DayOfWeek, Integer> schedule,
                                   Set<String> equipment) {
        return new ProfileSnapshot(178, 80, 30, Sex.MALE, Experience.INTERMEDIATE, primary, secondary, split,
                schedule, equipment, 0);
    }

    static List<PlanDay> training(WeekPlan plan) {
        return plan.days().stream().filter(d -> !d.rest()).toList();
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 3, 4, 5, 6})
    void everyWeekHasTheChosenTrainingDaysAndAtLeastOneRestDay(int n) {
        for (SplitType split : SplitType.values()) {
            WeekPlan plan = generator.generate(profile(Goal.GENERAL, null, split, days(n, 60), FULL_GYM), MONDAY);
            assertThat(plan.days()).hasSize(7);
            assertThat(training(plan)).hasSize(n);
            assertThat(plan.days().stream().filter(PlanDay::rest).count()).isGreaterThanOrEqualTo(1);
            assertThat(plan.days().get(0).date()).isEqualTo(MONDAY);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {30, 45, 60, 75, 90, 105, 120})
    void sessionsFitTheirTimeBudget(int minutes) {
        for (Goal goal : Goal.values()) {
            WeekPlan plan = generator.generate(profile(goal, null, SplitType.AUTO, days(4, minutes), FULL_GYM), MONDAY);
            for (PlanDay d : training(plan)) {
                assertThat(d.minutes()).isEqualTo(minutes);
                int required = d.estimatedMinutes() - d.exercises().stream().filter(PlannedExercise::optional)
                        .mapToInt(e -> e.estSeconds() / 60).sum();
                assertThat(required).as("%s %s min, %s", goal, minutes, d.title()).isLessThanOrEqualTo(minutes + 5);
                assertThat(d.exercises().size()).as("%s %s min, %s: %s", goal, minutes, d.title(), d.exercises())
                        .isGreaterThanOrEqualTo(PlanGenerator.MIN_EXERCISES);
            }
        }
    }

    @Test
    void longerSessionsGetMoreWork() {
        int shortSets = totalSets(generator.generate(profile(Goal.HYPERTROPHY, null, SplitType.AUTO, days(3, 45), FULL_GYM), MONDAY));
        int longSets = totalSets(generator.generate(profile(Goal.HYPERTROPHY, null, SplitType.AUTO, days(3, 105), FULL_GYM), MONDAY));
        assertThat(longSets).isGreaterThan(shortSets);
    }

    @Test
    void musclePairsTrainTwoGroupsPerDay() {
        WeekPlan plan = generator.generate(profile(Goal.HYPERTROPHY, null, SplitType.MUSCLE_PAIRS, days(4, 60), FULL_GYM), MONDAY);
        assertThat(training(plan)).extracting(PlanDay::focus)
                .containsExactly("CHEST_TRICEPS", "BACK_BICEPS", "LEGS_CORE", "SHOULDERS_ARMS");
        assertThat(training(plan)).allSatisfy(d -> assertThat(d.title()).contains("+"));
    }

    @ParameterizedTest
    @EnumSource(Goal.class)
    void exercisesOnlyUseSelectedEquipment(Goal goal) {
        Set<String> homeGym = Set.of("dumbbells", "bench", "pullup_bar");
        WeekPlan plan = generator.generate(profile(goal, null, SplitType.AUTO, days(4, 60), homeGym), MONDAY);
        for (PlanDay d : training(plan)) {
            for (PlannedExercise e : d.exercises()) {
                ExerciseDef def = catalog.exercise(e.exerciseId()).orElseThrow();
                assertThat(def.availableWith(homeGym)).as(e.exerciseId()).isTrue();
            }
        }
    }

    @Test
    void bodyweightOnlyStillProducesFullSessions() {
        WeekPlan plan = generator.generate(profile(Goal.GENERAL, null, SplitType.AUTO, days(3, 45), Set.of()), MONDAY);
        assertThat(training(plan)).allSatisfy(d -> assertThat(d.exercises().size()).isGreaterThanOrEqualTo(3));
    }

    @Test
    void strengthOpensWithHeavyLowRepMainLift() {
        WeekPlan plan = generator.generate(profile(Goal.STRENGTH, null, SplitType.AUTO, days(3, 75), FULL_GYM), MONDAY);
        for (PlanDay d : training(plan)) {
            PlannedExercise first = d.exercises().getFirst();
            assertThat(first.role()).isEqualTo(Role.MAIN);
            assertThat(first.repsMax()).isLessThanOrEqualTo(6);
            assertThat(first.restSec()).isGreaterThanOrEqualTo(150);
            assertThat(first.startKg()).isNotNull().isPositive();
        }
    }

    @Test
    void hypertrophyHitsWeeklyVolumeTargetsForMajorMuscles() {
        WeekPlan plan = generator.generate(profile(Goal.HYPERTROPHY, null, SplitType.AUTO, days(4, 75), FULL_GYM), MONDAY);
        for (String m : List.of("CHEST", "BACK", "QUADS")) {
            VolumeRow row = plan.volume().stream().filter(v -> v.muscle().equals(m)).findFirst().orElseThrow();
            assertThat(row.sets()).as(m).isGreaterThanOrEqualTo(10);
        }
    }

    @Test
    void fatLossAddsACardioFinisherEveryTrainingDay() {
        WeekPlan plan = generator.generate(profile(Goal.FAT_LOSS, null, SplitType.AUTO, days(3, 60), FULL_GYM), MONDAY);
        for (PlanDay d : training(plan)) {
            PlannedExercise last = d.exercises().getLast();
            assertThat(last.role()).isEqualTo(Role.CARDIO);
            assertThat(last.optional()).isFalse();
            assertThat(last.cardioMinutes()).isGreaterThanOrEqualTo(8);
        }
        assertThat(plan.cardioMinutes()).isPositive();
    }

    @Test
    void secondaryGoalChangesThePlan() {
        WeekPlan plain = generator.generate(profile(Goal.HYPERTROPHY, null, SplitType.AUTO, days(3, 60), FULL_GYM), MONDAY);
        WeekPlan blended = generator.generate(profile(Goal.HYPERTROPHY, Goal.STRENGTH, SplitType.AUTO, days(3, 60), FULL_GYM), MONDAY);
        PlannedExercise plainMain = training(plain).getFirst().exercises().getFirst();
        PlannedExercise blendedMain = training(blended).getFirst().exercises().getFirst();
        assertThat(blendedMain.repsMax()).isLessThan(plainMain.repsMax());
        assertThat(blended.notes()).anyMatch(n -> n.startsWith("Secondary goal"));
    }

    @Test
    void enduranceTurnsTheLastDayIntoConditioning() {
        WeekPlan plan = generator.generate(profile(Goal.ENDURANCE, null, SplitType.AUTO, days(3, 60), FULL_GYM), MONDAY);
        PlanDay last = training(plan).getLast();
        assertThat(last.focus()).isEqualTo("CONDITIONING");
        assertThat(last.exercises()).anyMatch(e -> e.role() == Role.CARDIO && e.hrLow() != null);
    }

    @Test
    void lowImpactCardioForHigherBmiOrOlderLifters() {
        ProfileSnapshot heavy = new ProfileSnapshot(170, 105, 45, Sex.FEMALE, Experience.BEGINNER, Goal.FAT_LOSS, null,
                SplitType.AUTO, days(3, 60), FULL_GYM, 0);
        assertThat(heavy.lowImpactOnly()).isTrue();
        WeekPlan plan = generator.generate(heavy, MONDAY);
        plan.days().stream().flatMap(d -> d.exercises().stream()).filter(e -> e.role() == Role.CARDIO)
                .forEach(e -> assertThat(catalog.exercise(e.exerciseId()).orElseThrow().isHighImpact()).as(e.exerciseId()).isFalse());
    }

    @Test
    void sameInputsGiveTheSamePlan() {
        ProfileSnapshot p = profile(Goal.GENERAL, Goal.FAT_LOSS, SplitType.UPPER_LOWER, days(4, 60), FULL_GYM);
        assertThat(generator.generate(p, MONDAY)).usingRecursiveComparison().isEqualTo(generator.generate(p, MONDAY));
    }

    @Test
    void repeatedFocusUsesVariedExercises() {
        WeekPlan plan = generator.generate(profile(Goal.HYPERTROPHY, null, SplitType.FULL_BODY, days(3, 60), FULL_GYM), MONDAY);
        List<PlanDay> t = training(plan);
        Set<String> a = t.get(0).exercises().stream().map(PlannedExercise::exerciseId).collect(Collectors.toSet());
        Set<String> c = t.get(2).exercises().stream().map(PlannedExercise::exerciseId).collect(Collectors.toSet());
        assertThat(t.get(0).focus()).isEqualTo(t.get(2).focus());
        assertThat(a).isNotEqualTo(c);
    }

    @Test
    void beginnersGetFewerSetsAndMoreRepsInReserve() {
        ProfileSnapshot beginner = new ProfileSnapshot(165, 60, 25, Sex.FEMALE, Experience.BEGINNER, Goal.HYPERTROPHY,
                null, SplitType.AUTO, days(3, 60), FULL_GYM, 0);
        WeekPlan plan = generator.generate(beginner, MONDAY);
        training(plan).stream().flatMap(d -> d.exercises().stream()).filter(e -> e.role() != Role.CARDIO)
                .forEach(e -> assertThat(e.rir()).isGreaterThanOrEqualTo(2));
    }

    private static int totalSets(WeekPlan plan) {
        return plan.days().stream().flatMap(d -> d.exercises().stream())
                .filter(e -> e.role() != Role.CARDIO).mapToInt(PlannedExercise::sets).sum();
    }
}
