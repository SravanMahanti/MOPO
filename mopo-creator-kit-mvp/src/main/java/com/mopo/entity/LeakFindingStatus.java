package com.mopo.entity;

/**
 * Review status of a {@link LeakFinding} found by PiracyWatch (Phase 2,
 * piracy monitoring v1). A finding starts NEW; a human marks it CONFIRMED
 * (real leak), FALSE_POSITIVE (legitimate page), or REMOVED (link is gone).
 */
public enum LeakFindingStatus {
    NEW,
    CONFIRMED,
    FALSE_POSITIVE,
    REMOVED
}
