package com.ignite.mse.dto;

import com.ignite.mse.model.FeedEntry;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public record DiscoverBucketsRequest(@NotNull @Valid FeedEntry showEntry) {
}