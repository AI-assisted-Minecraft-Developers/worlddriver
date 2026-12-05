package net.magicterra.worlddriver.bot.arbitration;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.magicterra.worlddriver.bot.behavior.BotState;
import net.magicterra.worlddriver.bot.behavior.CombatProcess;
import net.magicterra.worlddriver.bot.behavior.FightArea;
import net.magicterra.worlddriver.bot.world.ThreatScanner;
import net.magicterra.worlddriver.bot.world.WorldView;
import net.magicterra.worlddriver.config.ArbitrationConfig;
import net.magicterra.worlddriver.game.body.Body;
import net.minecraft.world.entity.LivingEntity;

/**
 * Phase C movement-channel chain (priority {@code COMBAT} 60, above the user task 50): hosts the {@link CombatProcess}
 * and decides when to bid for the channel.
 *
 * <p>Two activation sources:
 *
 * <ul>
 *   <li><b>Explicit</b> — {@code mc.bot.combat{mode,target}} calls {@link #engage}; the chain bids 60 until the
 *       {@link CombatProcess} reports the fight done (target dead / area clear), then clears its intent and hands the
 *       channel back to the suspended user task.
 *   <li><b>Auto</b> — with {@link ArbitrationConfig#autoFight} on, the chain bids 60 whenever a hostile scores at or
 *       above {@link ArbitrationConfig#autoFightThreatThreshold}, runs an ENGAGE clear, and drops to 0 when the area is
 *       quiet. {@link ArbitrationConfig#autoFightAnchor} keeps it near something.
 * </ul>
 *
 * <p>Like {@link RetreatChain}, this self-activates and self-deactivates via {@link #priority}; a higher chain
 * (retreat/dodge/panic) can preempt it mid-fight, and on resume it re-acquires its target and repaths from the new
 * position.
 */
public final class CombatChain implements Chain {
    private final BotState state;

    // Explicit intent, set by mc.bot.combat (null mode = no explicit intent).
    private volatile CombatProcess.Mode intentMode;

    private volatile Integer intentId;

    private volatile String intentType;

    /**
     * {@code force:true} on the mc.bot.combat verb overrides the frail-HP entry gate for THIS intent only (the agent
     * has explicitly accepted the risk).
     */
    private volatile boolean intentForce;

    private volatile FightArea intentArea; // where the explicit fight stays, or null

    private final BooleanSupplier taskHeld; // whether a user task waits to resume

    private FightArea autoArea; // autoFight's area, and the settings it was made from

    private String autoAnchor = "";

    private double autoRadius;

    private boolean autoWanted; // autoFight has something to fight; without, its process only walks back

    /**
     * An autoFight began inside its area and the bot has not been back at the anchor since. Kept through a dodge or a
     * retreat, which drop the process. One begun outside does not count: the bot was not guarding, and may be far off.
     */
    private boolean guarding;

    private CombatProcess process;

    /** The accepted action the explicit intent carries out, and what it reports when won. Client thread only. */
    private Ticket intentAction;

    private Object intentResult;

    /** Post-respawn autoFight suppression countdown (gap#68 grace). Tick thread only. */
    private int autoSuppressTicks;

    /** Creates the chain over {@code state}, the bot's shared state; {@code taskHeld} says a user task is held. */
    public CombatChain(BotState state, BooleanSupplier taskHeld) {
        this.state = state;
        this.taskHeld = taskHeld;
    }

    /**
     * Arm (or extend) the post-respawn grace: autoFight will not bid for {@code ticks} ticks. Does not affect an
     * explicit {@code mc.bot.combat} intent — that is the agent's own decision and is never suppressed.
     */
    public void suppressAutoFor(int ticks) {
        guarding = false; // a respawned bot is not sent back to where it died
        autoSuppressTicks = Math.max(autoSuppressTicks, ticks);
    }

    /** True while the post-respawn autoFight grace is still counting down. */
    public boolean autoSuppressed() {
        return autoSuppressTicks > 0;
    }

    /**
     * Tick the grace countdown by one. Called unconditionally from {@link #priority} every tick so it decays even while
     * some other chain holds the channel.
     */
    public void decayAutoSuppression() {
        if (autoSuppressTicks > 0) {
            autoSuppressTicks--;
        }
    }

    @Override
    public String name() {
        return "combat";
    }

    /**
     * Set an explicit combat intent (from the {@code mc.bot.combat} verb), with the frail-HP gate at default (not
     * forced). Delegates to the 4-arg overload.
     */
    public void engage(CombatProcess.Mode mode, Integer id, String type) {
        engage(mode, id, type, false);
    }

    /**
     * Set an explicit combat intent (from the {@code mc.bot.combat} verb). Resets the per-engagement telemetry and
     * forces a fresh process next tick.
     *
     * @param force gap#68-②: when true, overrides the frail-HP entry gate in {@link #bid} for this intent — the agent
     *     has explicitly accepted the risk of fighting at low HP.
     */
    public void engage(CombatProcess.Mode mode, Integer id, String type, boolean force) {
        engage(mode, id, type, force, null, null, null);
    }

