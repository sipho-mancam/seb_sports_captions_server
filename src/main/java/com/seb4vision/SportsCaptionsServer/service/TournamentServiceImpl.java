package com.seb4vision.SportsCaptionsServer.service;

import com.seb4vision.SportsCaptionsServer.model.Competition;
import com.seb4vision.SportsCaptionsServer.Repository.TournamentRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class TournamentServiceImpl implements TournamentService {

    private final TournamentRepository tournamentRepository;

    public TournamentServiceImpl(TournamentRepository tournamentRepository) {
        this.tournamentRepository = tournamentRepository;
    }

    @Override
    public List<Competition> getTournaments() {
        return tournamentRepository.findAll();
    }
}