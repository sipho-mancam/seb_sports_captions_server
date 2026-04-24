package com.ignite.mse.dto;

public record CreatePageResponse(
        int statusCode,
        String location,
        String responseBody,
        String payloadXml,
        String slug) {
}