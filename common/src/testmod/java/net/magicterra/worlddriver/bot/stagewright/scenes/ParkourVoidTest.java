package net.magicterra.worlddriver.bot.stagewright.scenes;

import java.util.Locale;
import net.magicterra.stagewright.test.Game;
import net.magicterra.stagewright.test.Plot;
import net.magicterra.stagewright.test.Scene;
import net.magicterra.worlddriver.api.methods.debug.BotDebugContracts;
import net.magicterra.worlddriver.api.methods.debug.BotDebugContracts.NavigatorReading;
import net.magicterra.worlddriver.api.methods.debug.BotDebugContracts.PlanCursor;
import net.magicterra.worlddriver.bot.stagewright.kit.NavWalk;
import net.magicterra.worlddriver.bot.stagewright.kit.SceneBot;
import net.magicterra.worlddriver.bot.stagewright.kit.Settings;
import net.magicterra.worlddriver.bot.stagewright.kit.SimProbes;
import net.magicterra.worlddriver.bot.stagewright.kit.Targets;
import net.magicterra.worlddriver.testcontent.TestMod;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;

/**
 * A FLAT parkour leap over a LETHAL drop.
 *
 * <h2>What was uncovered</h2>
 *
 * <p>The jumps the benchmark's parkour course times leap shallow pits, and the rising ones land <b>+1 higher</b> —
 * which is what exempts them from the defect this family is built around: the sprint gate in {@code DrivePhase} used to
 * read
 *
 * <pre>{@code
 * boolean parkourAscend = parkourEdge && wp.getY() > foot.getY();   // RISING leaps only
 * boolean sprint = ... && (!lethalNear || parkourAscend) && ...;    // now: (!lethalNear || parkourEdge)
 * }</pre>
 *
 * <p>so a <b>rising</b> parkour kept its sprint next to a killer edge and a <b>flat</b> one did not. {@code lethalNear}
 * is ANY of the foot cell's eight horizontal neighbours dropping further than {@code SurvivalMath#survivableFall} —
 * which on the rim of a small platform over void is true on <i>every grounded tick</i>. Observed on the End arrival
 * platform (rung 20): the bot met the first {@code parkour3} across two cells of void and fell out of the world,
 * {@code h:0.1530 -> 0.1382} across the takeoff — exactly the x0.91 decay of a player with no impulse at all.
 *
 * <h2>The anti-overfit arm</h2>
 *
 * {@code parkourVoidLongRunway}: <b>without it, "forbid every parkour and always bridge instead" is a full-marks
 * answer.</b>
 *
 * <h2>Rig rules this family keeps</h2>
 *
 * <ul>
 *   <li><b>The drop must READ as lethal, or the test measures nothing.</b> The catch floor hangs {@value #VOID_DEPTH}
 *       blocks under the pad: deep enough that the gap columns are unambiguously lethal. A shallower rig would silently
 *       turn the sprint gate OFF and every test here would pass while proving nothing.
 *   <li><b>{@link SimProbes#grantWaterEffects} is granted</b>, as the other terrain scenes do. It cannot weaken the
 *       gate: {@code survivableFall(float health)} takes health alone and never reads a resistance modifier.
 *   <li><b>Evidence is published on both outcomes</b>, because "the green run placed no blocks" is the reading that
 *       separates a leap from a bridge.
 * </ul>
 */
@Scene("wd.scenes")
@Execution(ExecutionMode.SAME_THREAD)
class ParkourVoidTest {

    private static final String NEVER = "never";

    /** Cells of pure void between the launch lip and the landing deck — {@code parkour3}'s gap. */
    private static final int GAP = 2;

    /**
     * How far the landing deck runs past the gap, in cells, so "arrived" cannot be satisfied by hanging on the deck's
     * first block.
     */
    private static final int DECK_LEN = 8;

    /**
     * Depth of the catch floor below the pad: the 30 cells directly under the gap hold nothing solid, and the column
     * still exceeds {@code survivableFall} (about 22 at full HP) so {@code lethalDropAdjacent} reads TRUE.
     */
    private static final int VOID_DEPTH = 32;

    /**
     * Ticks allowed between "foot cell reaches the lip column" and "standing on the deck". A sprint-jump arc is about
     * 12 ticks; a two-cell bridge is two aim+place rounds and an order of magnitude more.
     */
    private static final int LEAP_TICKS = 40;

