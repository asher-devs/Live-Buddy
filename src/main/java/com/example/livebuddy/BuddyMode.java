package com.example.livebuddy;

public enum BuddyMode {
    RECENT_FOLLOWER("Recent follower"),
    RECENT_GIFTER("Recent gifter"),
    TOP_GIFTER("Top gifter");

    public final String label;

    BuddyMode(String label) {
        this.label = label;
    }

    public BuddyMode next() {
        return values()[(ordinal() + 1) % values().length];
    }
}
