package com.example.livebuddy;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

public final class BuddyCommands {
    private BuddyCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("buddy")
                .then(Commands.literal("connect")
                        .executes(c -> connect(c, Config.WS_URL.get()))
                        .then(Commands.argument("url", StringArgumentType.greedyString())
                                .executes(c -> connect(c, StringArgumentType.getString(c, "url")))))
                .then(Commands.literal("disconnect").executes(c -> {
                    LiveBuddy.CLIENT.stop();
                    return say(c, "Disconnected from relay.");
                }))
                .then(Commands.literal("status").executes(c ->
                        say(c, "Relay: " + LiveBuddy.CLIENT.status() + " | Mode: " + LiveBuddy.STATE.mode().label
                                + " | " + AvatarCache.status())))
                .then(Commands.literal("avatar").executes(c ->
                        say(c, AvatarCache.status() + " | last url: " + AvatarCache.lastUrl())))
                .then(Commands.literal("reset").executes(c -> {
                    LiveBuddy.STATE.reset();
                    return say(c, "Cleared followers/gifters for this stream.");
                }))
                .then(Commands.literal("mode")
                        .then(Commands.argument("mode", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        new String[]{"follower", "gifter", "top"}, b))
                                .executes(BuddyCommands::mode)))
                .then(Commands.literal("test")
                        .then(Commands.literal("follow")
                                .then(Commands.argument("name", StringArgumentType.word())
                                        .executes(c -> {
                                            String n = StringArgumentType.getString(c, "name");
                                            LiveBuddy.STATE.follow(n, n, testAvatar(n));
                                            return say(c, "Fake follow from " + n);
                                        })))
                        .then(Commands.literal("gift")
                                .then(Commands.argument("name", StringArgumentType.word())
                                        .then(Commands.argument("coins", IntegerArgumentType.integer(1))
                                                .executes(c -> {
                                                    String n = StringArgumentType.getString(c, "name");
                                                    int coins = IntegerArgumentType.getInteger(c, "coins");
                                                    LiveBuddy.STATE.gift(n, n, testAvatar(n), coins, 1, "Test gift");
                                                    return say(c, "Fake gift from " + n + " (" + coins + " coins)");
                                                }))))));
    }

    /** For tests: use the Minecraft head of that player name as a stand-in profile picture. */
    private static String testAvatar(String name) {
        return "https://minotar.net/avatar/" + name + "/100.png";
    }

    private static int connect(CommandContext<CommandSourceStack> c, String url) {
        LiveBuddy.CLIENT.start(url);
        return say(c, "Connecting to " + url + " ...");
    }

    private static int mode(CommandContext<CommandSourceStack> c) {
        String s = StringArgumentType.getString(c, "mode").toLowerCase();
        BuddyMode m = switch (s) {
            case "follower" -> BuddyMode.RECENT_FOLLOWER;
            case "gifter" -> BuddyMode.RECENT_GIFTER;
            case "top" -> BuddyMode.TOP_GIFTER;
            default -> null;
        };
        if (m == null) return say(c, "Use follower, gifter or top.");
        LiveBuddy.STATE.setMode(m);
        return say(c, "Buddy mode: " + m.label);
    }

    private static int say(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendSuccess(() -> Component.literal(msg), false);
        return 1;
    }
}
