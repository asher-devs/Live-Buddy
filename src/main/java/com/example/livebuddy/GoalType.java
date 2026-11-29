package com.example.livebuddy;

public enum GoalType {
    FOLLOWERS("Followers"),
    COINS("Coins");

    public final String label;

    GoalType(String label) {
        this.label = label;
    }
}
