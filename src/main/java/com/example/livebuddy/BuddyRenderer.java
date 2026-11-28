package com.example.livebuddy;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/** Draws the buddy as a little blocky person with the viewer's profile picture as a face. */
public final class BuddyRenderer {
    private static final float PX = 0.5f / 16f; // model is built in pixels, 34px tall -> ~1.06 blocks
    private static ResourceLocation white;

    private BuddyRenderer() {}

    private static ResourceLocation white() {
        if (white == null) {
            NativeImage img = new NativeImage(2, 2, false);
            img.fillRect(0, 0, 2, 2, 0xFFFFFFFF);
            white = ResourceLocation.fromNamespaceAndPath(LiveBuddy.MODID, "white");
            Minecraft.getInstance().getTextureManager().register(white, new DynamicTexture(img));
        }
        return white;
    }

    public static void render(Buddy b, RenderLevelStageEvent e) {
        if (!b.isActive()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        PoseStack ps = e.getPoseStack();
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        var cam = e.getCamera().getPosition();
        var p = b.lerpPos(pt);
        float yaw = Mth.rotLerp(pt, b.prevYaw, b.yaw) + b.spinDeg(pt);
        float hop = b.hop(pt);
        float scale = b.popScale(pt);
        int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(p.x, p.y + 0.5, p.z));

        BuddyState.Viewer v = b.shown;
        String name = v == null ? "Waiting..." : v.name();
        int hash = name.hashCode();
        int shirt = Mth.hsvToRgb(((hash >>> 3) & 1023) / 1023f, 0.55f, 0.85f);
        int pants = Mth.hsvToRgb(((hash >>> 3) & 1023) / 1023f, 0.6f, 0.45f);
        int hair = Mth.hsvToRgb(((hash >>> 13) & 1023) / 1023f, 0.4f, 0.35f);
        int skin = 0xF2C9A0;
        boolean hasAvatar = b.avatar != null;

        float swing = (float) Math.sin(b.walkPhase) * 0.9f * b.walkAmp;
        float armL = swing;
        float armR = swing;
        if (b.reactTicks > 0) {
            // both arms up and cheering
            float w = (float) Math.sin((b.ticks + pt) * 0.9f) * 0.25f;
            armL = (float) Math.PI * 0.9f + w;
            armR = (float) Math.PI * 0.9f - w;
        } else if (b.popTicks < 40) {
            float t = b.popTicks + pt;
            armR = (float) Math.PI * 0.85f + (float) Math.sin(t * 0.9f) * 0.3f; // wave hello
        }

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        ps.pushPose();
        ps.translate(p.x - cam.x, p.y - cam.y + hop, p.z - cam.z);
        ps.mulPose(Axis.YP.rotationDegrees(180f - yaw));
        ps.scale(PX * scale, PX * scale, PX * scale);

        // Pass 1: everything on the white texture, tinted per part
        RenderType solid = RenderType.entityCutoutNoCull(white());
        VertexConsumer vc = buffers.getBuffer(solid);
        part(ps, vc, light, pants, 2, 12, 0, -swing, -2, -12, -2, 2, 0, 2, false);  // left leg
        part(ps, vc, light, pants, -2, 12, 0, swing, -2, -12, -2, 2, 0, 2, false);  // right leg
        part(ps, vc, light, shirt, 0, 0, 0, 0, -4, 12, -2, 4, 24, 2, false);      // body
        part(ps, vc, light, shirt, 6, 24, 0, armL, -2, -12, -2, 2, 0, 2, false);  // left arm
        part(ps, vc, light, shirt, -6, 24, 0, armR, -2, -12, -2, 2, 0, 2, false); // right arm
        part(ps, vc, light, hair, 0, 0, 0, 0, -5, 24, -5, 5, 34, 5, hasAvatar);   // head (front skipped if avatar)
        if (!hasAvatar) {
            // simple face tint while the profile picture loads / if there is none
            Quad.front(ps.last(), vc, light, skin, -5, 24, 5, 34, -5.02f);
        }
        buffers.endBatch(solid);

        // Pass 2: profile picture on the front of the head
        if (hasAvatar) {
            RenderType rt = RenderType.entityCutoutNoCull(b.avatar);
            VertexConsumer av = buffers.getBuffer(rt);
            Quad.front(ps.last(), av, light, 0xFFFFFF, -5, 24, 5, 34, -5f);
            buffers.endBatch(rt);
        }
        ps.popPose();

        // Name tag
        ps.pushPose();
        ps.translate(p.x - cam.x, p.y - cam.y + 1.0 * scale + 0.45, p.z - cam.z);
        ps.mulPose(e.getCamera().rotation());
        ps.scale(-0.022f, -0.022f, 0.022f);
        Matrix4f m = ps.last().pose();
        Font font = mc.font;
        String detail = v == null ? BuddyModeLabel.of(LiveBuddy.STATE.mode()) : v.detail();
        label(font, name, 0, 0xFFFFFFFF, m, buffers, light);
        label(font, detail, 11, 0xFFBBBBBB, m, buffers, light);
        buffers.endBatch();
        ps.popPose();
    }

