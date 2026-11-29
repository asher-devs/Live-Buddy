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
    // event counters so the buddy can react to every new follow/gift, whatever mode it is in
    private long giftSeq, followSeq, lastGiftCoins;
    // stream totals and goal tracking
    private long followsTotal, coinsTotal, goalBase;
    private int goalsHit;

    public synchronized long giftSeq() {
        return giftSeq;
    }

    public synchronized long followSeq() {
        return followSeq;
    }

    public synchronized long lastGiftCoins() {
        return lastGiftCoins;
    }

    public synchronized void follow(String id, String name, String avatar) {
        follower = new Viewer(id, name, avatar, "Newest follower");
        followSeq++;
        followsTotal++;
    }

    /** coins = total coin value of this gift event (unit price x count). */
    public synchronized void gift(String id, String name, String avatar, long coins, int count, String giftName) {
        giftSeq++;
        coinsTotal += coins;
        lastGiftCoins = coins;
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

    private Viewer viewerFor(BuddyMode m) {
        return switch (m) {
            case RECENT_FOLLOWER -> follower;
            case RECENT_GIFTER -> gifter;
            case TOP_GIFTER -> top;
        };
    }

    /** Auto-rotate: jump to the next mode that actually has someone to show. */
    public synchronized void rotateToNext() {
        BuddyMode m = mode;
        for (int i = 0; i < BuddyMode.values().length; i++) {
            m = m.next();
            if (viewerFor(m) != null) {
                mode = m;
                return;
            }
        }
    }

    private long goalTotal() {
        return Config.GOAL_TYPE.get() == GoalType.FOLLOWERS ? followsTotal : coinsTotal;
    }

    public synchronized long goalProgress() {
        return goalTotal() - goalBase;
    }

    public synchronized int goalsHit() {
        return goalsHit;
    }

    /** Returns true (once per goal) when the goal has just been reached. */
    public synchronized boolean checkGoal() {
        long target = Config.GOAL_TARGET.get();
        if (goalProgress() >= target) {
            goalBase += target;
            goalsHit++;
            return true;
        }
        return false;
    }

    public synchronized void resetGoal() {
        goalBase = goalTotal();
        goalsHit = 0;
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
        followsTotal = coinsTotal = goalBase = 0;
        goalsHit = 0;
    }
}
