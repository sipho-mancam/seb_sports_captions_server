package com.ignite.mse.dto;

import com.ignite.mse.model.FeedEntry;
import java.util.List;

public record BucketEntriesResponse(List<FeedEntry> entries, String xml) {
}