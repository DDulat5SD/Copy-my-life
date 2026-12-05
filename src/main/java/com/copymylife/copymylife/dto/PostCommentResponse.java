package com.copymylife.copymylife.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

// The author part carries only what a public profile already shows.
public record PostCommentResponse(
        Long id,
        Long postId,
        String text,
        boolean ownedByMe,
        Long authorId,
        String authorName,
        String authorUsername,
        String authorAvatarUrl,
        Instant createdAt,
        // Rewards 1.0: the author's equipped cosmetics; left out when there are none.
        @JsonInclude(JsonInclude.Include.NON_NULL)
        UserCosmetics authorCosmetics
) {

    public PostCommentResponse(Long id, Long postId, String text, boolean ownedByMe, Long authorId, String authorName,
                               String authorUsername, String authorAvatarUrl, Instant createdAt) {
        this(id, postId, text, ownedByMe, authorId, authorName, authorUsername, authorAvatarUrl, createdAt, null);
    }
}