    /** The pad's own y, plot-relative. Standing y is one above; the catch floor is {@link #VOID_DEPTH} below. */
    private static final int PAD_Y = 30;

    /** Hang the catch floor under the working box; the plot is otherwise air. */
    private static void catchFloor(Plot plot, int halfZ) {
        plot.fill(-14, PAD_Y - VOID_DEPTH, -halfZ, 14, PAD_Y - VOID_DEPTH, halfZ, Blocks.STONE);
    }

    /**
     * Launch pad {@code x in [0, padLen-1]}, {@link #GAP} cells of nothing, landing deck running back from
     * {@code -GAP-1}. All at {@link #PAD_Y}, all {@code 2*halfW+1} cells wide in z, centred on {@code z}.
     */
    private static void buildPadGapDeck(Plot plot, int z, int padLen, int halfW) {
        plot.fill(0, PAD_Y, z - halfW, padLen - 1, PAD_Y, z + halfW, Blocks.STONE);
        plot.fill(-GAP - DECK_LEN, PAD_Y, z - halfW, -GAP - 1, PAD_Y, z + halfW, Blocks.STONE);
    }

    private static int carrying(ServerPlayer fp, Item item) {
        int n = 0;
        for (ItemStack st : fp.getInventory().getNonEquipmentItems()) {
            if (st.is(item)) {
                n += st.getCount();
            }
        }
        return n;
    }

    /** Solid cells still standing in the gap columns — the direct reading of "did it bridge". */
    private static int gapSolidCells(ServerLevel level, int cx, int cz, int padY, int halfW) {
        int n = 0;
        for (int i = 1; i <= GAP; i++) {
            for (int dz = -halfW; dz <= halfW; dz++) {
                for (int dy = 0; dy <= 1; dy++) {
                    if (!level.getBlockState(new BlockPos(cx - i, padY + dy, cz + dz))
                            .isAir()) {
                        n++;
                    }
                }
            }
        }
        return n;
    }

    /** What one leap produced. */
    private record Leap(double minY, boolean crossed, int spent, int lipTick, int deckTick, String tally) {}

    /** What the tick loop of one leap observed. */
    private record LeapRun(
            NavigatorReading nav,
            double minY,
            double takeoffX,
            double takeoffHeightBefore,
            double takeoffHeightAfter,
            int takeoffTick,
            int lipTick,
            int deckTick,
            int fellTick,
            int ticks,
            String gapMove,
            String firstPlan) {}

    /** Give the player four stacks of cobblestone and select the first hotbar slot. */
    private static void stockCobblestone(ServerPlayer fp) {
        for (int i = 0; i < 4; i++) {
            fp.getInventory().add(new ItemStack(Items.COBBLESTONE, 64));
        }
        fp.getInventory().setSelectedSlot(0);
    }

    /** Tick the bot towards its goal, recording the lip, takeoff and deck moments, until it stops or falls. */
    private static LeapRun driveLeap(SceneBot bot, ServerPlayer fp, int cx, int padAbs, int standAbs) {
        boolean walking = true;
        NavigatorReading nav = bot.navigator();
        double minY = fp.getY();
        double prevX = fp.getX();
        double prevH = 0.0;
        double takeoffX = Double.NaN;
        double takeoffHeightBefore = Double.NaN;
        double takeoffHeightAfter = Double.NaN;
        int takeoffTick = -1;
        int lipTick = -1;
        int deckTick = -1;
        int fellTick = -1;
        int t = 0;
        String gapMove = null;
        String firstPlan = null;
        for (; t < 400 && walking; t++) {
            bot.tick();
            walking = bot.busy();
            nav = bot.navigator();
            final double h = Math.hypot(fp.getDeltaMovement().x, fp.getDeltaMovement().z);
            minY = Math.min(minY, fp.getY());
            if (firstPlan == null && nav.plan().map(PlanCursor::len).orElse(0) > 0) {
                firstPlan = NavWalk.trace(nav, "planTally");
            }
            if (lipTick < 0 && Mth.floor(fp.getX()) <= cx) {
                lipTick = t;
            }
            if (gapMove == null && fp.getX() < cx) {
                gapMove = nav.plan().flatMap(PlanCursor::move).orElse("null");
            }
            if (takeoffTick < 0 && fp.getY() > standAbs + 0.05) {
                takeoffTick = t;
                takeoffX = prevX;
                takeoffHeightBefore = prevH;
                takeoffHeightAfter = h;
            }
            if (deckTick < 0 && Mth.floor(fp.getX()) <= cx - GAP - 1 && Math.abs(fp.getY() - standAbs) <= 0.4) {
                deckTick = t;
            }
            // Stop the moment the player is in the void: a player that has fallen off spends the rest of the
            // budget asking A* about terrain 30 blocks down.
            if (fp.getY() < padAbs - 3) {
                fellTick = t;
                break;
            }
            prevX = fp.getX();
            prevH = h;
        }
        return new LeapRun(
                nav,
                minY,
                takeoffX,
                takeoffHeightBefore,
                takeoffHeightAfter,
                takeoffTick,
                lipTick,
                deckTick,
                fellTick,
                t,
                gapMove,
                firstPlan);
    }

