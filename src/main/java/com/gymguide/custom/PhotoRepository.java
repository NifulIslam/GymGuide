package com.gymguide.custom;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PhotoRepository extends JpaRepository<ExercisePhoto, UUID> {

    /** Photo ids without loading the image bytes. */
    @Query("select new com.gymguide.custom.PhotoRef(p.id, p.exerciseId) from ExercisePhoto p "
            + "where p.userId = :userId order by p.createdAt")
    List<PhotoRef> refs(@Param("userId") UUID userId);

    Optional<ExercisePhoto> findByIdAndUserId(UUID id, UUID userId);

    long countByUserId(UUID userId);

    long countByUserIdAndExerciseId(UUID userId, String exerciseId);

    @Modifying
    @Query("delete from ExercisePhoto p where p.userId = :userId and p.exerciseId = :exerciseId")
    void deleteAll(@Param("userId") UUID userId, @Param("exerciseId") String exerciseId);
}
