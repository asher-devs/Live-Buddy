package com.example.livebuddy;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.Optional;

@EventBusSubscriber(modid = LiveBuddy.MODID, value = Dist.CLIENT)
public final class ClientEvents {
    private ClientEvents() {}

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        LiveBuddy.BUDDY.tick();
        GoalHud.tick();
        Minecraft mc = Minecraft.getInstance();
        while (BuddyKeys.OPEN_MENU.consumeClick()) {
            if (mc.screen == null && mc.player != null) mc.setScreen(new BuddyScreen());
        }
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent e) {
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            BuddyRenderer.render(LiveBuddy.BUDDY, e);
        }
    }

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post e) {
        GoalHud.draw(e.getGuiGraphics());
        BuddyRenderer.drawLabel(LiveBuddy.BUDDY, e.getGuiGraphics());
    }

    /**
     * Shift + right-click the buddy opens the menu; left-click punches him away.
     * Plain right-click is left alone so building is never interrupted.
     */
    @SubscribeEvent
    public static void onUse(InputEvent.InteractionKeyMappingTriggered e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        boolean menu = e.isUseItem() && mc.player.isShiftKeyDown();
        boolean punch = e.isAttack() && Config.PUNCHABLE.get();
        if (!menu && !punch) return;

        Buddy b = LiveBuddy.BUDDY;
        if (!b.isActive()) return;

        Vec3 eye = mc.player.getEyePosition();
        Vec3 end = eye.add(mc.player.getViewVector(1f).scale(5.0));
        Optional<Vec3> hit = b.getBox().inflate(0.15).clip(eye, end);
        if (hit.isEmpty()) return;

        HitResult hr = mc.hitResult;
        if (hr != null && hr.getType() != HitResult.Type.MISS
                && eye.distanceToSqr(hr.getLocation()) < eye.distanceToSqr(hit.get())) {
            return; // something is in front of the buddy
        }

        e.setCanceled(true);
        if (menu) {
            e.setSwingHand(false);
            mc.setScreen(new BuddyScreen());
        } else {
            e.setSwingHand(true);
            b.punch(mc.player.getViewVector(1f));
        }
    }

    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn e) {
        if (Config.AUTO_CONNECT.get() && !LiveBuddy.CLIENT.isRunning()) {
            LiveBuddy.CLIENT.start(Config.WS_URL.get());
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) {
        LiveBuddy.BUDDY.reset();
    }

    @SubscribeEvent
    public static void onCommands(RegisterClientCommandsEvent e) {
        BuddyCommands.register(e.getDispatcher());
    }
}