    private static void label(Font font, String text, float y, int color, Matrix4f m,
                              MultiBufferSource buffers, int light) {
        Component c = Component.literal(text);
        float x = -font.width(c) / 2f;
        font.drawInBatch(c, x, y, 0x20FFFFFF, false, m, buffers, Font.DisplayMode.SEE_THROUGH, 0x66000000, light);
        font.drawInBatch(c, x, y, color, false, m, buffers, Font.DisplayMode.NORMAL, 0, light);
    }

    /** A box part rotated around a pivot (pivot given in model pixels; box coords are model-space too). */
    private static void part(PoseStack ps, VertexConsumer vc, int light, int rgb,
                             float px, float py, float pz, float angle,
                             float x0, float y0, float z0, float x1, float y1, float z1, boolean skipFront) {
        ps.pushPose();
        // arms/legs: box coords are relative to the pivot; body/head pivot is origin so they are absolute
        ps.translate(px, py, pz);
        if (angle != 0) ps.mulPose(Axis.XP.rotation(angle));
        Quad.box(ps.last(), vc, light, rgb, x0, y0, z0, x1, y1, z1, skipFront);
        ps.popPose();
    }

    /** Raw quad helpers. Model front is -Z. */
    private static final class Quad {
        static void box(PoseStack.Pose pose, VertexConsumer vc, int light, int rgb,
                        float x0, float y0, float z0, float x1, float y1, float z1, boolean skipFront) {
            int c = 0xFF000000 | rgb;
            if (!skipFront) q(pose, vc, light, c, 0, 0, -1, x1, y1, z0, x0, y1, z0, x0, y0, z0, x1, y0, z0);
            q(pose, vc, light, c, 0, 0, 1, x0, y1, z1, x1, y1, z1, x1, y0, z1, x0, y0, z1);
            q(pose, vc, light, c, 1, 0, 0, x1, y1, z1, x1, y1, z0, x1, y0, z0, x1, y0, z1);
            q(pose, vc, light, c, -1, 0, 0, x0, y1, z0, x0, y1, z1, x0, y0, z1, x0, y0, z0);
            q(pose, vc, light, c, 0, 1, 0, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1);
            q(pose, vc, light, c, 0, -1, 0, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0);
        }

        /** Front-facing (-Z) rectangle at depth z. */
        static void front(PoseStack.Pose pose, VertexConsumer vc, int light, int rgb,
                          float x0, float y0, float x1, float y1, float z) {
            int c = 0xFF000000 | rgb;
            q(pose, vc, light, c, 0, 0, -1, x1, y1, z, x0, y1, z, x0, y0, z, x1, y0, z);
        }

        // vertices in order: top-left, top-right, bottom-right, bottom-left (as seen from outside)
        private static void q(PoseStack.Pose pose, VertexConsumer vc, int light, int color,
                              float nx, float ny, float nz,
                              float ax, float ay, float az, float bx, float by, float bz,
                              float cx, float cy, float cz, float dx, float dy, float dz) {
            v(pose, vc, light, color, nx, ny, nz, ax, ay, az, 0, 0);
            v(pose, vc, light, color, nx, ny, nz, bx, by, bz, 1, 0);
            v(pose, vc, light, color, nx, ny, nz, cx, cy, cz, 1, 1);
            v(pose, vc, light, color, nx, ny, nz, dx, dy, dz, 0, 1);
        }

        private static void v(PoseStack.Pose pose, VertexConsumer vc, int light, int color,
                              float nx, float ny, float nz, float x, float y, float z, float u, float vv) {
            vc.addVertex(pose, x, y, z)
                    .setColor(color)
                    .setUv(u, vv)
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light)
                    .setNormal(pose, nx, ny, nz);
        }
    }

    private static final class BuddyModeLabel {
        static String of(BuddyMode m) {
            return "Waiting for: " + m.label.toLowerCase();
        }
    }
}
