package com.gymguide.plan.engine;

import com.gymguide.plan.domain.Enums.Experience;
import com.gymguide.plan.domain.Enums.Goal;

/**
 * Cardio dosing. Heart-rate targets use Tanaka's HRmax (208 − 0.7 × age):
 * zone 2 ≈ 60–70 %, hard intervals ≈ 85–92 %.
 */
public final class CardioPlanner {

    public record Block(int minutes, String protocol, int hrLow, int hrHigh) {
    }

    private CardioPlanner() {
    }

    public static int[] zone2(ProfileSnapshot p) {
        return new int[]{pct(p, 0.60), pct(p, 0.70)};
    }

    public static int[] intervals(ProfileSnapshot p) {
        return new int[]{pct(p, 0.85), pct(p, 0.92)};
    }

    private static int pct(ProfileSnapshot p, double f) {
        return (int) Math.round(p.hrMax() * f);
    }

    /** Minutes of finisher to reserve at the end of a lifting session. */
    public static int finisherMinutes(ProfileSnapshot p, int sessionMinutes) {
        int m = 0;
        if (p.primaryGoal() == Goal.FAT_LOSS) m = 15;
        else if (p.primaryGoal() == Goal.ENDURANCE) m = 20;
        else if (p.secondaryGoal() == Goal.FAT_LOSS) m = 10;
        else if (p.secondaryGoal() == Goal.ENDURANCE) m = 12;
        if (m == 0) return 0;
        return Math.max(8, Math.min(m, (int) Math.round(sessionMinutes * 0.35)));
    }

    public static Block finisher(ProfileSnapshot p, int minutes) {
        boolean intervals = p.hasGoal(Goal.FAT_LOSS) && p.primaryGoal() != Goal.ENDURANCE
                && p.experience() != Experience.BEGINNER && !p.lowImpactOnly() && minutes >= 10;
        if (intervals) {
            int rounds = Math.max(4, (minutes - 4) / 2);
            int[] hr = intervals(p);
            return new Block(minutes, "3 min easy, then " + rounds + " × (40 s hard / 80 s easy), 1 min easy to finish", hr[0], hr[1]);
        }
        int[] hr = zone2(p);
        return new Block(minutes, "Steady zone 2 — you can talk in full sentences, but not sing", hr[0], hr[1]);
    }

    public static Block conditioning(ProfileSnapshot p, int minutes) {
        int work = Math.max(3, Math.min(6, (minutes - 10) / 5));
        int[] hr = new int[]{pct(p, 0.80), pct(p, 0.88)};
        if (p.lowImpactOnly() || p.experience() == Experience.BEGINNER) {
            int[] z2 = zone2(p);
            return new Block(minutes, "5 min easy, " + (minutes - 10) + " min steady zone 2, 5 min easy", z2[0], z2[1]);
        }
        return new Block(minutes, "5 min easy, " + work + " × (3 min strong / 2 min easy), easy to finish", hr[0], hr[1]);
    }
}
