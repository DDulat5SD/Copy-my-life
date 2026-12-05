package com.copymylife.copymylife.repository;

import com.copymylife.copymylife.model.StreakDay;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface StreakDayRepository extends JpaRepository<StreakDay, Long> {

    // Records a day once: a day that already has a status keeps it and this returns 0.
    @Modifying
    @Query(value = """
            INSERT INTO streak_days (user_id, local_date, status, scheduled, created_at)
            VALUES (:userId, :day, :status, :scheduled, now())
            ON CONFLICT ON CONSTRAINT uk_streak_days_user_date DO NOTHING
            """, nativeQuery = true)
    int insertOnce(@Param("userId") Long userId, @Param("day") LocalDate day, @Param("status") String status,
                   @Param("scheduled") boolean scheduled);

    @Query("""
            SELECT d FROM StreakDay d
            WHERE d.user.id = :userId AND d.localDate BETWEEN :from AND :to
            ORDER BY d.localDate
            """)
    List<StreakDay> findBetween(@Param("userId") Long userId, @Param("from") LocalDate from, @Param("to") LocalDate to);

    Optional<StreakDay> findByUserIdAndLocalDate(Long userId, LocalDate localDate);
}
