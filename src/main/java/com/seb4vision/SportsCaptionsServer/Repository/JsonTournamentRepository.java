package com.seb4vision.SportsCaptionsServer.Repository;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seb4vision.SportsCaptionsServer.model.Competition;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Repository;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

@Repository
public class JsonTournamentRepository implements TournamentRepository {

    private static final String COMPETITIONS_FILE = "competitions.json";

    private final ObjectMapper objectMapper;

    public JsonTournamentRepository(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public List<Competition> findAll() {
        ClassPathResource resource = new ClassPathResource(COMPETITIONS_FILE);

        try (InputStream inputStream = resource.getInputStream()) {
            return objectMapper.readValue(inputStream, new TypeReference<>() {
            });
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to read tournaments from competitions.json", ex);
        }
    }
}