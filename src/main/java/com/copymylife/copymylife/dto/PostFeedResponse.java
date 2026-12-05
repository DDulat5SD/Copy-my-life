package com.copymylife.copymylife.dto;

import java.util.List;

// One page of the community feed; hasMore says whether a next page exists.
public record PostFeedResponse(
        List<PostResponse> posts,
        int page,
        boolean hasMore
) {
}
