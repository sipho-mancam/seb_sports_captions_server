package com.seb4vision.SportsCaptionsServer.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record Season(Long id, String name) {
}