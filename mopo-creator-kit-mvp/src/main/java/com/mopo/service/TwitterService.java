package com.mopo.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class TwitterService {

    private static final Logger logger = LoggerFactory.getLogger(TwitterService.class);

    private final RestTemplate restTemplate;

    @Value("${twitter.bearer-token:}")
    private String bearerToken;

    @Value("${twitter.api-base-url:https://api.twitter.com/2}")
    private String apiBaseUrl;

    @Value("${twitter.max-results:100}")
    private int defaultMaxResults;

    public TwitterService(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    public boolean isConfigured() {
        return bearerToken != null && !bearerToken.isBlank();
    }

    /**
     * Search recent tweets (last 7 days) about a movie.
     * Uses Twitter API v2 /tweets/search/recent endpoint.
     */
    public TwitterSearchResult searchRecentTweets(String movieTitle) {
        return searchRecentTweets(movieTitle, defaultMaxResults);
    }

    public TwitterSearchResult searchRecentTweets(String movieTitle, int maxResults) {
        if (!isConfigured()) {
            logger.debug("Twitter bearer token not configured; skipping tweet search");
            return TwitterSearchResult.empty();
        }

        try {
            String query = buildSearchQuery(movieTitle);
            maxResults = Math.max(10, Math.min(maxResults, 100));

            String url = UriComponentsBuilder.fromHttpUrl(apiBaseUrl + "/tweets/search/recent")
                    .queryParam("query", query)
                    .queryParam("max_results", maxResults)
                    .queryParam("tweet.fields", "public_metrics,created_at,lang,author_id")
                    .toUriString();

            HttpHeaders headers = new HttpHeaders();
            headers.setBearerAuth(bearerToken);
            headers.setAccept(List.of(MediaType.APPLICATION_JSON));

            HttpEntity<Void> entity = new HttpEntity<>(headers);

            ResponseEntity<TwitterApiResponse> response = restTemplate.exchange(
                    url, HttpMethod.GET, entity, TwitterApiResponse.class);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                return mapApiResponse(response.getBody(), movieTitle);
            }

            logger.warn("Twitter API returned non-success status: {}", response.getStatusCode());
            return TwitterSearchResult.empty();

        } catch (RestClientException e) {
            logger.error("Twitter API search failed for '{}': {}", movieTitle, e.getMessage());
            return TwitterSearchResult.empty();
        }
    }

    /**
     * Fetch tweet counts for a movie query (approximate volume).
     * Uses Twitter API v2 /tweets/counts/recent endpoint.
     */
    public long getRecentTweetCount(String movieTitle) {
        if (!isConfigured()) {
            return 0;
        }

        try {
            String query = buildSearchQuery(movieTitle);
            String url = UriComponentsBuilder.fromHttpUrl(apiBaseUrl + "/tweets/counts/recent")
                    .queryParam("query", query)
                    .toUriString();

            HttpHeaders headers = new HttpHeaders();
            headers.setBearerAuth(bearerToken);
            HttpEntity<Void> entity = new HttpEntity<>(headers);

            ResponseEntity<TwitterCountResponse> response = restTemplate.exchange(
                    url, HttpMethod.GET, entity, TwitterCountResponse.class);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null
                    && response.getBody().meta != null) {
                return response.getBody().meta.totalTweetCount;
            }
        } catch (RestClientException e) {
            logger.debug("Tweet count request failed for '{}': {}", movieTitle, e.getMessage());
        }

        return 0;
    }

    private String buildSearchQuery(String movieTitle) {
        // Build a query targeting movie discussions, excluding retweets for cleaner data
        return "\"" + movieTitle + "\" -is:retweet lang:en";
    }

    private TwitterSearchResult mapApiResponse(TwitterApiResponse apiResponse, String movieTitle) {
        TwitterSearchResult result = new TwitterSearchResult();
        result.query = movieTitle;

        if (apiResponse.data == null || apiResponse.data.isEmpty()) {
            result.tweets = Collections.emptyList();
            result.totalResults = 0;
            return result;
        }

        result.tweets = apiResponse.data.stream()
                .map(tweet -> {
                    TweetData td = new TweetData();
                    td.id = tweet.id;
                    td.text = tweet.text;
                    td.authorId = tweet.authorId;
                    td.createdAt = tweet.createdAt;
                    td.lang = tweet.lang;
                    if (tweet.publicMetrics != null) {
                        td.likeCount = tweet.publicMetrics.likeCount;
                        td.retweetCount = tweet.publicMetrics.retweetCount;
                        td.replyCount = tweet.publicMetrics.replyCount;
                        td.quoteCount = tweet.publicMetrics.quoteCount;
                    }
                    return td;
                })
                .collect(Collectors.toList());

        result.totalResults = (apiResponse.meta != null && apiResponse.meta.resultCount != null)
                ? apiResponse.meta.resultCount : result.tweets.size();

        result.totalLikes = result.tweets.stream().mapToLong(t -> t.likeCount).sum();
        result.totalRetweets = result.tweets.stream().mapToLong(t -> t.retweetCount).sum();
        result.totalReplies = result.tweets.stream().mapToLong(t -> t.replyCount).sum();

        return result;
    }

    // --- Twitter API v2 Response DTOs ---

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TwitterApiResponse {
        public List<TwitterTweet> data;
        public TwitterMeta meta;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TwitterTweet {
        public String id;
        public String text;
        @JsonProperty("author_id")
        public String authorId;
        @JsonProperty("created_at")
        public String createdAt;
        public String lang;
        @JsonProperty("public_metrics")
        public TwitterPublicMetrics publicMetrics;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TwitterPublicMetrics {
        @JsonProperty("retweet_count")
        public long retweetCount;
        @JsonProperty("reply_count")
        public long replyCount;
        @JsonProperty("like_count")
        public long likeCount;
        @JsonProperty("quote_count")
        public long quoteCount;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TwitterMeta {
        @JsonProperty("result_count")
        public Integer resultCount;
        @JsonProperty("next_token")
        public String nextToken;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TwitterCountResponse {
        public List<TwitterCountData> data;
        public TwitterCountMeta meta;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TwitterCountData {
        @JsonProperty("tweet_count")
        public long tweetCount;
        public String start;
        public String end;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TwitterCountMeta {
        @JsonProperty("total_tweet_count")
        public long totalTweetCount;
    }

    // --- Public result DTOs ---

    public static class TwitterSearchResult {
        public String query;
        public List<TweetData> tweets = new ArrayList<>();
        public int totalResults;
        public long totalLikes;
        public long totalRetweets;
        public long totalReplies;

        public static TwitterSearchResult empty() {
            TwitterSearchResult r = new TwitterSearchResult();
            r.tweets = Collections.emptyList();
            r.totalResults = 0;
            return r;
        }

        public boolean isEmpty() {
            return tweets == null || tweets.isEmpty();
        }

        public List<String> getTweetTexts() {
            if (tweets == null) return Collections.emptyList();
            return tweets.stream().map(t -> t.text).collect(Collectors.toList());
        }

        public long getTotalEngagement() {
            return totalLikes + totalRetweets + totalReplies;
        }

        public String getQuery() { return query; }
        public List<TweetData> getTweets() { return tweets; }
        public int getTotalResults() { return totalResults; }
        public long getTotalLikes() { return totalLikes; }
        public long getTotalRetweets() { return totalRetweets; }
        public long getTotalReplies() { return totalReplies; }
    }

    public static class TweetData {
        public String id;
        public String text;
        public String authorId;
        public String createdAt;
        public String lang;
        public long likeCount;
        public long retweetCount;
        public long replyCount;
        public long quoteCount;

        public String getId() { return id; }
        public String getText() { return text; }
        public String getAuthorId() { return authorId; }
        public String getCreatedAt() { return createdAt; }
        public long getLikeCount() { return likeCount; }
        public long getRetweetCount() { return retweetCount; }
        public long getReplyCount() { return replyCount; }
    }
}
