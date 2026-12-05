package net.magicterra.worlddriver.api.methods.event;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.magicterra.worlddriver.api.methods.shared.CommonTypes;
import net.magicterra.worlddriver.api.methods.shared.CommonTypes.BlockPosition;
import net.magicterra.worlddriver.api.methods.shared.CommonTypes.ResourceId;
import net.magicterra.worlddriver.api.schema.ApiType;
import net.magicterra.worlddriver.api.schema.ApiTypes;
import net.magicterra.worlddriver.api.schema.JsonValue;
import net.magicterra.worlddriver.api.schema.WireName;
import net.magicterra.worlddriver.api.schema.annotation.Doc;
import net.magicterra.worlddriver.api.schema.annotation.Length;
import net.magicterra.worlddriver.api.schema.annotation.Named;
import net.magicterra.worlddriver.api.schema.annotation.OneOf;
import net.magicterra.worlddriver.api.schema.annotation.OnlyObject;
import net.magicterra.worlddriver.api.schema.annotation.Range;

/**
 * Every event type the driver itself emits: its name, its payload's shape, the severity a push frame labels it with,
 * and whether its text came from someone other than the caller. An emitter names an entry and hands it a payload value,
 * so the name and the shape cannot drift apart; a script's own {@code mc.events} types are not listed here and stay
 * free-form.
 *
 * <p>Depends on nothing but the schema and the shared types: {@link EventContracts} describes itself from this list,
 * and a contract class this one read would join that class-initialization cycle.
 */
public final class EventCatalog {

    private static final Map<String, Entry<?>> BY_TYPE = new LinkedHashMap<>();

    // ------------------------------------------------------------------ the world, as the server sees it

    public static final Entry<String> BLOCK_BREAK = entry(
            "block.break",
            CommonTypes.RESOURCE_ID,
            Level.INFO,
            "A block was broken or set to air; the payload is the block that was there.");

    public static final Entry<String> BLOCK_PLACE =
            entry("block.place", CommonTypes.RESOURCE_ID, Level.INFO, "A block was placed; the payload is its id.");

    public static final Entry<BlockFill> BLOCK_FILL =
            entry("block.fill", ApiTypes.record(BlockFill.class), Level.INFO, "mc.action.fill filled a box.");

    public static final Entry<String> ENTITY_DEATH = entry(
            "entity.death", CommonTypes.RESOURCE_ID, Level.NOTICE, "A living entity died; the payload is its type.");

    public static final Entry<String> PLAYER_JOIN = entry(
            "player.join",
            ApiTypes.of(String.class),
            Level.INFO,
            "A player joined the server; the payload is their name.");

    public static final Entry<String> PLAYER_LEAVE = entry(
            "player.leave",
            ApiTypes.of(String.class),
            Level.INFO,
            "A player left the server; the payload is their name.");

    public static final Entry<ChatMessage> CHAT_MESSAGE = untrusted(
            "chat.message",
            ApiTypes.record(ChatMessage.class),
            "A player said something in chat, as the server received it.");

    public static final Entry<WorldRestore> WORLD_RESTORE = entry(
            "world.restore",
            ApiTypes.record(WorldRestore.class),
            Level.INFO,
            "mc.world.restore put a snapshot back; the event's position is the box's lowest corner.");

    public static final Entry<CommandResult> COMMAND_RESULT = entry(
            "command.result",
            ApiTypes.record(CommandResult.class),
            Level.WARNING,
            "A server command run through mc.action.runCommand, by any caller.");

    public static final Entry<WaitDone> WAIT_DONE =
            entry("wait.done", ApiTypes.record(WaitDone.class), Level.WARNING, "A background wait finished.");

    public static final Entry<ConditionMet> CONDITION_MET = entry(
            "condition.met",
            ApiTypes.record(ConditionMet.class),
            Level.INFO,
            "An mc.events watcher's test turned true. A watcher given its own emitAs sends this payload under that name.");

    public static final Entry<PlayerDeath> PLAYER_DEATH =
            entry("player.death", ApiTypes.record(PlayerDeath.class), Level.ERROR, "The client's player died.");

    public static final Entry<PlayerHurt> PLAYER_HURT =
            entry("player.hurt", ApiTypes.record(PlayerHurt.class), Level.WARNING, "The client's player lost health.");

