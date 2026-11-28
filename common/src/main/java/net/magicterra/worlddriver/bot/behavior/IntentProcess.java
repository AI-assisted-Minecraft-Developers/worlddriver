package net.magicterra.worlddriver.bot.behavior;

import java.util.ArrayList;
import java.util.List;
import net.magicterra.worlddriver.bot.control.Locomotor;
import net.magicterra.worlddriver.bot.control.Navigator;
import net.magicterra.worlddriver.bot.control.NavigatorSettings;
import net.magicterra.worlddriver.bot.planning.PathFinder;
import net.magicterra.worlddriver.bot.rules.Constraint;
import net.magicterra.worlddriver.bot.rules.CostModifier;
import net.magicterra.worlddriver.bot.rules.Goal;
import net.magicterra.worlddriver.bot.rules.ProfileRisk;
import net.magicterra.worlddriver.bot.rules.RiskAt;
import net.magicterra.worlddriver.bot.rules.SearchProfile;
import net.magicterra.worlddriver.bot.rules.constraints.LeashHardRadius;
import net.magicterra.worlddriver.bot.rules.constraints.SightExposure;
import net.magicterra.worlddriver.bot.rules.modifiers.LeashAnchor;
import net.magicterra.worlddriver.bot.world.WorldView;
import net.magicterra.worlddriver.game.body.Body;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The generic navigation process for the LLM navigation intent layer: drives the {@link Navigator} toward an
 * {@link Intent}'s target. Supersedes the old {@code GotoProcess} — the {@code mc.bot.goto} verb, replay installs, and
 * the server-side {@code Body} proof all build an {@link Intent} and start this process. Phase A1 handles a static
 * target (behavior-identical to the old goto); later phases add dynamic/derived targets, cost modifiers, capability
 * profiles, and constraints.
 *
 * <p>{@code kind()} stays {@code "goto"} so the {@link BotState#mc_goto} slot, status reporting, and
 * {@code UserTaskChain} mapping are unchanged.
 */
public final class IntentProcess implements BotProcess, Navigating {
    private static final Logger LOG = LoggerFactory.getLogger("WorldDriver");

    /**
     * {@code endReason} for a run that ended because the bot left the world its goal was set in.
     *
     * <p><b>Distinct from both of the two verdicts it used to be indistinguishable from</b>, which is the whole reason
     * it is a third value rather than a flavour of {@code path-consumed}: "arrived", "could not get there" and "the
     * goal is not in this world any more" want three different things from the caller, and only the last one means the
     * goal itself has stopped meaning anything.
     */
    public static final String DIMENSION_CHANGED = "dimension-changed";

    private static final int ANCHOR_RESOLVE_MIN_TICKS = 20;

    private static final double ANCHOR_DIRTY_DIST_SQ = 2 * 2;

    private final Intent intent;

    private final Navigator navigator;

    /**
     * Which of {@link Intent#targets()} the navigator is on. The waypoints ({@code route.via}) come first; arriving at
     * one moves to the next, and only the last one ends the process.
     */
    private int leg;

    /**
     * The dimension the goal's coordinates belong to, latched on the first tick that has a player. Not taken in
     * {@link #attach} because that is handed a {@link BotState} and no {@code Body}.
     */
    private ResourceKey<Level> plannedIn;

    /**
     * The route events of this intent (null when the route declared nothing to report on), judged once per finished
     * deep search: {@link #searchesJudged} is the navigator's count the last judgement saw. Dies with the intent, as
     * the exposure memory it keeps should.
     */
    private final RouteEvents events;

    private final RiskAt risk;

    private int searchesJudged;

    private BlockPos lastAnchor; // last solved anchor block (null = not yet solved)

    private int ticksSinceAnchorSolve; // rate limiter

    private String failure;

    /**
     * The navigator driving this intent, for its
     * {@link net.magicterra.worlddriver.bot.control.NavigatorInspector#tallies()}: a scene that holds the process reads
     * the counts of the player it handed the process to, on either helm.
     */
    @Override
    public Navigator navigator() {
        return navigator;
    }

    /** Creates a process for {@code intent} that reports no route events. */
    public IntentProcess(Intent intent) {
        this(intent, (type, pos, data) -> {});
    }

    /** Creates a process for {@code intent} that sends its route events to {@code emitter}. */
    public IntentProcess(Intent intent, RouteEvents.Emitter emitter) {
        this.intent = intent;
        this.navigator = new Navigator(NavigatorSettings.named("goto").withProfile(intent.searchProfile()));
        navigator.start(intent.targets().get(0));
        navigator.passThrough = intent.targets().size() > 1;
        boolean conditions = !intent.bias().isEmpty() || !intent.constraints().isEmpty();
        boolean sight = intent.bias().stream().anyMatch(m -> m instanceof SightExposure)
                || intent.constraints().stream().anyMatch(c -> c instanceof SightExposure);
        events = conditions ? new RouteEvents(intent.constraintNames(), true, sight, emitter) : null;
        risk = sight ? new ProfileRisk(intent.searchProfile()) : null;
    }

    /** Judges the route events for a deep search the navigator finished since the last tick. */
    private void judgeSearch(BlockPos foot) {
        if (events == null) {
            return;
        }
        events.tick();
        int n = navigator.inspect().tallies().searches;
        if (n == searchesJudged) {
            return;
        }
        searchesJudged = n;
        PathFinder.Result res = navigator.inspect().tallies().lastResult;
        PathFinder.Search search = navigator.inspect().tallies().lastSearch;
        events.onSearch(
                res, intent.targets().get(leg), foot, leg, risk, search == null ? null : () -> search.taxTotals(res));
    }

    /** The Intent this process drives — the preview/adoption and the route events read it. */
    public Intent intent() {
        return intent;
    }

    /** Zero-based index of the goal the navigator is on; {@code targets().size() - 1} is the goal proper. */
    public int leg() {
        return leg;
    }

    @Override
    public String kind() {
        return "goto";
    }

    @Override
    public void attach(BotState st) {
        Goal goal = intent.target();
        BlockPos target = goal instanceof Goal.Block b
                ? b.target()
                : goal instanceof Goal.Near n
                        ? n.target()
                        : goal instanceof Goal.TwoBlocks t
                                ? t.target()
                                : goal instanceof Goal.GetToBlock g ? g.target() : null;
        st.mc_goto.beginRun(goal.toString(), target);
    }

    /**
     * Written against {@code Body}: drives the client LocalPlayer (via the BotProcess bridge) or a server FakePlayer
     * (PlayerBot) identically — pure movement, so it just hands the Navigator the same {@code Body}.
     */
    @Override
    public boolean tick(Body a, WorldView w, BotState st) {
        LivingEntity body = a.entity();
        ResourceKey<Level> here = body == null ? null : body.level().dimension();
        if (here != null) {
            if (plannedIn == null) {
                plannedIn = here;
            } else if (!plannedIn.equals(here)) {
                return crossedOut(st, here);
            }
        }
        EntityLeash el = intent.entityLeash();
        if (el != null) {
            trackAnchor(a, el);
        }
        final Locomotor.Status s = navigator.tick(a, w);
        judgeSearch(body == null ? null : body.blockPosition());
        publishProgress(st, w, body);
        if (s == Locomotor.Status.MOVING) {
            return false;
        }
        // A waypoint reached: on to the next goal. start resets the navigator's path and every
        // per-goal latch, so the next segment plans afresh from where the bot stands; the search
        // profile (the route's conditions) carries over untouched. A segment that fell short ends
        // the whole intent, a give-up that stopped as ARRIVED included — a waypoint the bot did not
        // reach is the caller's condition unmet, not a detour to take silently.
        String shortfall = navigator.result().reason();
        int last = intent.targets().size() - 1;
        if (shortfall == null && leg < last) {
            leg++;
            LOG.info(
                    "[IntentProcess] via {} reached, segment {}/{} → {}",
                    intent.targets().get(leg - 1),
                    leg + 1,
                    intent.targets().size(),
                    intent.targets().get(leg));
            navigator.start(intent.targets().get(leg));
            navigator.passThrough = leg < last;
            st.mc_goto.goal = intent.targets().get(leg).toString();
            return false;
        }
        if (s == Locomotor.Status.FAILED) {
            st.mc_goto.lastError = navigator.result().reason();
        }
        st.mc_goto.goalReached = navigator.result().goalReached();
        st.mc_goto.endReason = navigator.result().endReason();
        st.mc_goto.finalDist = navigator.result().finalDist();
        st.mc_goto.reset();
        failure = shortfall == null || leg == last
                ? shortfall
                : "waypoint " + (leg + 1) + " of " + last + ": " + shortfall;
        return true;
    }

    /** Re-solves the dynamic anchor of an entity leash, at most once per {@link #ANCHOR_RESOLVE_MIN_TICKS}. */
    private void trackAnchor(Body a, EntityLeash el) {
        ticksSinceAnchorSolve++;
        if (lastAnchor == null || ticksSinceAnchorSolve >= ANCHOR_RESOLVE_MIN_TICKS) {
            // Reset on every SCAN attempt, not just dirty hits — the AABB entity scan is
            // the cost being rate-limited. (Un-latched lastAnchor==null still scans every
            // tick via the OR, so we latch onto a late-appearing anchor promptly.)
            ticksSinceAnchorSolve = 0;
            LivingEntity self = a.entity();
            Entity anchor = self != null ? EntityFind.nearest(self.level(), self, el.entity()) : null;
            if (anchor != null) {
                BlockPos ab = anchor.blockPosition();
                if (lastAnchor == null || ab.distSqr(lastAnchor) > ANCHOR_DIRTY_DIST_SQ) {
                    LOG.info(
                            "[IntentProcess] anchor re-solve: {} -> {} (was {}), repath",
                            el.entity(),
                            ab.toShortString(),
                            lastAnchor == null ? "first" : lastAnchor.toShortString());
                    lastAnchor = ab;
                    navigator.replan(profileWith(el, ab));
                }
            }
            // anchor==null → stale lastAnchor keeps governing; tolerated, not fatal.
        }
    }

    /** Copies this tick's navigator readings onto the goto slot. */
    private void publishProgress(BotState st, WorldView w, LivingEntity body) {
        st.mc_goto.pathLen = navigator.pathLen();
        st.mc_goto.pathStep = navigator.pathStep();
        // LATCH THE FIRST PLAN, ONCE. See BotState.ProcessSlot.firstPlan: everything else in this
        // slot is a live value, and a walk that ends where the bot should never have been reports
        // the planning of THAT place. Latched on the first tick that actually holds a path, so it
        // records the plan the run started from rather than the one it died in.
        if (st.mc_goto.firstPlan == null && navigator.pathLen() > 0) {
            st.mc_goto.firstPlan = "bot at "
                    + (body == null ? "?" : body.blockPosition().toShortString())
                    + " firstMove=" + navigator.inspect().pathMove()
                    + " firstNode="
                    + (navigator.inspect().pathNode() == null
                            ? "?"
                            : navigator.inspect().pathNode().toShortString())
                    + "; smoothed: " + navigator.inspect().planTally()
                    + "; before smoothing: " + navigator.inspect().rawPlanTally()
                    + "; terrain along the path: " + navigator.inspect().planTerrain(w)
                    + "; cell by cell: " + navigator.inspect().planSpans(w, 4)
                    + "; smoothing self-audit: "
                    + net.magicterra.worlddriver.bot.control.route.PathSmoothing.smoothingAudit();
        }
        // Published from the SAME tick as the two counters above, so a reader cannot pair a step
        // index with a node the navigator had already moved past. See BotState.ProcessSlot.pathNode.
        st.mc_goto.pathNode = navigator.inspect().pathNode();
        st.mc_goto.pathMove = navigator.inspect().pathMove();
        // Same tick, same reason (see BotState.ProcessSlot.driveTag): whether this tick reached the
        // drive tail at all is what separates "the edge guard said no" from "the edge guard never
        // ran", and only the navigator knows.
        if (!"none".equals(navigator.inspect().parkourTakeoff())) {
            st.mc_goto.parkourTakeoff = navigator.inspect().parkourTakeoff();
        }
        st.mc_goto.driveTag = navigator.inspect().driveTag();
        st.mc_goto.jumpTag = navigator.inspect().jumpTag();
    }

    @Override
    public String failure() {
        return failure;
    }

    /**
     * The bot changed worlds under a goal that was set in the old one: stop, and say which of the three things
     * happened.
     *
     * <h2>Why a walk must not survive a portal</h2>
     *
     * <p>A {@link Goal}'s coordinates are dimension-scoped. Nothing in the navigator knows that, so a process that
     * keeps ticking after a transfer plans a route across the NEW world's terrain toward the OLD world's numbers — and
     * then drives the bot along it. Measured on rung 19, 2026-08-17: the End crossing happened inside a 1200-tick
     * {@code settle} aimed at the stronghold's portal cell {@code -1092,25,1314}. Vanilla delivered the bot correctly
     * onto the 5x5 arrival platform at {@code 100,49,0} — {@code platform.obsidian = 25/25} proves the platform was
     * there — and the navigator, still pushing toward an overworld coordinate a thousand blocks away, walked it
     * straight off the edge. Two runs, {@code arrived.at = 87,-4376,-1} and {@code 84,-4290,4}: different landing
     * spots, which is what a bot that WALKED off looks like and not what a mis-delivered teleport looks like.
     *
     * <h2>Why it is stopped rather than re-aimed or waited out</h2>
     *
     * <p>Re-aiming would mean this class deciding where the bot should go in a world it was never told about — the
     * caller set that goal, and only the caller knows what it meant. Waiting "a few more ticks" waits for an event that
     * cannot happen: the goal will never become reachable because it does not exist here. So the honest move is to end
     * the run, and to end it with a verdict the caller can act on.
     *
     * <p><b>{@code finalDist} stays −1 deliberately.</b> {@code goal.estimate(foot)} would happily return a number
     * here, and that number would be the distance from the bot in this world to another world's coordinates — an
     * evidence row asserting a quantity that does not exist. There is no distance to report, so none is reported.
     */
    private boolean crossedOut(BotState st, ResourceKey<Level> here) {
        // Fire the pathfinder's terminal so an in-flight path archive is flushed for the partial run,
        // exactly as an external cancel does. Without it the trace for this run is never closed.
        navigator.cancel(DIMENSION_CHANGED);
        st.mc_goto.goalReached = false;
        st.mc_goto.endReason = DIMENSION_CHANGED;
        st.mc_goto.lastError = "goal was set in " + plannedIn.identifier()
                + ", the bot is now in " + here.identifier()
                + " — those coordinates mean nothing here, so the walk was stopped rather than "
                + "re-aimed (a goal belongs to whoever set it)";
        st.mc_goto.finalDist = -1;
        failure = st.mc_goto.lastError;
        st.mc_goto.reset();
        LOG.info(
                "[IntentProcess] {} → {}: goal {} abandoned, {}",
                plannedIn.identifier(),
                here.identifier(),
                intent.target(),
                DIMENSION_CHANGED);
        return true;
    }

    /**
     * Resumed after preemption — discard the stale path and repath from where the bot ended up (it may have been
     * knocked back while suspended).
     */
    @Override
    public void onResume() {
        navigator.replan();
    }

    /**
     * Cancelled before arriving (mc.bot.cancel / superseded): fire the Navigator's pathfinder terminal so an
     * in-progress path archive is flushed for the partial run.
     */
    @Override
    public void onCancelled(String reason) {
        navigator.cancel(reason);
    }

    /**
     * Rebuild the search profile with a leash modifier/constraint at the anchor's CURRENT cell centre — the only
     * mutable seam of the dynamic anchor.
     */
    private SearchProfile profileWith(EntityLeash el, BlockPos anchor) {
        double ax = anchor.getX() + 0.5;
        double ay = anchor.getY();
        double az = anchor.getZ() + 0.5;
        List<CostModifier> bias = intent.bias();
        List<Constraint> cons = intent.constraints();
        if (el.hard()) {
            List<Constraint> c2 = new ArrayList<>(cons);
            c2.add(new LeashHardRadius(ax, ay, az, el.radius()));
            return new SearchProfile(bias, intent.capability(), c2);
        }
        List<CostModifier> b2 = new ArrayList<>(bias);
        b2.add(new LeashAnchor(ax, ay, az, el.radius(), el.weight()));
        return new SearchProfile(b2, intent.capability(), cons);
    }
}
