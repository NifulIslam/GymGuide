package com.gymguide.plan.engine;

import com.gymguide.catalog.ExerciseDef;
import com.gymguide.plan.domain.Enums.Mechanic;
import com.gymguide.plan.domain.Enums.Muscle;
import com.gymguide.plan.domain.Enums.Pattern;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LiftProgressionTest {

    private static final LocalDate W1 = LocalDate.of(2026, 12, 14);
    private final ExerciseDef bench = new ExerciseDef("bench_press", "Bench", Pattern.HORIZONTAL_PUSH,
            List.of(Muscle.CHEST), List.of(), Mechanic.COMPOUND, List.of(List.of("barbell")), "BB", 0.7,
            "BEGINNER", "LOW", List.of(), List.of(), List.of(), List.of(), "test");

    @Test
    void successfulWeekAddsOneRepAndKeepsTheWeight() {
        var s = LiftProgression.seed(60.0, 3, 8, 12, W1);
        s = LiftProgression.record(s, true, W1);
        var step = LiftProgression.advance(s, bench, W1.plusWeeks(1));
        assertThat(step.state().weightKg()).isEqualTo(60.0);
        assertThat(step.state().sets()).isEqualTo(3);
        assertThat(step.state().targetReps()).isEqualTo(9);
    }

    @Test
    void atTheTopOfTheRangeASetIsAddedAndRepsReset() {
        var s = new LiftProgression.State(60.0, 3, 12, 8, 12, 3, W1, W1, W1, true);
        var step = LiftProgression.advance(s, bench, W1.plusWeeks(1));
        assertThat(step.state().sets()).isEqualTo(4);
        assertThat(step.state().targetReps()).isEqualTo(8);
        assertThat(step.state().weightKg()).isEqualTo(60.0);
    }

    @Test
    void weightMovesOnlyAfterFourWeeksAndThenRepsAndSetsReset() {
        var ready = new LiftProgression.State(60.0, 5, 12, 8, 12, 3, W1, W1.plusWeeks(2), W1.plusWeeks(2), true);
        var early = LiftProgression.advance(ready, bench, W1.plusWeeks(3));
        assertThat(early.state().weightKg()).isEqualTo(60.0);
        assertThat(early.state().sets()).isEqualTo(5);

        var later = new LiftProgression.State(60.0, 5, 12, 8, 12, 3, W1, W1.plusWeeks(3), W1.plusWeeks(3), true);
        var step = LiftProgression.advance(later, bench, W1.plusWeeks(4));
        assertThat(step.state().weightKg()).isGreaterThan(60.0);
        assertThat(step.state().sets()).isEqualTo(3);
        assertThat(step.state().targetReps()).isEqualTo(8);
    }

    @Test
    void missedTargetDoesNotProgress() {
        var s = LiftProgression.record(LiftProgression.seed(60.0, 3, 8, 12, W1), false, W1);
        var step = LiftProgression.advance(s, bench, W1.plusWeeks(1));
        assertThat(step.state().targetReps()).isEqualTo(8);
        assertThat(step.state().weightKg()).isEqualTo(60.0);
    }

    @Test
    void poundsAreTheDefaultDisplayAndRoundTrip() {
        assertThat(WeightUnits.normalize(null)).isEqualTo("LB");
        double shown = WeightUnits.toDisplay(60, "LB");
        assertThat(shown).isBetween(132.0, 132.5);
        assertThat(WeightUnits.toKg(shown, "LB")).isCloseTo(60, org.assertj.core.data.Offset.offset(0.05));
        assertThat(WeightUnits.format(60, "KG")).isEqualTo("60 kg");
    }
}
