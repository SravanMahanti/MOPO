package com.mopo.entity;

/**
 * Campaign types as defined in the MOPO Campaign Engine.
 * Each type describes what fans can win and helps studios configure appropriate prize descriptions.
 */
public enum CampaignType {
    /** In-person meeting with the star */
    MEET_AND_GREET("In-person meeting with the star", "Meet Allu Arjun at AMB Cinemas Hyderabad"),

    /** VIP seats at premiere night */
    PREMIERE_TICKETS("VIP seats at premiere night", "Win 2 premiere tickets for Pushpa 3"),

    /** Autographed posters, scripts, props */
    SIGNED_MERCHANDISE("Autographed posters, scripts, props", "Win a poster signed by the entire cast"),

    /** 5-min private video call */
    VIDEO_CALL_WITH_STAR("5-min private video call with star", "Win a video call with Rashmika Mandanna"),

    /** Pre-release private screening */
    EXCLUSIVE_SCREENING("Pre-release private screening", "Be one of 50 fans to see it before anyone else"),

    /** Themed party, cosplay contest */
    FAN_EVENT("Themed party, cosplay contest", "Pushpa Fan Night — best costume wins"),

    /** See the next trailer 24 hours early */
    EARLY_TRAILER_ACCESS("See the next trailer 24 hours early", "Be first to see the Pushpa 3 teaser"),

    /** Anything the studio defines */
    CUSTOM_PRIZE("Anything the studio defines", "Win a trip to the shooting location");

    private final String description;
    private final String example;

    CampaignType(String description, String example) {
        this.description = description;
        this.example = example;
    }

    public String getDescription() {
        return description;
    }

    public String getExample() {
        return example;
    }
}