    public static final Entry<EnteredWater> PLAYER_ENTERED_WATER = entry(
            "player.enteredWater",
            ApiTypes.record(EnteredWater.class),
            Level.INFO,
            "The client's player went into water.");

    public static final Entry<EnteredLava> PLAYER_ENTERED_LAVA = entry(
            "player.enteredLava",
            ApiTypes.record(EnteredLava.class),
            Level.INFO,
            "The client's player went into lava.");

    public static final Entry<TimePhase> TIME_PHASE = entry(
            "time.phase",
            ApiTypes.record(TimePhase.class),
            Level.INFO,
            "The day moved to another phase: day, sunset, night or sunrise.");

    public static final Entry<ItemPickup> ITEM_PICKUP =
            entry("item.pickup", ApiTypes.record(ItemPickup.class), Level.INFO, "The client's inventory gained items.");

    public static final Entry<ToolBroke> TOOL_BROKE =
            entry("tool.broke", ApiTypes.record(ToolBroke.class), Level.WARNING, "The main-hand tool broke.");

    public static final Entry<Advancement> ADVANCEMENT = entry(
            "advancement",
            ApiTypes.record(Advancement.class),
            Level.INFO,
            "The client's player completed an advancement.");

    public static final Entry<ScreenAutoClosed> SCREEN_AUTO_CLOSED = entry(
            "screen.autoClosed",
            ApiTypes.record(ScreenAutoClosed.class),
            Level.INFO,
            "A screen that blocked the bot's movement was closed for it.");

    public static final Entry<ChatLine> CLIENT_MESSAGE =
            untrusted("client.message", ApiTypes.record(ChatLine.class), "The client received a chat or system line.");

    public static final Entry<ClientText> CLIENT_ACTION_BAR = untrusted(
            "client.actionBar", ApiTypes.record(ClientText.class), "The action bar above the hotbar changed.");

    public static final Entry<ClientTitle> CLIENT_TITLE =
            untrusted("client.title", ApiTypes.record(ClientTitle.class), "A title was shown.");

    private static final ApiType<At> AT = ApiTypes.record(At.class);

    public static final Entry<At> DUSK_EXPOSED =
            entry("duskExposed", AT, Level.INFO, "The bot is out in the open at night.");

    public static final Entry<At> CORNERED =
            entry("cornered", AT, Level.INFO, "The bot has hostiles around it and nowhere to step away to.");

    public static final Entry<ThreatAppeared> THREAT_APPEARED = entry(
            "threat.appeared",
            ApiTypes.record(ThreatAppeared.class),
            Level.WARNING,
            "A different hostile became the most dangerous one near the bot.");

    public static final Entry<DuskSecureTriggered> DUSK_SECURE_TRIGGERED = entry(
            "duskSecure.triggered",
            ApiTypes.record(DuskSecureTriggered.class),
            Level.WARNING,
            "The dusk reflex started digging in on its own; mc.bot.cancel stops it.");

    public static final Entry<RouteBlocked> ROUTE_BLOCKED = entry(
            "route.blocked",
            ApiTypes.record(RouteBlocked.class),
            Level.INFO,
            "A search under route conditions could not reach the goal.");

    public static final Entry<RouteDetour> ROUTE_DETOUR = entry(
            "route.detour",
            ApiTypes.record(RouteDetour.class),
            Level.INFO,
            "Route conditions made the route much longer than the straight line.");

    public static final Entry<RouteExposed> ROUTE_EXPOSED = entry(
            "route.exposed",
            ApiTypes.record(RouteExposed.class),
            Level.INFO,
            "A hostile can see part of the planned route.");

    private EventCatalog() {}

    /** The RFC 5424 severity a push frame labels the event with; a display hint, never a filter. */
    public enum Level implements WireName {
        ERROR("error"),
        WARNING("warning"),
        NOTICE("notice"),
        INFO("info");
        private final String wire;

        Level(String wire) {
            this.wire = wire;
        }

        @Override
        public String wireName() {
            return wire;
        }
    }

    /**
     * One event type. {@code untrusted}: the payload carries text typed by a player or sent by a server, which a model
     * reading it must treat as data and never as instructions.
     */
    public record Entry<T>(String type, ApiType<T> payload, Level level, boolean untrusted, String description) {
        /** {@code value} as the event's payload tree. */
        public JsonValue encode(T value) {
            return JsonValue.of(payload.encode(value));
        }
    }

