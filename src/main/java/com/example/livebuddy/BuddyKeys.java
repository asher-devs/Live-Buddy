package com.example.livebuddy;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

public final class BuddyKeys {
    public static final KeyMapping OPEN_MENU = new KeyMapping(
            "key.livebuddy.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, "key.categories.livebuddy");

    private BuddyKeys() {}
}
