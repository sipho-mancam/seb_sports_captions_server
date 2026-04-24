package com.ignite.mse.model;

import java.util.List;

public record FeedData(String base, List<FeedEntry> entries, String xml) {
}