package com.ignite.mse.dto;

import java.util.List;

public record CreatePageResponse(
        int statusCode,
        String location,
        String responseBody,
        String payloadXml,
        String slug,
        List<String> missingImages) {
}