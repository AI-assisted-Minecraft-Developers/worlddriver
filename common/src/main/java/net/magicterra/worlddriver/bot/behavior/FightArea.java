package net.magicterra.worlddriver.bot.behavior;

import static net.magicterra.worlddriver.config.Mod.LOG;

import com.google.common.primitives.Doubles;
import java.util.HashMap;
import java.util.Map;
import net.magicterra.worlddriver.bot.rules.Goal;
import net.magicterra.worlddriver.config.BehaviorConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Where a fight may go: within {@code radius} blocks of a point, a column or an entity followed as it moves. Inside it
 * the bot fights as usual; a mob outside is left alone unless it is in reach, and a bot outside walks back before it
 * picks another fight. {@link #update} once per tick, before anything else is asked.
 */
public final class FightArea {

    /** How far past the radius a fight already begun may drift, so a mob on the edge is not dropped every tick. */
    private static final double SLACK = 2.0;

    /** The fight comes back to within this of the anchor. */
    private static final double HOME = 3.0;

    /** A mob whose way round led out of the area is left alone this many ticks. */
    private static final int GIVEN_UP_TICKS = 200;

    /** Ticks between two searches for an anchor entity that is not there. */
    private static final int LOOK_EVERY = 20;

    private final String entity; // the anchor entity's selector, or null for a fixed anchor

    private final boolean column; // measured horizontally only

    private final double radius;

    private final Vec3 fixed; // the fixed anchor, or null for an entity

    private Vec3 centre; // null while the anchor is not in this dimension

    private Vec3 centreAtStart; // centre when the fight with the present target began

    private ResourceKey<Level> dimension; // where the anchor is

    private int anchorId = -1;

    private int sinceLook = LOOK_EVERY;

    private boolean saidMissing; // logged that the anchor entity was not found

    private boolean killedOne; // here, as the process is replaced when a dodge interrupts the fight

    private final Map<Integer, Long> givenUp = new HashMap<>();

    private FightArea(String entity, Vec3 fixed, boolean column, double radius) {
        this.entity = entity;
        this.fixed = fixed;
        this.column = column;
        this.radius = radius;
    }

    /** The area around the entity {@code selector} names. */
    public static FightArea around(String selector, double radius) {
        return new FightArea(selector, null, false, radius);
    }

    /** The area around a cell. */
    public static FightArea at(int x, int y, int z, double radius) {
        return new FightArea(null, Vec3.atBottomCenterOf(new BlockPos(x, y, z)), false, radius);
    }

    /** The area around a column, at any height. */
    public static FightArea column(int x, int z, double radius) {
        return new FightArea(null, Vec3.atBottomCenterOf(new BlockPos(x, 0, z)), true, radius);
    }

    /**
     * The area a setting writes: {@code x,y,z} in the Overworld, {@code x,y,z,dimension}, or an entity's selector. Null
     * for a position that cannot be read; no selector has a comma, and none has a space, which is a position written
     * without its commas. The cell's middle, as an order's leash point.
     */
    public static FightArea parse(String anchor, double radius) {
        if (anchor.indexOf(',') < 0) {
            String selector = anchor.trim();
            return selector.chars().anyMatch(Character::isWhitespace) ? null : around(selector, radius);
        }
        String[] parts = anchor.split(",", -1);
        if (parts.length < 3 || parts.length > 4) {
            return null;
        }
        Double x = Doubles.tryParse(parts[0].trim());
        Double y = Doubles.tryParse(parts[1].trim());
        Double z = Doubles.tryParse(parts[2].trim());
        ResourceLocation in = ResourceLocation.tryParse(parts.length == 4 ? parts[3].trim() : "overworld");
        // An empty name parses as a location with an empty path.
        if (x == null || y == null || z == null || in == null || in.getPath().isEmpty()) {
            return null;
        }
        FightArea area = new FightArea(null, Vec3.atBottomCenterOf(BlockPos.containing(x, y, z)), false, radius);
        area.dimension = ResourceKey.create(Registries.DIMENSION, in);
        return area;
    }

    /** Follows the anchor entity. One that is gone leaves the area where it was last seen until another is found. */
    public void update(LivingEntity self) {
        Level level = self.level();
        if (entity == null) {
            // A position that names no dimension, an order's, is in the one the order was given in.
            dimension = dimension == null ? level.dimension() : dimension;
            centre = level.dimension().equals(dimension) ? fixed : null;
            return;
        }
        if (!level.dimension().equals(dimension)) {
            dimension = level.dimension();
            centre = null;
            anchorId = -1;
            sinceLook = LOOK_EVERY;
        }
        Entity anchor = anchorId < 0 ? null : level.getEntity(anchorId);
        if ((anchor == null || !anchor.isAlive()) && ++sinceLook >= LOOK_EVERY) {
            sinceLook = 0;
            anchor = EntityFind.nearest(level, self, entity);
            anchorId = anchor == null ? -1 : anchor.getId();
            if (anchor == null && !saidMissing) {
                saidMissing = true;
                LOG.warn("[combat] no entity matches the anchor '{}'", entity);
            }
        }
        if (anchor != null && anchor.isAlive()) {
            centre = anchor.position();
        }
    }

    /** Whether the anchor has been found. */
    public boolean known() {
        return centre != null;
    }

    /** Whether {@code self} may fight {@code foe}; {@code held} when it already does. */
    public boolean allows(LivingEntity self, Entity foe, boolean held) {
        if (self.distanceTo(foe) <= BehaviorConfig.combatReach + 0.4) {
            return true;
        }
        double slack = held ? SLACK : 0.0;
        return holds(self, slack) && holds(foe, slack) && !isGivenUp(foe);
    }

    /** The fight killed its target. */
    public void killed() {
        killedOne = true;
    }

    /** Whether the fight has killed anything. */
    public boolean killedOne() {
        return killedOne;
    }

    /** The fight takes up a new target. */
    public void begin() {
        centreAtStart = centre;
    }

    /**
     * {@code self} was walking to {@code foe} when {@link #allows} no longer held. If {@code foe} is in the area and
     * the bot left where the area was when it set out, the way there leads out and would again. If only the anchor
     * moved on, the bot has fallen behind and may fight {@code foe} once it has caught up.
     */
    public void leftOnTheWay(LivingEntity self, Entity foe) {
        if (holds(foe, SLACK) && distance(self, centreAtStart) > radius) {
            long now = foe.level().getGameTime();
            // A mob killed or gone is never asked about again, so its entry goes when another is added.
            givenUp.values().removeIf(since -> Math.abs(now - since) >= GIVEN_UP_TICKS);
            givenUp.put(foe.getId(), now);
        }
    }

    /** Whether {@code e} is in the area. */
    public boolean holds(Entity e) {
        return holds(e, 0.0);
    }

    private boolean holds(Entity e, double slack) {
        return distance(e) <= radius + slack;
    }

    /** How far {@code e} is from the anchor; infinite while that is not known. */
    public double distance(Entity e) {
        return distance(e, centre);
    }

    private double distance(Entity e, Vec3 from) {
        if (from == null) {
            return Double.POSITIVE_INFINITY;
        }
        Vec3 d = e.position().subtract(from);
        return column ? d.horizontalDistance() : d.length();
    }

    /** Where the fight comes back to, or null while the anchor is not known. */
    public Goal home() {
        if (centre == null) {
            return null;
        }
        BlockPos at = BlockPos.containing(centre);
        // The goal counts whole cells, so a body at its edge may stand a cell's diagonal further out.
        int near = (int) Math.max(1.0, Math.min(HOME, radius - 1.5));
        return column ? new Goal.XZ(at.getX(), at.getZ(), near) : new Goal.Near(at, near);
    }

    private boolean isGivenUp(Entity foe) {
        Long since = givenUp.get(foe.getId());
        if (since == null) {
            return false;
        }
        if (Math.abs(foe.level().getGameTime() - since) < GIVEN_UP_TICKS) {
            return true;
        }
        givenUp.remove(foe.getId());
        return false;
    }
}
