package com.example.livebuddy;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.Locale;

/** On-screen follower/coin goal bar at the top of the screen. */
public final class GoalHud {
    private static int celebrateTicks;

    private GoalHud() {}

    /** Called when the goal is reached. */
    public static void celebrate() {
        celebrateTicks = 160;
    }

    public static void tick() {
        if (celebrateTicks > 0) celebrateTicks--;
    }

    private static String fmt(long n) {
        return String.format(Locale.ROOT, "%,d", n);
    }

    public static void draw(GuiGraphics g) {
        if (!Config.GOAL_ENABLED.get()) return;
        Minecraft mc = Minecraft.getInstance();
        int w = mc.getWindow().getGuiScaledWidth();

        long target = Math.max(1, Config.GOAL_TARGET.get());
        long prog = Math.max(0, Math.min(LiveBuddy.STATE.goalProgress(), target));
        boolean followers = Config.GOAL_TYPE.get() == GoalType.FOLLOWERS;
        String label = (followers ? "Follower goal: " : "Coin goal: ") + fmt(prog) + " / " + fmt(target);

        int barW = 180, barH = 9;
        int x = (w - barW) / 2, y = 8;
        g.drawCenteredString(mc.font, label, w / 2, y, 0xFFFFFF);

        int by = y + 11;
        g.fill(x - 1, by - 1, x + barW + 1, by + barH + 1, 0xFF000000);
        g.fill(x, by, x + barW, by + barH, 0xFF333333);
        int fillW = (int) (barW * (double) prog / target);
        boolean flash = celebrateTicks > 0 && (celebrateTicks / 5) % 2 == 0;
        g.fill(x, by, x + fillW, by + barH, flash ? 0xFFFFD83D : 0xFF55FF55);

        if (celebrateTicks > 0) {
            int color = (celebrateTicks / 5) % 2 == 0 ? 0xFFFFAA00 : 0xFFFFFF55;
            g.drawCenteredString(mc.font, "GOAL REACHED!", w / 2, by + barH + 4, color);
        } else if (LiveBuddy.STATE.goalsHit() > 0) {
            g.drawCenteredString(mc.font, "Goals hit: " + LiveBuddy.STATE.goalsHit(), w / 2, by + barH + 4, 0xFFAAAAAA);
        }
    }
}
