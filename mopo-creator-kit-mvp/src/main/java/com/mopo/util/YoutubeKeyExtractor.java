package com.mopo.util;

/**
 * Extracts the 11-character YouTube video key from the URL shapes producers
 * and fans paste: watch?v=, youtu.be/, /embed/, /shorts/, /live/ and
 * /v/ links. Returns null when the URL is not a recognisable YouTube link.
 * The frontend builds thumbnails (i.ytimg.com/vi/{key}/hqdefault.jpg) and
 * embeds (youtube.com/embed/{key}) from the key, so it never parses URLs.
 */
public final class YoutubeKeyExtractor {

    private YoutubeKeyExtractor() {
    }

    public static String extract(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        String u = url.trim();
        String key = null;
        int v = u.indexOf("v=");
        if (v >= 0) {
            key = u.substring(v + 2);
        } else if (u.contains("youtu.be/")) {
            key = u.substring(u.indexOf("youtu.be/") + 9);
        } else if (u.contains("/embed/")) {
            key = u.substring(u.indexOf("/embed/") + 7);
        } else if (u.contains("/shorts/")) {
            key = u.substring(u.indexOf("/shorts/") + 8);
        } else if (u.contains("/live/")) {
            key = u.substring(u.indexOf("/live/") + 6);
        } else if (u.contains("/v/")) {
            key = u.substring(u.indexOf("/v/") + 3);
        }
        if (key == null) {
            return null;
        }
        int end = key.length();
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            if (c == '&' || c == '?' || c == '#' || c == '/') {
                end = i;
                break;
            }
        }
        key = key.substring(0, end);
        return key.length() == 11 ? key : null;
    }
}
