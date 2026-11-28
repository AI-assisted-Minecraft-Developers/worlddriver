package net.magicterra.worlddriver.bot.world;

import static net.magicterra.worlddriver.game.body.BotUtil.HAZARD_BLOCKS;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.magicterra.worlddriver.config.WorldConfig;
import net.magicterra.worlddriver.game.body.Locomotion;
import net.magicterra.worlddriver.game.observe.BuildBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

/**
 * Reads a player's live {@link Level} for the pathfinder: passability, solidity, fluids, climbables, hazards and
 * break-cost. Extracted from BotApiImpl. The cell predicates are {@link StateWorldView}'s, shared with the server views
 * so the wd.* suite plans on the rules the shipped client plans on ({@code wd.clientWorldViewParity}); this view
 * supplies the cached state. The level and the player come from whoever builds it — the client wiring hands in the
 * client's own, a server player bot its own server level and player — so the view names no client class, and must not
 * load one.
 */
public final class PlayerWorldView implements StateWorldView {

    /**
     * Chebyshev radius around the search origin in which water-escape breaks are allowed. WHY this exists: the
     * swim-escape break moves let A* mine through ANY bank, which — applied to every water cell of an open ocean —
     * explodes the branching factor (observed: 16k+ nodes, search never completes, bot drowns waiting for a path). The
     * escape use-case is purely LOCAL ("I'm stuck HERE, dig out HERE"), so confining break candidates to a small bubble
     * around the stuck bot keeps the search tractable while still digging out of a pit / high bank. Beyond it, water
     * pathing uses only swim/walk/normal moves.
     */
    private static final int ESCAPE_RADIUS = 6;

    /** Cardinal offsets for {@link #risesFromWater}'s open-face probe. */
    private static final int[][] ESCAPE_FACE_OFFSETS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    // Cells checked for lava/fire around a candidate stand position: the 4
    // horizontal neighbours at foot, head, and foot-below levels. Diagonals
    // and the cell itself are skipped — the cell + the block directly below
    // are already hard-rejected by isHazard/canStandAt, and 12 face reads
    // keep the per-node cost cheap.
    private static final int[][] DANGER_OFFSETS = {
        {1, 0, 0},
        {-1, 0, 0},
        {0, 0, 1},
        {0, 0, -1}, // foot ring
        {1, 1, 0},
        {-1, 1, 0},
        {0, 1, 1},
        {0, 1, -1}, // head ring
        {1, -1, 0},
        {-1, -1, 0},
        {0, -1, 1},
        {0, -1, -1}, // below-feet ring
        // Diagonals + straight-up: a swim route hugging a lava shore kept its
        // nodes legal (canStandAt rejects lava-in-head) yet the 0.6-wide player
        // drifted into the DIAGONALLY adjacent lava cell mid-stroke — live ×3
        // (round31: enteredLava at (-689,63,566) and (-804/-805,63,478), fire
        // res masked what would kill a naked bot). Charging the diagonal and
        // overhead cells makes A* keep a 1-cell margin whenever any detour
        // exists; a true single-file lava channel still prices in, not out.
        {0, 1, 0},
        {1, 0, 1},
        {1, 0, -1},
        {-1, 0, 1},
        {-1, 0, -1}, // foot diagonals
        {1, 1, 1},
        {1, 1, -1},
        {-1, 1, 1},
        {-1, 1, -1}, // head diagonals
    };

    // The 4 cardinal horizontal neighbours, for the cliff-edge probe below.
    private static final int[][] HORIZONTAL_4 = {
        {1, 0}, {-1, 0}, {0, 1}, {0, -1},
    };

    // How far out openSkyNearby looks: every cell of a tunnel through a wall up to eight thick is that close to
    // daylight.
    private static final int OPEN_SKY_REACH = 4;

    private static final long STUCK_AVOID_MS = 15_000; // entries decay after 15s

    private static final double STUCK_AVOID_PENALTY = 600; // soft, finite — a sole route is still taken

    private static final double STUCK_AVOID_RADIUS = 2.5; // blocks; smooth bump around the failed node

    private static final int STUCK_AVOID_MAX_STRENGTH = 6; // cap: max bump = 6×600 = 3600 (overcomes a detour delta)

    /**
     * Read afresh on every call: either may be null (title screen, a world being torn down) and both change across a
     * dimension hop or a reconnect.
     */
    private final Supplier<? extends Level> level;

    private final Supplier<? extends Player> player;

    // Player-global dig modifiers (Haste / Mining Fatigue, the Efficiency holder), taken once
    // per search like bucketFallReady/mobXyz so pricing does not re-read them per candidate.
    private volatile CellRules.DigSnapshot dig = CellRules.DigSnapshot.BARE;

    /** Set per search by PathFinder: a DIVE search keeps submerged cells as nodes. */
    private volatile boolean diveSearch;

    /**
     * The bot's WorldModel, injected by the client wiring so dangerCost can query the per-tick HazardField; null until
     * wired (headless / unit tests).
     */
    private WorldModel worldModel;

    private java.util.function.IntSupplier chunkRadius; // the client's effective view distance, see setChunkRadius

    /** How many inventory slots the executor reaches for a block to place; see {@link #setPlaceReach}. */
    private int placeReach = Inventory.getSelectionSize();

    /**
     * HazardField snapshotted at the start of each search (beginSearch) so dangerCost queries are consistent across the
     * whole A* run and don't race the per-tick WorldModel update.
     */
    private HazardField hazardSnapshot;

    /**
     * Flee-context, snapshotted at beginSearch: when true (a RunAwayProcess is driving this search) water/ledge danger
     * is boosted so the flee won't dive into water or off a cliff. Consistent for the whole A* run.
     */
    private volatile boolean fleeSearch;

    private final MoveSignals signals = new MoveSignals();

    /**
     * Survivable fall depth (blocks) for the controlled entity's CURRENT health, snapshotted per search. The ledge
     * penalty fires only for drops DEEPER than this (a genuinely lethal lip) — a healthy bot descends hillsides freely;
     * a fragile one avoids dangerous drops. Default a full-HP value until snapshotted.
     */
    private volatile int ledgeSafeDepth = 22;

