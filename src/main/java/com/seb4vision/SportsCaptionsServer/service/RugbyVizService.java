package com.seb4vision.SportsCaptionsServer.service;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.Map;

public interface RugbyVizService {

    JsonNode getTournaments();

    JsonNode searchMatchesByDate(LocalDate date, Long compId, Long seasonId);

    JsonNode getMatchStats(Long matchId);

    JsonNode getManifestCatalog();

    JsonNode getManifestData(String dataType, String type, Map<String, String> parameters);
}