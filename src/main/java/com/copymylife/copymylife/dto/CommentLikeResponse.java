package com.copymylife.copymylife.dto;

// A routine comment's likes after a like or unlike, as stored.
public record CommentLikeResponse(
        Long commentId,
        long likeCount,
        boolean likedByMe
) {
}
