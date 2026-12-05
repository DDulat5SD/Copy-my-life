package com.copymylife.copymylife.repository;

import com.copymylife.copymylife.model.AdminRewardAction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

// Admin Rewards Management audit. Rows are inserted here and nowhere else, never updated or deleted.
public interface AdminRewardActionRepository extends JpaRepository<AdminRewardAction, Long> {

    // Records an action once: a request key already used (uk_admin_reward_actions_request) or an
    // action already corrected (uk_admin_reward_actions_corrects), even by a request running at
    // the same moment, inserts nothing and returns 0.
    @Modifying
    @Query(value = """
            INSERT INTO admin_reward_actions
                (admin_user_id, target_user_id, action_type, points_delta, xp_delta, item_code, reason,
                 request_key, transaction_id, corrects_action_id, created_at)
            VALUES (:adminId, :targetId, :type, :points, :xp, :itemCode, :reason,
                    :requestKey, :transactionId, :correctsId, now())
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    int insertOnce(
            @Param("adminId") Long adminId,
            @Param("targetId") Long targetId,
            @Param("type") String type,
            @Param("points") int points,
            @Param("xp") int xp,
            @Param("itemCode") String itemCode,
            @Param("reason") String reason,
            @Param("requestKey") String requestKey,
            @Param("transactionId") Long transactionId,
            @Param("correctsId") Long correctsId
    );

    Optional<AdminRewardAction> findByRequestKey(String requestKey);

    Optional<AdminRewardAction> findByCorrectsActionId(Long correctsActionId);
}
