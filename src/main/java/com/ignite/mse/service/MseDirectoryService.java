package com.ignite.mse.service;

import com.ignite.mse.dto.BucketEntriesResponse;
import com.ignite.mse.dto.LoadShowsResponse;
import com.ignite.mse.dto.ShowBucketsResponse;
import com.ignite.mse.exception.ApiException;
import com.ignite.mse.model.FeedData;
import com.ignite.mse.model.FeedEntry;
import com.seb4vision.SportsCaptionsServer.service.GraphicManifestService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class MseDirectoryService {

    private static final Pattern SHOW_STORAGE_PATTERN = Pattern.compile("/activation/storage/shows/([^/?#]+)");

    private final AtomFeedClient feedClient;
    private final VdfInspector vdfInspector;
    private final GraphicManifestService graphicManifestService;

    public MseDirectoryService(
            AtomFeedClient feedClient,
            VdfInspector vdfInspector,
            GraphicManifestService graphicManifestService) {
        this.feedClient = feedClient;
        this.vdfInspector = vdfInspector;
        this.graphicManifestService = graphicManifestService;
    }

    public LoadShowsResponse loadShows(String rootDirectoryUrl) {
        FeedData rootFeed = feedClient.fetchFeed(rootDirectoryUrl);
        String showsDirectoryUrl = findShowsDirectoryUrl(rootFeed);
        if (showsDirectoryUrl == null || showsDirectoryUrl.isBlank()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY,
                    "Could not find the 'shows' directory from the root directory feed.");
        }

        FeedData showsFeed = feedClient.fetchFeed(showsDirectoryUrl);
        List<FeedEntry> shows = showsFeed.entries().stream()
                .filter(entry -> entry.categories().contains("show"))
                .toList();
        if (shows.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "No show entries were found in the shows directory.");
        }

        return new LoadShowsResponse(rootFeed.xml(), showsFeed.xml(), showsDirectoryUrl, shows);
    }

    public ShowBucketsResponse discoverShowBuckets(FeedEntry showEntry, String rootDirectoryUrl) {
        Map<String, String> buckets = new LinkedHashMap<>();
        buckets.put("templates", null);
        buckets.put("elements", null);
        buckets.put("playlists", null);

        String showFeedUrl = feedClient.firstLink(showEntry.links(), "alternate", "type=feed", null);
        String showFeedXml = "";

        String resolvedElementCollection = getElementCollectionUri(showEntry, rootDirectoryUrl);
        if (resolvedElementCollection != null && !resolvedElementCollection.isBlank()) {
            buckets.put("elements", resolvedElementCollection);
        }

        if (showFeedUrl != null && !showFeedUrl.isBlank()) {
            try {
                FeedData showFeed = feedClient.fetchFeed(showFeedUrl);
                showFeedXml = showFeed.xml();
                for (FeedEntry entry : showFeed.entries()) {
                    String alternateFeed = feedClient.firstLink(entry.links(), "alternate", "type=feed", null);
                    if (entry.categories().contains("templates") && alternateFeed != null) {
                        buckets.put("templates", alternateFeed);
                    }
                    if (entry.categories().contains("elements") && alternateFeed != null) {
                        buckets.put("elements", alternateFeed);
                    }
                    if (entry.categories().contains("directory") && alternateFeed != null) {
                        String title = entry.title() == null ? "" : entry.title().trim().toLowerCase();
                        if (title.contains("playlist") || alternateFeed.toLowerCase().contains("/playlists/")) {
                            buckets.put("playlists", alternateFeed);
                        }
                    }
                }
            } catch (RuntimeException ignored) {
            }
        }

        if (buckets.values().stream().allMatch(value -> value != null && !value.isBlank())) {
            return new ShowBucketsResponse(Map.copyOf(buckets), showFeedXml);
        }

        String storageId = extractShowStorageId(showEntry);
        if (storageId == null || storageId.isBlank()) {
            return new ShowBucketsResponse(Map.copyOf(buckets), showFeedXml);
        }

        String origin = feedClient.getOrigin(rootDirectoryUrl);
        populateFallbackBuckets(buckets, origin, storageId);
        return new ShowBucketsResponse(Map.copyOf(buckets), showFeedXml);
    }

    public String getElementCollectionUri(FeedEntry showEntry, String rootDirectoryUrl) {
        String showFeedUrl = feedClient.firstLink(showEntry.links(), "alternate", "type=feed", null);
        if (showFeedUrl != null && !showFeedUrl.isBlank()) {
            try {
                FeedData showFeed = feedClient.fetchFeed(showFeedUrl);
                for (FeedEntry entry : showFeed.entries()) {
                    if (!entry.categories().contains("elements")) {
                        continue;
                    }
                    String alternate = feedClient.firstLink(entry.links(), "alternate", "type=feed", null);
                    if (alternate != null && alternate.contains("/element_collection/")) {
                        return alternate;
                    }
                }
            } catch (RuntimeException ignored) {
            }
        }

        if (showEntry.categories().contains("elements")) {
            String alternate = feedClient.firstLink(showEntry.links(), "alternate", "type=feed", null);
            if (alternate != null && alternate.contains("/element_collection/")) {
                return alternate;
            }
        }

        String storageId = extractShowStorageId(showEntry);
        if (storageId != null && !storageId.isBlank()) {
            String candidate = feedClient.getOrigin(rootDirectoryUrl) + "/element_collection/storage/shows/" + storageId;
            try {
                feedClient.fetchFeed(candidate);
                return candidate;
            } catch (RuntimeException ignored) {
            }
        }

        return "";
    }

    public BucketEntriesResponse loadBucketEntries(String bucketUrl) {
        if (bucketUrl == null || bucketUrl.isBlank()) {
            return new BucketEntriesResponse(List.of(), "");
        }
        FeedData feed = feedClient.fetchFeed(bucketUrl);
        List<FeedEntry> entries = feed.entries();
        if (isTemplateBucket(bucketUrl)) {
            entries = filterEntriesByAvailableManifest(entries);
        }
        return new BucketEntriesResponse(entries, feed.xml());
    }

    public Map<String, Object> fetchTemplateVdf(FeedEntry templateEntry) {
        String directVdf = feedClient.firstLink(templateEntry.links(), null, null, "vdf");
        if (directVdf == null) {
            directVdf = feedClient.firstLink(templateEntry.links(), null, "vdf", null);
        }

        String templateXml = templateEntry.xml();
        if (directVdf == null) {
            String entryUrl = feedClient.firstLink(templateEntry.links(), "self", "type=entry", null);
            if (entryUrl == null) {
                entryUrl = feedClient.firstLink(templateEntry.links(), "edit", "type=entry", null);
            }
            if (entryUrl == null) {
                entryUrl = feedClient.firstLink(templateEntry.links(), "alternate", "type=feed", null);
            }
            if (entryUrl != null) {
                templateXml = feedClient.getText(entryUrl, "application/atom+xml");
                directVdf = vdfInspector.findVdfLinkInXml(templateXml);
            }
        }

        if (directVdf == null || directVdf.isBlank()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Could not locate a VDF link for the selected template.");
        }

        String baseLink = feedClient.firstLink(templateEntry.links(), "alternate", null, null);
        String vdfUrl = vdfInspector.resolveRelative(baseLink == null ? "" : baseLink, directVdf);
        String vdfContent = fetchVdfBody(vdfUrl);

        return Map.of(
                "templateXml", templateXml,
                "vdfUrl", vdfUrl,
                "vdfContent", vdfContent,
                "fielddefValues", vdfInspector.extractFielddefNameValues(vdfContent));
    }

    private String findShowsDirectoryUrl(FeedData rootFeed) {
        for (FeedEntry entry : rootFeed.entries()) {
            String title = entry.title() == null ? "" : entry.title().trim().toLowerCase();
            if (entry.categories().contains("directory") && "shows".equals(title)) {
                String url = feedClient.firstLink(entry.links(), "alternate", "type=feed", null);
                if (url != null) {
                    return url;
                }
            }
        }
        for (FeedEntry entry : rootFeed.entries()) {
            if (!entry.categories().contains("directory")) {
                continue;
            }
            String url = feedClient.firstLink(entry.links(), "alternate", "type=feed", null);
            if (url != null && url.toLowerCase().contains("/shows")) {
                return url;
            }
        }
        return null;
    }

    private void populateFallbackBuckets(Map<String, String> buckets, String origin, String storageId) {
        if (buckets.get("templates") == null) {
            String candidate = origin + "/template_collection/storage/shows/" + storageId + "/";
            if (isResolvableFeed(candidate)) {
                buckets.put("templates", candidate);
            }
        }
        if (buckets.get("elements") == null) {
            String candidate = origin + "/element_collection/storage/shows/" + storageId;
            if (isResolvableFeed(candidate)) {
                buckets.put("elements", candidate);
            }
        }
        if (buckets.get("playlists") == null) {
            String candidate = origin + "/directory/storage/shows/" + storageId + "/playlists/";
            if (isResolvableFeed(candidate)) {
                buckets.put("playlists", candidate);
            }
        }
    }

    private boolean isTemplateBucket(String bucketUrl) {
        return bucketUrl.toLowerCase().contains("/template_collection/");
    }

    private List<FeedEntry> filterEntriesByAvailableManifest(List<FeedEntry> entries) {
        Set<String> availableManifestIds = graphicManifestService.getAvailableManifestIds().stream()
                .map(String::trim)
                .filter(id -> !id.isBlank())
                .collect(java.util.stream.Collectors.toSet());

        if (availableManifestIds.isEmpty()) {
            return List.of();
        }

        return entries.stream()
                .filter(entry -> availableManifestIds.contains(normalizeManifestKey(entry.title())))
                .toList();
    }

    private String normalizeManifestKey(String value) {
        return value == null ? "" : value.trim();
    }

    private boolean isResolvableFeed(String candidate) {
        try {
            feedClient.fetchFeed(candidate);
            return true;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private String extractShowStorageId(FeedEntry showEntry) {
        for (var link : showEntry.links()) {
            Matcher matcher = SHOW_STORAGE_PATTERN.matcher(link.href());
            if (matcher.find()) {
                return matcher.group(1);
            }
        }
        return null;
    }

    private String fetchVdfBody(String vdfUrl) {
        try {
            return feedClient.getText(vdfUrl, "*/*");
        } catch (RuntimeException exception) {
            return feedClient.getText(vdfUrl, "application/xml");
        }
    }
}