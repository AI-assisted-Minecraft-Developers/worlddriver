package net.magicterra.worlddriver.bot.control.act;

import net.magicterra.worlddriver.bot.control.Navigator;
import net.magicterra.worlddriver.bot.world.WorldView;
import net.magicterra.worlddriver.game.body.Body;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * The end of a walk that would leave its body to coast over an edge. Ending the walk lets go of every key, so a body
 * that reaches its goal cell in the air and at a sprint lands past it with nobody to stop it.
 */
public final class Landing {

    /** Below this a push against the motion would only reverse it. */
    private static final double SLOW = 0.03;

    /** The deepest fall that does no damage. */
    private static final int SAFE_FALL = 3;

    /** What the air and ordinary ground leave of a body's horizontal speed each tick. */
    private static final double AIR_KEEPS = 0.91;

    private static final double GROUND_KEEPS = 0.546;

    private static final double HALF_WIDTH = 0.3;

    /**
     * The most ticks in a row a walk brakes. A sprint stops in well under this; a body something keeps pushing toward
     * the edge would otherwise hold the walk open for as long as the push lasts.
     */
    private static final int MAX_BRAKE_TICKS = 40;

    private Landing() {}

    /**
     * Whether the walk has to go on this tick to keep its body from an edge; the brakes are then on. Not at a via
     * point, which the body goes on past, and not past {@link #MAX_BRAKE_TICKS} in a row.
     */
    public static boolean brakes(Navigator nav, Body a, WorldView world) {
        LivingEntity p = a.entity();
        if (p == null || nav.passThrough || p.isInWater() || p.onClimbable() || !coastsOff(world, p)) {
            nav.brakeTicks = 0;
            return false;
        }
        if (nav.brakeTicks >= MAX_BRAKE_TICKS) {
            return false;
        }
        nav.brakeTicks++;
        Vec3 v = p.getDeltaMovement();
        p.setSprinting(false);
        a.commandToward(p.getX() - v.x * 100, p.getZ() - v.z * 100, 1f);
        Keys.sneak(a, p.onGround()); // in the air it would only weaken the push
        return true;
    }

    /** Whether the body, let go now, comes down or slides to where it falls further than it can without damage. */
    private static boolean coastsOff(WorldView world, LivingEntity p) {
        Vec3 v = p.getDeltaMovement();
        if (v.horizontalDistance() < SLOW) {
            return false;
        }
        Vec3 at = p.position();
        while (!p.onGround() && !floorWithin(world, at, 0)) {
            at = at.add(v);
            v = new Vec3(v.x * AIR_KEEPS, (v.y - 0.08) * 0.98, v.z * AIR_KEEPS);
            if (p.getY() - at.y > SAFE_FALL + 1) {
                return true;
            }
        }
        double slide = 1 / (1 - GROUND_KEEPS);
        return !floorWithin(world, at.add(v.x * slide, 0, v.z * slide), SAFE_FALL);
    }

    /** Whether something holds a body at {@code at}, or catches it at most {@code depth} blocks further down. */
    private static boolean floorWithin(WorldView world, Vec3 at, int depth) {
        int top = Mth.floor(at.y - 0.01);
        for (int y = top; y >= top - depth; y--) {
            for (int corner = 0; corner < 4; corner++) {
                double x = at.x + (corner % 2 == 0 ? -HALF_WIDTH : HALF_WIDTH);
                double z = at.z + (corner < 2 ? -HALF_WIDTH : HALF_WIDTH);
                BlockPos cell = BlockPos.containing(x, y, z);
                if (world.isSolid(cell) || world.isWater(cell)) {
                    return true;
                }
            }
        }
        return false;
    }
}
