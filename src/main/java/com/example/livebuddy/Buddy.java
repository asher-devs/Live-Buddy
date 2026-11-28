package com.example.livebuddy;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The companion. Purely client-side: not an Entity, just a position we move and draw. */
public final class Buddy {
    Vec3 pos = Vec3.ZERO, prevPos = Vec3.ZERO;
    float yaw, prevYaw, walkPhase, walkAmp;
    int popTicks = 100;
    int ticks;
    boolean active;
    BuddyState.Viewer shown;
    ResourceLocation avatar;

    private Level lastLevel;
    private String key = "";

    public boolean isActive() {
        return active;
    }

    public void reset() {
        active = false;
        lastLevel = null;
    }

    public AABB getBox() {
        return new AABB(pos.x - 0.4, pos.y, pos.z - 0.4, pos.x + 0.4, pos.y + 1.2, pos.z + 0.4);
    }

    public Vec3 lerpPos(float pt) {
        return prevPos.lerp(pos, pt);
    }

    public float popScale(float pt) {
        float t = Mth.clamp((popTicks + pt) / 10f, 0f, 1f);
        float c1 = 1.70158f, c3 = c1 + 1f;
        return 1f + c3 * (float) Math.pow(t - 1f, 3) + c1 * (float) Math.pow(t - 1f, 2);
    }

    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        ClientLevel lvl = mc.level;
        if (p == null || lvl == null) {
            active = false;
            return;
        }
        ticks++;

        // Who should we be showing?
        BuddyState.Viewer v = LiveBuddy.STATE.current();
        BuddyMode mode = LiveBuddy.STATE.mode();
        String newKey = mode.name() + ":" + (v == null ? "none" : v.id());
        if (!newKey.equals(key)) {
            key = newKey;
            popTicks = 0;
            avatar = null;
        }
        shown = v;
        // refreshed every tick so the cache knows this picture is in use (and reloads it if it was evicted)
        avatar = v == null ? null : AvatarCache.get(v.avatarUrl());
        if (popTicks < 100) popTicks++;

        // Movement
        Vec3 pp = p.position();
        if (!active || lastLevel != lvl || pos.distanceToSqr(pp) > 256) {
            Vec3 right = rightOf(p.getYRot());
            pos = pp.add(right.scale(1.2));
            prevPos = pos;
            yaw = prevYaw = p.getYRot();
            popTicks = 0;
            active = true;
            lastLevel = lvl;
        }
        prevPos = pos;
        prevYaw = yaw;

        double dx = pp.x - pos.x, dz = pp.z - pos.z;
        double dist = Math.sqrt(dx * dx + dz * dz);
        double stop = Config.FOLLOW_DISTANCE.get();
        double step = 0;
        double nx = pos.x, nz = pos.z;
        if (dist > stop + 0.2) {
            step = Math.min(Math.min((dist - stop) * 0.2 + 0.05, dist - stop), 0.5);
            nx += dx / dist * step;
            nz += dz / dist * step;
        }
        if (dist > 0.01) {
            float target = (float) (Math.atan2(-dx, dz) * 180.0 / Math.PI);
            yaw += Mth.wrapDegrees(target - yaw) * 0.3f;
        }
        double gy = groundY(lvl, nx, nz, pp.y);
        double ny = Mth.lerp(0.4, pos.y, gy);
        pos = new Vec3(nx, ny, nz);

        walkAmp = Mth.lerp(0.4f, walkAmp, (float) Math.min(1.0, step * 6));
        walkPhase += (float) step * 4.0f;
    }

    private static Vec3 rightOf(float yawDeg) {
        double r = Math.toRadians(yawDeg);
        return new Vec3(-Math.cos(r), 0, -Math.sin(r));
    }

    private static double groundY(Level lvl, double x, double z, double aroundY) {
        int bx = Mth.floor(x), bz = Mth.floor(z);
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (int y = Mth.floor(aroundY) + 1; y >= Mth.floor(aroundY) - 6; y--) {
            mp.set(bx, y, bz);
            BlockState st = lvl.getBlockState(mp);
            VoxelShape s = st.getCollisionShape(lvl, mp);
            if (!s.isEmpty()) return y + s.max(Direction.Axis.Y);
        }
        return aroundY;
    }
}
