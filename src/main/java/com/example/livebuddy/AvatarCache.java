package com.example.livebuddy;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Downloads TikTok profile pictures and turns them into textures. get() returns null until ready.
 * Uses Minecraft's own image decoder (PNG/JPEG), tries the URL as given and then a .jpeg variant,
 * and remembers what went wrong so it can be shown in the menu and /buddy status.
 */
public final class AvatarCache {
    private static final int MAX_TEXTURES = 32;
    private static final String UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36";

    private static final Set<String> STARTED = ConcurrentHashMap.newKeySet();
    /** Access-ordered so the oldest unused picture is freed first (keeps VRAM bounded on long streams). */
    private static final Map<String, ResourceLocation> LOADED = Collections.synchronizedMap(
            new LinkedHashMap<String, ResourceLocation>(16, 0.75f, true) {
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
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static final AtomicInteger OK = new AtomicInteger(), FAILED = new AtomicInteger();
    private static volatile String lastUrl = "", lastResult = "nothing requested yet";

    private AvatarCache() {}

    public static ResourceLocation get(String url) {
        if (url == null || url.isBlank()) return null;
        ResourceLocation r = LOADED.get(url);
        if (r != null) return r;
        if (STARTED.add(url)) {
            lastUrl = url;
            lastResult = "loading...";
            List<String> candidates = new ArrayList<>();
            candidates.add(url);
            String swapped = url.replaceAll("(?i)\\.(webp|heic|avif)", ".jpeg");
            if (!swapped.equals(url)) candidates.add(swapped);
            attempt(url, candidates, 0, "");
        }
        return null;
    }

    public static String status() {
        return "Pictures: " + OK.get() + " loaded, " + FAILED.get() + " failed (last: " + lastResult + ")";
    }

    public static String lastUrl() {
        return lastUrl;
    }

    private static void attempt(String orig, List<String> candidates, int i, String lastErr) {
        if (i >= candidates.size()) {
            FAILED.incrementAndGet();
            lastResult = lastErr.isEmpty() ? "failed" : lastErr;
            // allow a retry later (network blips, expired links get replaced by new events)
            CompletableFuture.delayedExecutor(30, TimeUnit.SECONDS).execute(() -> STARTED.remove(orig));
            return;
        }
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(candidates.get(i)))
                    .header("User-Agent", UA)
                    .header("Referer", "https://www.tiktok.com/")
                    .header("Accept", "image/jpeg,image/png,image/*;q=0.8")
                    .GET().build();
            HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofByteArray()).whenComplete((resp, err) -> {
                if (err != null) {
                    attempt(orig, candidates, i + 1, "network error: " + err.getClass().getSimpleName());
                    return;
                }
                if (resp.statusCode() != 200) {
                    attempt(orig, candidates, i + 1, "HTTP " + resp.statusCode());
                    return;
                }
                try {
                    NativeImage ni = NativeImage.read(new ByteArrayInputStream(resp.body()));
                    Minecraft.getInstance().execute(() -> register(orig, ni));
                } catch (Throwable t) {
                    attempt(orig, candidates, i + 1, "can't decode image (webp/heic?)");
                }
            });
        } catch (Exception ex) {
            attempt(orig, candidates, i + 1, "bad url");
        }
    }

    private static void register(String url, NativeImage ni) {
        ResourceLocation loc = ResourceLocation.fromNamespaceAndPath(
                LiveBuddy.MODID, "avatar/" + Integer.toUnsignedString(url.hashCode(), 16));
        Minecraft.getInstance().getTextureManager().register(loc, new DynamicTexture(ni));
        LOADED.put(url, loc);
        OK.incrementAndGet();
        lastResult = "ok";
    }
}
