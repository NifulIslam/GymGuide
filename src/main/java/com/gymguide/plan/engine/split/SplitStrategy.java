package com.gymguide.plan.engine.split;

import com.gymguide.plan.domain.Enums.SplitType;
import com.gymguide.plan.engine.DayFocus;
import com.gymguide.plan.engine.ProfileSnapshot;

import java.util.List;

/** Strategy: maps a number of training days to an ordered list of session templates. */
public interface SplitStrategy {

    SplitType type();

    List<DayFocus> focuses(int trainingDays, ProfileSnapshot profile);

    default String label(int trainingDays) {
        return type().label;
    }
}
