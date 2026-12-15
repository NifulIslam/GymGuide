package com.gymguide.plan.store;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface WorkoutPlanRepository extends JpaRepository<WorkoutPlanEntity, UUID> {

    Optional<WorkoutPlanEntity> findByUserIdAndWeekStart(UUID userId, LocalDate weekStart);
}
