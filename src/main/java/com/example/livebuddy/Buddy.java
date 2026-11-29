package com.example.livebuddy;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The companion. Purely client-side: not an Entity, just a position we simulate and draw. */
public final class Buddy {
    // collision box (smaller than the visual model so it fits through gaps)
    private static final double W = 0.5, H = 1.05;
    private static final int[] DURATION = {20, 30, 50, 80, 120};
    private static final float[] HOP = {0.15f, 0.25f, 0.35f, 0.5f, 0.6f};

    Vec3 pos = Vec3.ZERO, prevPos = Vec3.ZERO;
    float yaw, prevYaw, walkPhase, walkAmp;
    int popTicks = 100;
    int ticks;
    boolean active;
    BuddyState.Viewer shown;
    ResourceLocation avatar;

    // screen-space name tag, filled in by the renderer every frame
    boolean labelVisible;
    float labelX, labelY, labelScale = 1f;
    String labelName = "", labelDetail = "";

    // gift / follow reaction
    int reactTicks, reactTotal, reactTier;

    // punched away
    int hurtTicks;
    private double kbX, kbZ;
    private int rotateTicks;

    private double vy;
    private boolean onGround;
    private int stuck;
    private long seenGift, seenFollow;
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
        return new AABB(pos.x - 0.35, pos.y, pos.z - 0.35, pos.x + 0.35, pos.y + 1.0, pos.z + 0.35);
    }

    public Vec3 lerpPos(float pt) {
        return prevPos.lerp(pos, pt);
    }

    public float popScale(float pt) {
        float t = Mth.clamp((popTicks + pt) / 10f, 0f, 1f);
        float c1 = 1.70158f, c3 = c1 + 1f;
        return 1f + c3 * (float) Math.pow(t - 1f, 3) + c1 * (float) Math.pow(t - 1f, 2);
    }

    /** Visual-only vertical hop while celebrating. */
    public float hop(float pt) {
        if (reactTicks <= 0) return 0f;
        float t = reactTotal - reactTicks + pt;
        float fade = Mth.clamp((reactTicks - pt) / 8f, 0f, 1f);
        return Math.abs((float) Math.sin(t * 0.45f)) * HOP[reactTier] * fade;
    }

    /** Visual-only spin (whole turns, eased) for bigger gifts. */
    public float spinDeg(float pt) {
        if (reactTicks <= 0 || reactTier < 2) return 0f;
        int turns = reactTier >= 4 ? 3 : reactTier >= 3 ? 2 : 1;
        float p = Mth.clamp((reactTotal - reactTicks + pt) / reactTotal, 0f, 1f);
        float s = p * p * (3f - 2f * p);
        return 360f * turns * s;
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

        // Auto-rotate between follower / gifter / top gifter
        if (Config.AUTO_ROTATE.get()) {
            if (++rotateTicks >= Config.ROTATE_SECONDS.get() * 20) {
                rotateTicks = 0;
                LiveBuddy.STATE.rotateToNext();
            }
        } else {
            rotateTicks = 0;
        }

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

        if (!active || lastLevel != lvl) {
            teleportNear(lvl, p, false);
            popTicks = 0;
            reactTicks = 0;
            seenGift = LiveBuddy.STATE.giftSeq();
            seenFollow = LiveBuddy.STATE.followSeq();
            active = true;
            lastLevel = lvl;
        }
        prevPos = pos;
        prevYaw = yaw;

        // Reactions to new gifts / follows (any mode)
        boolean reactions = Config.REACTIONS.get();
        long gs = LiveBuddy.STATE.giftSeq();
        if (gs != seenGift) {
            seenGift = gs;
            if (reactions) startReaction(tierFor(LiveBuddy.STATE.lastGiftCoins()));
        }
        long fs = LiveBuddy.STATE.followSeq();
        if (fs != seenFollow) {
            seenFollow = fs;
            if (reactions && reactTicks <= 0) startReaction(0);
        }
        if (!reactions) reactTicks = 0;
        if (hurtTicks > 0) hurtTicks--;
        if (Config.GOAL_ENABLED.get() && LiveBuddy.STATE.checkGoal()) {
            GoalHud.celebrate();
            if (reactions) startReaction(4);
        }
        tickReaction(lvl);

        moveAndCollide(lvl, p);
    }

    /** Knock the buddy away from the player (look = the player's view direction). */
    public void punch(Vec3 look) {
        double len = Math.hypot(look.x, look.z);
        double hx = len < 1e-4 ? 0 : look.x / len;
        double hz = len < 1e-4 ? 1 : look.z / len;
        kbX = hx * 0.9;
        kbZ = hz * 0.9;
        vy = 0.45;
        onGround = false;
        stuck = 0;
        hurtTicks = 20;
        Minecraft mc = Minecraft.getInstance();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0f));
        if (mc.level != null) {
            RandomSource r = mc.level.random;
            for (int i = 0; i < 10; i++) {
                mc.level.addParticle(ParticleTypes.CRIT, pos.x, pos.y + 0.7, pos.z,
                        (r.nextDouble() - 0.5) * 0.6, r.nextDouble() * 0.5, (r.nextDouble() - 0.5) * 0.6);
            }
        }
    }

    // ------------------------------------------------------------------ movement

    private void moveAndCollide(ClientLevel lvl, LocalPlayer p) {
        Vec3 pp = p.position();
        double dx = pp.x - pos.x, dz = pp.z - pos.z;
        double dist = Math.sqrt(dx * dx + dz * dz);
        double stop = Config.FOLLOW_DISTANCE.get();

        double mx = 0, mz = 0;
        if (dist > stop + 0.2) {
            double step = Math.min(Math.min((dist - stop) * 0.2 + 0.05, dist - stop), 0.5);
            mx = dx / dist * step;
            mz = dz / dist * step;
        }
        if (dist > 0.01) {
            float target = (float) (Math.atan2(-dx, dz) * 180.0 / Math.PI);
            yaw += Mth.wrapDegrees(target - yaw) * 0.3f;
        }

        // being punched: knockback overrides the normal walking toward the player
        double kb = Math.hypot(kbX, kbZ);
        if (kb > 0.03) {
            mx = kbX;
            mz = kbZ;
        } else {
            kbX = kbZ = 0;
            kb = 0;
        }

        boolean inWater = lvl.getFluidState(BlockPos.containing(pos.x, pos.y + 0.2, pos.z)).is(FluidTags.WATER);
        double startX = pos.x, startZ = pos.z;

        // gravity (or float when in water)
        if (inWater) {
            vy = 0.08;
        } else {
            vy = (vy - 0.08) * 0.98;
        }

        // horizontal, one axis at a time so it slides along walls
        if (inWater) {
            mx *= 0.6;
            mz *= 0.6;
        }
        moveHoriz(lvl, mx, 0);
        moveHoriz(lvl, 0, mz);
        if (kb > 0) {
            double f = onGround ? 0.8 : 0.97;
            kbX *= f;
            kbZ *= f;
        }

        // vertical
        if (vy != 0) {
            Vec3 np = pos.add(0, vy, 0);
            if (free(lvl, np)) {
                pos = np;
                onGround = false;
            } else {
                double lo = 0, hi = vy;
                for (int i = 0; i < 8; i++) {
                    double mid = (lo + hi) / 2;
                    if (free(lvl, pos.add(0, mid, 0))) lo = mid;
                    else hi = mid;
                }
                pos = pos.add(0, lo, 0);
                onGround = vy < 0;
                vy = 0;
            }
        }

        double moved = Math.hypot(pos.x - startX, pos.z - startZ);
        walkAmp = Mth.lerp(0.4f, walkAmp, (float) Math.min(1.0, moved * 6));
        walkPhase += (float) moved * 4.0f;

        // Stuck / lost / buried -> pop back next to the player
        boolean far = dist > stop + 1.5 || (p.onGround() && Math.abs(pp.y - pos.y) > 3);
        if (kb == 0 && far && moved < 0.02) stuck++;
        else stuck = 0;
        // only count horizontal distance (or a huge drop while you stand on the ground), otherwise he
        // would keep teleporting into the air while you fly or build very high
        boolean lost = dist > 16 || (p.onGround() && Math.abs(pp.y - pos.y) > 24);
        if (stuck > 50 || lost || !free(lvl, pos)) {
            teleportNear(lvl, p, true);
            popTicks = 0;
        }
    }

    private void moveHoriz(ClientLevel lvl, double dx, double dz) {
        if (dx == 0 && dz == 0) return;
        Vec3 np = pos.add(dx, 0, dz);
        if (free(lvl, np)) {
            pos = np;
            return;
        }
        // small steps (stairs, slabs): walk up to 0.6 blocks
        for (int i = 1; i <= 6; i++) {
            Vec3 up = new Vec3(np.x, pos.y + i * 0.1, np.z);
            if (free(lvl, up)) {
                pos = up;
                return;
            }
        }
        // full block: jump if there is room above
        if (onGround && free(lvl, new Vec3(np.x, pos.y + 1.1, np.z)) && free(lvl, pos.add(0, 1.1, 0))) {
            vy = 0.42;
        }
    }

    private static AABB boxAt(Vec3 at) {
        return new AABB(at.x - W / 2, at.y, at.z - W / 2, at.x + W / 2, at.y + H, at.z + W / 2);
    }

    private static boolean free(Level lvl, Vec3 at) {
        return lvl.noCollision(boxAt(at));
    }

    private void teleportNear(ClientLevel lvl, LocalPlayer p, boolean poof) {
        if (poof) puff(lvl, pos);
        Vec3 pp = p.position();
        Vec3 spot = pp.add(rightOf(p.getYRot()).scale(1.2));
        if (!free(lvl, spot)) spot = pp;
        pos = spot;
        prevPos = spot;
        kbX = kbZ = 0;
        vy = 0;
        onGround = false;
        stuck = 0;
        yaw = prevYaw = p.getYRot();
        if (poof) puff(lvl, pos);
    }

    private static void puff(ClientLevel lvl, Vec3 at) {
        RandomSource r = lvl.random;
        for (int i = 0; i < 8; i++) {
            lvl.addParticle(ParticleTypes.POOF, at.x, at.y + 0.5, at.z,
                    (r.nextDouble() - 0.5) * 0.2, r.nextDouble() * 0.15, (r.nextDouble() - 0.5) * 0.2);
        }
    }

    private static Vec3 rightOf(float yawDeg) {
        double r = Math.toRadians(yawDeg);
        return new Vec3(-Math.cos(r), 0, -Math.sin(r));
    }

    // ------------------------------------------------------------------ reactions

    private static int tierFor(long coins) {
        if (coins < 10) return 1;
        if (coins < 100) return 2;
        if (coins < 1000) return 3;
        return 4;
    }

    private void startReaction(int tier) {
        if (reactTicks > 0 && tier < reactTier) return; // don't cut off a bigger celebration
        reactTier = tier;
        reactTotal = reactTicks = DURATION[tier];
        Minecraft mc = Minecraft.getInstance();
        if (tier >= 3) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1.0f));
        } else if (tier >= 2) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.0f));
        }
    }

    private void tickReaction(ClientLevel lvl) {
        if (reactTicks <= 0) return;
        reactTicks--;
        int t = reactTotal - reactTicks;
        RandomSource r = lvl.random;
        double cx = pos.x, cy = pos.y + 1.2, cz = pos.z;

        int bursts = switch (reactTier) {
            case 0, 1 -> 0;
            case 2 -> 1;
            case 3 -> 2;
            default -> 4;
        };
        for (int i = 0; i < bursts; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            double sp = 0.1 + r.nextDouble() * 0.25;
            lvl.addParticle(ParticleTypes.FIREWORK, cx, cy + r.nextDouble() * 0.4, cz,
                    Math.cos(a) * sp, 0.05 + r.nextDouble() * 0.2, Math.sin(a) * sp);
        }
        if (t % (reactTier >= 3 ? 3 : 5) == 0) {
            lvl.addParticle(ParticleTypes.HEART, cx + (r.nextDouble() - 0.5) * 0.8, cy + 0.5,
                    cz + (r.nextDouble() - 0.5) * 0.8, 0, 0.05, 0);
        }
        if (reactTier >= 1 && t % 6 == 0) {
            lvl.addParticle(ParticleTypes.HAPPY_VILLAGER, cx + (r.nextDouble() - 0.5) * 0.8, cy,
                    cz + (r.nextDouble() - 0.5) * 0.8, 0, 0, 0);
        }
        if (reactTier >= 3 && t % 8 == 0) {
            for (int i = 0; i < 10; i++) {
                lvl.addParticle(ParticleTypes.TOTEM_OF_UNDYING, cx, cy, cz,
                        (r.nextDouble() - 0.5) * 0.6, r.nextDouble() * 0.5, (r.nextDouble() - 0.5) * 0.6);
            }
        }
    }
}