    // ── Per-search blockstate cache ──────────────────────────────────────────
    // Node expansion is the hot path: each candidate move re-reads the SAME cells
    // (foot, head, the cell below, cardinal neighbours) and adjacent nodes overlap
    // heavily, so a single expansion did ~100-200 getBlockState calls — each a
    // chunk+section+palette lookup. Memoising per search collapses the duplicates
    // (measured nodes/sec rises several-fold in dense terrain, where the search
    // budget — not optimality — was the binding constraint on the backtrack).
    //
    // Correctness rests on the A* static-world assumption: the world doesn't change
    // mid-search. The cache is therefore CLEARED each {@link #beginSearch} and is
    // only LIVE while a search slice is expanding ({@code cacheActive}, toggled by
    // PathFinder.Search.advance). The Navigator's per-tick reads run with the cache
    // INACTIVE so they always see the live world as the bot/blocks move.
    // Long2Object (primitive long keys) — NOT HashMap<Long,…>: a search touches tens
    // of thousands of distinct cells, so autoboxing every key into a Long on each
    // get/put would allocate (and GC-churn) right on the render thread, eating the
    // very getBlockState saving the cache exists to buy. fastutil hashes the long
    // directly.
    private final Long2ObjectMap<BlockState> stateCache = new Long2ObjectOpenHashMap<>();

    // The client-side surface of each column the underground penalty has read, kept and cleared with stateCache. The
    // penalty and its open-sky check walk the column above a node and the columns four out on each side, a few hundred
    // reads per deep node, and neighbouring nodes ask for the same columns again and again.
    private final Long2IntMap surfaceCache = new Long2IntOpenHashMap();

    private boolean cacheActive = false;

    /**
     * Search origin (the bot's block pos when this findPath began), snapshotted in {@link #beginSearch}. Water-escape
     * breaks are only priced finite within {@link #ESCAPE_RADIUS} of it — see {@link #escapeBreakCost}.
     */
    private volatile BlockPos escapeOrigin = null;

    /**
     * How far under the surface the search's destination lies, snapshotted in {@link #beginSearch(BlockPos)}; -1 with
     * no destination. Depth down to it, at or above {@link #goalY}, is not charged by {@link #undergroundPenalty}: see
     * {@link WorldConfig#deepDarkSparesGoalDepth}.
     */
    private volatile int goalDepth = -1;

    /** The height of the search's destination, snapshotted with {@link #goalDepth}. */
    private volatile int goalY;

    /**
     * With both the search's start and its destination underground, the lower of their two heights; a foot at or above
     * it is not charged by {@link #undergroundPenalty}. {@link Integer#MAX_VALUE} otherwise. See
     * {@link WorldConfig#deepDarkSparesUndergroundTrip}.
     */
    private volatile int undergroundFloorY = Integer.MAX_VALUE;

    // Water-bucket (MLG) fall availability, snapshotted once per search:
    // Move.ALL enumerates ~68 candidate fall heights per node, so re-scanning
    // the hotbar for a water bucket in every WaterBucketFall.valid would be
    // wasteful. Refreshed every repath (the bucket may have been used/refilled).
    private volatile boolean bucketFallReady = false;

    // Navigator failure blacklist (Baritone-style): nodes where the Navigator couldn't
    // execute a move, mapped to their expiry time (ms). penalizeStuckNode adds an
    // entry; beginSearch prunes expired ones and snapshots the rest into
    // stuckAvoidXyz so dangerCost stays consistent across a sliced search.
    private final Map<BlockPos, Long> stuckAvoid = new HashMap<>();

    private final Map<BlockPos, Integer> stuckStrength = new HashMap<>(); // accumulated wedge count per node

    // The block each stuck penalty's cell held when it was charged; see stuckCellChanged.
    private final Map<BlockPos, Block> stuckState = new HashMap<>();

    private float[] stuckAvoidXyz = new float[0]; // flat [x,y,z,strength, ...] (stride-4), snapshot per search

    // Controlled-entity movement attributes, snapshotted once per search so the
    // whole A* run sees a consistent capability (and the Navigator reads the same).
    // Sourced from the VEHICLE when mounted (a horse steps/jumps differently).
    private volatile int stepUpBlocks = 0; // floor(STEP_HEIGHT): full blocks walkable-up without a jump

    private volatile int jumpUpBlocks = 1; // floor(jump apex): full blocks reachable WITH a jump

    private volatile Set<Locomotion.Mode> moveModes = Locomotion.WALK_AND_SWIM;

    /** Reads the world and the controlled player through suppliers, so a view outlives level and respawn changes. */
    public PlayerWorldView(Supplier<? extends Level> level, Supplier<? extends Player> player) {
        this.level = level;
        this.player = player;
    }

    @Override
    public void diveSearch(boolean on) {
        diveSearch = on;
    }

    @Override
    public boolean surfaceWaterNodes() {
        return WorldConfig.pathfinderSurfaceWaterNodes && !diveSearch;
    }

    @Override
    public MoveSignals signals() {
        return signals;
    }

    public void setWorldModel(WorldModel wm) {
        this.worldModel = wm;
    }

    /**
     * Count placeable blocks over the whole inventory instead of the hotbar. The planner must count what its executor
     * can hold: the client's {@code BotInteract.ensureHoldingPlaceableAny} reaches only the hotbar in survival, while a
     * server player's {@code ServerPlayerBody.holdPlaceable} swaps a stack up from the bag.
     */
    public void setPlaceReach(boolean wholeInventory) {
        this.placeReach = wholeInventory ? Integer.MAX_VALUE : Inventory.getSelectionSize();
    }

    /** Where {@link #chunkRadius} comes from: the client's effective view distance. Unset, it answers -1. */
    public void setChunkRadius(java.util.function.IntSupplier radius) {
        this.chunkRadius = radius;
    }

    @Override
    public int chunkRadius() {
        return chunkRadius == null ? -1 : chunkRadius.getAsInt();
    }

    /**
     * Toggled true by the time-sliced search around its node-expansion work, false otherwise (Navigator per-tick
     * reads). When false, {@link #state} bypasses the cache entirely so live reads stay fresh.
     *
     * <p>Every slice starts empty. The map used to live for the whole search, and a search from a tunnel spans tens to
     * hundreds of ticks while the bot digs: the cells it dug stayed solid in the search's eyes, and cells it placed
     * stayed air. A slice is a few milliseconds of a static world; a search is not.
     */
    @Override
    public void cacheActive(boolean on) {
        if (on) {
            stateCache.clear();
            surfaceCache.clear();
        }
        this.cacheActive = on;
    }

    /**
     * No level yet (title screen, or a world being torn down) means no tick to group by, and the default sentinel
     * disables the accounting rather than folding every search into one imaginary tick.
     */
    @Override
    public long tickMarker() {
        Level lvl = level.get();
        return lvl == null ? Long.MIN_VALUE : lvl.getGameTime();
    }

