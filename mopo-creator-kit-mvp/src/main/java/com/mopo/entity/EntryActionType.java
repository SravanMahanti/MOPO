package com.mopo.entity;

public enum EntryActionType {
    ONE_CLICK_ENTER(1),
    SHARE_WHATSAPP(3),
    SHARE_INSTAGRAM(3),
    SHARE_TWITTER(2),
    REFER_FRIEND(5),
    WRITE_REVIEW(3),
    WATCH_TRAILER(2),
    COMPLETE_QUIZ(2),
    DAILY_CHECK_IN(1);

    private final int defaultEntries;

    EntryActionType(int defaultEntries) {
        this.defaultEntries = defaultEntries;
    }

    public int getDefaultEntries() {
        return defaultEntries;
    }
}
