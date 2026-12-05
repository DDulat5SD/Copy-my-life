package com.copymylife.copymylife.repository;

import com.copymylife.copymylife.model.SavedRoutine;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface SavedRoutineRepository extends JpaRepository<SavedRoutine, Long> {

    List<SavedRoutine> findByUserId(Long userId);

    Optional<SavedRoutine> findByUserIdAndRoutineId(
            Long userId,
            Long routineId
    );

    long deleteByUserIdAndRoutineId(
            Long userId,
            Long routineId
    );

    long countByRoutineId(Long routineId);

    @Query("""
            SELECT COUNT(s)
            FROM SavedRoutine s
            WHERE s.routine.id = :routineId
            AND (
                s.createdAt >= :from
                OR s.createdAt IS NULL
            )
            """)
    long countRecentSaves(
            @Param("routineId") Long routineId,
            @Param("from") LocalDateTime from
    );

    // PERF-02: saves of many routines in one query, as [routine id, count] rows.
    @Query("SELECT s.routine.id, COUNT(s) FROM SavedRoutine s WHERE s.routine.id IN :ids GROUP BY s.routine.id")
    List<Object[]> countByRoutineIds(@Param("ids") Collection<Long> ids);

    // The same rule as countRecentSaves, for every routine at once.
    @Query("""
            SELECT s.routine.id, COUNT(s) FROM SavedRoutine s
            WHERE s.createdAt >= :from OR s.createdAt IS NULL
            GROUP BY s.routine.id
            """)
    List<Object[]> countRecentSavesByRoutine(@Param("from") LocalDateTime from);
}
