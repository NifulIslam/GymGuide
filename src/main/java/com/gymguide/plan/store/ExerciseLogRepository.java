package com.gymguide.plan.store;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ExerciseLogRepository extends JpaRepository<ExerciseLog, UUID> {

    List<ExerciseLog> findByUserIdAndExerciseIdInAndPerformedOnAfterOrderByCreatedAtDesc(
            UUID userId, Collection<String> exerciseIds, LocalDate after);

    List<ExerciseLog> findByUserIdAndPerformedOnBetween(UUID userId, LocalDate from, LocalDate to);
}
