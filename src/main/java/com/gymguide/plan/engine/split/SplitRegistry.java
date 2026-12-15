package com.gymguide.plan.engine.split;

import com.gymguide.plan.domain.Enums.SplitType;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Factory/registry resolving a {@link SplitType} to its strategy. */
@Component
public class SplitRegistry {

    private final Map<SplitType, SplitStrategy> strategies = new EnumMap<>(SplitType.class);

    public SplitRegistry() {
        for (SplitStrategy s : List.of(new Splits.FullBody(), new Splits.UpperLower(), new Splits.PushPullLegs(),
                new Splits.MusclePairs(), new Splits.Auto())) {
            strategies.put(s.type(), s);
        }
    }

    public SplitStrategy get(SplitType type) {
        return strategies.getOrDefault(type == null ? SplitType.AUTO : type, strategies.get(SplitType.AUTO));
    }
}
