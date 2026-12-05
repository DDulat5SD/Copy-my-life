package com.copymylife.copymylife.service;

import com.copymylife.copymylife.dto.CommentLikeResponse;
import com.copymylife.copymylife.dto.CommentResponse;
import com.copymylife.copymylife.model.Routine;
import com.copymylife.copymylife.model.RoutineComment;
import com.copymylife.copymylife.model.User;
import com.copymylife.copymylife.repository.RoutineCommentLikeRepository;
import com.copymylife.copymylife.repository.RoutineCommentRepository;
import com.copymylife.copymylife.repository.RoutineRepository;
import com.copymylife.copymylife.repository.UserRepository;
import com.copymylife.copymylife.repository.UserRewardItemRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Routine comment likes: a like is stored once and the answer is the stored count; a removed
 * comment or one under a routine the viewer may not see cannot be liked; comments are read with
 * their real like counts, so "Most liked" sorts by them.
 */
class RoutineCommentLikeServiceTest {

    private final RoutineCommentRepository comments = mock(RoutineCommentRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final RoutineAccessService access = mock(RoutineAccessService.class);
    private final RoutineCommentLikeRepository likes = mock(RoutineCommentLikeRepository.class);
    private final RoutineCommentService service =
            new RoutineCommentService(comments, mock(RoutineRepository.class), users, access, likes,
                    new CosmeticsService(mock(UserRewardItemRepository.class), false));

    private final User viewer = user(7L, "viewer@example.com");
    private final Routine routine = new Routine();

    RoutineCommentLikeServiceTest() {
        routine.setId(3L);
        when(users.findByEmail(viewer.getEmail())).thenReturn(Optional.of(viewer));
    }

    private static User user(Long id, String email) {
        User user = new User();
        user.setId(id);
        user.setEmail(email);
        user.setName("Member " + id);
        return user;
    }

    private RoutineComment comment(Long id, boolean deleted) {
        RoutineComment comment = mock(RoutineComment.class);
        when(comment.getId()).thenReturn(id);
        when(comment.getRoutine()).thenReturn(routine);
        when(comment.isDeleted()).thenReturn(deleted);
        when(comment.getUser()).thenReturn(user(8L, "author@example.com"));
        when(comment.getText()).thenReturn("Nice routine");
        when(comment.getCreatedAt()).thenReturn(LocalDateTime.now());
        return comment;
    }

    @Test
    void likeIsStoredOnceAndAnsweredWithTheStoredCount() {
        RoutineComment liked = comment(5L, false);
        when(comments.findById(5L)).thenReturn(Optional.of(liked));
        when(likes.countByCommentId(5L)).thenReturn(4L);
        when(likes.existsByCommentIdAndUserId(5L, 7L)).thenReturn(true);

        CommentLikeResponse response = service.likeComment(viewer.getEmail(), 5L);

        verify(access).requireViewableRoutine(3L, viewer);
        verify(likes).likeOnce(5L, 7L);
        assertEquals(new CommentLikeResponse(5L, 4L, true), response);
    }

    @Test
    void unlikeRemovesOnlyTheViewersLike() {
        RoutineComment liked = comment(5L, false);
        when(comments.findById(5L)).thenReturn(Optional.of(liked));
        when(likes.countByCommentId(5L)).thenReturn(3L);

        CommentLikeResponse response = service.unlikeComment(viewer.getEmail(), 5L);

        verify(likes).unlike(5L, 7L);
        assertEquals(new CommentLikeResponse(5L, 3L, false), response);
    }

    @Test
    void removedOrHiddenCommentsCannotBeLiked() {
        RoutineComment gone = comment(5L, true);
        RoutineComment hidden = comment(6L, false);
        when(comments.findById(5L)).thenReturn(Optional.of(gone));
        ResponseStatusException removed = assertThrows(ResponseStatusException.class, () -> service.likeComment(viewer.getEmail(), 5L));
        assertEquals(HttpStatus.NOT_FOUND, removed.getStatusCode());

        when(comments.findById(6L)).thenReturn(Optional.of(hidden));
        when(access.requireViewableRoutine(3L, viewer)).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Routine not found"));
        assertThrows(ResponseStatusException.class, () -> service.likeComment(viewer.getEmail(), 6L));

        verify(likes, never()).likeOnce(any(), any());
    }

    @Test
    void commentsAreReadWithTheirRealLikes() {
        RoutineComment popular = comment(5L, false);
        RoutineComment quiet = comment(6L, false);
        when(comments.findByRoutineIdOrderByCreatedAtDesc(3L)).thenReturn(List.of(popular, quiet));
        when(likes.countsOfRoutine(3L)).thenReturn(List.<Object[]>of(new Object[]{5L, 2L}));
        when(likes.likedInRoutine(3L, 7L)).thenReturn(List.of(5L));

        List<CommentResponse> read = service.getRoutineComments(viewer.getEmail(), 3L);

        assertEquals(2L, read.get(0).getLikeCount());
        assertTrue(read.get(0).isLikedByMe());
        assertEquals(0L, read.get(1).getLikeCount());
        assertFalse(read.get(1).isLikedByMe());
    }
}
