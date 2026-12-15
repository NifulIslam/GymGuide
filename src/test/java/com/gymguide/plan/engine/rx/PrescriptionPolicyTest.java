package com.gymguide.plan.engine.rx;

import com.gymguide.plan.domain.Enums.Experience;
import com.gymguide.plan.domain.Enums.Goal;
import com.gymguide.plan.domain.Enums.Role;
import com.gymguide.plan.domain.Enums.Sex;
import com.gymguide.plan.domain.Enums.SplitType;
import com.gymguide.plan.engine.ProfileSnapshot;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.util.Set;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

class PrescriptionPolicyTest {

    static ProfileSnapshot person(int age, Experience exp, Goal primary, Goal secondary) {
        TreeMap<DayOfWeek, Integer> schedule = new TreeMap<>();
        schedule.put(DayOfWeek.MONDAY, 60);
        schedule.put(DayOfWeek.THURSDAY, 60);
        return new ProfileSnapshot(175, 75, age, Sex.MALE, exp, primary, secondary, SplitType.AUTO, schedule, Set.of(), 0);
    }

    static Prescription rx(ProfileSnapshot p, Role role) {
        return new PrescriptionPolicy(p).prescribe(role);
    }

    @Test
    void strengthMainLiftIsHeavyWithLongRest() {
        Prescription r = rx(person(30, Experience.INTERMEDIATE, Goal.STRENGTH, null), Role.MAIN);
        assertThat(r.repsMax()).isLessThanOrEqualTo(5);
        assertThat(r.restSec()).isGreaterThanOrEqualTo(180);
        assertThat(r.rir()).isBetween(1, 3);
    }

    @Test
    void hypertrophyIsolationIsHigherRepCloseToFailure() {
        Prescription r = rx(person(30, Experience.INTERMEDIATE, Goal.HYPERTROPHY, null), Role.ISOLATION);
        assertThat(r.repsMin()).isGreaterThanOrEqualTo(10);
        assertThat(r.rir()).isLessThanOrEqualTo(2);
    }

    @Test
    void secondaryStrengthMakesTheMainLiftHeavier() {
        Prescription plain = rx(person(30, Experience.INTERMEDIATE, Goal.HYPERTROPHY, null), Role.MAIN);
        Prescription blended = rx(person(30, Experience.INTERMEDIATE, Goal.HYPERTROPHY, Goal.STRENGTH), Role.MAIN);
        assertThat(blended.repsMin()).isEqualTo(4);
        assertThat(blended.repsMax()).isEqualTo(6);
        assertThat(blended.repsMax()).isLessThan(plain.repsMax());
        Prescription iso = rx(person(30, Experience.INTERMEDIATE, Goal.HYPERTROPHY, Goal.STRENGTH), Role.ISOLATION);
        assertThat(iso).isEqualTo(rx(person(30, Experience.INTERMEDIATE, Goal.HYPERTROPHY, null), Role.ISOLATION));
    }

    @Test
    void beginnersDoLessAndStayFurtherFromFailure() {
        Prescription inter = rx(person(30, Experience.INTERMEDIATE, Goal.HYPERTROPHY, null), Role.COMPOUND);
        Prescription beg = rx(person(30, Experience.BEGINNER, Goal.HYPERTROPHY, null), Role.COMPOUND);
        assertThat(beg.sets()).isLessThan(inter.sets());
        assertThat(beg.rir()).isGreaterThan(inter.rir());
        assertThat(rx(person(30, Experience.BEGINNER, Goal.STRENGTH, null), Role.MAIN).repsMin()).isGreaterThanOrEqualTo(5);
    }

    @Test
    void advancedLiftersGetAnExtraCompoundSet() {
        Prescription inter = rx(person(30, Experience.INTERMEDIATE, Goal.STRENGTH, null), Role.MAIN);
        Prescription adv = rx(person(30, Experience.ADVANCED, Goal.STRENGTH, null), Role.MAIN);
        assertThat(adv.sets()).isEqualTo(inter.sets() + 1);
    }

    @Test
    void olderAndTeenLiftersAvoidVeryLowReps() {
        assertThat(rx(person(68, Experience.INTERMEDIATE, Goal.STRENGTH, null), Role.MAIN).repsMin()).isGreaterThanOrEqualTo(6);
        assertThat(rx(person(16, Experience.INTERMEDIATE, Goal.STRENGTH, null), Role.MAIN).repsMin()).isGreaterThanOrEqualTo(6);
        Prescription young = rx(person(30, Experience.INTERMEDIATE, Goal.STRENGTH, null), Role.MAIN);
        Prescription fifty = rx(person(55, Experience.INTERMEDIATE, Goal.STRENGTH, null), Role.MAIN);
        assertThat(fifty.restSec()).isEqualTo(young.restSec() + 30);
    }
}
