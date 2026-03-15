package com.mopo.entity;

public enum EntryActionType {
    ONE_CLICK_ENTER(1, false),
    SHARE_WHATSAPP(3, false),
    SHARE_INSTAGRAM(3, false),
    SHARE_TWITTER(2, false),
    REFER_FRIEND(5, true),
    WRITE_REVIEW(3, false),
    WATCH_TRAILER(2, false),
    COMPLETE_QUIZ(2, false),
    DAILY_CHECK_IN(1, true),
    SUBMIT_FAN_ART(5, true);

    private final int defaultEntries;
    private final boolean repeatable;

    EntryActionType(int defaultEntries, boolean repeatable) {
        this.defaultEntries = defaultEntries;
        this.repeatable = repeatable;
    }

    public int getDefaultEntries() {
        return defaultEntries;
    }

    public boolean isRepeatable() {
        return repeatable;
    }
}
