package com.copymylife.copymylife.repository;

import com.copymylife.copymylife.model.StreakActiveDay;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface StreakActiveDayRepository extends JpaRepository<StreakActiveDay, Long> {

    // Remembers that a routine was planned on the day; a day already remembered stays as it is.
    @Modifying
    @Query(value = """
            INSERT INTO streak_active_days (user_id, local_date, created_at)
            VALUES (:userId, :day, now())
            ON CONFLICT ON CONSTRAINT uk_streak_active_days_user_date DO NOTHING
            """, nativeQuery = true)
    int insertOnce(@Param("userId") Long userId, @Param("day") LocalDate day);

    @Query("""
            SELECT d.localDate FROM StreakActiveDay d
            WHERE d.user.id = :userId AND d.localDate BETWEEN :from AND :to
            """)
    List<LocalDate> findDatesBetween(@Param("userId") Long userId, @Param("from") LocalDate from, @Param("to") LocalDate to);
}