    /**
     * <b>The anti-overfit arm.</b> A 12-cell launch pad and ten cells of run-up over two cells of lethal void.
     *
     * <ol>
     *   <li>it arrives at deck level without falling;
     *   <li><b>it spent no blocks</b> — it must not have bridged;
     *   <li><b>it crossed within {@value #LEAP_TICKS} ticks of reaching the lip.</b> The block count alone is fooled by
     *       a bot that places a block and then does not cross on it; the clock is what distinguishes them. Written so
     *       it <b>cannot be satisfied vacuously</b>: a run that never reaches the deck is a violation.
     * </ol>
     *
     * <p><b>If this arm is RED, the premise "a long run-up gets across" is itself false</b> — a finding about the
     * product. Do not lengthen the pad, shrink the gap or widen the tolerance to make it green.
     */
    @Test
    void parkourVoidLongRunway(
            Game game, @Plot.Centered @Plot.Size(x = 32, y = 96, z = 16) Plot plot, TestReporter reporter) {
        final int padLen = 12;
        final int spawnDx = 10;
        final int halfW = 1; // 3 cells wide: the End platform is not a plank
        final int standY = PAD_Y + 1;
        catchFloor(plot, halfW + 1);
        buildPadGapDeck(plot, 0, padLen, halfW);
        BlockPos goal = plot.at(-GAP - 6, standY, 0);

        Settings.pinUntimed(game)
                .set("allowPlace", true) // bridging is a legitimate way across
                .set("allowBreak", false) // digging around it is not
                .set("allowParkour4", false) // the gap is a parkour3; 4-cell leaps stay off
                .set("navigatorDebug", true);

        SceneBot bot = SceneBot.spawn(game, plot.at(spawnDx, standY, 0));
        final int cx = plot.origin().getX();
        final int cz = plot.origin().getZ();
        final int padAbs = plot.at(0, PAD_Y, 0).getY();
        final int standAbs = padAbs + 1;

        Leap leap = game.onServer(s -> {
            ServerPlayer fp = bot.player();
            final ServerLevel level = bot.level();
            SimProbes.grantWaterEffects(fp);
            stockCobblestone(fp);
            final int cobbleBefore = carrying(fp, Items.COBBLESTONE);
            bot.goTo(Targets.block(goal));

            final LeapRun run = driveLeap(bot, fp, cx, padAbs, standAbs);
            final int spent = cobbleBefore - carrying(fp, Items.COBBLESTONE);
            final boolean crossed = fp.getX() < cx - GAP - 0.5 && Math.abs(fp.getY() - standAbs) <= 0.4;
            final String st = NavWalk.step(bot);
            final BotDebugContracts.Hands hands = bot.body().hands();

            reporter.publishEntry(
                    "rig",
                    String.format(
                            Locale.ROOT,
                            "pad y=%d stand y=%d | pad x=[%d,%d] (%d cells) |"
                                    + " gap x=%d..%d (%d clear cells below, catch floor y=%d) | deck x<=%d | goal %s",
                            padAbs,
                            standAbs,
                            cx,
                            cx + padLen - 1,
                            padLen,
                            cx - 1,
                            cx - GAP,
                            VOID_DEPTH - 1,
                            padAbs - VOID_DEPTH,
                            cx - GAP - 1,
                            goal.toShortString()));
            reporter.publishEntry(
                    "takeoff.x",
                    run.takeoffTick() < 0
                            ? "never jumped"
                            : String.format(
                                    Locale.ROOT,
                                    "%.4f (lip cell x=%d, so the jump fired %.4f cells short of the lip)",
                                    run.takeoffX(),
                                    cx,
                                    run.takeoffX() - cx));
            reporter.publishEntry(
                    "takeoff.h",
                    run.takeoffTick() < 0
                            ? "never jumped"
                            : String.format(
                                    Locale.ROOT,
                                    "before %.4f -> after %.4f (a sprint-jump shows about 0.35; a x0.91 ratio is pure air decay)",
                                    run.takeoffHeightBefore(),
                                    run.takeoffHeightAfter()));
            reporter.publishEntry(
                    "takeoff.navigator",
                    run.nav().plan().flatMap(PlanCursor::parkourTakeoff).orElse("none"));
            reporter.publishEntry("gap.move", run.gapMove() == null ? "never got past the lip" : run.gapMove());
            reporter.publishEntry("gap.solidCells", String.valueOf(gapSolidCells(level, cx, cz, padAbs, halfW)));
            reporter.publishEntry(
                    "plan.first", run.firstPlan() == null ? "none - the run never held a path" : run.firstPlan());
            reporter.publishEntry("plan.last", NavWalk.trace(run.nav(), "planTally"));
            reporter.publishEntry("place.spent", spent + " cobblestone (started with " + cobbleBefore + ")");
            reporter.publishEntry(
                    "ticks",
                    String.format(
                            Locale.ROOT,
                            "ran %d | reached lip cell t=%s | stood on deck" + " t=%s | left the pad t=%s",
                            run.ticks(),
                            run.lipTick() < 0 ? NEVER : String.valueOf(run.lipTick()),
                            run.deckTick() < 0 ? NEVER : String.valueOf(run.deckTick()),
                            run.fellTick() < 0 ? "no" : String.valueOf(run.fellTick())));
            TestMod.LOG.info(
                    "[wd.parkourVoidLongRunway] step={} pos=({},{},{}) minY={} crossed={} spent={} takeoffX={}"
                            + " takeoffH={}->{} gapMove={} tLip={} tDeck={}",
                    st,
                    fp.getX(),
                    fp.getY(),
                    fp.getZ(),
                    run.minY(),
                    crossed,
                    spent,
                    run.takeoffX(),
                    run.takeoffHeightBefore(),
                    run.takeoffHeightAfter(),
                    run.gapMove(),
                    run.lipTick(),
                    run.deckTick());
            return new Leap(
                    run.minY(),
                    crossed,
                    spent,
                    run.lipTick(),
                    run.deckTick(),
                    hands.placeTally()
                            + String.format(
                                    Locale.ROOT,
                                    " | end step=%s pos=(%.3f,%.3f,%.3f)",
                                    st,
                                    fp.getX(),
                                    fp.getY(),
                                    fp.getZ()));
        });

        // Soft checks so every verdict is reported: "fell into the void" and "stood still on the lip" are opposite
        // outcomes and one merged line prints them the same.
        game.check(
                leap.minY() > padAbs - 3,
                "A must not fall: lowest y of the whole run " + leap.minY() + " (pad y=" + padAbs
                        + ", criterion minY > " + (padAbs - 3) + ")");
        game.check(
                leap.crossed(),
                "B must get across (criterion x < " + (cx - GAP - 0.5) + " and |y - " + standAbs
                        + "| <= 0.4; leaping and bridging both count, standing still does not): " + leap.tally());
        game.check(
                leap.spent() == 0,
                "C must have LEAPT, not bridged: " + leap.spent() + " cobblestone spent" + " (place.tally="
                        + leap.tally() + ")");
        game.check(
                leap.deckTick() >= 0 && leap.lipTick() >= 0 && leap.deckTick() - leap.lipTick() <= LEAP_TICKS,
                "D must have leapt FAST: from reaching the lip cell t=" + (leap.lipTick() < 0 ? NEVER : leap.lipTick())
                        + " to standing on the deck t=" + (leap.deckTick() < 0 ? NEVER : leap.deckTick()) + ", budget "
                        + LEAP_TICKS + " ticks (never reaching the deck is a violation too)");
    }

