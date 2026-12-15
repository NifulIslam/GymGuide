package com.gymguide.plan.engine;

import com.gymguide.catalog.Catalog;
import com.gymguide.catalog.ExerciseDef;
import com.gymguide.plan.domain.Enums.Experience;
import com.gymguide.plan.domain.Enums.Goal;
import com.gymguide.plan.domain.Enums.Mechanic;
import com.gymguide.plan.domain.Enums.Pattern;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Scores catalog exercises for a slot given the person's equipment, level and goals. */
public class ExerciseSelector {

    private final Catalog catalog;
    private final ProfileSnapshot p;

    public ExerciseSelector(Catalog catalog, ProfileSnapshot profile) {
        this.catalog = catalog;
        this.p = profile;
    }

    public List<ExerciseDef> candidates(Pattern pattern, Set<String> exclude) {
        List<ExerciseDef> list = catalog.exercises().stream()
                .filter(e -> e.pattern() == pattern)
                .filter(e -> e.availableWith(p.equipment()))
                .filter(e -> !exclude.contains(e.id()))
                .toList();
        if (pattern == Pattern.CARDIO && p.lowImpactOnly()) {
            List<ExerciseDef> gentle = list.stream().filter(e -> !e.isHighImpact()).toList();
            if (!gentle.isEmpty()) return gentle;
        }
        return list;
    }

    public Optional<ExerciseDef> select(DayFocus.Slot slot, Set<String> used, int variant, boolean mainLift) {
        List<ExerciseDef> list = candidates(slot.pattern(), used);
        if (list.isEmpty()) return Optional.empty();
        List<ExerciseDef> ranked = list.stream()
                .sorted(Comparator.comparingInt((ExerciseDef e) -> -score(e, slot.prefer(), mainLift)).thenComparing(ExerciseDef::id))
                .toList();
        int best = score(ranked.getFirst(), slot.prefer(), mainLift);
        List<ExerciseDef> band = ranked.stream().filter(e -> score(e, slot.prefer(), mainLift) >= best - 1).toList();
        return Optional.of(band.get(Math.floorMod(variant + p.seed(), band.size())));
    }

    int score(ExerciseDef e, Mechanic prefer, boolean mainLift) {
        int s = 0;
        Experience exp = p.experience();
        if (prefer != null) s += e.mechanic() == prefer ? 3 : -3;
        if (exp == Experience.BEGINNER && e.isIntermediate()) s -= 4;
        if (mainLift && p.hasGoal(Goal.STRENGTH) && "BB".equals(e.load())) s += 3;
        if (exp == Experience.BEGINNER && ("MC".equals(e.load()) || "DB".equals(e.load()) || "CB".equals(e.load()))) s += 1;
        if (exp != Experience.BEGINNER && "BB".equals(e.load())) s += 1;
        if (e.isBodyweightOnly() && !"TIME".equals(e.load())) s -= 1;
        if (p.age() >= 65 && "MC".equals(e.load())) s += 1;
        if (p.age() >= 65 && "BB".equals(e.load())) s -= 1;
        if (e.pattern() == Pattern.CARDIO && p.lowImpactOnly() && !e.isHighImpact()) s += 2;
        return s;
    }
}
