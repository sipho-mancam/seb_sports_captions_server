package com.ignite.mse.dto;

import java.util.Map;

public record ShowBucketsResponse(Map<String, String> buckets, String showFeedXml) {
}