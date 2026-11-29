package com.example.livebuddy;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The Live Buddy menu: opened with shift + right-click on the buddy (or the menu key, B by default).
 * Three tabs, two columns each. To add an option, put a toggle()/btn() call in the matching tab method.
 */
public class BuddyScreen extends Screen {
    private static final int COL_W = 150, GAP = 10, H = 20, ROW = 24;
    private static final String[] TABS = {"Buddy", "Stream", "Tools"};

    private static final int[] TEST_AMOUNTS = {5, 50, 500, 5000};
    private static final int[] ROTATE_OPTIONS = {10, 20, 30, 60};
    private static final int[] FOLLOW_TARGETS = {10, 25, 50, 100, 250, 500, 1000};
    private static final int[] COIN_TARGETS = {100, 500, 1000, 5000, 10000, 50000};
    private static final String[] FAKE_NAMES = {"Steve", "Alex", "Notch", "Herobrine", "Jeb_", "Dream",
            "Technoblade", "Dinnerbone"};

    private static int tab = 0;
    private static int testIdx = 1;

    private int top, leftX, rightX;

    public BuddyScreen() {
        super(Component.literal("Live Buddy"));
    }

    @Override
    protected void init() {
        top = this.height / 2 - 62;
        leftX = this.width / 2 - COL_W - GAP / 2;
        rightX = this.width / 2 + GAP / 2;

        // tab buttons
        int tw = 96, tg = 4;
        int tx = this.width / 2 - (3 * tw + 2 * tg) / 2;
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            MutableComponent label = Component.literal(i == tab ? "> " + TABS[i] + " <" : TABS[i]);
            if (i == tab) label.withStyle(ChatFormatting.YELLOW);
            addRenderableWidget(Button.builder(label, b -> {
                tab = idx;
                rebuildWidgets();
            }).bounds(tx + i * (tw + tg), top - 30, tw, H).build());
        }

        switch (tab) {
            case 0 -> buddyTab();
            case 1 -> streamTab();
            default -> toolsTab();
        }

        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(this.width / 2 - 100, top + ROW * 4 + 4, 200, H).build());
    }

    // ------------------------------------------------------------------ tabs

    private void buddyTab() {
        BuddyMode cur = LiveBuddy.STATE.mode();
        int row = 0;
        for (BuddyMode m : BuddyMode.values()) {
            MutableComponent label = Component.literal((m == cur ? "> " : "") + m.label);
            if (m == cur) label.withStyle(ChatFormatting.GREEN);
            btn(leftX, row++, label, b -> {
                LiveBuddy.STATE.setMode(m);
                rebuildWidgets();
            });
        }

        toggle(rightX, 0, "Nametag", Config.SHOW_NAMETAG);
        int pct = Config.NAME_SCALE.get();
        btn(rightX, 1, Component.literal("Nametag size: " + pct + "%"), b -> {
            Config.NAME_SCALE.set(pct < 85 ? 100 : pct < 115 ? 130 : 70);
            Config.NAME_SCALE.save();
            rebuildWidgets();
        });
        toggle(rightX, 2, "Punch him away", Config.PUNCHABLE);
        toggle(rightX, 3, "Gift reactions", Config.REACTIONS);
    }

    private void streamTab() {
        // left: auto-rotate
        toggle(leftX, 0, "Auto-rotate modes", Config.AUTO_ROTATE);
        int secs = Config.ROTATE_SECONDS.get();
        btn(leftX, 1, Component.literal("Rotate every: " + secs + "s"), b -> {
            Config.ROTATE_SECONDS.set(nextIn(ROTATE_OPTIONS, secs));
            Config.ROTATE_SECONDS.save();
            rebuildWidgets();
        });

        // right: goal bar
        toggle(rightX, 0, "Goal bar", Config.GOAL_ENABLED);
        GoalType type = Config.GOAL_TYPE.get();
        btn(rightX, 1, Component.literal("Goal type: " + type.label), b -> {
            GoalType next = type == GoalType.FOLLOWERS ? GoalType.COINS : GoalType.FOLLOWERS;
            Config.GOAL_TYPE.set(next);
            Config.GOAL_TYPE.save();
            Config.GOAL_TARGET.set(next == GoalType.FOLLOWERS ? 50 : 1000);
            Config.GOAL_TARGET.save();
            LiveBuddy.STATE.resetGoal();
            rebuildWidgets();
        });
        int target = Config.GOAL_TARGET.get();
        int[] list = type == GoalType.FOLLOWERS ? FOLLOW_TARGETS : COIN_TARGETS;
        btn(rightX, 2, Component.literal("Goal target: " + fmt(target)), b -> {
            Config.GOAL_TARGET.set(nextIn(list, target));
            Config.GOAL_TARGET.save();
            rebuildWidgets();
        });
        btn(rightX, 3, Component.literal("Reset goal progress"), b -> LiveBuddy.STATE.resetGoal());
    }

    private void toolsTab() {
        btn(leftX, 0, Component.literal("Reconnect relay"), b -> LiveBuddy.CLIENT.start(Config.WS_URL.get()));
        btn(leftX, 1, Component.literal("Clear stream stats"), b -> LiveBuddy.STATE.reset());

        toggle(rightX, 0, "Test buttons", Config.SHOW_TEST_TOOLS);
        if (Config.SHOW_TEST_TOOLS.get()) {
            btn(rightX, 1, Component.literal("Fake follow"), b -> {
                String n = randomName();
                LiveBuddy.STATE.follow(n, n, BuddyCommands.testAvatar(n));
            });
            btn(rightX, 2, Component.literal("Gift amount: " + TEST_AMOUNTS[testIdx] + " coins"), b -> {
                testIdx = (testIdx + 1) % TEST_AMOUNTS.length;
                rebuildWidgets();
            });
            btn(rightX, 3, Component.literal("Send fake gift"), b -> {
                String n = randomName();
                LiveBuddy.STATE.gift(n, n, BuddyCommands.testAvatar(n), TEST_AMOUNTS[testIdx], 1, "Test gift");
            });
        }
    }

    // ------------------------------------------------------------------ helpers

    private void btn(int x, int row, Component label, Button.OnPress press) {
        addRenderableWidget(Button.builder(label, press).bounds(x, top + ROW * row, COL_W, H).build());
    }

    private void toggle(int x, int row, String name, ModConfigSpec.BooleanValue value) {
        boolean on = value.get();
        MutableComponent label = Component.literal(name + ": ")
                .append(Component.literal(on ? "ON" : "OFF").withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED));
        btn(x, row, label, b -> {
            value.set(!value.get());
            value.save();
            rebuildWidgets();
        });
    }

    /** Next option in the list that is bigger than the current value, wrapping around. */
    private static int nextIn(int[] options, int current) {
        for (int o : options) {
            if (o > current) return o;
        }
        return options[0];
    }

    private static String fmt(long n) {
        return String.format(Locale.ROOT, "%,d", n);
    }

    private static String randomName() {
        return FAKE_NAMES[ThreadLocalRandom.current().nextInt(FAKE_NAMES.length)];
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(this.font, this.title, this.width / 2, top - 46, 0xFFFFFF);

        int y = top + ROW * 4 + 4 + H + 6;
        g.drawCenteredString(this.font, "Relay: " + LiveBuddy.CLIENT.status(), this.width / 2, y, 0xAAAAAA);
        g.drawCenteredString(this.font, AvatarCache.status(), this.width / 2, y + 10, 0xAAAAAA);
        g.drawCenteredString(this.font, "Shift + right-click him (or press B) to open this menu",
                this.width / 2, y + 20, 0x777777);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