    /**
     * Single funnel for every world blockstate read in this class. Cached only while {@link #cacheActive} (a search
     * slice) AND {@link WorldConfig#pathfinderCacheEnabled}; otherwise reads straight through. Returns AIR when the
     * level is gone so callers behave as for an unloaded cell.
     */
    private BlockState state(BlockPos p) {
        Level lvl = level.get();
        if (lvl == null) {
            return Blocks.AIR.defaultBlockState();
        }
        if (!cacheActive || !WorldConfig.pathfinderCacheEnabled) {
            return lvl.getBlockState(p);
        }
        long k = p.asLong();
        BlockState s = stateCache.get(k);
        if (s == null) {
            s = lvl.getBlockState(p);
            stateCache.put(k, s);
        }
        return s;
    }

    @Override
    public BlockState blockState(BlockPos p) {
        return state(p);
    }

    @Override
    public Level stateLevel() {
        return level.get();
    }

    @Override
    public boolean isKnown(BlockPos p) {
        Level lvl = level.get();
        // ClientChunkCache.hasChunk → the chunk is actually loaded client-side
        // (an unloaded position reads as air from getBlockState, which is the
        // very ambiguity isKnown disambiguates for the long-distance planner).
        return lvl != null && lvl.getChunkSource().hasChunk(p.getX() >> 4, p.getZ() >> 4);
    }

    @Override
    public Vec3 waterFlow(BlockPos p) {
        Level lvl = level.get();
        if (lvl == null) {
            return Vec3.ZERO;
        }
        FluidState fs = state(p).getFluidState();
        if (!fs.is(FluidTags.WATER)) {
            return Vec3.ZERO;
        }
        return fs.getFlow(lvl, p); // (x,y,z) velocity; zero for a still source
    }

    @Override
    public double directionalCost(BlockPos from, BlockPos to) {
        double dc = 0;
        // §91 steep-ascent chain tax (#15 smoothness: the slow-map showed 74% of a
        // mixed journey's samples under 1.5 b/s, 220s/300s burned in THREE steep-climb
        // zones with y sawing up-down — climb-2-slide-1. A* prices stepUp at 15 vs
        // walk 10, but a CONTINUED climb (wall straight ahead at the landing, so the
        // next move must climb again) executes at ~5s/block real time. Tax exactly
        // that shape — ascending edge whose landing faces another 2-high wall — so
        // the planner prefers a gentle switchback/detour; an isolated step or a
        // staircase with a flat landing stays untaxed.
        if (WorldConfig.pathfinderSteepAscentTax > 0 && to.getY() > from.getY()) {
            int adx = Integer.signum(to.getX() - from.getX());
            int adz = Integer.signum(to.getZ() - from.getZ());
            if (adx != 0 || adz != 0) {
                BlockPos ahead = to.offset(adx, 0, adz);
                if (isSolid(ahead) && isSolid(ahead.above())) {
                    dc += WorldConfig.pathfinderSteepAscentTax;
                }
            }
        }
        if (WorldConfig.waterFlowPenalty <= 0) {
            return dc;
        }
        Vec3 flow = waterFlow(to);
        double fx = flow.x;
        double fz = flow.z;
        double fm = Math.sqrt(fx * fx + fz * fz);
        if (fm < 1e-3) {
            return dc; // still water → no current
        }
        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        double dm = Math.sqrt(dx * dx + dz * dz);
        if (dm < 1e-6) {
            return dc; // pure vertical move
            // Component of travel AGAINST the current (>0 only when heading upstream).
        }
        double upstream = -(fx * dx + fz * dz) / dm; // = |flow|·cos(angle to downstream), signed
        if (upstream <= 0) {
            return dc; // crossing or with the flow → no extra cost
        }
        return dc + WorldConfig.waterFlowPenalty * upstream; // |flow|·cosθ scaled
    }

    @Override
    public double breakCost(BlockPos p) {
        // Hopeless-dig poison (see BreakFeasibility): cells the executor proved
        // unfinishable price +INF so the next search routes around (live 2026-07-21:
        // quick-start stub kept re-adopting a bare-hand submerged bank carve,
        // 4000t sticky-dig churn per lap).
        if (BreakFeasibility.isPoisoned(p)) {
            return Double.POSITIVE_INFINITY;
        }
        if (!WorldConfig.allowBreak) {
            // Flee-escape exception: a fleeing bot enclosed by LEAVES must be able to
            // punch through them to escape (the canopy-snipe death — autoRetreat fired
            // but the bot was boxed in by leaf blocks and couldn't move, so a skeleton
            // shot it in place). Leaves are hardness-0.2 (near-instant), so pricing
            // them finite can't explode the search the way general breaking would, and
            // it's gated to an ACTIVE flee (fleeSearch) + leaves only — normal,
            // demo-safe movement still never breaks anything.
            if (fleeSearch && WorldConfig.allowFleeBreak && state(p).is(BlockTags.LEAVES)) {
                return rawBreakCost(p);
            }
            return Double.POSITIVE_INFINITY;
        }
        return rawBreakCost(p);
    }

    /**
     * Vanilla's underwater mining multiplier (no Aqua Affinity): eyes in water while digging = ÷5 destroy speed.
     * Applied when the move's from-node has its EYE cell (from+1) in water — then the dig genuinely happens submerged
     * and the stance-free estimate is 5× too cheap, which is exactly how A* chose a lake-bed deepslate tunnel over a
     * surface swim (round37). The extra ×5 for not-on-ground is left out: from-nodes are standable cells, the
     * swimming-while-floating case is rarer and the single ×5 already reprices a 7.5s dig to 37.5s — far past any swim
     * detour.
     */
    @Override
    public double breakCost(BlockPos p, BlockPos from) {
        double c = breakCost(p);
        if (c > 0 && Double.isFinite(c) && isWater(from.offset(0, 1, 0))) {
            // pathfinderFloatingBreakTax (§81, ultra#1): when the FROM cell itself is
            // water the bot digs while FLOATING — vanilla stacks not-on-ground ÷5 on
            // top of the eyes-in-water ÷5 (25× total), and the executor adds bob-drift
            // aim resets on top (live flooded-oak forest: 200-291t held on one log,
            // progress reset, 90s churn). ×5 alone priced that dig 5× too cheap, which
            // is exactly how A* chose "tunnel through submerged trunks" over a detour.
            return c * (WorldConfig.pathfinderFloatingBreakTax && isWater(from) ? 25 : 5);
        }
        return c;
    }

