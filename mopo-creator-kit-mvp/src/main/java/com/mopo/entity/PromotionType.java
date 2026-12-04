package com.mopo.entity;

/**
 * Kind of a promotion (P3). Reuses the {@link MovieContentType} values
 * (what the promotion is about) plus ANNOUNCEMENT for plain news
 * (e.g. a release-date or casting announcement with no video).
 */
public enum PromotionType {
    TRAILER,
    TEASER,
    INTERVIEW,
    SONG,
    BTS,
    TV_APPEARANCE,
    EVENT,
    INSTAGRAM_POST,
    INSTAGRAM_REEL,
    ANNOUNCEMENT
}
