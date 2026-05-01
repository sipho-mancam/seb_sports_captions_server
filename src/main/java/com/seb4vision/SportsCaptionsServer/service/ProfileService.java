package com.seb4vision.SportsCaptionsServer.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.ignite.mse.model.FeedEntry;
import com.seb4vision.SportsCaptionsServer.dto.CreateProfileRequest;
import com.seb4vision.SportsCaptionsServer.model.Profile;
import com.seb4vision.SportsCaptionsServer.model.ProfilePage;

import java.util.List;

public interface ProfileService {

    Profile createProfile(CreateProfileRequest request);

    List<Profile> getProfiles();

    Profile setActiveProfile(String profileName);

    Profile getActiveProfile();

    JsonNode getActiveProfileStatsPageDefaults();

    Profile updateActiveProfileSelectedShow(FeedEntry showEntry);

    Profile addPageToActiveProfile(ProfilePage page);
}