    @Override
    public double escapeBreakCost(BlockPos p) {
        if (!WorldConfig.allowSwimEscapeBreak) {
            return Double.POSITIVE_INFINITY;
        }
        BlockPos o = escapeOrigin;
        boolean nearOrigin = o == null
                || (Math.abs(p.getX() - o.getX()) <= ESCAPE_RADIUS
                        && Math.abs(p.getY() - o.getY()) <= ESCAPE_RADIUS
                        && Math.abs(p.getZ() - o.getZ()) <= ESCAPE_RADIUS);
        // Allow a break either inside the local bubble around the (stuck) bot OR
        // on a BANK FACE that rises out of nearby water within a bounded depth.
        // WHY the second clause: a bot that must SWIM a wide river (>ESCAPE_RADIUS)
        // then climb a TALL far bank has its whole staircase outside the origin
        // bubble, so every escape-break was +∞ and A* returned "no path" to the
        // elevated far shore. Anchoring to "water down an open face nearby" lets
        // the break-climb candidates follow the cliff UP while staying tied to the
        // water the bot escaped — and mirrors the same geometry as
        // {@link net.magicterra.worlddriver.bot.rules.Move#bankClimbContext}, so a
        // candidate the move would emit is also priced finite. Bounded: the escape
        // moves only eval from bot-cells in a water / bank-climb context (the
        // actual path frontier), and open water far from any bank has no solid
        // neighbours to break — no branching explosion.
        if (!nearOrigin && !risesFromWater(p, WorldConfig.swimBankClimbMaxHeight + 2)) {
            // With general breaking on, the same cell is already finite to the dry break moves; see
            // WorldConfig.pathfinderEscapeBreakOutsideBubble for the pool this left with only a flooding tunnel.
            return WorldConfig.pathfinderEscapeBreakOutsideBubble ? breakCost(p) : Double.POSITIVE_INFINITY;
        }
        // Hopeless-dig poison applies HERE too (2026-07-21 live, minutes after the
        // poison shipped): the swim-escape moves (SwimAshoreBreak &c.) price through
        // this method, so a cell the executor just proved unfinishable was re-adopted
        // by the very next quick search THROUGH the escape pricing — gate-trip →
        // repath → same cell, several laps per second. See BreakFeasibility for why
        // this cannot break the MC-always-escapable contract.
        if (BreakFeasibility.isPoisoned(p)) {
            return Double.POSITIVE_INFINITY;
        }
        return rawBreakCost(p);
    }

    /**
     * True if the candidate break cell {@code p} is part of a bank face rising out of water within {@code maxDepth}
     * blocks: water straight DOWN (the waterline) OR water down an OPEN cardinal-neighbour face (the exposed sheet of a
     * sheer cliff over the water the bot escaped — the case that a strict straight-down scan misses once the staircase
     * has carved up into the cliff). Mirrors {@link net.magicterra.worlddriver.bot.rules.Move#bankClimbContext} so a
     * break the move would emit is also priced finite. Each face scan stops at the first solid cell, never tunnelling
     * down through rock to unrelated water. ≤5·maxDepth reads, only for cells outside the origin bubble.
     */
    private boolean risesFromWater(BlockPos p, int maxDepth) {
        BlockPos c = p.offset(0, -1, 0);
        for (int d = 1; d <= maxDepth; d++, c = c.offset(0, -1, 0)) {
            if (isWater(c)) {
                return true;
            }
            if (!isSolid(c)) {
                break; // gap under the column → try the open faces
            }
        }
        for (int[] off : ESCAPE_FACE_OFFSETS) {
            BlockPos face = p.offset(off[0], 0, off[1]);
            if (isSolid(face)) {
                continue; // solid neighbour = into the cliff, not a face
            }
            BlockPos f = face;
            for (int d = 0; d <= maxDepth; d++, f = f.offset(0, -1, 0)) {
                if (isWater(f)) {
                    return true;
                }
                if (isSolid(f)) {
                    break; // face interrupted by solid → not the open water face
                }
            }
        }
        return false;
    }

    /**
     * Tool-aware mining cost, independent of which break-gate authorised it (general allowBreak vs the water-escape
     * allowSwimEscapeBreak).
     */
    private double rawBreakCost(BlockPos p) {
        Level lvl = level.get();
        Player pl = player.get();
        if (lvl == null || pl == null) {
            return Double.POSITIVE_INFINITY;
        }
        return CellRules.breakCost(lvl, p, state(p), pl, dig);
    }

    @Override
    public boolean canPlace() {
        return WorldConfig.allowPlace && hasPlaceableBlock();
    }

    @Override
    public boolean canParkourPlace() {
        return WorldConfig.allowParkourPlace && hasPlaceableBlock();
    }

    /**
     * A placeable, NON-FALLING BlockItem is within the executor's reach ({@link #setPlaceReach}; creative can pull from
     * anywhere). Falling blocks (sand/gravel/concrete_powder) are excluded: a BRIDGE or PARKOUR place sets a block over
     * air/water, where a falling block immediately drops away — so it can never form the footing those moves rely on.
     * Counting sand as placeable made A* plan a pillar-up the bot then couldn't build (it bobbed in place forever).
     * With none, A* falls back to the break-to-ascend moves (StairUpBreak / SwimAshoreBreak), which need no placed
     * blocks.
     *
     * <p><b>This list said PillarUp too, and for PillarUp the reason is false.</b> A pillar sets its block on the solid
     * rung the bot is standing on, so nothing drops away — {@code BuildBlocks#isUsablePillarBlock} exists precisely to
     * say so ("that hazard does not exist for an in-place pillar") and accepts sand/gravel. Two separate things follow,
     * and only the first is a real divergence:
     *
     * <ul>
     *   <li>{@code PillarUp.eval} gates on {@link #canPlace()}, i.e. on THIS scan, while the navigator's pillar
     *       actuators gate on {@code net.magicterra.worlddriver.game.body.Equipment#holdPillarBlock} →
     *       {@code BotInteract.ensureHoldingPillarBlock}, which accepts falling blocks AND reaches menu slots 9-35
     *       through {@code swapFromMainInv}. So a bot carrying only sand — deserts, beaches, rivers — gets zero planned
     *       PillarUp edges for a climb its own recovery path would pillar out of. {@code DrivePhase} and
     *       {@code StallDetectPhase} both already say in so many words "gate on holdPillarBlock (not world.canPlace)";
     *       that knowledge simply never reached this javadoc.
     *   <li>The "bobbed in place forever" measurement is still real, but it dates from before
     *       {@code isUsablePillarBlock} existed and does not license the stated reason.
     * </ul>
     *
     * <p>Left as-is: splitting this into a build scan and a pillar scan LOOSENS what A* will plan, which is the
     * direction that needs a gate run rather than a tidy-up.
     */
    private boolean hasPlaceableBlock() {
        Player pl = player.get();
        if (pl == null) {
            return false;
        }
        if (pl.isCreative()) {
            return true;
        }
        Inventory inv = pl.getInventory();
        for (int slot = 0;
                slot < Math.min(placeReach, inv.getNonEquipmentItems().size());
                slot++) {
            ItemStack stk = inv.getNonEquipmentItems().get(slot);
            if (stk.isEmpty() || !(stk.getItem() instanceof BlockItem bi)) {
                continue;
            }
            if (BuildBlocks.isUsableBuildBlock(bi.getBlock())) {
                return true; // isUsableBuildBlock refuses falling/thin/non-cube: no footing
            }
        }
        return false;
    }

