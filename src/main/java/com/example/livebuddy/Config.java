package com.example.livebuddy;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class Config {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    public static final ModConfigSpec.ConfigValue<String> WS_URL = B
            .comment("WebSocket URL of the TikTok relay (see relay/relay.js)")
            .define("websocketUrl", "ws://localhost:21213/");

    public static final ModConfigSpec.BooleanValue AUTO_CONNECT = B
            .comment("Connect to the relay automatically when you join a world")
            .define("autoConnect", true);

    public static final ModConfigSpec.DoubleValue FOLLOW_DISTANCE = B
            .comment("How close (in blocks) the buddy stays to you")
            .defineInRange("followDistance", 2.0, 1.0, 8.0);

    public static final ModConfigSpec.BooleanValue SHOW_NAMETAG = B
            .comment("Show the name tag above the buddy")
            .define("showNametag", true);

    public static final ModConfigSpec.IntValue NAME_SCALE = B
            .comment("Name tag size in percent")
            .defineInRange("nametagSizePercent", 100, 40, 200);

    public static final ModConfigSpec.BooleanValue PUNCHABLE = B
            .comment("Left-click the buddy to punch him away")
            .define("punchable", true);

    public static final ModConfigSpec.BooleanValue REACTIONS = B
            .comment("Buddy celebrates gifts and follows")
            .define("giftReactions", true);

    public static final ModConfigSpec SPEC = B.build();

    private Config() {}
}
