package com.gymguide.plan.engine.split;

import com.gymguide.plan.domain.Enums.SplitType;
import com.gymguide.plan.engine.DayFocus;
import com.gymguide.plan.engine.ProfileSnapshot;

import java.util.ArrayList;
import java.util.List;

import static com.gymguide.plan.engine.DayFocus.*;

/** Concrete split strategies. */
final class Splits {

    private Splits() {
    }

    static List<DayFocus> take(List<DayFocus> cycle, int n) {
        List<DayFocus> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) out.add(cycle.get(i % cycle.size()));
        return out;
    }

    static final class FullBody implements SplitStrategy {
        public SplitType type() { return SplitType.FULL_BODY; }

        public List<DayFocus> focuses(int days, ProfileSnapshot p) {
            return take(List.of(FULL_A, FULL_B), days);
        }
    }

    static final class UpperLower implements SplitStrategy {
        public SplitType type() { return SplitType.UPPER_LOWER; }

        public List<DayFocus> focuses(int days, ProfileSnapshot p) {
            return switch (days) {
                case 2 -> List.of(UPPER_A, LOWER_A);
                case 3 -> List.of(UPPER_A, LOWER_A, FULL_B);
                case 5 -> List.of(UPPER_A, LOWER_A, UPPER_B, LOWER_B, FULL_A);
                default -> take(List.of(UPPER_A, LOWER_A, UPPER_B, LOWER_B), days);
            };
        }
    }

    static final class PushPullLegs implements SplitStrategy {
        public SplitType type() { return SplitType.PUSH_PULL_LEGS; }

        public List<DayFocus> focuses(int days, ProfileSnapshot p) {
            return switch (days) {
                case 2 -> List.of(UPPER_A, LOWER_A);
                case 4 -> List.of(PUSH, PULL, LEGS, UPPER_B);
                case 5 -> List.of(PUSH, PULL, LEGS, UPPER_B, LOWER_B);
                default -> take(List.of(PUSH, PULL, LEGS), days);
            };
        }

        public String label(int days) {
            return days == 2 ? "Upper / Lower (PPL needs 3+ days)" : type().label;
        }
    }

    /** Two muscle groups trained together each day. */
    static final class MusclePairs implements SplitStrategy {
        public SplitType type() { return SplitType.MUSCLE_PAIRS; }

        public List<DayFocus> focuses(int days, ProfileSnapshot p) {
            return switch (days) {
                case 2 -> List.of(CHEST_BACK, LEGS_SHOULDERS);
                case 3 -> List.of(CHEST_TRICEPS, BACK_BICEPS, LEGS_SHOULDERS);
                case 4 -> List.of(CHEST_TRICEPS, BACK_BICEPS, LEGS_CORE, SHOULDERS_ARMS);
                case 5 -> List.of(CHEST_TRICEPS, BACK_BICEPS, LEGS_CORE, SHOULDERS_ARMS, CHEST_BACK);
                default -> List.of(CHEST_TRICEPS, BACK_BICEPS, LEGS_CORE, SHOULDERS_ARMS, CHEST_BACK, LEGS_SHOULDERS);
            };
        }
    }

    /** Picks the split with the best weekly frequency for the available days. */
    static final class Auto implements SplitStrategy {
        private final SplitStrategy fullBody = new FullBody();
        private final SplitStrategy upperLower = new UpperLower();
        private final SplitStrategy ppl = new PushPullLegs();

        public SplitType type() { return SplitType.AUTO; }

        private SplitStrategy delegate(int days) {
            if (days <= 3) return fullBody;
            if (days == 4) return upperLower;
            return ppl;
        }

        public List<DayFocus> focuses(int days, ProfileSnapshot p) {
            if (days == 5) return List.of(UPPER_A, LOWER_A, PUSH, PULL, LEGS);
            return delegate(days).focuses(days, p);
        }

        public String label(int days) {
            if (days == 5) return "Upper / Lower + Push / Pull / Legs";
            return delegate(days).label(days);
        }
    }
}