    /**
     * Total count of placeable, non-falling blocks the executor reaches ({@link #setPlaceReach}) — the placement budget
     * (see {@link WorldView#placeableBlockCount}). Creative = unbounded.
     */
    @Override
    public int placeableBlockCount() {
        Player pl = player.get();
        if (pl == null) {
            return 0;
        }
        if (pl.isCreative()) {
            return Integer.MAX_VALUE;
        }
        List<ItemStack> items = pl.getInventory().getNonEquipmentItems();
        return BuildBlocks.placeableCount(items.subList(0, Math.min(placeReach, items.size())));
    }

    /**
     * Blacklist a node the Navigator couldn't execute a move at. Penalty ACCUMULATES: a flat one-shot bump (the
     * original behaviour) doesn't route around a wedge whose only forward move (e.g. a parkour leap the bot rams
     * without run-up) is cheaper-than-the-detour by MORE than the bump — A* re-picks it every repath, and escape was
     * only ever non-deterministic physical drift (a ~31 s, 6-wedge- cycle stall observed at a steep mountain parkour
     * gap). Escalating the bump each time the SAME node re-wedges within its live window makes the reroute
     * deterministic in 2–3 cycles: a node the Navigator fails repeatedly is almost certainly unexecutable, so it should
     * get progressively more expensive. Capped + still 15 s-decaying, so a genuinely sole route reopens and is taken
     * later.
     */
    @Override
    public void penalizeStuckNode(BlockPos pos) {
        long now = System.currentTimeMillis();
        BlockPos key = pos.immutable();
        Long exp = stuckAvoid.get(key);
        int strength = exp != null && exp > now ? stuckStrength.getOrDefault(key, 1) + 1 : 1;
        strength = Math.min(strength, STUCK_AVOID_MAX_STRENGTH);
        // Decay scales with strength: one stray wedge still clears in 15 s, but a
        // node that keeps failing (or a proven dead pocket re-marked every lap)
        // stays charged up to 90 s — long enough to outlive a multi-minute
        // relapse loop that re-enters only after the flat window expired.
        stuckAvoid.put(key, now + STUCK_AVOID_MS * strength);
        stuckStrength.put(key, strength);
        Level lvl = level.get();
        if (lvl != null) {
            stuckState.put(key, lvl.getBlockState(key).getBlock());
        }
    }

    /**
     * Whether the cell of a stuck penalty no longer holds the block it held when the penalty was charged. A penalty
     * says "this bot failed to move through here", and that is a statement about the terrain it failed in: once a block
     * there was dug, placed or rebuilt, the next search has to judge the new terrain afresh. Kept to its 15-90 s decay
     * instead, a pool's worth of penalties outlived the pool: the next scene built a stone block in the same place, and
     * its tunnel along the old pool's rim cost 360 a node more than a route over the top.
     */
    private boolean stuckCellChanged(Level lvl, BlockPos cell) {
        if (!WorldConfig.stuckPenaltyForgetsChangedCells || lvl == null) {
            return false;
        }
        // The block, not its state: a current's water changes level by itself, and a door swings, without the
        // terrain the bot met being any different.
        Block then = stuckState.get(cell);
        return then != null && lvl.getBlockState(cell).getBlock() != then;
    }

    @Override
    public boolean hasStuckPenalties() {
        long now = System.currentTimeMillis();
        for (Long exp : stuckAvoid.values()) {
            if (exp > now) {
                return true;
            }
        }
        return false;
    }

