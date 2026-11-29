package com.example.livebuddy;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Vector4f;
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

/**
 * Draws the buddy as a cute chibi character: big head with a face, hair, little body and shoes.
 * The viewer's profile picture is shown in a framed badge on the chest.
 * Model units are pixels, feet at y=0, front is -Z.
 */
public final class BuddyRenderer {
    private static final float PX = 0.6f / 16f; // ~0.95 blocks tall
    private static ResourceLocation white;

    // The buddy's fixed look (RGB hex). Change these to restyle him.
    private static final int SHIRT_COLOR = 0x5BC0EB;
    private static final int PANTS_COLOR = 0x3E4A6E;
    private static final int SKIN_COLOR = 0xF6D5B8;
    private static final int HAIR_COLOR = 0x5A3A22;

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
        b.labelVisible = false;
        if (!b.isActive()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        PoseStack ps = e.getPoseStack();
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        var cam = e.getCamera().getPosition();
        var p = b.lerpPos(pt);
        float yaw = Mth.rotLerp(pt, b.prevYaw, b.yaw) + b.spinDeg(pt);
        float scale = b.popScale(pt);
        int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(p.x, p.y + 0.5, p.z));

        BuddyState.Viewer v = b.shown;
        String name = v == null ? "Waiting..." : v.name();
        int hash = name.hashCode();
        // Same look for everyone; only the name and profile picture change.
        int shirt = SHIRT_COLOR;
        int pants = PANTS_COLOR;
        int skin = SKIN_COLOR;
        int hair = HAIR_COLOR;
        int shoes = 0x3B2F2F;
        boolean hasAvatar = b.avatar != null;
        boolean cheering = b.reactTicks > 0;

        // animation
        float swing = (float) Math.sin(b.walkPhase) * 0.9f * b.walkAmp;
        float armL = -swing, armR = swing; // each arm swings opposite to the leg on its side
        if (cheering) {
            float w = (float) Math.sin((b.ticks + pt) * 0.9f) * 0.25f;
            armL = (float) Math.PI * 0.9f + w;
            armR = (float) Math.PI * 0.9f - w;
        } else if (b.popTicks < 40) {
            float t = b.popTicks + pt;
            armR = (float) Math.PI * 0.85f + (float) Math.sin(t * 0.9f) * 0.3f; // wave hello
        }
        float bounce = Math.abs((float) Math.sin(b.walkPhase * 2f)) * 0.03f * b.walkAmp;
        float breathe = (float) Math.sin((b.ticks + pt) * 0.15f) * 0.012f * (1f - b.walkAmp);
        float hop = b.hop(pt);
        boolean blink = ((b.ticks + (hash & 31)) % 90) < 4;

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        ps.pushPose();
        ps.translate(p.x - cam.x, p.y - cam.y + hop + bounce + breathe, p.z - cam.z);
        ps.mulPose(Axis.YP.rotationDegrees(180f - yaw));
        ps.scale(PX * scale, PX * scale, PX * scale);

        // Pass 1: everything on the plain white texture, tinted per part
        RenderType solid = RenderType.entityCutoutNoCull(white());
        VertexConsumer vc = buffers.getBuffer(solid);

        leg(ps, vc, light, pants, shoes, 2.2f, swing);
        leg(ps, vc, light, pants, shoes, -2.2f, -swing);
        arm(ps, vc, light, shirt, skin, 5.4f, armL);
        arm(ps, vc, light, shirt, skin, -5.4f, armR);

        box(ps, vc, light, shirt, -4f, 6f, -2.5f, 4f, 14f, 2.5f);          // body
        box(ps, vc, light, pants, -4.1f, 6f, -2.6f, 4.1f, 8f, 2.6f);       // shorts
        box(ps, vc, light, skin, -5f, 14f, -4.7f, 5f, 23.5f, 4.7f);        // head

        // hair
        box(ps, vc, light, hair, -5.3f, 22.2f, -5f, 5.3f, 24.4f, 5f);      // top
        box(ps, vc, light, hair, -5.3f, 15f, 3.6f, 5.3f, 24.4f, 5.3f);     // back
        box(ps, vc, light, hair, 4.9f, 17.5f, -3.8f, 5.4f, 24.4f, 5.3f);   // side
        box(ps, vc, light, hair, -5.4f, 17.5f, -3.8f, -4.9f, 24.4f, 5.3f); // side
        box(ps, vc, light, hair, -5.3f, 20.6f, -5.3f, -1.2f, 24.4f, -4.3f); // bangs L
        box(ps, vc, light, hair, 1.2f, 20.6f, -5.3f, 5.3f, 24.4f, -4.3f);   // bangs R
        box(ps, vc, light, hair, -1.2f, 21.8f, -5.3f, 1.2f, 24.4f, -4.3f);  // bangs middle
        box(ps, vc, light, hair, -0.5f, 24.4f, -0.5f, 0.5f, 26f, 0.5f);     // little tuft

