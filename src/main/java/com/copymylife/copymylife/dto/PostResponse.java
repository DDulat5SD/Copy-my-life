package com.copymylife.copymylife.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

// The author part carries only what a public profile already shows.
public record PostResponse(
        Long id,
        String text,
        String imageUrl,
        boolean isPublic,
        boolean ownedByMe,
        Long authorId,
        String authorName,
        String authorUsername,
        String authorAvatarUrl,
        Instant createdAt,
        Instant updatedAt,
        long likeCount,
        boolean likedByMe,
        long commentCount,
        // US-25: only ever true for the author, the one person who still sees a hidden post.
        boolean hiddenByAdmin,
        // US-16: whether the viewer bookmarked it.
        boolean savedByMe,
        // Rewards 1.0: the author's equipped cosmetics; left out when there are none.
        @JsonInclude(JsonInclude.Include.NON_NULL)
        UserCosmetics authorCosmetics
) {

    public PostResponse(Long id, String text, String imageUrl, boolean isPublic, boolean ownedByMe, Long authorId,
                        String authorName, String authorUsername, String authorAvatarUrl, Instant createdAt,
                        Instant updatedAt, long likeCount, boolean likedByMe, long commentCount,
                        boolean hiddenByAdmin, boolean savedByMe) {
        this(id, text, imageUrl, isPublic, ownedByMe, authorId, authorName, authorUsername, authorAvatarUrl, createdAt,
                updatedAt, likeCount, likedByMe, commentCount, hiddenByAdmin, savedByMe, null);
    }
}