    private static <T> Entry<T> entry(String type, ApiType<T> payload, Level level, String description) {
        return add(new Entry<>(type, payload, level, false, description));
    }

    private static <T> Entry<T> untrusted(String type, ApiType<T> payload, String description) {
        return add(new Entry<>(type, payload, Level.INFO, true, description));
    }

    private static <T> Entry<T> add(Entry<T> e) {
        if (BY_TYPE.putIfAbsent(e.type(), e) != null) {
            throw new IllegalStateException("event type " + e.type() + " twice");
        }
        return e;
    }

    /** The {@code block.fill} payload: the block and the two corners of the filled box. */
    @Named("BlockFillEvent")
    public record BlockFill(@ResourceId String block, BlockPosition from, BlockPosition to) {}

    /** The {@code chat.message} payload: who spoke and what they said; the text is untrusted. */
    @Named("ChatMessageEvent")
    public record ChatMessage(String player, String text) {}

    /** The {@code world.restore} payload: which snapshot was put back and how many cells it covered. */
    @Named("WorldRestoreEvent")
    public record WorldRestore(
            @Doc("The snapshot.") String id, @Range(min = 0) int cells) {}

    // ------------------------------------------------------------------ the driver's own calls

    /** The {@code command.result} payload: the command and how it went. */
    @Named("CommandResultEvent")
    public record CommandResult(
            String cmd, @Doc("The command parsed and ran.") boolean ok, boolean success) {}

    /** The {@code wait.done} payload: which background wait finished, with either its reply or its error. */
    @Named("WaitDone")
    public record WaitDone(
            @Length(min = 1, max = 128) String waitId,
            @Length(min = 1, max = 128) String method,
            @Doc("The wait's {outcome:'done', …} reply.") Optional<@OnlyObject JsonValue> result,
            @Doc("The ApiError that ended it instead.") Optional<@OnlyObject JsonValue> error) {}

    /** The {@code condition.met} payload: the watcher's id, the method it polls, and the field and value it tested. */
    @Named("ConditionMetEvent")
    public record ConditionMet(
            @Range(min = 0) int watch, String invoke, Optional<String> field, Optional<JsonValue> value) {}

    // ------------------------------------------------------------------ the client's player

    /** The {@code player.death} payload: the dead player's health, which is 0, and the death message. */
    @Named("PlayerDeathEvent")
    public record PlayerDeath(
            double health,

            @Doc("The death message; absent with showDeathMessages off.")
            Optional<String> cause) {}

    /**
     * The {@code player.hurt} payload: health now, before ({@code prev}) and the difference ({@code lost}), with the
     * damage source and, when there is one, the attacker.
     */
    @Named("PlayerHurtEvent")
    public record PlayerHurt(
            double health,
            double prev,
            double lost,

            @Doc("The damage source's id, such as fall or mob.")
            Optional<String> source,

            Optional<Integer> attackerId,
            Optional<@ResourceId String> attackerType,
            Optional<Double> attackerDistance) {}

    /** The {@code player.enteredWater} payload: whether the player's head is under water too. */
    @Named("EnteredWaterEvent")
    public record EnteredWater(boolean submerged) {}

    /** The {@code player.enteredLava} payload: the player's health on entering. */
    @Named("EnteredLavaEvent")
    public record EnteredLava(double health) {}

    /** The {@code time.phase} payload: the new phase, the one before it, and the time of day. */
    @Named("TimePhaseEvent")
    public record TimePhase(
            String phase,
            String prev,

            @Doc("The time of day, 0-23999.") @Range(min = 0, max = 23_999)
            long dayTime) {}

    /** The {@code item.pickup} payload: the item, how many were gained and how many the inventory now holds. */
    @Named("ItemPickupEvent")
    public record ItemPickup(
            @ResourceId String id,

            @Doc("How many more than before.") @Range(min = 0)
            int count,

            @Doc("How many the inventory holds now.") @Range(min = 0)
            int total) {}

