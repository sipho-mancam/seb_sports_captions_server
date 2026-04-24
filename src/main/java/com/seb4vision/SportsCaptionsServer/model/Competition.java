package com.seb4vision.SportsCaptionsServer.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record Competition(Long id, String seasonName, String name, List<Season> seasons) {
}