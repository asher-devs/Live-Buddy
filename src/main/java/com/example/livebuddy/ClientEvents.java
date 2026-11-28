package com.example.livebuddy;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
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
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent e) {
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            BuddyRenderer.render(LiveBuddy.BUDDY, e);
        }
    }

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post e) {
        BuddyRenderer.drawLabel(LiveBuddy.BUDDY, e.getGuiGraphics());
    }

    /** Right-click the buddy to cycle recent follower -> recent gifter -> top gifter. */
    @SubscribeEvent
    public static void onUse(InputEvent.InteractionKeyMappingTriggered e) {
        Minecraft mc = Minecraft.getInstance();
        if (!e.isUseItem() || mc.player == null) return;
        Buddy b = LiveBuddy.BUDDY;
        if (!b.isActive()) return;

        Vec3 eye = mc.player.getEyePosition();
        Vec3 end = eye.add(mc.player.getViewVector(1f).scale(6.0));
        Optional<Vec3> hit = b.getBox().inflate(0.15).clip(eye, end);
        if (hit.isEmpty()) return;

        HitResult hr = mc.hitResult;
        if (hr != null && hr.getType() != HitResult.Type.MISS
                && eye.distanceToSqr(hr.getLocation()) < eye.distanceToSqr(hit.get())) {
            return; // something is in front of the buddy
        }

        e.setCanceled(true);
        e.setSwingHand(false);
        BuddyMode m = LiveBuddy.STATE.cycle();
        mc.player.displayClientMessage(Component.literal("Buddy mode: " + m.label), true);
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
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
