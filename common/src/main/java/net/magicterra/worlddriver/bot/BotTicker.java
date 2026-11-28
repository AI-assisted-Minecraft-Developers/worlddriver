package net.magicterra.worlddriver.bot;

import java.util.concurrent.CopyOnWriteArrayList;
import net.magicterra.worlddriver.api.action.ActionRegistry;
import net.magicterra.worlddriver.api.methods.shared.Responses;
import net.magicterra.worlddriver.bot.planning.PathFinder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * Phase 2 registry: the server-tick driver of every registered {@link Bot}. The platform calls {@link #tickAll()} once
 * per server tick (from {@code ServerTickEvent.Post}). A bot stays on the list when its task ends — an idle bot's
 * reflexes keep it alive — and leaves it when it is {@link #unregister}ed, when its entity has been removed from the
 * world (its action ends as {@code bot_removed}), or when its tick throws, so a single faulty agent can never wedge the
 * whole server tick.
 *
 * <p>This is the seam that makes agent driving headless: the same Navigator loop the arenas exercise now runs
 * autonomously on the dedicated-server tick, with no {@code LocalPlayer} / client involved.
 *
 * <p>MIGRATION (P1.6 Task 1): this is the SINGLE registry, shared by every loader, so the {@code /worlddriver server}
 * command ({@link BotCommand}) and the dogfood scenes land in the same list that {@code WorldDriverEvents}' server-tick
 * handler drives.
 *
 * <p>The list holds {@link Bot}s rather than {@link PlayerBot}s, so a driver over a controlled entity that is not a
 * player rides the same tick and the same crash guard.
 */
public final class BotTicker {

    // Declared as the concrete class: addIfAbsent exists only on CopyOnWriteArrayList.
    @SuppressWarnings("PMD.LooseCoupling")
    private static final CopyOnWriteArrayList<Bot> ACTIVE = new CopyOnWriteArrayList<>();

    // The server tick loads this class before any driver can search, so the planner's stall rows
    // count drivers from the first one on.
    static {
        PathFinder.driverCount = BotTicker::activeCount;
    }

    private BotTicker() {}

    /** Puts {@code d} on the tick list; a bot already on it stays where it is. */
    public static void register(Bot d) {
        ACTIVE.addIfAbsent(d);
    }

    /** Takes {@code d} off the tick list; its task is left as it is. */
    public static void unregister(Bot d) {
        ACTIVE.remove(d);
    }

    /** Whether {@code d} is on the tick list, idle or not. */
    public static boolean isRegistered(Bot d) {
        return ACTIVE.contains(d);
    }

    /**
     * How many registered bots are on a task. An idle bot is ticked but not counted, so a caller waiting for the tasks
     * it started reads zero when they have ended.
     */
    public static int activeCount() {
        int n = 0;
        for (Bot d : ACTIVE) {
            if (d.busy()) {
                n++;
            }
        }
        return n;
    }

    /** How many bots are on the tick list, idle or not. */
    public static int size() {
        return ACTIVE.size();
    }

    /** The bots on the tick list now. */
    public static java.util.List<Bot> all() {
        return java.util.List.copyOf(ACTIVE);
    }

    /** Empties the tick list without ending any bot's task. */
    public static void clear() {
        ACTIVE.clear();
    }

    /**
     * Whether a bot's entity has left the world for good. A player twenty ticks dead has been removed from its level
     * but is still on the server, waiting to respawn, and its bot drives the player that replaces it.
     */
    private static boolean gone(LivingEntity e) {
        return e == null
                || e.isRemoved()
                        && !(e instanceof ServerPlayer p
                                && p.isDeadOrDying()
                                && p.level().getServer().getPlayerList().getPlayer(p.getUUID()) == p);
    }

    /** Advance every registered bot one tick; drop the ones whose entity is gone, and the crashed. */
    public static void tickAll() {
        for (Bot d : ACTIVE) {
            if (gone(d.entity())) {
                ACTIVE.remove(d);
                // Nothing ticks its task again, so the action a caller waits on ends here.
                ActionRegistry.GLOBAL.cancelBot(d.id(), Responses.CancelReason.BOT_REMOVED);
                d.entityRemoved();
                continue;
            }
            try {
                d.tick();
            } catch (Throwable t) {
                net.magicterra.worlddriver.config.Mod.LOG.error("[BotTicker] driver crashed, removing", t);
                ACTIVE.remove(d); // a crashed driver must not wedge the server tick
                try {
                    d.crashed(t);
                } catch (Throwable again) {
                    net.magicterra.worlddriver.config.Mod.LOG.error(
                            "[BotTicker] ending the crashed driver's task failed", again);
                }
            }
        }
    }
}
