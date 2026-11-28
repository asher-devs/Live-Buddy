package com.example.livebuddy;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

@Mod(value = LiveBuddy.MODID, dist = Dist.CLIENT)
public class LiveBuddy {
    public static final String MODID = "livebuddy";

    public static final BuddyState STATE = new BuddyState();
    public static final LiveClient CLIENT = new LiveClient(STATE);
    public static final Buddy BUDDY = new Buddy();

    public LiveBuddy(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
    }
}
