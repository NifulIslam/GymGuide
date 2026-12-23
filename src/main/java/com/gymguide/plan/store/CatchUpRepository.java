package com.gymguide.plan.store;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CatchUpRepository extends JpaRepository<CatchUpItem, UUID> {

    List<CatchUpItem> findByUserIdAndWeekStartOrderByFromDateAsc(UUID userId, LocalDate weekStart);

    Optional<CatchUpItem> findByIdAndUserId(UUID id, UUID userId);

    boolean existsByUserIdAndWeekStartAndFromDateAndExerciseId(UUID userId, LocalDate weekStart, LocalDate fromDate, String exerciseId);
}