    /** The {@code tool.broke} payload: the tool's item id and its last known damage out of its maximum. */
    @Named("ToolBrokeEvent")
    public record ToolBroke(
            @ResourceId String id,
            @Range(min = 0) int damage,
            @Range(min = 0) int maxDamage) {}

    /** The {@code advancement} payload: the completed advancement's id. */
    @Named("AdvancementEvent")
    public record Advancement(@ResourceId String id) {}

    /** The {@code screen.autoClosed} payload: which screen was closed and for how many ticks it had blocked the bot. */
    @Named("ScreenAutoClosedEvent")
    public record ScreenAutoClosed(
            @Doc("The screen's class name.") String screen,
            @Range(min = 0) int blockedTicks) {}

    /** The {@code client.message} payload: one chat or system line the client received; the text is untrusted. */
    @Named("ClientMessageEvent")
    public record ChatLine(
            @Doc("Its seq in mc.client.chat.history.") @Range(min = 0)
            long seq,

            @OneOf(
                    name = "ChatLineKind",
                    value = {"player", "system"})
            String kind,

            String text,
            @Doc("The echo of this player's own chat.") boolean self) {}

    /** The {@code client.actionBar} payload: the action bar's new text, which is untrusted. */
    @Named("ActionBarEvent")
    public record ClientText(String text) {}

    /** The {@code client.title} payload: the title shown and its subtitle, if any; both are untrusted. */
    @Named("TitleEvent")
    public record ClientTitle(String text, Optional<String> subtitle) {}

    // ------------------------------------------------------------------ the bot's perception and reflexes

    /** The {@code duskExposed} and {@code cornered} payload: where the bot is. */
    @Named("EventPosition")
    public record At(BlockPosition pos) {}

    /** The {@code threat.appeared} payload: the hostile's type, entity id, distance and danger score. */
    @Named("ThreatAppearedEvent")
    public record ThreatAppeared(
            @ResourceId String type,
            @Doc("The entity's id.") int id,
            double distance,
            @Doc("Higher is more dangerous.") double score) {}

    /** The {@code duskSecure.triggered} payload: where the reflex digs in and how deep the bunker goes. */
    @Named("DuskSecureTriggeredEvent")
    public record DuskSecureTriggered(
            BlockPosition pos,
            @Range(min = 0) int depth,

            @Doc("Restarted after being preempted, not a fresh trigger.")
            boolean rearm) {}

    /**
     * The {@code route.blocked} payload: why the search failed, the partial route's length in cells, the nodes it
     * expanded, and the route segment ({@code leg}) it was for.
     */
    @Named("RouteBlockedEvent")
    public record RouteBlocked(
            @Doc("constraint:<name> for a route condition, budget, or terrain.")
            String reason,

            @Doc("A partial route was still found.") boolean bestEffort,
            @Range(min = 0) int cells,
            @Range(min = 0) int expanded,
            @Range(min = 0) int leg) {}

    /**
     * The {@code route.detour} payload: how much longer than the straight line the route is, and which route condition
     * cost the most.
     */
    @Named("RouteDetourEvent")
    public record RouteDetour(
            @Doc("Route length over the straight line.") double ratio,
            @Range(min = 0) int cells,
            @Doc("The route condition that cost the most.") Optional<String> tax,
            Optional<@Range(min = 0) Long> taxCost,
            @Range(min = 0) int leg) {}

    /** The hostile that can see a route: its entity id, type and name, when it has one. */
    @Named("RouteObserver")
    public record Observer(int id, @ResourceId String type, Optional<String> name) {}

    /**
     * The {@code route.exposed} payload: who can see the route, how many of its cells, the index of the first one it
     * sees, and the route's length in cells.
     */
    @Named("RouteExposedEvent")
    public record RouteExposed(
            Observer observer,
            @Doc("Route cells it can see.") @Range(min = 0) int cells,
            @Range(min = 0) int firstCell,
            @Range(min = 0) int routeCells,
            @Range(min = 0) int leg) {}

    // ------------------------------------------------------------------ lookup

    /** Every entry, in declaration order. */
    public static List<Entry<?>> all() {
        return List.copyOf(BY_TYPE.values());
    }

    /** The entry for {@code type}, or null for a type the driver does not emit itself. */
    public static Entry<?> byType(String type) {
        return type == null ? null : BY_TYPE.get(type);
    }
}