    /**
     * A live penalty counts when some cell within {@link #STUCK_AVOID_RADIUS} of it was priced by the search, measured
     * the way {@link #stuckNodePenalty} measures: between the two cells' bottom centres. Only those cells pay for it.
     */
    @Override
    public boolean hasStuckPenaltiesNear(Predicate<BlockPos> priced) {
        long now = System.currentTimeMillis();
        int reach = (int) Math.ceil(STUCK_AVOID_RADIUS);
        BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
        for (Map.Entry<BlockPos, Long> e : stuckAvoid.entrySet()) {
            if (e.getValue() <= now) {
                continue;
            }
            BlockPos at = e.getKey();
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dy = -reach; dy <= reach; dy++) {
                    for (int dz = -reach; dz <= reach; dz++) {
                        if (Math.sqrt(dx * dx + dy * dy + dz * dz) < STUCK_AVOID_RADIUS
                                && priced.test(cell.setWithOffset(at, dx, dy, dz))) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    @Override
    public int maxStepUpBlocks() {
        return stepUpBlocks;
    }

    @Override
    public int maxJumpUpBlocks() {
        return jumpUpBlocks;
    }

    @Override
    public Set<Locomotion.Mode> moveModes() {
        return moveModes;
    }

    /**
     * Refresh {@link #stepUpBlocks}/{@link #jumpUpBlocks} from the entity the player is actually controlling (itself,
     * or its vehicle when riding).
     */
    private void snapshotMovementCaps() {
        Player pl = player.get();
        Entity mover = pl;
        if (pl != null && pl.getControlledVehicle() != null) {
            mover = pl.getControlledVehicle();
        }
        if (mover == null) {
            stepUpBlocks = 0;
            jumpUpBlocks = 1;
            moveModes = Locomotion.WALK_AND_SWIM;
            return;
        }
        Locomotion loco = Locomotion.of(mover);
        stepUpBlocks = loco.stepUpBlocks();
        jumpUpBlocks = loco.jumpUpBlocks();
        moveModes = loco.modes();
    }

    @Override
    public boolean canWaterBucketFall() {
        return bucketFallReady;
    }

    @Override
    public int maxWaterBucketFall() {
        return WorldConfig.maxWaterBucketFall;
    }

    @Override
    public boolean isMlgFloor(BlockPos p) {
        Level lvl = level.get();
        if (lvl == null) {
            return false;
        }
        BlockPos bp = p;
        BlockState s = state(bp);
        if (!s.getFluidState().isEmpty()) {
            return false; // not a fluid
            // Waterloggable (trapdoor/slab/stairs/fence/…) → the bucket waterlogs
            // the block instead of filling the air cell above → fall not broken.
        }
        // Must be a full cube so the player lands flat on top and the water
        // source fills the whole landing cell (end rods / torches / partial
        // blocks have a thin collision the player slides off).
        return !s.hasProperty(BlockStateProperties.WATERLOGGED) && s.isCollisionShapeFullBlock(lvl, bp);
    }

    @Override
    public void beginSearch() {
        beginSearch(null);
    }

    @Override
    public void beginSearch(BlockPos target) {
        beginSearch(null, target);
    }

    @Override
    public void beginSearch(BlockPos start, BlockPos target) {
        // Fresh world per search: drop any blockstates memoised for the previous run
        // (the bot/world may have changed between searches).
        stateCache.clear();
        surfaceCache.clear();
        Level targetLevel = level.get();
        goalDepth = target == null || targetLevel == null ? -1 : depthBelowSurface(targetLevel, target);
        goalY = target == null ? 0 : target.getY();
        // Snapshot the search origin so escapeBreakCost can confine water-escape
        // break candidates to a small bubble around the (stuck) bot — see
        // ESCAPE_RADIUS. Without this the break moves explode the search in open water.
        {
            Player op = player.get();
            escapeOrigin = op != null ? op.blockPosition() : null;
        }
        // The search's start node, not the body's block: a body mid-jump stands a block above the floor it plans from.
        BlockPos from = start != null ? start : escapeOrigin;
        undergroundFloorY = from == null
                        || goalDepth < WorldConfig.deepDarkMinDepth
                        || depthBelowSurface(targetLevel, from) < WorldConfig.deepDarkMinDepth
                ? Integer.MAX_VALUE
                : Math.min(from.getY(), goalY);
        bucketFallReady = WorldConfig.allowWaterBucketFall
                && player.get() != null
                && net.magicterra.worlddriver.game.body.Hotbar.slotOf(player.get(), Items.WATER_BUCKET) >= 0;
        dig = CellRules.DigSnapshot.of(player.get(), level.get());
        // Mobs are no longer snapshotted here. The per-mob berth lives in the profile's MobCluster
        // component (route.mobs, or the avoidMobs default that RouteParams expands), fed by the
        // SearchScope the Navigator gathers per search — one snapshot for both the client player and
        // the server-side player, so the server-side bot avoids mobs too and nothing is priced
        // twice. dangerCost below is terrain only.
        // Navigator stuck-node blacklist: prune expired entries, then snapshot the
        // live ones so dangerCost applies a consistent penalty for the whole run.
        {
            long now = System.currentTimeMillis();
            Level stuckLevel = level.get();
            for (Iterator<Map.Entry<BlockPos, Long>> it = stuckAvoid.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<BlockPos, Long> e = it.next();
                if (e.getValue() < now || stuckCellChanged(stuckLevel, e.getKey())) {
                    stuckStrength.remove(e.getKey());
                    stuckState.remove(e.getKey());
                    it.remove();
                }
            }
            float[] arr = new float[stuckAvoid.size() * 4];
            int i = 0;
            for (BlockPos b : stuckAvoid.keySet()) {
                arr[i++] = b.getX() + 0.5f;
                arr[i++] = b.getY();
                arr[i++] = b.getZ() + 0.5f;
                arr[i++] = stuckStrength.getOrDefault(b, 1);
            }
            stuckAvoidXyz = arr;
        }
        // Controlled-entity step/jump capability (on-foot vs mounted), snapshotted
        // so the search and the Navigator agree on what heights are reachable.
        snapshotMovementCaps();
        // Flee-context flag, snapshotted consistent for the whole A* run.
        fleeSearch = signals.fleeing;
        // Survivable-fall depth for the ledge penalty (HP-aware lethal-lip detection).
        {
            Player lp = player.get();
            ledgeSafeDepth = lp != null ? SurvivalMath.survivableFall(lp.getHealth()) : 22;
        }
        // Snapshot the HazardField from WorldModel so dangerCost can apply the
        // lethal-cell penalty. Done AFTER the mob snapshot so both are consistent
        // for the full A* run. Null-safe: headless tests have no worldModel wired.
        hazardSnapshot = worldModel != null ? worldModel.hazard() : null;
    }

    // Each helper below takes the running penalty and returns it grown: the terms must be added to one accumulator in
    // this order, because floating-point addition is not associative and the search compares costs bit for bit.
    @Override
    public double dangerCost(BlockPos foot) {
        double penalty = 0;
        if (WorldConfig.avoidDanger) {
            Level lvl = level.get();
            if (lvl != null) {
                penalty = hazardRingPenalty(penalty, foot);
                penalty = ledgePenalty(penalty, foot);
                penalty = waterPenalty(penalty, foot);
                // Canopy-walk snag: leaves block motion, so A* otherwise treats the
                // tree-tops as a free floor and routes across them — the bumpy
                // per-block surface wedges the bot (wooded-mountain stall). Penalise
                // standing ON a leaf block so the planner prefers ground / going
                // around / breaking through. Additive, not a ban.
                if (WorldConfig.leafSnagPenalty > 0
                        && state(foot.offset(0, -1, 0)).is(BlockTags.LEAVES)) {
                    penalty += WorldConfig.leafSnagPenalty;
                }
                // (Vine-cling A/B-DISPROVEN 2026-06-06: a blanket dangerCost penalty on
                // cells with a vine in the player's space inflated A* 6k→21k nodes / cost
                // 315→1715 in dense jungle
                // — every cell near a vine curtain got penalised, gutting the heuristic and
                // producing winding paths — WITHOUT fixing the freeze, since the dominant
                // stall there is solid LEAVES/trunks, not vines. Vine-cling needs a
                // NAVIGATOR-side detach (sneak/release-forward off a climbable when the path
                // doesn't go up), not a path cost. Reverted; vineSnagPenalty default 0.)
                penalty = undergroundPenalty(penalty, lvl, foot);
            }
        }
        penalty = avoidZonePenalty(penalty, foot);
        penalty = stuckNodePenalty(penalty, foot);
        // HazardField lethal-cell penalty: a lethal cell (fatal drop, deep water,
        // lava/fire contact) adds 10 000 to the node cost. Huge-but-finite keeps A*
        // feasible even when every path crosses a lethal cell (bot holds on the
        // safest reachable cell rather than refusing to move at all). Additive with
        // the existing static-hazard and mob penalties so all signals are preserved.
        HazardField hf = hazardSnapshot;
        if (hf != null) {
            penalty += hf.lethalPenalty(foot);
        }
        return penalty;
    }

    /**
     * Severity-graded hazard ring: lava (lethal) ≫ fire > contact plants. The old model lumped lava and fire at one
     * flat cost and ignored the contact blocks entirely.
     */
    private double hazardRingPenalty(double penalty, BlockPos foot) {
        for (int[] o : DANGER_OFFSETS) {
            BlockState s = state(foot.offset(o[0], o[1], o[2]));
            if (s.getFluidState().is(FluidTags.LAVA)) { // tag: source AND flowing (lake edges)
                penalty += WorldConfig.lavaDangerPenalty;
            } else if (s.is(BlockTags.FIRE)) {
                penalty += WorldConfig.dangerPenaltyPerCell;
            } else if (WorldConfig.contactDangerPenalty > 0 && HAZARD_BLOCKS.contains(s.getBlock())) {
                penalty += WorldConfig.contactDangerPenalty;
            }
        }
        return penalty;
    }

    /**
     * Cliff / void edge: an open horizontal neighbour with a tall empty drop below means this stand cell is on a lip.
     * ONLY a LETHAL lip is penalised (drop deeper than the bot's survivable fall, no water to break it) — truly lethal
     * cells are already hard-blocked by the HazardField (+10000) and the edge-brake reflex, so taxing SURVIVABLE
     * hillside step-downs here was pure harm: it inflated every descending route, so best-effort fled UP onto flat
     * hilltops/canopy and the bot walked in circles (the dense-jungle backtrack — A/B root cause 2026-06-06). Healthy
     * bot descends freely; a fragile one (low HP → small survivableFall) still shuns dangerous drops.
     */
    private double ledgePenalty(double penalty, BlockPos foot) {
        if (WorldConfig.ledgeDangerPenalty <= 0) {
            return penalty;
        }
        int lethalDepth = Math.max(WorldConfig.ledgeDangerMinDrop, ledgeSafeDepth + 1);
        int scanCap = lethalDepth + 1;
        for (int[] h : HORIZONTAL_4) {
            BlockPos n = foot.offset(h[0], 0, h[1]);
            if (!isPassable(n) || isHazard(n)) {
                continue; // neighbour blocked → not an open edge
                // Measure the TRUE drop depth below the neighbour. Water ends
                // the scan as a safe splash (FallIntoWater/MLG); solid/hazard
                // ends it as the floor. Only an unbroken drop ≥ lethalDepth lips.
            }
            int depth = 0;
            boolean water = false;
            for (BlockPos pr = n.offset(0, -1, 0); depth < scanCap; pr = pr.offset(0, -1, 0)) {
                if (isWater(pr)) {
                    water = true;
                    break;
                }
                if (!isPassable(pr) || isHazard(pr)) {
                    break;
                }
                depth++;
            }
            if (!water && depth >= lethalDepth) {
                penalty += WorldConfig.ledgeDangerPenalty * (fleeSearch ? WorldConfig.fleeDangerBoost : 1.0);
                break;
            }
        }
        return penalty;
    }

    /** Still-water and flowing-water penalties for a node whose foot is in water. */
    private double waterPenalty(double penalty, BlockPos foot) {
        // Prefer dry land over water: a node whose foot is in water costs
        // extra so A* routes around ponds/oceans when a land path exists.
        // Additive (not a ban) — a sole water crossing is still taken, but
        // a long open-water swim loses to any reasonable land detour. This
        // is the fix for pathfinding that walked into the sea and drowned.
        if (WorldConfig.waterDangerPenalty > 0 && isWater(foot)) {
            penalty += WorldConfig.waterDangerPenalty * (fleeSearch ? WorldConfig.fleeDangerBoost : 1.0);
            // SUBMERGED layer extra: a cell the bot floats fully under moves at
            // ~2 b/s vs ~5.6 b/s surface sprint-swim, yet Walk prices both 10, so
            // A* hugs the lake bed whenever the floor undulates and the executor
            // see-saws jump/sneak chasing waypoints that alternate bed/surface
            // (round41 kelp field: 6 blocks in 95 s, the jump↔sneak "piston"). Tax
            // the submerged layer ≈ the real speed ratio so surface cruising wins;
            // additive, so a genuine dive (cave entry, swim-under) still prices.
            //
            // WHICH cell decides "submerged" is WorldView#isSubmergedFoot's business,
            // and this line asks it rather than repeating the offset. It used to
            // carry the offset inline under a comment reading "water at head height
            // too — eyes below the surface", and that prose describes foot+1 while
            // the offset was and is foot+2 — one cell apart, and the stricter one.
            // A cell with water at the head and air above it is NOT taxed here, by
            // design: isSubmergedFoot's javadoc derives foot+2 from what a buoyant
            // player can still do (jump-mount a bank from within one cell of the
            // surface), so anyone tuning waterDangerPenalty off the old sentence was
            // tuning a gate one cell tighter than they thought.
            if (isSubmergedFoot(foot)) {
                penalty += WorldConfig.waterDangerPenalty * 4;
            }
        }
        // FLOWING water (a current) costs extra on top of the still-water
        // penalty: a current drifts the bot off the planned line, so A*
        // should minimise time in it (prefer a bridge / the narrowest crossing
        // / still water). Flat + omnidirectional here (drift risk); the
        // upstream-specific cost is in directionalCost. Scaled by flow
        // magnitude (capped at 1 — a full-speed current).
        if (WorldConfig.waterFlowPenalty > 0) {
            Vec3 flow = waterFlow(foot);
            double fm = Math.sqrt(flow.x * flow.x + flow.z * flow.z);
            if (fm > 1e-3) {
                penalty += WorldConfig.waterFlowPenalty * Math.min(1.0, fm);
            }
        }
        return penalty;
    }

    /**
     * Prefer the surface: penalize a foot that sits well BELOW the world-surface heightmap at its x,z — i.e.
     * underground, where mobs persist in daylight and a naked bot gets swarmed. Keying off the heightmap (not the
     * search origin) is position-independent, so it always reflects "how far underground" even after the bot has
     * already descended — the bug that let A* keep diving (origin reset underground → deeper stopped costing).
     * Depth-scaled + additive → a deep cave route is prohibitively expensive vs any surface detour, but a short
     * deliberate dig / a genuinely path-less descent still happens. Fix for the bot routing y70→y22 into a cave and
     * dying (GAP #17, strengthened).
     *
     * <p>A foot no lower than the destination and no deeper under its own surface than the destination is under its own
     * ({@link #goalDepth}, -1 with none) is spared, because every route has to come down to that depth and charging for
     * it only bends the route: a bot tunnelling to a room eight under the top of a stone block climbed to seven under,
     * crossed over the room and dug back down into it from above. Both bounds are needed. The depth alone spared a cell
     * that deep under any column anywhere, a cave far below the goal included; the height alone spared a tunnel under a
     * mountain higher than the goal's hill.
     *
     * <p>When the search both starts and ends underground, a foot no lower than the lower of the two is spared too
     * ({@link #undergroundFloorY}), whatever lies above it: the route is underground whichever way it goes, and the
     * relief of the surface far overhead says nothing about it. Going below both ends is charged as before, so the
     * origin reset above cannot come back. Without it a chase across a cave floor climbed a steep side to the creeper's
     * height and back down, because every floor cell below the creeper cost 1600.
     */
    private double undergroundPenalty(double penalty, Level lvl, BlockPos foot) {
        if (WorldConfig.deepDarkPenalty > 0) {
            int depthBelow = depthBelowSurface(lvl, foot);
            if (depthBelow >= WorldConfig.deepDarkMinDepth
                    && !(WorldConfig.deepDarkSparesGoalDepth && foot.getY() >= goalY && depthBelow <= goalDepth)
                    && !(WorldConfig.deepDarkSparesUndergroundTrip && foot.getY() >= undergroundFloorY)
                    && !(WorldConfig.deepDarkOpenSkyNearby && openSkyNearby(lvl, foot))) {
                penalty += WorldConfig.deepDarkPenalty * Math.min(depthBelow, 64);
            }
        }
        return penalty;
    }

    /**
     * How far {@code foot} sits under the surface at its column, as the underground penalty reads it. Any answer under
     * {@link WorldConfig#deepDarkMinDepth} only means "not deep".
     */
    private int depthBelowSurface(Level lvl, BlockPos foot) {
        return surfaceNoLeaves(lvl, foot.getX(), foot.getZ(), deepFloor(foot)) - foot.getY();
    }

    /**
     * Whether a column within {@link #OPEN_SKY_REACH} cells straight out from the foot has its surface less than
     * {@link WorldConfig#deepDarkMinDepth} above the foot: the foot is inside a wall or the face of a hill, with
     * daylight a few steps away, not down a cave. The column above a tunnel through a free-standing wall reads as deep
     * underground (dig-and-build benchmark course: a wall twelve high and six thick, 1008..1013,150,1300), and the
     * planner climbed over it to tunnel just under the top instead of at the floor.
     */
    private boolean openSkyNearby(Level lvl, BlockPos foot) {
        for (int[] h : HORIZONTAL_4) {
            for (int d = 1; d <= OPEN_SKY_REACH; d++) {
                int x = foot.getX() + h[0] * d;
                int z = foot.getZ() + h[1] * d;
                if (surfaceNoLeaves(lvl, x, z, deepFloor(foot)) - foot.getY() < WorldConfig.deepDarkMinDepth) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The lowest surface that still counts as deep above {@code foot}: one under the underground threshold. */
    private static int deepFloor(BlockPos foot) {
        return foot.getY() + WorldConfig.deepDarkMinDepth - 1;
    }

    /**
     * What {@code MOTION_BLOCKING_NO_LEAVES} holds at x,z on a server: one above the highest block that stops movement
     * or holds fluid and is not leaves. A client never receives that heightmap with a chunk, so there it reads the
     * world bottom except on columns edited since the chunk arrived, and the underground penalty fired only on blocks
     * set while the bot was nearby (dig-and-build benchmark course built by commands: its wall read 162, an untouched
     * column -64). On a client this walks down from {@code MOTION_BLOCKING}, which a client does get, past leaves and
     * open cells, and stops at {@code floor}: an answer at or below it only matters as "not deep".
     *
     * <p>During a search slice the walk goes all the way down once per column and is kept in {@link #surfaceCache}; the
     * answer for any floor is then that surface raised to the floor, which is what the bounded walk returns.
     */
    private int surfaceNoLeaves(Level lvl, int x, int z, int floor) {
        if (!lvl.isClientSide() || !WorldConfig.deepDarkClientSurface) {
            return lvl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        }
        if (!cacheActive || !WorldConfig.pathfinderCacheEnabled) {
            return walkDownToSurface(lvl, x, z, floor);
        }
        long column = ((long) x << 32) | (z & 0xFFFFFFFFL);
        int surface = surfaceCache.getOrDefault(column, Integer.MIN_VALUE);
        if (surface == Integer.MIN_VALUE) {
            surface = walkDownToSurface(lvl, x, z, lvl.getMinBuildHeight());
            surfaceCache.put(column, surface);
        }
        return Math.max(surface, floor);
    }

    /** One above the highest cell at x,z that stops movement or holds fluid and is not leaves, or {@code floor}. */
    private static int walkDownToSurface(Level lvl, int x, int z, int floor) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, 0, z);
        for (int y = lvl.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1; y >= floor; y--) {
            BlockState s = lvl.getBlockState(p.setY(y));
            if ((s.blocksMotion() || !s.getFluidState().isEmpty()) && !(s.getBlock() instanceof LeavesBlock)) {
                return y + 1;
            }
        }
        return floor;
    }

    /**
     * Agent-supplied danger zones (mc.bot.setting avoidPoints): explicit regions the Agent marked to route around —
     * applied regardless of avoidMobs and not tied to the live mob snapshot, so the planner detours around a known bad
     * area (a monster tunnel it spotted from afar) even with no mob scanned there.
     */
    private static double avoidZonePenalty(double penalty, BlockPos foot) {
        double[][] zones = WorldConfig.avoidZones;
        if (zones.length > 0) {
            double fx = foot.getX() + 0.5;
            double fy = foot.getY();
            double fz = foot.getZ() + 0.5;
            for (double[] z : zones) {
                if (z.length < 4) {
                    continue;
                }
                double dx = fx - z[0];
                double dy = fy - z[1];
                double dz = fz - z[2];
                double r = z[3];
                if (r <= 0) {
                    continue;
                }
                double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (dist < r) {
                    penalty += WorldConfig.avoidZonePenalty * (r - dist) / r;
                }
            }
        }
        return penalty;
    }

    /**
     * Navigator stuck-node blacklist: a soft, decaying bump around each node the Navigator couldn't execute a move at,
     * so this search routes around the spot (the steep-mountain stepUp/pillar wedge) instead of re-planning into it.
     */
    private double stuckNodePenalty(double penalty, BlockPos foot) {
        float[] sa = stuckAvoidXyz;
        if (sa.length > 0) {
            double fx = foot.getX() + 0.5;
            double fy = foot.getY();
            double fz = foot.getZ() + 0.5;
            for (int i = 0; i + 3 < sa.length; i += 4) {
                double dx = fx - sa[i];
                double dy = fy - sa[i + 1];
                double dz = fz - sa[i + 2];
                double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (dist < STUCK_AVOID_RADIUS) {
                    penalty += STUCK_AVOID_PENALTY * sa[i + 3] * (STUCK_AVOID_RADIUS - dist) / STUCK_AVOID_RADIUS;
                }
            }
        }
        return penalty;
    }
}
