package com.example.livebuddy;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Downloads TikTok profile pictures and turns them into textures. get() returns null until ready. */
public final class AvatarCache {
    private static final int MAX_TEXTURES = 64;
    /** Access-ordered so the oldest unused picture is freed first (keeps VRAM bounded on long streams). */
    private static final Map<String, ResourceLocation> LOADED = java.util.Collections.synchronizedMap(
            new java.util.LinkedHashMap<String, ResourceLocation>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, ResourceLocation> eldest) {
                    if (size() > MAX_TEXTURES) {
                        Minecraft.getInstance().getTextureManager().release(eldest.getValue());
                        STARTED.remove(eldest.getKey());
                        return true;
                    }
                    return false;
                }
            });
    private static final Set<String> STARTED = ConcurrentHashMap.newKeySet();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private AvatarCache() {}

    public static ResourceLocation get(String url) {
        if (url == null || url.isBlank()) return null;
        ResourceLocation r = LOADED.get(url);
        if (r != null) return r;
        if (STARTED.add(url)) load(url);
        return null;
    }

    private static void load(String url) {
        try {
            // Java can't decode webp, TikTok's CDN will happily serve jpeg instead.
            String fixed = url.replace(".webp", ".jpeg");
            HttpRequest req = HttpRequest.newBuilder(URI.create(fixed))
                    .header("User-Agent", "Mozilla/5.0")
                    .GET().build();
            HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofByteArray())
                    .thenAccept(resp -> {
                        try {
                            BufferedImage img = ImageIO.read(new ByteArrayInputStream(resp.body()));
                            if (img == null) return;
                            Minecraft.getInstance().execute(() -> register(url, img));
                        } catch (Exception ignored) {
                        }
                    })
                    .exceptionally(t -> null);
        } catch (Exception ignored) {
        }
    }

    private static void register(String url, BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        NativeImage ni = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = img.getRGB(x, y);
                int a = argb >>> 24, r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
                ni.setPixelRGBA(x, y, (a << 24) | (b << 16) | (g << 8) | r);
            }
        }
        ResourceLocation loc = ResourceLocation.fromNamespaceAndPath(
                LiveBuddy.MODID, "avatar/" + Integer.toUnsignedString(url.hashCode(), 16));
        Minecraft.getInstance().getTextureManager().register(loc, new DynamicTexture(ni));
        LOADED.put(url, loc);
    }
}