    /**
     * {@code allowParkourPlace}: a two-cell leap onto a cell with no floor, the block under it placed mid-air. A 1-wide
     * pad ends at x=0, x=-1 is void, and the landing cell x=-2 has no floor; its only neighbour is one block beside it
     * at z=+1, which is the place support ({@code ParkourPlace.eval}: {@code canParkourPlace()}, a runway, a real gap,
     * and {@code Move.hasPlaceSupport} for the landing floor) and the goal. No leap reaches that block from the pad, so
     * the way there is through the landing. (A goal on the floorless cell itself is snapped by {@code goto} to the
     * nearest standable cell.) The walk ends on the goal having spent one block, which sits under the landing cell.
     */
    @Test
    void parkourPlaceLeapsOntoItsOwnBlock(
            Game game, @Plot.Centered @Plot.Size(x = 32, y = 96, z = 16) Plot plot, TestReporter reporter) {
        final int standY = PAD_Y + 1;
        catchFloor(plot, 2);
        plot.fill(0, PAD_Y, 0, 9, PAD_Y, 0, Blocks.STONE); // launch pad, lip at x=0; x=-1 is void
        plot.place(-2, PAD_Y, 1, Blocks.STONE); // the support beside the landing floor, and the goal
        BlockPos floor = plot.at(-2, PAD_Y, 0);
        BlockPos goal = plot.at(-2, standY, 1);

        Settings settings = Settings.pinUntimed(game).set("allowBreak", false).set("allowParkour4", false);
        SceneBot bot = SceneBot.spawn(game, plot.at(6, standY, 0));
        bot.give(Items.COBBLESTONE, 16);
        settings.set("allowParkourPlace", true);

        int padAbs = plot.at(0, PAD_Y, 0).getY();
        int lipX = plot.at(0, PAD_Y, 0).getX();
        String[] gapMove = {null};
        double[] walk = game.onServer(s -> {
            ServerPlayer fp = bot.player();
            SimProbes.grantWaterEffects(fp);
            fp.getInventory().setSelectedSlot(0);
            bot.goTo(Targets.block(goal));
            double minY = fp.getY();
            int t = 0;
            for (; t < 400 && bot.busy(); t++) {
                bot.tick();
                minY = Math.min(minY, fp.getY());
                if (gapMove[0] == null && fp.getX() < lipX) {
                    gapMove[0] =
                            bot.navigator().plan().flatMap(PlanCursor::move).orElse("none");
                }
                if (fp.getY() < padAbs - 3) {
                    break;
                }
            }
            bot.park();
            return new double[] {minY, fp.getX(), fp.getY(), fp.getZ(), 16 - carrying(fp, Items.COBBLESTONE), t};
        });
        final boolean floorPlaced =
                game.onServer(s -> bot.level().getBlockState(floor).is(Blocks.COBBLESTONE));
        String walked = String.format(
                Locale.ROOT,
                "minY=%.2f end=(%.2f,%.2f,%.2f) spent=%d ticks=%d move past the lip=%s",
                walk[0],
                walk[1],
                walk[2],
                walk[3],
                (int) walk[4],
                (int) walk[5],
                gapMove[0]);
        reporter.publishEntry("walk", walked);
        game.check(walk[0] > padAbs - 1, "the bot fell during the leap: lowest y " + walk[0] + ", pad y " + padAbs);
        // Within a block of the goal's centre, at its height: the navigator calls a walk arrived at the edge of the
        // cell before it, which here is the placed block itself.
        game.check(
                Math.hypot(walk[1] - (goal.getX() + 0.5), walk[3] - (goal.getZ() + 0.5)) <= 1.0
                        && Math.abs(walk[2] - goal.getY()) <= 0.4,
                "the bot did not end standing at the goal " + goal.toShortString() + ": " + walked);
        game.check(
                (int) walk[4] == 1,
                "the leap spent " + (int) walk[4] + " blocks, not the one landing block: " + walked);
        game.check(floorPlaced, "no cobblestone under the landing cell " + floor.toShortString() + ": " + walked);
    }
}
