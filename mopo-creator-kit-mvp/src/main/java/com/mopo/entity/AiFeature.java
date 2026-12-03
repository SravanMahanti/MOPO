package com.mopo.entity;

/**
 * The AI feature that consumed metered usage. Only the first three are
 * enforced today (supercut analysis + valuation); the rest are reserved
 * for the follow-up that wires metering into the other AI pages
 * (marketing brief, piracy shield, audience DNA, release timing,
 * box-office prediction) — those controllers do not resolve a user yet,
 * so they cannot be metered per-user without more work.
 */
public enum AiFeature {
    SUPERCUT_ANALYSIS,
    VALUATION_CALCULATION,
    DEAL_GRADING,
    MARKETING_BRIEF,
    PIRACY_SHIELD_ASSESSMENT,
    AUDIENCE_DNA,
    RELEASE_TIMING,
    BOX_OFFICE_PREDICTION
}
