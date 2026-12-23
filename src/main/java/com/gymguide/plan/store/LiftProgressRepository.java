package com.gymguide.plan.store;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LiftProgressRepository extends JpaRepository<LiftProgress, UUID> {

    List<LiftProgress> findByUserId(UUID userId);

    Optional<LiftProgress> findByUserIdAndExerciseId(UUID userId, String exerciseId);
}
