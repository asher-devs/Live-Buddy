package com.example.livebuddy;

import java.util.HashMap;
import java.util.Map;

/** Thread-safe store of who the buddy can show. Written by the websocket thread, read by the game thread. */
public final class BuddyState {
    public record Viewer(String id, String name, String avatarUrl, String detail) {}

    private final Map<String, Long> totals = new HashMap<>();
    private Viewer follower, gifter, top;
    private long topTotal;
    private BuddyMode mode = BuddyMode.RECENT_FOLLOWER;

    public synchronized void follow(String id, String name, String avatar) {
        follower = new Viewer(id, name, avatar, "Newest follower");
    }

    /** coins = total coin value of this gift event (unit price x count). */
    public synchronized void gift(String id, String name, String avatar, long coins, int count, String giftName) {
        long total = totals.merge(id, coins, Long::sum);
        String what = (giftName == null || giftName.isBlank()) ? "Gift" : giftName;
        String times = count > 1 ? " x" + count : "";
        gifter = new Viewer(id, name, avatar, what + times + " - " + coins(coins));
        if (total > topTotal) {
            topTotal = total;
            top = new Viewer(id, name, avatar, "Top gifter: " + coins(total) + " total");
        }
    }

    private static String coins(long n) {
        return n == 1 ? "1 coin" : String.format(java.util.Locale.ROOT, "%,d", n) + " coins";
    }

    public synchronized Viewer current() {
        return switch (mode) {
            case RECENT_FOLLOWER -> follower;
            case RECENT_GIFTER -> gifter;
            case TOP_GIFTER -> top;
        };
    }

    public synchronized BuddyMode mode() {
        return mode;
    }

    public synchronized void setMode(BuddyMode m) {
        mode = m;
    }

    public synchronized BuddyMode cycle() {
        mode = mode.next();
        return mode;
    }

    public synchronized void reset() {
        totals.clear();
        follower = gifter = top = null;
        topTotal = 0;
    }
}
