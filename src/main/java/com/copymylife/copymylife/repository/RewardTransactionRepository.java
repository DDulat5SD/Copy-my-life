package com.copymylife.copymylife.repository;

import com.copymylife.copymylife.model.RewardTransaction;
import com.copymylife.copymylife.model.RewardTransactionType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface RewardTransactionRepository extends JpaRepository<RewardTransaction, Long> {

    // Records a grant once: a second insert with the same key, even from a request running at
    // the same moment, changes nothing and returns 0, so nothing is credited twice.
    @Modifying
    @Query(value = """
            INSERT INTO reward_transactions
                (user_id, type, points_delta, xp_delta, local_date, routine_id, routine_completion_id,
                 idempotency_key, created_at)
            VALUES (:userId, :type, :points, :xp, :localDate, :routineId, :runId, :idempotencyKey, now())
            ON CONFLICT ON CONSTRAINT uk_reward_transactions_user_key DO NOTHING
            """, nativeQuery = true)
    int insertOnce(
            @Param("userId") Long userId,
            @Param("type") String type,
            @Param("points") int points,
            @Param("xp") int xp,
            @Param("localDate") LocalDate localDate,
            @Param("routineId") Long routineId,
            @Param("runId") Long runId,
            @Param("idempotencyKey") String idempotencyKey
    );

    // A shop purchase: a negative Points delta, the item bought, and the request's own key.
    @Modifying
    @Query(value = """
            INSERT INTO reward_transactions
                (user_id, type, points_delta, xp_delta, local_date, item_code, idempotency_key, created_at)
            VALUES (:userId, 'PURCHASE', :points, 0, :localDate, :itemCode, :idempotencyKey, now())
            ON CONFLICT ON CONSTRAINT uk_reward_transactions_user_key DO NOTHING
            """, nativeQuery = true)
    int insertPurchase(
            @Param("userId") Long userId,
            @Param("points") int points,
            @Param("localDate") LocalDate localDate,
            @Param("itemCode") String itemCode,
            @Param("idempotencyKey") String idempotencyKey
    );

    // An administrator's grant, correction, gift or gift taken back (AdminRewardService), with
    // the administrator's request key; recorded once like every other row.
    @Modifying
    @Query(value = """
            INSERT INTO reward_transactions
                (user_id, type, points_delta, xp_delta, local_date, item_code, idempotency_key, created_at)
            VALUES (:userId, :type, :points, :xp, :localDate, :itemCode, :idempotencyKey, now())
            ON CONFLICT ON CONSTRAINT uk_reward_transactions_user_key DO NOTHING
            """, nativeQuery = true)
    int insertAdmin(
            @Param("userId") Long userId,
            @Param("type") String type,
            @Param("points") int points,
            @Param("xp") int xp,
            @Param("localDate") LocalDate localDate,
            @Param("itemCode") String itemCode,
            @Param("idempotencyKey") String idempotencyKey
    );

    Optional<RewardTransaction> findByUserIdAndIdempotencyKey(Long userId, String idempotencyKey);

    boolean existsByUserIdAndTypeAndItemCode(Long userId, RewardTransactionType type, String itemCode);

    // Newest first; the id breaks ties between rows written at the same moment.
    @Query("SELECT t FROM RewardTransaction t WHERE t.user.id = :userId ORDER BY t.createdAt DESC, t.id DESC")
    Slice<RewardTransaction> findHistory(@Param("userId") Long userId, Pageable page);

    // The same, only rows of these types (Rewards 2.0: the purchases and gifts in Inventory).
    @Query("SELECT t FROM RewardTransaction t WHERE t.user.id = :userId AND t.type IN :types ORDER BY t.createdAt DESC, t.id DESC")
    Slice<RewardTransaction> findHistoryOf(@Param("userId") Long userId, @Param("types") Collection<RewardTransactionType> types,
                                           Pageable page);

    @Query("SELECT MAX(t.localDate) FROM RewardTransaction t WHERE t.user.id = :userId AND t.type = :type")
    LocalDate lastDateOf(@Param("userId") Long userId, @Param("type") RewardTransactionType type);

    boolean existsByUserIdAndTypeAndLocalDate(Long userId, RewardTransactionType type, LocalDate localDate);

    // One routine's grants on one reward day, to see which run earned them.
    @Query("""
            SELECT t FROM RewardTransaction t
            WHERE t.user.id = :userId AND t.localDate = :day AND t.routineId = :routineId
            """)
    List<RewardTransaction> findRoutineGrants(@Param("userId") Long userId, @Param("day") LocalDate day,
                                              @Param("routineId") Long routineId);

    // The routines that earned anything on one reward day (at most RewardRules.ROUTINES_PER_DAY).
    @Query("""
            SELECT DISTINCT t.routineId FROM RewardTransaction t
            WHERE t.user.id = :userId AND t.localDate = :day AND t.routineId IS NOT NULL
            """)
    List<Long> rewardedRoutinesOn(@Param("userId") Long userId, @Param("day") LocalDate day);

    // BUG-010: what the member earned themselves (check-ins and routines), what they spent in the
    // shop, and what administrators added or took back are reported apart.
    Set<RewardTransactionType> EARNED = EnumSet.of(
            RewardTransactionType.CHECK_IN, RewardTransactionType.ROUTINE_80, RewardTransactionType.ROUTINE_100);
    Set<RewardTransactionType> FROM_ADMIN = EnumSet.of(
            RewardTransactionType.ADMIN_GRANT, RewardTransactionType.ADMIN_CORRECTION);

    @Query("""
            SELECT COALESCE(SUM(t.pointsDelta), 0) FROM RewardTransaction t
            WHERE t.user.id = :userId AND t.localDate = :day AND t.type IN :types
            """)
    long pointsOfTypesOn(@Param("userId") Long userId, @Param("day") LocalDate day,
                         @Param("types") Collection<RewardTransactionType> types);

    @Query("""
            SELECT COALESCE(SUM(t.xpDelta), 0) FROM RewardTransaction t
            WHERE t.user.id = :userId AND t.localDate = :day AND t.type IN :types
            """)
    long xpOfTypesOn(@Param("userId") Long userId, @Param("day") LocalDate day,
                     @Param("types") Collection<RewardTransactionType> types);

    // Points earned on a day from check-ins and routines (never lowered by purchases).
    default long pointsOn(Long userId, LocalDate day) {
        return pointsOfTypesOn(userId, day, EARNED);
    }

    // Points spent in the shop on a day, as a positive number.
    default long pointsSpentOn(Long userId, LocalDate day) {
        return -pointsOfTypesOn(userId, day, EnumSet.of(RewardTransactionType.PURCHASE));
    }

    // Points administrators added (or took back) on a day, net.
    default long adminPointsOn(Long userId, LocalDate day) {
        return pointsOfTypesOn(userId, day, FROM_ADMIN);
    }

    // XP earned on a day from routines (administrators' XP is not counted as earned).
    default long xpOn(Long userId, LocalDate day) {
        return xpOfTypesOn(userId, day, EARNED);
    }
}
