package com.copymylife.copymylife.repository;

import com.copymylife.copymylife.model.UserRewardItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRewardItemRepository extends JpaRepository<UserRewardItem, Long> {

    List<UserRewardItem> findByUserIdOrderByAcquiredAtAscIdAsc(Long userId);

    Optional<UserRewardItem> findByUserIdAndItemCode(Long userId, String itemCode);

    List<UserRewardItem> findByUserIdAndSlotAndEquippedTrue(Long userId, String slot);

    // What the given members have equipped among the given items, in one query for a whole
    // page of authors: rows of (user id, item code).
    @Query("""
            select i.user.id, i.itemCode from UserRewardItem i
            where i.equipped = true and i.user.id in :userIds and i.itemCode in :codes
            """)
    List<Object[]> findEquippedOf(@Param("userIds") Collection<Long> userIds, @Param("codes") Collection<String> codes);
}
