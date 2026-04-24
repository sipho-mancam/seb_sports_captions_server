package com.seb4vision.SportsCaptionsServer.service;

import com.seb4vision.SportsCaptionsServer.model.Competition;

import java.util.List;

public interface TournamentService {

    List<Competition> getTournaments();
}