    /**
     * {@link #engage} for an accepted action, which this chain ends: with {@code result} when the fight is won, failed
     * when it gives up or the health gate refuses it, superseded by the next explicit fight. A retreat or dodge that
     * interrupts the fight only pauses it. {@code area} is where the fight stays, or null. Client thread only.
     */
    public void engage(
            CombatProcess.Mode mode,
            Integer id,
            String type,
            boolean force,
            FightArea area,
            Ticket action,
            Object result) {
        Ticket prev = intentAction;
        intentAction = action;
        intentResult = result;
        if (prev != null) {
            if (action != null) {
                prev.supersede(action.id());
            } else {
                prev.cancelled(Ticket.Stop.REQUESTED);
            }
        }
        this.intentMode = mode;
        this.intentId = id;
        this.intentType = type;
        this.intentForce = force;
        this.intentArea = area;
        this.process = null;
        resetCounters();
        state.combat.beginRun(
                "combat " + mode.name().toLowerCase(java.util.Locale.ROOT) + (id != null ? " id=" + id : "")
                        + (type != null ? " type=" + type : ""),
                null);
    }

    /**
     * Drop any combat intent and release the channel (the {@code mc.bot.cancel} path). Telemetry is kept for a
     * post-mortem read, mirroring lastError. {@code body} is what the fight held inputs on, or null when there is none
     * to release.
     */
    public void standDown(Body body) {
        standDown(body, h -> h.cancelled(Ticket.Stop.REQUESTED));
    }

    /** {@link #standDown}, ending the explicit fight's action with {@code ending}. */
    public void standDown(Body body, Consumer<Ticket> ending) {
        this.intentMode = null;
        this.intentId = null;
        this.intentType = null;
        this.intentForce = false;
        this.intentArea = null;
        this.process = null;
        this.guarding = false;
        state.combat.active = false;
        if (body != null) {
            body.releaseControls();
            releaseUseKey(body);
        }
        endIntentAction(ending);
    }

    /** Stand down if the explicit fight is still {@code action}'s; false when that action has left. */
    public boolean cancelAction(Body body, Ticket action) {
        if (action == null || !action.equals(intentAction)) {
            return false;
        }
        standDown(body, h -> {});
        return true;
    }

    private void endIntentAction(Consumer<Ticket> ending) {
        Ticket a = intentAction;
        intentAction = null;
        intentResult = null;
        if (a != null) {
            ending.accept(a);
        }
    }

    /**
     * True while the chain has work — an explicit intent or a live process. Drives the
     * {@code mc.bot.status.combat.active} flag (awaitability).
     */
    public boolean engaged() {
        return intentMode != null || process != null;
    }

    @Override
    public float priority(Body body, WorldView w, BotState st) {
        decayAutoSuppression();
        float bid = bid(body);
        // Keep the status slot truthful EVERY tick (not just on engage). Without
        // this an explicit fight left combat.active stuck true after it finished
        // (the same stale-slot bug as the retreat reflex), and an AUTO fight never
        // set active at all (under-report) — both gave the agent a false read of
        // who owns movement. active == engaged() == "has a live fight".
        state.combat.active = engaged();
        return bid;
    }

    /**
     * Refuses to ENTER a fight on fragile HP. Pure and matrix-testable. {@code force} (explicit-intent only) overrides
     * the gate — the agent has accepted the risk.
     */
    public static boolean frailBlocked(float hp, float thr, boolean force) {
        return !force && hp <= thr;
    }

    private float bid(Body body) {
        LivingEntity p = body == null ? null : body.entity();
        if (p == null) {
            return 0f;
        }
        float hp = p.getHealth();
        if (intentMode != null) {
            if (frailBlocked(hp, ArbitrationConfig.combatFrailThreshold, intentForce)) {
                // Explicit kill order on fragile HP: refuse loudly instead of dying quietly.
                String why = "frail-abort: health " + hp + " is at or below combatFrailThreshold "
                        + ArbitrationConfig.combatFrailThreshold + "; pass force: true to fight anyway";
                standDown(body, h -> h.fail(why));
                state.combat.lastError = "frail-abort hp=" + hp;
                return 0f;
            }
            return Priorities.COMBAT;
        }
        // A body CombatProcess cannot fight with would take the channel and fail the fight on its first
        // tick, every tick; an explicit order is refused before it gets here.
        boolean canFight = body.attack().isPresent() && body.equipment().isPresent() && body.asPlayer() != null;
        if (ArbitrationConfig.autoFight && autoSuppressTicks == 0 && canFight) {
            if (frailBlocked(hp, ArbitrationConfig.combatFrailThreshold, false)) {
                // Auto-fight turned frail mid-swing: stand down LOUDLY; Retreat (>=100)
                // naturally takes over. This must live here in bid(), NOT in tick() —
                // once this bid returns 0 the scheduler interrupts the chain and never
                // ticks it again (tick() only runs on the winning chain), so a
                // tick()-side disengage would be unreachable and the exit silent.
                // Entering frail while NOT engaged stays quiet: simply don't bid.
                if (engaged()) {
                    boolean comesBack = guarding; // once its health is back
                    standDown(body);
                    guarding = comesBack;
                    state.combat.lastError = "frail-disengage";
                }
                return 0f;
            }
            FightArea area = autoArea();
            if (process != null && process.area() != area) {
                dropProcess(body, "the autoFight anchor changed");
            }
            if (area == null) {
                ThreatScanner.Threat top = state.threats.current().top();
                return top != null && top.score() >= ArbitrationConfig.autoFightThreatThreshold
                        ? Priorities.COMBAT
                        : 0f;
            }
            area.update(p);
            autoWanted = state.threats.current().threats().stream()
                    .anyMatch(t -> t.score() >= ArbitrationConfig.autoFightThreatThreshold
                            && area.allows(p, t.entity(), process != null && process.isWith(t.entity())));
            if (taskHeld.getAsBoolean()) {
                guarding = false; // the waiting task knows where to be
            }
            // With nothing left to fight the bot still walks back.
            if (autoWanted || guarding) {
                return Priorities.COMBAT;
            }
        } else if (!ArbitrationConfig.autoFight) {
            guarding = false;
        }
        return 0f;
    }

