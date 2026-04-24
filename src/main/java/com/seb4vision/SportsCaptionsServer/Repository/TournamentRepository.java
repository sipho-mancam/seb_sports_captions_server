package com.seb4vision.SportsCaptionsServer.Repository;

import com.seb4vision.SportsCaptionsServer.model.Competition;

import java.util.List;

public interface TournamentRepository {

    List<Competition> findAll();
}