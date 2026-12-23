package com.gymguide.plan;

import com.gymguide.custom.CustomContent;
import com.gymguide.plan.domain.Enums.Role;
import com.gymguide.plan.domain.PlanModel.PlannedExercise;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PersonalizeTest {

    private static PlannedExercise bench() {
        return new PlannedExercise(0, "bench_press", "Bench Press", Role.MAIN, "PRESS", 3, 6, 10, "6–10 reps", 120, 2,
                "Hard", 60.0, "kg", 60 + 3 * 160, null, null, null, null, false);
    }

    private static CustomContent rx(Integer sets, Integer min, Integer max, Integer rest) {
        return new CustomContent(null, null, null, null, null, false, sets, min, max, rest);
    }

    @Test
    void noCustomizationKeepsThePlan() {
        PlannedExercise pe = bench();
        assertThat(PlanService.personalize(pe, null)).isSameAs(pe);
        assertThat(PlanService.personalize(pe, rx(null, null, null, null))).isSameAs(pe);
    }

    @Test
    void personalNumbersReplaceTheGeneratedOnes() {
        PlannedExercise out = PlanService.personalize(bench(), rx(5, 3, 5, 180));
        assertThat(out.sets()).isEqualTo(5);
        assertThat(out.repsMin()).isEqualTo(3);
        assertThat(out.repsMax()).isEqualTo(5);
        assertThat(out.repsLabel()).isEqualTo("3–5 reps");
        assertThat(out.restSec()).isEqualTo(180);
        assertThat(out.estSeconds()).isEqualTo(60 + (40 + 180) * 5);
        assertThat(out.startKg()).isEqualTo(60.0);
    }

    @Test
    void partialOverridesKeepTheRest() {
        PlannedExercise out = PlanService.personalize(bench(), rx(4, null, null, null));
        assertThat(out.sets()).isEqualTo(4);
        assertThat(out.repsLabel()).isEqualTo("6–10 reps");
        assertThat(out.restSec()).isEqualTo(120);
    }

    @Test
    void customNameAppliesEvenToCardio() {
        PlannedExercise walk = new PlannedExercise(3, "treadmill_walk", "Incline Walk", Role.CARDIO, "CARDIO", 1, 0, 0,
                "20 min", 0, 0, "Easy", null, null, 1200, 20, "Zone 2", 110, 130, true);
        CustomContent mine = new CustomContent("Hill walk", null, null, null, null, false, 5, 1, 2, 30);
        PlannedExercise out = PlanService.personalize(walk, mine);
        assertThat(out.name()).isEqualTo("Hill walk");
        assertThat(out.sets()).isEqualTo(1);
        assertThat(out.cardioMinutes()).isEqualTo(20);
    }

    @Test
    void repLabelsKeepTheirUnits() {
        assertThat(PlanService.repsLabel("30–45 s hold", 20, 40)).isEqualTo("20–40 s hold");
        assertThat(PlanService.repsLabel("8–12 reps each side", 10, 10)).isEqualTo("10 reps each side");
        assertThat(PlanService.repsLabel("8–12 reps", 6, 8)).isEqualTo("6–8 reps");
    }
}
