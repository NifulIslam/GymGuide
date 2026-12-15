package com.gymguide.plan.engine.rx;

import com.gymguide.plan.domain.Enums.Experience;
import com.gymguide.plan.domain.Enums.Goal;
import com.gymguide.plan.domain.Enums.Role;
import com.gymguide.plan.engine.ProfileSnapshot;

import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Builds the final prescription: primary goal scheme, decorated by the secondary goal,
 * then passed through a chain of personal modifiers (experience, age).
 */
public final class PrescriptionPolicy {

    /** A step in the modifier chain. */
    interface Modifier {
        Prescription apply(Prescription rx, Role role, ProfileSnapshot p);
    }

    private final GoalScheme scheme;
    private final ProfileSnapshot profile;
    private final List<Modifier> chain;

    public PrescriptionPolicy(ProfileSnapshot profile) {
        this.profile = profile;
        GoalScheme base = GoalScheme.of(profile.primaryGoal());
        this.scheme = profile.secondaryGoal() == null || profile.secondaryGoal() == profile.primaryGoal()
                ? base : new BlendedScheme(base, profile.secondaryGoal());
        this.chain = List.of(PrescriptionPolicy::experience, PrescriptionPolicy::age);
    }

    public Prescription prescribe(Role role) {
        Prescription rx = scheme.prescribe(role);
        for (Modifier m : chain) rx = m.apply(rx, role, profile);
        return rx;
    }

    /** Decorator: layers a secondary goal on top of the primary scheme. */
    static final class BlendedScheme implements GoalScheme {
        private final GoalScheme primary;
        private final Goal secondary;

        BlendedScheme(GoalScheme primary, Goal secondary) {
            this.primary = primary;
            this.secondary = secondary;
        }

        @Override
        public Prescription prescribe(Role role) {
            Prescription rx = primary.prescribe(role);
            UnaryOperator<Prescription> tweak = switch (secondary) {
                case STRENGTH -> r -> role == Role.MAIN
                        ? new Prescription(Math.max(3, r.sets()), 4, 6, Math.max(r.restSec(), 150), 2, "Heavy · ~80–85% of your max")
                        : r;
                case HYPERTROPHY -> r -> switch (role) {
                    case ISOLATION -> new Prescription(Math.max(3, r.sets()), 10, 15, Math.max(60, r.restSec()), 1, "Close to failure");
                    case COMPOUND -> r.withReps(Math.min(r.repsMin(), 8), Math.max(r.repsMax(), 12));
                    default -> r;
                };
                case FAT_LOSS -> r -> role == Role.ISOLATION || role == Role.CORE
                        ? r.withRest(Math.max(45, r.restSec() - 15)) : r;
                case ENDURANCE -> r -> role == Role.ISOLATION ? r.withReps(15, 20).withRest(Math.max(45, r.restSec() - 15)) : r;
                case GENERAL -> UnaryOperator.identity();
            };
            return tweak.apply(rx);
        }
    }

    static Prescription experience(Prescription rx, Role role, ProfileSnapshot p) {
        if (role == Role.CARDIO) return rx;
        Experience e = p.experience();
        if (e == Experience.BEGINNER) {
            Prescription r = rx.withSets(Math.max(2, rx.sets() - (role == Role.MAIN ? 0 : 1)))
                    .withRir(Math.min(4, rx.rir() + 1));
            if (r.repsMin() < 5) r = r.withReps(5, Math.max(r.repsMax(), 8)).withIntensity("Moderately heavy · build technique first");
            return r;
        }
        if (e == Experience.ADVANCED && (role == Role.MAIN || role == Role.COMPOUND)) {
            return rx.withSets(Math.min(5, rx.sets() + 1)).withRir(Math.max(1, rx.rir() - (role == Role.MAIN ? 0 : 1)));
        }
        return rx;
    }

    static Prescription age(Prescription rx, Role role, ProfileSnapshot p) {
        if (role == Role.CARDIO) return rx;
        Prescription r = rx;
        if (p.age() >= 50 && (role == Role.MAIN || role == Role.COMPOUND)) {
            r = r.withRest(r.restSec() + 30).withRir(Math.min(4, r.rir() + 1));
        }
        if ((p.age() >= 65 || p.age() < 18) && r.repsMin() < 6) {
            r = r.withReps(6, Math.max(10, r.repsMax())).withIntensity("Moderate · smooth, pain-free reps");
        }
        return r;
    }
}
