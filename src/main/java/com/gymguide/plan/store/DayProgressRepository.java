package com.gymguide.plan.store;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DayProgressRepository extends JpaRepository<DayProgress, UUID> {

    Optional<DayProgress> findByUserIdAndDayDate(UUID userId, LocalDate date);

    List<DayProgress> findByUserIdAndDayDateBetween(UUID userId, LocalDate from, LocalDate to);
}
