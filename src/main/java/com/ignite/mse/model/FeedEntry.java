package com.ignite.mse.model;

import java.util.List;

public record FeedEntry(
        String title,
        String summary,
        String id,
        List<String> categories,
        List<FeedLink> links,
        String xml,
        String elementCollectionUri) {
}