    /** Where {@code autoFight} stays, or null for anywhere; kept while the settings are, for what it remembers. */
    private FightArea autoArea() {
        String anchor = ArbitrationConfig.autoFightAnchor;
        double radius = ArbitrationConfig.autoFightRadius;
        if (!anchor.equals(autoAnchor) || radius != autoRadius) {
            autoAnchor = anchor;
            autoRadius = radius;
            guarding = false;
            autoArea = anchor.isBlank() ? null : FightArea.parse(anchor, radius);
        }
        return autoArea;
    }

    @Override
    public void tick(Body body, WorldView w, BotState st) {
        if (process == null) {
            if (intentMode != null) {
                process = new CombatProcess(intentMode, intentId, intentType, intentArea);
            } else {
                // Auto-fight: clear everything in range. Fresh engagement → reset stats.
                resetCounters();
                state.combat.startedAtMs = System.currentTimeMillis();
                FightArea area = autoArea();
                guarding |= area != null && area.holds(body.entity());
                process = new CombatProcess(CombatProcess.Mode.ENGAGE, null, null, area);
            }
            process.attach(st);
        }
        process.fightOn(intentMode != null || process.area() == null || autoWanted);
        boolean done = process.tick(body, w, st);
        if (done) {
            String failure = process.failure();
            process = null;
            guarding = false;
            // An explicit intent is one-shot: fulfilled → clear it so priority drops.
            // Auto-fight leaves intent null; priority re-evaluates next tick.
            if (intentMode != null) {
                intentMode = null;
                intentId = null;
                intentType = null;
                intentForce = false;
                intentArea = null;
                Object result = intentResult;
                endIntentAction(h -> {
                    if (failure != null) {
                        h.fail(failure);
                    } else if (result != null) {
                        h.succeed(result);
                    } else {
                        h.succeed();
                    }
                });
            }
            body.releaseControls();
        }
        // Reflect liveness immediately (so a finished fight clears active this tick,
        // not one tick late via priority()).
        state.combat.active = engaged();
    }

    /**
     * Preempted by a higher chain (retreat/dodge/panic): stop steering and drop the process so resume re-acquires the
     * target and repaths. Intent is preserved so the fight continues once the higher chain stands down. gap#72-①:
     * dropped via the unified lifecycle (onCancelled fires) but with NO slot — state.combat is recomputed from
     * engaged() every tick, so it never orphans.
     */
    @Override
    public void onInterrupt(Body body, Chain by) {
        dropProcess(body, "preempted by " + (by != null ? by.name() : "unknown"));
    }

    private void dropProcess(Body body, String why) {
        process = ChainProcessLifecycle.drop(process, null, ChainProcessLifecycle.INTERRUPTED, why);
        if (body != null) {
            body.releaseControls();
            releaseUseKey(body);
        }
    }

    @Override
    public void onResume() {
        // The fight carries on from the state it already holds, so there is nothing to restore here.
    }

    @Override
    public String episodePhase() {
        return engaged() ? "ENGAGED" : null;
    }

    @Override
    public void cancelEpisode(Body body, String reason) {
        if (engaged()) {
            standDown(body);
            state.combat.lastError = reason;
        }
    }

    /**
     * Drop the use intent the {@link CombatProcess} holds while drawing a bow. {@link Body#releaseControls()}
     * deliberately omits it (the idle path runs it AFTER the shield/heal/eat reflexes set the intent, so clearing it
     * there would clobber them every tick); but on a combat preempt/stand-down the bow draw must drop, or the bot flees
     * with the bow still held — CombatProcess's own release path is bypassed once the process is detached.
     */
    private static void releaseUseKey(Body body) {
        body.equipment().ifPresent(h -> h.commandUseItem(false));
    }

    private void resetCounters() {
        state.combatSwings = 0;
        state.combatWellTimed = 0;
        state.combatCrits = 0;
        state.combatKills = 0;
        state.combatBlocked = 0;
    }
}
