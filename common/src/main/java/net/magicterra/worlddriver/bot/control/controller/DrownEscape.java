package net.magicterra.worlddriver.bot.control.controller;

import static net.magicterra.worlddriver.config.Mod.LOG;

import java.util.EnumSet;
import java.util.Set;
import net.magicterra.worlddriver.bot.control.Navigator;
import net.magicterra.worlddriver.bot.control.ResetScope;
import net.magicterra.worlddriver.bot.control.TickCtx;
import net.magicterra.worlddriver.bot.control.act.Keys;
import net.magicterra.worlddriver.bot.world.WorldView;
import net.magicterra.worlddriver.config.ControlConfig;
import net.magicterra.worlddriver.config.GameConfig;
import net.magicterra.worlddriver.game.body.Body;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;

/**
 * Surfacing for air (navigatorDrowningEscape). A submerged climb-out deadlock can pin the bot under a bank lip until
 * its air runs out — Peaceful does not prevent drowning (live 2026-06-29: died at (-21,60,-42) while the climb-out
 * place spun 26 engage/bail cycles). Air below ~3 s while under water latches a surface-for-air override that outranks
 * every climb, dig and pillar: hold the swim-up jump, and if a solid lip caps the head (or a wall blocks the rise) swim
 * toward open surface. Released once air recovers or out of water; the interrupted climb resumes fresh.
 *
 * <p>The latch is read from the world, not only from the body's flags: the client's under-water and air flags survive a
 * teleport (and a corpse) un-ticked — a replay put the bot on DRY land with stale under-water and zero air, and the
 * latch froze the whole walk. It engages and holds only while the world has water at the feet or eyes and the bot is
 * alive.
 */
public final class DrownEscape implements Controller {

    private static final Set<Channel> CHANNELS = EnumSet.allOf(Channel.class);

    /** Ticks a picked heading is held, so the bot crosses cells instead of jittering between picks. */
    private static final int HEADING_HOLD_TICKS = 25;

    /** Whether the world has water where the bot is, this tick. */
    private boolean reallyInWater;

    /** Surface for air until the air recovers; set and cleared in {@link #sense}. */
    private boolean latch;

    /** Ticks left holding the current escape heading, and that heading in degrees. */
    private int turnTicks;

    private float heading;

    /**
     * Where the next heading probe starts, rotated each pick so a falsely open direction is not picked forever; kept
     * across goals for the same reason.
     */
    private int probe;

    @Override
    public String name() {
        return "drownEscape";
    }

    @Override
    public Set<Channel> channels() {
        return CHANNELS;
    }

    @Override
    public int priority() {
        return 1;
    }

    /** The wait lets go of every key, and a body in water sinks through it. */
    @Override
    public boolean runsWhileWaiting() {
        return true;
    }

    /** As long as the air takes to come back; the latch, not a count, ends it. */
    @Override
    public int maxTicks() {
        return Integer.MAX_VALUE;
    }

    @Override
    public void sense(Navigator nav, TickCtx cx, WorldView world) {
        if (!ControlConfig.navigatorDrowningEscape) {
            return;
        }
        LivingEntity p = cx.frame.player;
        BlockPos foot = cx.frame.foot;
        reallyInWater = p.getHealth() > 0 && (world.isWater(foot) || world.isWater(foot.above()));
        if (reallyInWater && p.isUnderWater() && p.getAirSupply() <= 60) {
            if (!latch && GameConfig.navigatorDebug) {
                LOG.info(
                        "[navigator] DROWNING-ESCAPE engaged: air={} foot={},{},{} → surface for air",
                        p.getAirSupply(),
                        foot.getX(),
                        foot.getY(),
                        foot.getZ());
            }
            latch = true;
        } else if (!reallyInWater || !p.isInWater() || p.getAirSupply() >= 240) {
            if (latch && GameConfig.navigatorDebug) {
                LOG.info("[navigator] DROWNING-ESCAPE released: air={} → resume", p.getAirSupply());
            }
            latch = false;
        }
    }

    @Override
    public String whyNot(Navigator nav, TickCtx cx, WorldView world) {
        if (!ControlConfig.navigatorDrowningEscape) {
            return "switched off";
        }
        if (!latch) {
            return "air is fine";
        }
        if (!reallyInWater || !cx.frame.player.isInWater()) {
            return "not in water";
        }
        return null;
    }

    @Override
    public boolean canContinue(Navigator nav, TickCtx cx, WorldView world) {
        return whyNot(nav, cx, world) == null;
    }

    @Override
    public boolean tick(Navigator nav, TickCtx cx, Body a, WorldView world) {
        LivingEntity p = cx.frame.player;
        final BlockPos foot = cx.frame.foot;
        nav.keys.jump(a, true);
        nav.blocks.breakHold(false);
        p.setSprinting(false);
        boolean riseBlocked = world.isSolid(foot.offset(0, 2, 0)) || p.horizontalCollision;
        if (riseBlocked) {
            // Swim toward open surface. A single fixed "reverse" heading dies in a POCKET (live
            // 2026-06-29 (-254,61,-219): capped head + the reverse heading also walled → the bot spun in
            // place a full minute and drowned at hp 5→0). Probe the 8 horizontal directions for one whose
            // column two cells out is water at head height with NO solid lid two above (a buoyant rise is
            // possible there); rotate the probe start each pick so a falsely-open direction can't be
            // re-picked forever.
            if (turnTicks <= 0) {
                turnTicks = HEADING_HOLD_TICKS;
                float pick = p.getYRot() + 180f; // fallback: straight back
                for (int i = 0; i < 8; i++) {
                    float cand = (probe + i) % 8 * 45f;
                    int dx = (int) Math.round(-Math.sin(Math.toRadians(cand)));
                    int dz = (int) Math.round(Math.cos(Math.toRadians(cand)));
                    BlockPos out = foot.offset(dx * 2, 0, dz * 2);
                    if (world.isWater(out.above()) && !world.isSolid(out.offset(0, 2, 0))) {
                        pick = cand;
                        probe = (probe + i + 1) % 8;
                        break;
                    }
                }
                heading = pick;
            }
            turnTicks--;
            p.setYRot(heading);
            p.yHeadRot = heading;
            p.yBodyRot = heading;
            p.setXRot(0f);
            Keys.forward(a, true);
        } else {
            Keys.forward(a, false);
        }
        return true;
    }

    @Override
    public void stop(String why) {
        turnTicks = 0;
    }

    @Override
    public void reset(ResetScope scope) {
        latch = false;
        turnTicks = 0;
    }
}
