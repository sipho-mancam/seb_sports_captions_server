package com.ignite.mse.dto;

import com.ignite.mse.model.FeedEntry;
import java.util.List;

public record LoadShowsResponse(
        String rootFeedXml,
        String showsFeedXml,
        String showsDirectoryUrl,
        List<FeedEntry> shows) {
}