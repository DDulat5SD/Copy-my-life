package com.copymylife.copymylife.service;

import com.copymylife.copymylife.dto.PostFeedResponse;
import com.copymylife.copymylife.model.Post;
import com.copymylife.copymylife.model.User;
import com.copymylife.copymylife.repository.PostCommentRepository;
import com.copymylife.copymylife.repository.PostLikeRepository;
import com.copymylife.copymylife.repository.PostRepository;
import com.copymylife.copymylife.repository.SavedPostRepository;
import com.copymylife.copymylife.repository.UserRepository;
import com.copymylife.copymylife.repository.UserRewardItemRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.SliceImpl;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Community feed: each sort reads its own query a page at a time, Following only for the viewer,
 * real like and comment numbers come from the stored rows, and an unknown sort is refused.
 */
class PostFeedServiceTest {

    private final PostRepository posts = mock(PostRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final PostLikeRepository likes = mock(PostLikeRepository.class);
    private final PostCommentRepository comments = mock(PostCommentRepository.class);
    private final PostService service = new PostService(posts, users, mock(UserService.class), mock(FileUploadService.class),
            likes, comments, mock(SavedPostRepository.class), new CosmeticsService(mock(UserRewardItemRepository.class), false));

    private final User viewer = user(7L, "viewer@example.com");

    private static User user(Long id, String email) {
        User user = new User();
        user.setId(id);
        user.setEmail(email);
        user.setName("Member " + id);
        return user;
    }

    private static Post postBy(User author) {
        Post post = new Post();
        post.setUser(author);
        post.setText("Morning run done");
        post.setPublic(true);
        return post;
    }

    @Test
    void latestReadsOnePageAndSaysWhetherMoreFollow() {
        when(users.findByEmail(viewer.getEmail())).thenReturn(Optional.of(viewer));
        when(posts.findFeedLatest(PageRequest.of(2, 10)))
                .thenReturn(new SliceImpl<>(List.of(postBy(user(8L, "a@example.com"))), PageRequest.of(2, 10), true));
        when(likes.countByPostId(any())).thenReturn(4L);
        when(likes.existsByPostIdAndUserId(any(), eq(7L))).thenReturn(true);
        when(comments.countShownOf(any())).thenReturn(2L);

        PostFeedResponse feed = service.getFeed(viewer.getEmail(), "latest", 2, 10);

        assertEquals(1, feed.posts().size());
        assertEquals(2, feed.page());
        assertTrue(feed.hasMore());
        assertEquals(4L, feed.posts().get(0).likeCount());
        assertTrue(feed.posts().get(0).likedByMe());
        assertEquals(2L, feed.posts().get(0).commentCount());
        assertFalse(feed.posts().get(0).ownedByMe());
    }

    @Test
    void popularAndFollowingUseTheirOwnQueriesAndPageLimits() {
        when(users.findByEmail(viewer.getEmail())).thenReturn(Optional.of(viewer));
        when(posts.findFeedPopular(any())).thenReturn(new SliceImpl<>(List.of()));
        when(posts.findFeedFollowing(any(), any())).thenReturn(new SliceImpl<>(List.of()));

        assertFalse(service.getFeed(viewer.getEmail(), " Popular ", -3, 500).hasMore());
        verify(posts).findFeedPopular(PageRequest.of(0, PostService.MAX_FEED_PAGE));

        service.getFeed(viewer.getEmail(), "following", 1, 0);
        verify(posts).findFeedFollowing(7L, PageRequest.of(1, 1));
        verify(posts, never()).findFeedLatest(any());
    }

    @Test
    void anUnknownSortIsRefused() {
        when(users.findByEmail(viewer.getEmail())).thenReturn(Optional.of(viewer));

        ResponseStatusException refused = assertThrows(ResponseStatusException.class,
                () -> service.getFeed(viewer.getEmail(), "random", 0, 10));
        assertEquals(HttpStatus.BAD_REQUEST, refused.getStatusCode());
        verifyNoInteractions(likes);
    }
}
