package com.seb4vision.SportsCaptionsServer.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.seb4vision.SportsCaptionsServer.model.Competition;
import com.seb4vision.SportsCaptionsServer.service.RugbyVizService;
import com.seb4vision.SportsCaptionsServer.service.TournamentService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/sportscaption")
public class TournamentController {

    private final TournamentService tournamentService;
    private final RugbyVizService rugbyVizService;

    public TournamentController(TournamentService tournamentService, RugbyVizService rugbyVizService) {
        this.tournamentService = tournamentService;
        this.rugbyVizService = rugbyVizService;
    }

    @GetMapping("/tournaments")
    public List<Competition> getTournaments() {
        return tournamentService.getTournaments();
    }

    @GetMapping("/tournaments/rugbyviz")
    public JsonNode getRugbyVizTournaments() {
        return rugbyVizService.getTournaments();
    }

    @GetMapping("/matches/rugbyviz/search")
    public JsonNode searchRugbyVizMatchesByDate(
            @RequestParam("from") LocalDate fromDate,
            @RequestParam("compId") Long compId,
            @RequestParam("seasonId") Long seasonId
    ) {
        return rugbyVizService.searchMatchesByDate(fromDate, compId, seasonId);
    }

    @GetMapping("/matches/rugbyviz/stats")
    public JsonNode getRugbyVizMatchStats(@RequestParam("matchId") Long matchId) {
        return rugbyVizService.getMatchStats(matchId);
    }

    @GetMapping("/rugbyviz/data")
    public JsonNode getRugbyVizData(
            @RequestParam("dataType") String dataType,
            @RequestParam(value = "type", required = false) String type,
            @RequestParam Map<String, String> queryParams
    ) {
        Map<String, String> requestParameters = new LinkedHashMap<>(queryParams);
        requestParameters.remove("dataType");
        requestParameters.remove("type");

        return rugbyVizService.getManifestData(dataType, type, requestParameters);
    }

    @GetMapping("/rugbyviz/data-types")
    public JsonNode getRugbyVizDataTypes() {
        return rugbyVizService.getManifestCatalog();
    }
}