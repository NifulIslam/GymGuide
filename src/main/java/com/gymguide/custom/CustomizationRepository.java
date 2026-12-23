package com.gymguide.custom;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomizationRepository extends JpaRepository<ExerciseCustomization, UUID> {

    List<ExerciseCustomization> findByUserId(UUID userId);

    Optional<ExerciseCustomization> findByUserIdAndExerciseId(UUID userId, String exerciseId);
}
