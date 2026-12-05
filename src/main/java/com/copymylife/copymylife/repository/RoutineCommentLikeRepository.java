package com.copymylife.copymylife.repository;

import com.copymylife.copymylife.model.RoutineCommentLike;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface RoutineCommentLikeRepository extends JpaRepository<RoutineCommentLike, Long> {

    // Liking twice, even at the same moment, leaves one like: the unique key absorbs the second.
    @Modifying
    @Query(value = """
            INSERT INTO routine_comment_likes (comment_id, user_id, created_at)
            VALUES (:commentId, :userId, now())
            ON CONFLICT ON CONSTRAINT uk_routine_comment_likes_comment_user DO NOTHING
            """, nativeQuery = true)
    int likeOnce(@Param("commentId") Long commentId, @Param("userId") Long userId);

    // A bulk delete, so a like already gone (another tab) is simply nothing to remove.
    @Modifying
    @Query("DELETE FROM RoutineCommentLike l WHERE l.comment.id = :commentId AND l.user.id = :userId")
    int unlike(@Param("commentId") Long commentId, @Param("userId") Long userId);

    long countByCommentId(Long commentId);

    boolean existsByCommentIdAndUserId(Long commentId, Long userId);

    // Every comment of one routine with its number of likes, in one query: [commentId, count].
    @Query("""
            SELECT l.comment.id, COUNT(l) FROM RoutineCommentLike l
            WHERE l.comment.routine.id = :routineId
            GROUP BY l.comment.id
            """)
    List<Object[]> countsOfRoutine(@Param("routineId") Long routineId);

    // The comments of one routine this user liked.
    @Query("""
            SELECT l.comment.id FROM RoutineCommentLike l
            WHERE l.comment.routine.id = :routineId AND l.user.id = :userId
            """)
    List<Long> likedInRoutine(@Param("routineId") Long routineId, @Param("userId") Long userId);
}
