package com.example.livebuddy;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.neoforge.common.ModConfigSpec;

/** The Live Buddy menu: opened with shift + right-click on the buddy (or the menu key, B by default). */
public class BuddyScreen extends Screen {
    private static final int COL_W = 150, GAP = 10, H = 20, ROW = 24;
    private int top, leftX, rightX;

    public BuddyScreen() {
        super(Component.literal("Live Buddy"));
    }

    @Override
    protected void init() {
        top = this.height / 2 - 62;
        leftX = this.width / 2 - COL_W - GAP / 2;
        rightX = this.width / 2 + GAP / 2;

        // Left column: what the buddy shows + actions
        BuddyMode cur = LiveBuddy.STATE.mode();
        int y = top;
        for (BuddyMode m : BuddyMode.values()) {
            MutableComponent label = Component.literal((m == cur ? "> " : "") + m.label);
            if (m == cur) label.withStyle(ChatFormatting.GREEN);
            addRenderableWidget(Button.builder(label, b -> {
                LiveBuddy.STATE.setMode(m);
                rebuildWidgets();
            }).bounds(leftX, y, COL_W, H).build());
            y += ROW;
        }
        addRenderableWidget(Button.builder(Component.literal("Reconnect relay"),
                b -> LiveBuddy.CLIENT.start(Config.WS_URL.get())).bounds(leftX, y, COL_W, H).build());
        y += ROW;
        addRenderableWidget(Button.builder(Component.literal("Clear stream stats"),
                b -> LiveBuddy.STATE.reset()).bounds(leftX, y, COL_W, H).build());

        // Right column: options (add new ones here)
        y = top;
        toggle(rightX, y, "Nametag", Config.SHOW_NAMETAG);
        y += ROW;
        int pct = Config.NAME_SCALE.get();
        addRenderableWidget(Button.builder(Component.literal("Nametag size: " + pct + "%"), b -> {
            int next = pct < 85 ? 100 : pct < 115 ? 130 : 70;
            Config.NAME_SCALE.set(next);
            Config.NAME_SCALE.save();
            rebuildWidgets();
        }).bounds(rightX, y, COL_W, H).build());
        y += ROW;
        toggle(rightX, y, "Punch him away", Config.PUNCHABLE);
        y += ROW;
        toggle(rightX, y, "Gift reactions", Config.REACTIONS);

        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(this.width / 2 - 100, top + ROW * 5 + 4, 200, H).build());
    }

    private void toggle(int x, int y, String name, ModConfigSpec.BooleanValue value) {
        boolean on = value.get();
        MutableComponent label = Component.literal(name + ": ")
                .append(Component.literal(on ? "ON" : "OFF").withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED));
        addRenderableWidget(Button.builder(label, b -> {
            value.set(!value.get());
            value.save();
            rebuildWidgets();
        }).bounds(x, y, COL_W, H).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(this.font, this.title, this.width / 2, top - 22, 0xFFFFFF);
        g.drawString(this.font, "Showing", leftX, top - 11, 0xAAAAAA, false);
        g.drawString(this.font, "Options", rightX, top - 11, 0xAAAAAA, false);

        int y = top + ROW * 5 + 4 + H + 6;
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
