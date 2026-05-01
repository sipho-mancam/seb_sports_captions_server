package com.seb4vision.SportsCaptionsServer.dto;

import com.ignite.mse.model.FeedEntry;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public record UpdateSelectedShowRequest(@NotNull @Valid FeedEntry showEntry) {
}