        // face
        for (int side = -1; side <= 1; side += 2) {
            float cx = side * 2.2f;
            if (blink || b.hurtTicks > 0) {
                box(ps, vc, light, 0x2B2B3A, cx - 0.9f, 17.1f, -5.2f, cx + 0.9f, 17.6f, -4.7f);
            } else {
                box(ps, vc, light, 0x2B2B3A, cx - 0.9f, 16.8f, -5.2f, cx + 0.9f, 19.4f, -4.7f);
                box(ps, vc, light, 0xFFFFFF, cx - 0.6f, 18.5f, -5.35f, cx + 0.1f, 19.2f, -5.2f); // sparkle
            }
            float bx = side * 3.5f; // blush
            box(ps, vc, light, 0xF4A0A0, bx - 0.8f, 15.7f, -4.9f, bx + 0.8f, 16.6f, -4.7f);
        }
        if (cheering || b.hurtTicks > 0) {
            box(ps, vc, light, 0x5A1E24, -1.3f, 14.9f, -5.0f, 1.3f, 16.5f, -4.7f);   // open mouth
            box(ps, vc, light, 0xE8707A, -0.7f, 14.9f, -5.1f, 0.7f, 15.5f, -4.9f);   // tongue
        } else {
            box(ps, vc, light, 0x7A3B3B, -0.7f, 15.3f, -5.0f, 0.7f, 15.8f, -4.7f);  // smile
            box(ps, vc, light, 0x7A3B3B, -1.7f, 15.8f, -5.0f, -0.7f, 16.3f, -4.7f);
            box(ps, vc, light, 0x7A3B3B, 0.7f, 15.8f, -5.0f, 1.7f, 16.3f, -4.7f);
        }

        // frame for the profile picture badge
        if (hasAvatar) {
            box(ps, vc, light, 0xFFFFFF, -3.1f, 6.9f, -2.9f, 3.1f, 13.1f, -2.5f);
        }
        buffers.endBatch(solid);

        // Pass 2: profile picture on the chest badge
        if (hasAvatar) {
            RenderType rt = RenderType.entityCutoutNoCull(b.avatar);
            VertexConsumer av = buffers.getBuffer(rt);
            Quad.front(ps.last(), av, light, 0xFFFFFF, -2.8f, 7.2f, 2.8f, 12.8f, -3.0f);
            buffers.endBatch(rt);
        }
        ps.popPose();

        // Name tag: project the point above his head to the screen; drawLabel() paints it as GUI text.
        float rx = (float) (p.x - cam.x), ry = (float) (p.y - cam.y + 0.98 * scale + 0.2), rz = (float) (p.z - cam.z);
        Vector4f v4 = new Vector4f(rx, ry, rz, 1f);
        new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix()).transform(v4);
        if (v4.w > 0.05f) {
            float ndcX = v4.x / v4.w, ndcY = v4.y / v4.w;
            if (Math.abs(ndcX) < 1.3f && Math.abs(ndcY) < 1.3f) {
                b.labelX = (ndcX * 0.5f + 0.5f) * mc.getWindow().getGuiScaledWidth();
                b.labelY = (0.5f - ndcY * 0.5f) * mc.getWindow().getGuiScaledHeight();
                float dist = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
                b.labelScale = Mth.clamp(3.2f / Math.max(dist, 0.1f), 0.6f, 1.1f) * (Config.NAME_SCALE.get() / 100f);
                b.labelVisible = true;
            }
        }
        b.labelName = name;
        b.labelDetail = v == null ? BuddyModeLabel.of(LiveBuddy.STATE.mode()) : v.detail();
    }

    /** Paints the name tag; called every GUI frame (after the world was rendered). */
    public static void drawLabel(Buddy b, GuiGraphics g) {
        if (!b.labelVisible || !b.isActive() || !Config.SHOW_NAMETAG.get()) return;
        Font f = Minecraft.getInstance().font;
        String name = b.labelName, detail = b.labelDetail;
        int w1 = f.width(name), w2 = f.width(detail);
        int half = Math.max(w1, w2) / 2 + 4;
        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(b.labelX, b.labelY, 0);
        ps.scale(b.labelScale, b.labelScale, 1f);
        g.fill(-half, -24, half, -2, 0x88000000);
        g.drawString(f, name, -w1 / 2, -22, 0xFFFFFFFF, true);
        g.drawString(f, detail, -w2 / 2, -12, 0xFFCCCCCC, true);
        ps.popPose();
    }

    /** A plain box in model space. */
    private static void box(PoseStack ps, VertexConsumer vc, int light, int rgb,
                            float x0, float y0, float z0, float x1, float y1, float z1) {
        Quad.box(ps.last(), vc, light, rgb, x0, y0, z0, x1, y1, z1);
    }

    /** Leg with a shoe, swinging around the hip (x offset = side). */
    private static void leg(PoseStack ps, VertexConsumer vc, int light, int pants, int shoes, float x, float angle) {
        ps.pushPose();
        ps.translate(x, 6f, 0f);
        if (angle != 0) ps.mulPose(Axis.XP.rotation(angle));
        Quad.box(ps.last(), vc, light, pants, -1.75f, -4.4f, -1.75f, 1.75f, 0f, 1.75f);
        Quad.box(ps.last(), vc, light, shoes, -1.9f, -6f, -3.2f, 1.9f, -4.4f, 1.9f);
        ps.popPose();
    }

    /** Arm with a sleeve and a hand, swinging around the shoulder. */
    private static void arm(PoseStack ps, VertexConsumer vc, int light, int shirt, int skin, float x, float angle) {
        ps.pushPose();
        ps.translate(x, 13.3f, 0f);
        if (angle != 0) ps.mulPose(Axis.XP.rotation(angle));
        Quad.box(ps.last(), vc, light, shirt, -1.5f, -3f, -1.5f, 1.5f, 0f, 1.5f);
        Quad.box(ps.last(), vc, light, skin, -1.35f, -6f, -1.35f, 1.35f, -3f, 1.35f);
        ps.popPose();
    }

    /** Raw quad helpers. Model front is -Z. */
    private static final class Quad {
        static void box(PoseStack.Pose pose, VertexConsumer vc, int light, int rgb,
                        float x0, float y0, float z0, float x1, float y1, float z1) {
            int c = 0xFF000000 | rgb;
            q(pose, vc, light, c, 0, 0, -1, x1, y1, z0, x0, y1, z0, x0, y0, z0, x1, y0, z0);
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
