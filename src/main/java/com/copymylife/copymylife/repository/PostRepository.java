package com.copymylife.copymylife.repository;

import com.copymylife.copymylife.model.Post;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PostRepository extends JpaRepository<Post, Long> {

    @Query("SELECT p FROM Post p WHERE p.user.id = :userId ORDER BY p.createdAt DESC, p.id DESC")
    List<Post> findAllOf(@Param("userId") Long userId);

    @Query("SELECT p FROM Post p WHERE p.user.id = :userId AND p.isPublic = true AND p.hiddenAt IS NULL ORDER BY p.createdAt DESC, p.id DESC")
    List<Post> findPublicOf(@Param("userId") Long userId);

    Optional<Post> findByIdAndUserId(Long id, Long userId);

    // The community feed (community.html): exactly the posts anyone may see
    // (PostService.canView): public, not hidden by an administrator, by a member who is
    // neither banned nor hidden. Newest first.
    @Query("""
            SELECT p FROM Post p JOIN FETCH p.user u
            WHERE p.isPublic = true AND p.hiddenAt IS NULL
              AND u.role = 'USER' AND u.banned = false AND u.profileHiddenAt IS NULL
            ORDER BY p.createdAt DESC, p.id DESC
            """)
    Slice<Post> findFeedLatest(Pageable page);

    // The same posts, most likes plus shown comments (PostCommentRepository.countShownOf) first.
    @Query("""
            SELECT p FROM Post p JOIN FETCH p.user u
            WHERE p.isPublic = true AND p.hiddenAt IS NULL
              AND u.role = 'USER' AND u.banned = false AND u.profileHiddenAt IS NULL
            ORDER BY (SELECT COUNT(l) FROM PostLike l WHERE l.post = p)
                   + (SELECT COUNT(c) FROM PostComment c WHERE c.post = p AND c.user.banned = false) DESC,
                     p.createdAt DESC, p.id DESC
            """)
    Slice<Post> findFeedPopular(Pageable page);

    // The same posts, only by members the viewer follows. Newest first.
    @Query("""
            SELECT p FROM Post p JOIN FETCH p.user u
            WHERE p.isPublic = true AND p.hiddenAt IS NULL
              AND u.role = 'USER' AND u.banned = false AND u.profileHiddenAt IS NULL
              AND EXISTS (SELECT f.id FROM UserFollow f WHERE f.follower.id = :viewerId AND f.following = u)
            ORDER BY p.createdAt DESC, p.id DESC
            """)
    Slice<Post> findFeedFollowing(@Param("viewerId") Long viewerId, Pageable page);
}
