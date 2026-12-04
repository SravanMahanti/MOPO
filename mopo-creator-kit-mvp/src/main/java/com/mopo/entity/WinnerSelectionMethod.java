package com.mopo.entity;

public enum WinnerSelectionMethod {
    RANDOM_DRAW,
    MOST_ENTRIES,
    STUDIO_PICKS,
    /** Top quiz scorers win (P2b); ties break by total entries, then user id. */
    HIGHEST_SCORE
}
