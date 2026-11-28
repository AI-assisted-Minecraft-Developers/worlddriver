package net.magicterra.worlddriver.game.body;

import com.mojang.authlib.GameProfile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import net.magicterra.worlddriver.config.GameConfig;
import net.magicterra.worlddriver.config.Mod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * {@link Body} over a server {@link ServerPlayer}. The driver writes what a client's input would hold — impulse, jump,
 * sneak, sprint, yaw — and {@link #step()} hands that to {@code BotBody.pump}, which ticks the player through vanilla's
 * own chain the way a connected player is ticked: {@code baseTick}, the jump gate and its cooldown, {@code travel},
 * item use, food, pose and pickups are the game's code, not a copy of it.
 *
 * <p><b>It used to integrate movement by hand</b> — {@code baseTick}, a hand-written jump gate, {@code travel}, and the
 * pieces of {@code Player.tick} it had been caught missing, mirrored one defect at a time — because the fake player it
 * once drove could not run its own tick. {@code docs/dev/fake-player-parity.md} keeps what that copy got wrong while it
 * stood.
 *
 * <p>Physics parity is asserted by the {@code wd.physicsParity} and {@code wd.waterPhysicsParity} scenes in the testmod
 * ({@code WorldDriverCoreScenes} / {@code WorldDriverWaterBankScenes}). This line used to name a
 * {@code SimPhysicsParity} GameTest instead; that suite was retired in P4-final and the name now survives nowhere else
 * in the tree.
 *
 * <p>MIGRATION (P1.6 Task 1): moved verbatim from {@code net.magicterra.worlddriver.neoforge.sim.ServerPlayerBody}; the
 * ONLY substantive change is that the player type is now vanilla {@link ServerPlayer} (was NeoForge {@code FakePlayer})
 * and the player is obtained through the {@link JoinedPlayers#BOTS} seam instead of {@code FakePlayerFactory} directly.
 *
 * <p><b>Who calls this.</b> {@link #createNamed}, through {@link net.magicterra.worlddriver.bot.PlayerBot#createNamed}:
 * every bot {@code mc.bot.roster} spawns — the testmod's scenes spawn theirs there — and a named {@code /worlddriver
 * server}; {@link #createUnique}, through {@link net.magicterra.worlddriver.bot.PlayerBot#createIsolated}, for an
 * unnamed {@code /worlddriver server} ({@link net.magicterra.worlddriver.bot.BotCommand}). The class stays
 * {@code non-final} because it is extension surface for other mods; the NeoForge shim that used to subclass it was
 * deleted with the fake players.
 *
 * <p>See {@link JoinedPlayers#BOTS} for where the player comes from: always a player that has joined.
 */
public class ServerPlayerBody implements Body, Equipment, Attack, BlockInteraction, Bag, Menus {

    private static final java.util.concurrent.atomic.AtomicInteger BODY_SEQ =
            new java.util.concurrent.atomic.AtomicInteger();

    /** The player; a respawn replaces a bot's with another, and this follows it ({@link BotBody#onReplaced}). */
    private volatile ServerPlayer fp;

    /* Three LivingEntity members this avatar must touch, all opened by
     * common/src/main/resources/worlddriver.accesswidener (and its neoforge AT twin)
     * rather than reflected. Each used to be a getDeclaredField/Method resolved once into
     * a static, with a null check at every use site and a warn-and-degrade fallback; all
     * three of those lookups threw in the shipped fabric jar, so the fallbacks were the
     * REAL behaviour there, not a safety net. A widened member is an ordinary access that
     * tiny-remapper rewrites with the rest of the code, so the null checks and the
     * degraded paths are gone with them.
     *
     * attackStrengthTicker (protected, declared on LivingEntity not Player)
     *   Player.tick() increments it once per tick and getAttackStrengthScale() reads it.
     *   We deliberately do NOT run Player.tick() (only baseTick(), to avoid double
     *   physics), so without mirroring the increment in step() the scale stays pinned at
     *   0 after attack() resets it and a server-driven CombatProcess could only ever land
     *   its FIRST swing.
     *
     * jumping (protected)
     *   On a CLIMBABLE, handleRelativeFrictionAndCalculateMovement forces vy=+0.2 while
     *   (horizontalCollision || jumping) — the ONLY upward drive on a WALL-LESS vine,
     *   which by definition has no wall and so no horizontalCollision. A LocalPlayer gets
     *   this set by aiStep from input.jumping; this avatar bypasses aiStep (it integrates
     *   physics manually in step()), so without mirroring the bit each tick the FakePlayer
     *   can NEVER climb a free-hanging vine and a wall-less vine arena cannot reproduce
     *   the live -711 climb. Only travel()'s climbable branch reads it here (aiStep's
     *   ground/fluid jump is not run), so this cannot double-jump.
     *
     * updatingUsingItem() (PRIVATE, called only from LivingEntity.tick())
     *   The whole engine of a HELD use: decrements useItemRemaining each tick and at zero
     *   calls completeUsingItem() — the swallow of a bite, the drink, the release of a
     *   fully-drawn bow. commandUseItem(boolean) calls startUsingItem, which only ARMS
     *   that countdown; with nothing advancing it a server-side use begins and never ends
     *   (getTicksUsingItem() stays 0 forever, so a bow releases at zero charge and a
     *   shield never reaches its 5-tick blocking threshold). Calling vanilla's own method
     *   reproduces the entire chain including the protected completeUsingItem;
     *   reimplementing it by hand would fork the eat/drink/release semantics.
     */

    private float pendingLeft;

    private float pendingForward;

    private boolean pendingJump;

    private boolean pendingSneak;

    private final JumpRelease jumpRelease = new JumpRelease();

    private BlockPos aimTarget;

    private boolean breakHeld;

    private boolean useHeld;

    private BlockPos breakProgPos;

    private float breakProg;

    /** The client's cooldown after a finished break, in ticks that drive a dig ({@code MultiPlayerGameMode}). */
    private static final int DESTROY_DELAY_TICKS = 5;

    /** Driven dig ticks left of that cooldown. */
    private int destroyDelay;

    /** The sequence number a client stamps on each block action, for the game mode's acknowledgement. */
    private int breakSequence;

    /** Vanilla's right-click delay after a use: {@code Minecraft.rightClickDelay = 4}. */
    private static final int USE_DELAY_TICKS = 4;

    /** The player tick of the last place click; far enough back that the first click goes at once. */
    private int lastPlaceClickTick = Integer.MIN_VALUE / 2;

    /**
     * The cell a break last advanced on and the player tick it did — the pair that keeps {@link #continueDestroy} from
     * advancing a cell {@link #breakHold} already advanced this tick, which under {@code GameConfig.faithfulBreak}
     * would dig at double speed. The player's own tick count, not the level's: {@link #step()} advances it, and a scene
     * may step a bot many times inside one level tick.
     */
    private BlockPos advancedCell;

    private int advancedTick = -1;

    /**
     * Steps a dig in progress survives with no drive and the latch up: the client's two stand-aside passes
     * ({@code ClientIntents}) before vanilla's attack pass, the button up, aborts it. A drive restores them; releasing
     * the latch drops them, so the next step aborts unless a drive follows in the same tick.
     */
    private static final int DIG_STAND_ASIDE_STEPS = 2;

    private int digStandAside;

    // HOW OFTEN THE NAVIGATOR ASKED, AND THE TWO SILENT WAYS THAT ASK ENDS IN NOTHING.
    //
    // Both early returns below used to be invisible: no log, no counter, no return value. A caller
    // that watched its own inventory could see that no block had been spent and could not see WHY —
    // and the two causes want opposite fixes. Measured 2026-08-17 on the End arrival platform: a
    // 7-node `bridgePlace` plan, 1024 cobblestone carried, and zero blocks placed while the bot
    // fell 23 000 blocks into the void.
    //
    // The FIRSTs matter more than the totals and are kept separately for that reason. A bot that
    // falls keeps asking for thousands of ticks with nothing solid anywhere near it, so the totals
    // are dominated by the aftermath; the first call, and the first refusal, are the only samples
    // taken while there was still ground under the question.
    private int placeCalls;

    private int placeNoFace;

    private int placeNoBlock;

    private String firstCallAt;

    private String firstNoFaceAt;

    private String firstNoBlockAt;

    private boolean loggedDugOwnFloor;

    /**
     * Why the last swing was declined by {@code Attack.attackEntity}'s footing guard, or null. Unlike the client's,
     * this object outlives the tick — so a stale reading here would be a lie the next tick; {@code attackEntity}
     * therefore writes it on EVERY call, pass or refuse.
     */
    private String lastAttackRefusal;

    /** A body over {@code fp}, attaching the inventory-menu listener a placed player would have had. */
    public ServerPlayerBody(ServerPlayer fp) {
        this.fp = fp;
        // Attach vanilla's own inventory-menu listener. A real player gets this from
        // PlayerList.placeNewPlayer; a player that was never placed through the player list has an
        // inventoryMenu with NO listeners at all, and it is that listener — not the packets it
        // sits next to — which fires CriteriaTriggers.INVENTORY_CHANGED and thereby awards
        // story/root, story/mine_stone, story/upgrade_tools and story/smelt_iron. Without it a
        // server-driven agent can craft a table, mine cobblestone, upgrade its pickaxe and smelt
        // iron and earn nothing at all; the journey ladder records an advancement per rung and
        // reported not-earned for every one of them. The synchronizer it also attaches writes to
        // a connection that discards what it is given, which is what made this look skippable.
        fp.initInventoryMenu();
        if (fp instanceof BotBody bot) {
            bot.onReplaced(this::replacedBy);
        }
    }

    /**
     * A respawn replaced the player: drive the new one, holding nothing. A client's keys are up after the death screen,
     * so the dig, the use, the aim and the jump the dead player was holding are not carried into the new life.
     */
    private void replacedBy(ServerPlayer next) {
        pendingLeft = 0;
        pendingForward = 0;
        pendingJump = false;
        pendingSneak = false;
        jumpRelease.reset();
        aimTarget = null;
        breakHeld = false;
        useHeld = false;
        breakProgPos = null;
        breakProg = 0;
        destroyDelay = 0;
        lastPlaceClickTick = Integer.MIN_VALUE / 2;
        advancedCell = null;
        advancedTick = -1;
        digStandAside = 0;
        this.fp = next;
    }

    /**
     * Respawn this bot's dead player, as a client does from the death screen; this body drives the player that replaces
     * it from then on.
     *
     * @throws IllegalStateException when the player is alive, or is not a bot's
     */
    public void respawn() {
        if (!(fp instanceof BotBody bot)) {
            throw new IllegalStateException(
                    fp.getGameProfile().name() + " respawns from its own client, not from a driver");
        }
        bot.respawnFromDeath();
    }

    /**
     * Take a bot's player off the level's entity loop, so only the steps it is given move it, or put it back. A player
     * that is not a bot's is ticked by its own connection, and this leaves it alone.
     */
    public void handTicked(boolean byHand) {
        if (fp instanceof BotBody bot) {
            bot.handTicked(byHand);
        }
    }

    /**
     * A bot player at {@code (x, y, z)} in {@code level}, ready to drive, with a player of its OWN — a fresh unique
     * GameProfile, so this avatar can never be steered/teleported through another driver's player (gap #48). An unnamed
     * {@code /worlddriver server} agent comes from here, as {@code agent-body-N}; a bot with a name, which is every
     * {@code mc.bot.roster} bot, comes from {@link #createNamed}, and two names are two players the same way.
     *
     * <p>There was a factory that shared one player per level. It went because a concurrent scene could steal/teleport
     * the shared player, so a solo-RED scene could ride a neighbour's shove to a full-suite false green (proven twice:
     * descentOvershootResync, descentDrift).
     *
     * <p>What per-player isolation costs, measured 2026-07-12 on the retired GameTest arenas: the suite's other
     * cross-arena couplings (shared world regions, server-thread load) surfaced as drifting failures (3 isolated runs →
     * failure sets {leash,descentdrift,rpcsmoke}/{leash,descentdrift}/{leash, descentdrift,horizon,rpcsmoke}, 139s vs
     * 41s).
     *
     * <p>NOTE: the seam caches players by profile name, and each call here mints a new profile, so each call joins one
     * more player that stays until it is discarded. Fine for the single-demo-agent command; revisit if agents get
     * spawned in bulk.
     */
    public static ServerPlayerBody createUnique(ServerLevel level, double x, double y, double z) {
        String name = "agent-body-" + BODY_SEQ.incrementAndGet();
        GameProfile profile = new GameProfile(
                java.util.UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name);
        return init(level, JoinedPlayers.BOTS.unique(level, profile), x, y, z);
    }

    /**
     * A bot player whose in-game name is {@code name}, with the UUID an offline-mode server gives that name, so the
     * same name is the same player every time: selectors and {@code /data get entity <name>} find it, and after a
     * restart it is the player it was. The join loads whatever the world saved for that UUID (bag, health, game mode,
     * effects, and where it stood) as it does for any player; a name never seen in this world joins fresh. The caller
     * checks the name is not already on the server.
     *
     * <p>Where it ends up: at {@code pos} in {@code level} when {@code pos} is given. With no {@code pos}, a player
     * that has a save stays where the save left it, provided {@code level} is null or the save's own dimension;
     * otherwise it goes to the world spawn of {@code level}, or of the overworld when {@code level} is null.
     */
    public static ServerPlayerBody createNamed(
            MinecraftServer server, String name, @Nullable ServerLevel level, @Nullable Vec3 pos) {
        GameProfile profile = new GameProfile(UUIDUtil.createOfflinePlayerUUID(name), name);
        // Asked before the join, because the join is what the save is read by, and the player list writes one on
        // the way out (PlayerList.remove saves, as for a disconnect), so after it there always is one.
        boolean saved = hasSave(server, profile);
        ServerLevel join = level != null ? level : server.overworld();
        ServerPlayer fp = JoinedPlayers.BOTS.unique(join, profile);
        if (saved && pos == null && (level == null || level == fp.level())) {
            fp.setDeltaMovement(Vec3.ZERO);
            return new ServerPlayerBody(fp);
        }
        Vec3 at =
                pos != null ? pos : Vec3.atBottomCenterOf(join.getRespawnData().pos());
        return init(join, fp, at.x, at.y, at.z);
    }

    /** Whether this world holds player data for {@code profile}, in the file vanilla's player storage reads. */
    private static boolean hasSave(MinecraftServer server, GameProfile profile) {
        Path dir = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        String id = profile.id().toString();
        return Files.isRegularFile(dir.resolve(id + ".dat")) || Files.isRegularFile(dir.resolve(id + ".dat_old"));
    }

    private static ServerPlayerBody init(ServerLevel level, ServerPlayer fp, double x, double y, double z) {
        // The join puts a player in the dimension its saved data names, and in the overworld when it has none,
        // whatever level it was built for.
        if (fp.level() != level) {
            fp.teleportTo(level, x, y, z, Set.of(), 0f, 0f, true);
        }
        fp.setPos(x, y, z);
        fp.setDeltaMovement(Vec3.ZERO);
        fp.setYRot(0);
        fp.setXRot(0);
        return new ServerPlayerBody(fp);
    }

    /** The server player this body drives; the same object as {@link #entity()}. */
    public ServerPlayer fakePlayer() {
        return fp;
    }

    @Override
    public ServerPlayer entity() {
        return fp;
    }

    /** A player has every capability; this class is all of them. */
    @Override
    public Optional<Equipment> equipment() {
        return Optional.of(this);
    }

    @Override
    public Optional<Attack> attack() {
        return Optional.of(this);
    }

    @Override
    public Optional<BlockInteraction> blockInteraction() {
        return Optional.of(this);
    }

    @Override
    public Optional<Bag> bag() {
        return Optional.of(this);
    }

    @Override
    public Optional<Menus> menus() {
        return Optional.of(this);
    }

    @Override
    public net.minecraft.world.Container contents() {
        return fp == null ? null : fp.getInventory();
    }

    @Override
    public void commandMove(float left, float forward) {
        pendingLeft = left;
        pendingForward = forward;
    }

    @Override
    public void commandForward(float forward) {
        pendingForward = forward;
        pendingLeft = 0;
    }

    @Override
    public void commandJump(boolean v) {
        pendingJump = v;
    }

    @Override
    public void commandSneak(boolean v) {
        pendingSneak = v;
    }

    /**
     * The flag itself, as the client player sets it. The pump's stop rules can clear it again within the same step, as
     * {@code LocalPlayer.aiStep} does on the client.
     */
    @Override
    public void commandSprint(boolean v) {
        fp.setSprinting(v);
    }

    @Override
    public void commandUseItem(boolean hold) {
        // Edge-trigger: start using on the rising edge, release on the falling edge.
        // It must be releaseUsingItem(), not stopUsingItem(): only the former calls
        // ItemStack.releaseUsing, which is where a bow spawns its arrow. stopUsingItem()
        // just clears useItem and the flag, so a bow drawn to full and "released" that
        // way looks identical to one that fired -- draw timer climbs, ammo untouched,
        // no exception, and no projectile. RELEASE_USE_ITEM from a real client lands on
        // releaseUsingItem() too.
        if (hold && !useHeld) {
            fp.startUsingItem(useHand());
        } else if (!hold && useHeld) {
            fp.releaseUsingItem();
        }
        useHeld = hold;
    }

    /**
     * The hand the client's use key ends up using: the main hand, unless it holds nothing that can be used and the
     * offhand does. Always the main hand left an offhand shield down behind an empty hand or a sword.
     */
    private InteractionHand useHand() {
        return !usable(fp.getMainHandItem()) && usable(fp.getOffhandItem())
                ? InteractionHand.OFF_HAND
                : InteractionHand.MAIN_HAND;
    }

    private boolean usable(ItemStack stack) {
        return !stack.isEmpty() && stack.getUseDuration(fp) > 0;
    }

    @Override
    public void requestLookSnap() {
        /* no camera slew server-side */
    }

    /**
     * Move the hand AND publish it — the one and only way this class may write {@code selected}.
     *
     * <p><b>Why publishing is not optional.</b> Every write site here used to carry the comment that the write was
     * server-authoritative and needed no packet, because this player's connection swallows packets anyway. That is true
     * of the headless player and <b>false of the adopted one</b> — the integrated-server topology adopts the client's
     * real {@code ServerPlayer} and wraps it in this avatar, and that player's connection reaches a live
     * {@code LocalPlayer}. Nothing on the client can notice the drift on its own: the driver's own
     * {@code BotInteract.ensureHolding} opens with {@code if (inv.getSelectedItem().getItem() == item) return true;},
     * and vanilla's {@code MultiPlayerGameMode.ensureHasSentCarriedItem} compares against {@code carriedIndex}, which
     * is "what I last sent", not "what the server has". Both look at their OWN copy, so the two hands never reconverge.
     * Measured: {@code wd.actuatorSplitOnAnAdoptedBody} reports server slot 4 / client slot 0, identical at the same
     * tick and ten ticks later.
     *
     * <p><b>What that costs when it is missing.</b> The server is the hand that acts:
     * {@code ServerboundUseItemOnPacket} carries a hand, never an item, so {@code handleUseItemOn} resolves
     * {@code getItemInHand} from the SERVER's {@code selected}. A tower whose client hand holds cobblestone while the
     * server hand still holds the pickaxe a preceding mine selected right-clicks a block face with a pickaxe:
     * {@code useOn} returns PASS, legally and silently. Rung 9's exit towers gave up on dry ground with cobblestone x74
     * before and x74 after, {@code builder.lastError == null} — the client's own prediction had placed the block, so
     * the only reading that could have told the truth was the server's stock, which never moved. One course with no Y
     * gain ends a whole raise.
     *
     * <p><b>No topology test, deliberately.</b> The joined player's packets end in {@code SilentConnection.send}, which
     * keeps only chat lines, so for the headless player this is one allocation and a short chain of virtual calls. An
     * {@code if (isARealPlayer)} would be a branch that can be written backwards.
     *
     * <p><b>The equality guard is not an optimisation.</b> The client applies the packet but does NOT update
     * {@code carriedIndex}, so its next tick echoes the value back as a {@code ServerboundSetCarriedItemPacket}.
     * Normally that echo is convergent — it carries what the server just published. But an echo already in flight when
     * a SECOND write happens carries the older value, and {@code handleSetCarriedItem} will roll the hand back to it
     * (and {@code stopUsingItem()} on the way, cancelling a drawn bow). Bounded by one round trip, and publishing a
     * value that did not change would open that window for nothing.
     *
     * <p>Vanilla has no {@code setSelectedSlot(player, slot)} to reuse: {@code Inventory.selected} is a public field
     * that {@code ServerGamePacketListenerImpl.handlePickItem} writes directly before sending this packet by hand. What
     * is reusable is the PACKET, not a method. See {@code docs/dev/fake-player-parity.md} for the full derivation, the
     * jar-wide proof that no menu path ever syncs this field, and the residuals this does not close.
     */
    private void carryTo(int slot) {
        var inv = fp.getInventory();
        if (slot < 0 || slot > 8 || inv.getSelectedSlot() == slot) {
            return;
        }
        inv.setSelectedSlot(slot);
        // Null only for a player nobody installed a listener on; both of today's are covered
        // (placeNewPlayer for the joined player, a real login for the adopted one).
        if (fp.connection != null) {
            fp.connection.send(new ClientboundSetHeldSlotPacket(slot));
        }
    }

    @Override
    public boolean holdPlaceable() {
        // The bag counts, and a scan not reaching it is a defect with a measured price. A bot
        // holding 110 cobblestone in slots 9..35 is not out of blocks; it is out of reach of a scan
        // that stops at 8. Two arms of wd.serverWidens* differ by exactly that and nothing else:
        // stack in slot 0 -> the footing remedy spends a block and the sole goes 0.168 -> 0.360;
        // the same stack in slot 20 -> zero blocks spent, sole 0.168 -> 0.184, bot off the ledge.
        // Rung 20 walks its End segments with the haul wherever picking it up put it, which is why the
        // ladder logged five footing pins and not one support placement. Swapping up from the bag is what the
        // tool selector below has always done for exactly the same reason.
        return holdMatching(ServerPlayerBody::isSupport);
    }

    /**
     * The first stack {@code want} accepts into the main hand: the held one, else a hotbar slot, else one swapped up
     * from the bag into an empty hotbar slot, or into the held slot when none is empty. The client's
     * {@code BotInteract.swapFromMainInv} keeps the same order, so both bodies hold the same slot. Contents only, so
     * the swap rides broadcastChanges.
     */
    private boolean holdMatching(Predicate<ItemStack> want) {
        var inv = fp.getInventory();
        if (want.test(inv.getSelectedItem())) {
            return true;
        }
        for (int slot = 0; slot < 9; slot++) {
            if (want.test(inv.getNonEquipmentItems().get(slot))) {
                carryTo(slot);
                return true;
            }
        }
        for (int slot = 9; slot < inv.getNonEquipmentItems().size(); slot++) {
            if (want.test(inv.getNonEquipmentItems().get(slot))) {
                int to = inv.getSelectedSlot();
                for (int h = 0; h < 9; h++) {
                    if (inv.getNonEquipmentItems().get(h).isEmpty()) {
                        to = h;
                        break;
                    }
                }
                ItemStack bag = inv.getNonEquipmentItems().get(slot);
                inv.getNonEquipmentItems().set(slot, inv.getNonEquipmentItems().get(to));
                inv.getNonEquipmentItems().set(to, bag);
                // `to` starts AS the selected slot and only moves if an empty hotbar slot was found, so
                // this is often a no-op write; carryTo's equality guard is what keeps it from putting a
                // pointless packet on the wire.
                carryTo(to);
                return true;
            }
        }
        return false;
    }

    /**
     * Whether the main hand already holds a block item a click places as it is: seeds, a torch, a slab, as much as a
     * building block. A falling block is not, so a bridge never goes down in sand while a solid block is to hand.
     */
    private boolean heldPlaceableAsIs() {
        ItemStack held = fp.getMainHandItem();
        return !held.isEmpty() && held.getItem() instanceof BlockItem bi && !(bi.getBlock() instanceof FallingBlock);
    }

    private static boolean isSupport(ItemStack stk) {
        return !stk.isEmpty()
                && stk.getItem() instanceof BlockItem bi
                && !(bi.getBlock() instanceof FallingBlock)
                && bi.getBlock().defaultBlockState().blocksMotion();
    }

    /**
     * Put the best tool for this block in the main hand, swapping it up from the bag if need be.
     *
     * <p>This was a no-op — "arena breaks with hand/held; best-tool optional" — and until blocks started dropping their
     * harvest it genuinely was optional: nothing the avatar broke produced anything, so which tool was held could not
     * change an outcome.
     *
     * <p><b>What it decides.</b> Break SPEED, through {@code getDestroyProgress} on the {@code faithfulBreak} path, and
     * since breaks go through {@code fp.gameMode.destroyBlock}, the DROP as well: the held stack decides whether a
     * block that needs a tool yields anything, Silk Touch and Fortune apply, and the tool wears. A wrong tool here is
     * now a reason a bag comes back empty, as it is for a player.
     *
     * <p><b>Ranking is the client's rule, minus Efficiency.</b> A candidate wins if it is correct-for-drops when the
     * current pick is not, or if it is equally correct and faster — exactly {@code BotInteract.selectBestToolFor}'s
     * comparison. That utility cannot be reused here: it takes a {@code Minecraft} and lives on the client side of the
     * seam. The Efficiency lookup it does is dropped rather than duplicated, because it only reorders tools that are
     * already correct-for-drops, and correctness is the half that decides whether anything drops.
     *
     * <p>The bag is searched as well as the hotbar, and a winner outside the hotbar is SWAPPED into the selected slot.
     * A player does that by hand; a bot that could only use what happened to be on its hotbar would fail for a reason
     * no agent could see or fix through the API.
     */
    @Override
    public void selectTool(BlockPos cell) {
        var state = fp.level().getBlockState(cell);
        if (state.isAir()) {
            return;
        }
        var inv = fp.getInventory();
        ItemStack held = inv.getSelectedItem();
        float bestSpeed = held.getDestroySpeed(state);
        boolean bestCorrect = held.isCorrectToolForDrops(state);
        int bestSlot = -1;
        for (int slot = 0; slot < inv.getNonEquipmentItems().size(); slot++) {
            if (slot == inv.getSelectedSlot()) {
                continue;
            }
            ItemStack candidate = inv.getNonEquipmentItems().get(slot);
            if (candidate.isEmpty()) {
                continue;
            }
            float speed = candidate.getDestroySpeed(state);
            boolean correct = candidate.isCorrectToolForDrops(state);
            if ((correct && !bestCorrect) || (correct == bestCorrect && speed > bestSpeed)) {
                bestSlot = slot;
                bestSpeed = speed;
                bestCorrect = correct;
            }
        }
        if (bestSlot < 0) {
            return;
        }
        if (bestSlot < 9) {
            carryTo(bestSlot);
            return;
        }
        // Out of the bag and into the hand. This half needs no packet of its own: swapping stacks
        // inside `inv.items` moves SLOT CONTENTS, and those already have a channel — every slot of
        // the inventory is a slot of `inventoryMenu`, and `ServerPlayer.tick` runs
        // `containerMenu.broadcastChanges()`, which diffs against `remoteSlots` and sends a
        // ClientboundContainerSetSlotPacket for each one that moved. The field with NO channel is
        // `selected`, which this branch does not touch (the promotion lands in whichever slot is
        // already selected) — see carryTo for the half that does.
        ItemStack promoted = inv.getNonEquipmentItems().get(bestSlot);
        inv.getNonEquipmentItems().set(bestSlot, inv.getNonEquipmentItems().get(inv.getSelectedSlot()));
        inv.getNonEquipmentItems().set(inv.getSelectedSlot(), promoted);
    }

    @Override
    public void setSelectedSlot(int slot) {
        carryTo(slot); // range-checked inside, and published: see carryTo
    }

    @Override
    public void aimAtBlock(BlockPos cell) {
        aimTarget = cell.immutable();
        double dx = cell.getX() + 0.5 - fp.getX();
        double dy = cell.getY() + 0.5 - fp.getEyeY();
        double dz = cell.getZ() + 0.5 - fp.getZ();
        double horiz = Math.sqrt(dx * dx + dz * dz);
        fp.setYRot((float) Math.toDegrees(Math.atan2(-dx, dz)));
        fp.setXRot((float) -Math.toDegrees(Math.atan2(dy, horiz)));
    }

    @Override
    public BlockPos lookingAtBlock() {
        Vec3 eye = fp.getEyePosition();
        // Compute the view vector directly from yRot/xRot rather than
        // getViewVector(1f): the latter lerps from yRotO, which is stale for a
        // FakePlayer that aimAtBlock just rotated without an intervening tick
        // (it returned a +z vector for a -90° yaw — the raycast then missed). The reach is the
        // player's own attribute, as the client's crosshair pick uses.
        Vec3 end =
                eye.add(Vec3.directionFromRotation(fp.getXRot(), fp.getYRot()).scale(fp.blockInteractionRange()));
        var hit = fp.level()
                .clip(new net.minecraft.world.level.ClipContext(
                        eye,
                        end,
                        net.minecraft.world.level.ClipContext.Block.OUTLINE,
                        net.minecraft.world.level.ClipContext.Fluid.NONE,
                        fp));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK ? hit.getBlockPos() : null;
    }

    /** Where this bot was and what it was aiming at, for the place tally's first-sample rows. */
    private String placeSample(BlockPos cell) {
        return "bot at " + fp.blockPosition().toShortString() + " → target " + cell.toShortString();
    }

    /**
     * The place actuator's own tally, for a caller that can see "no block was spent" and cannot see why. Read it as a
     * partition: {@code calls=0} means the actuator never ran at all (an ordering or momentum fault upstream, not a
     * placement one); {@code noFace>0} means it ran and found no solid neighbour to click; {@code noBlock>0} means the
     * bot was not holding anything placeable.
     */
    public String placeTally() {
        return "calls=" + placeCalls + " noFace=" + placeNoFace + " noBlock=" + placeNoBlock
                + "; first call: " + (firstCallAt == null ? "none" : firstCallAt)
                + "; first noFace: " + (firstNoFaceAt == null ? "none" : firstNoFaceAt)
                + "; first noBlock: " + (firstNoBlockAt == null ? "none" : firstNoBlockAt);
    }

    @Override
    public void place(Predicate<BlockPos> solid, BlockPos cell) {
        placeCalls++;
        if (firstCallAt == null) {
            firstCallAt = placeSample(cell);
        }
        for (Direction d : Direction.values()) {
            BlockPos against = cell.relative(d);
            if (solid.test(against)) {
                // The client's navigator place clicks with no use delay, so this one does not wait either; and it
                // swaps a building block into the hand first, so a torch or a sapling held is never what it places.
                click(against, d.getOpposite(), false);
                return;
            }
        }
        // NOTHING TO CLICK. Not an error and not a no-op worth hiding: this player places by clicking a
        // face, so a cell with six non-solid neighbours cannot be placed into at all, however much
        // the inventory holds and however firmly the planner intended it.
        placeNoFace++;
        if (firstNoFaceAt == null) {
            firstNoFaceAt = placeSample(cell);
        }
    }

    @Override
    public void placeOn(BlockPos clickBlock, Direction face) {
        if (!placeReady()) {
            return;
        }
        if (click(clickBlock, face, GameConfig.serverPlaceClicksHeldBlock)) {
            lastPlaceClickTick = fp.tickCount;
        }
    }

    /**
     * Click {@code face} of {@code clickBlock} with a placeable block in hand; false when there was none to click. With
     * {@code heldAsIs} a block item already in hand is clicked as it is, as a task's own click on the client is;
     * otherwise a building block is swapped in, as the client's navigator place does.
     */
    private boolean click(BlockPos clickBlock, Direction face, boolean heldAsIs) {
        if (!(heldAsIs && heldPlaceableAsIs()) && !holdPlaceable()) {
            placeNoBlock++;
            if (firstNoBlockAt == null) {
                firstNoBlockAt = placeSample(clickBlock);
            }
            return false;
        }
        Vec3 hit = new Vec3(
                clickBlock.getX() + 0.5 + face.getStepX() * 0.5,
                clickBlock.getY() + 0.5 + face.getStepY() * 0.5,
                clickBlock.getZ() + 0.5 + face.getStepZ() * 0.5);
        BlockHitResult brh = new BlockHitResult(hit, face, clickBlock, false);
        swingIf(fp.gameMode.useItemOn(fp, fp.level(), fp.getMainHandItem(), InteractionHand.MAIN_HAND, brh));
        return true;
    }

    /**
     * Whether a place click may go now: under {@link GameConfig#serverPlaceWaitsForUseDelay}, only once vanilla's
     * right-click delay, four ticks from the last click, has run out, as a client's held use button clicks.
     */
    @Override
    public boolean placeReady() {
        return !GameConfig.serverPlaceWaitsForUseDelay || fp.tickCount - lastPlaceClickTick >= USE_DELAY_TICKS;
    }

    /**
     * Swing when a connected player's client would have, and tell this player's own client too ({@code updateSelf}),
     * which an adopted player has.
     *
     * <p>The swing a player's place shows comes from its client when the result's swing source is {@code CLIENT} (the
     * client's own {@code useItemOn} answers the same as the server's) and from the packet handler when it is
     * {@code SERVER}; a {@code NONE} result swings on neither side. {@code useItemInHand} and
     * {@code attackEntityUnchecked} do not swing here: their callers already do, and a second swing in the same tick
     * would broadcast twice.
     */
    private void swingIf(net.minecraft.world.InteractionResult r) {
        if (r instanceof net.minecraft.world.InteractionResult.Success success
                && success.swingSource() != net.minecraft.world.InteractionResult.SwingSource.NONE) {
            fp.swing(InteractionHand.MAIN_HAND, true);
        }
    }

    @Override
    public void breakHold(boolean v) {
        breakHeld = v;
        if (!v) {
            digStandAside = 0;
        }
        if (!v || aimTarget == null) {
            // Only the latch, as on the client: a release lets the next step's attack pass stop the dig unless a drive
            // follows it in the same tick (see step()). Under faithfulBreak, dropping the progress here restarted a
            // dig whose release came before its drive in the tick, and none finished.
            if (!GameConfig.faithfulBreak) {
                breakProgPos = null;
                breakProg = 0f;
            }
            return;
        }
        advanceBreak(aimTarget);
    }

    /**
     * The client's drive on an exact cell, which is how a reflex digs out of a block its eyes are inside (no crosshair
     * can resolve that). Here it advances the same break {@link #breakHold} does, on {@code cell}, unless
     * {@code breakHold} advanced that cell this tick already — the processes call both, one after the other, every tick
     * they dig.
     */
    @Override
    public void continueDestroy(BlockPos cell) {
        if (cell == null || (advancedTick == fp.tickCount && cell.equals(advancedCell))) {
            return;
        }
        advanceBreak(cell);
    }

    /** Abandon the break in progress, as vanilla's {@code stopDestroyBlock} does. */
    @Override
    public void stopDestroy() {
        abortBreak();
    }

    @Override
    public float destroyProgress() {
        return breakProgPos == null ? -1f : breakProg;
    }

    /**
     * One driven tick of the cooldown a finished break leaves, as a held attack button spends it in vanilla's
     * {@code continueDestroyBlock}, without starting a dig.
     */
    @Override
    public boolean burnDigCooldown(BlockPos cell) {
        if (!GameConfig.faithfulBreak
                || destroyDelay <= 0
                || breakProgPos != null
                || cell == null
                || fp.level().getBlockState(cell).isAir()
                || advancedTick == fp.tickCount) {
            return false;
        }
        advancedCell = cell.immutable();
        advancedTick = fp.tickCount;
        destroyDelay--;
        return true;
    }

    /** Drop the break in progress; one the game mode is timing is aborted there, as the client's stop sends it. */
    private void abortBreak() {
        if (breakProgPos != null && GameConfig.faithfulBreak) {
            fp.gameMode.handleBlockBreakAction(
                    breakProgPos,
                    ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK,
                    faceToward(breakProgPos),
                    fp.level().getMaxY(),
                    ++breakSequence);
        }
        breakProgPos = null;
        breakProg = 0f;
    }

    private void advanceBreak(BlockPos cell) {
        if (fp.level().getBlockState(cell).isAir() || !canBreakFromHere(cell)) {
            abortBreak();
            return;
        }
        advancedCell = cell.immutable();
        advancedTick = fp.tickCount;
        digStandAside = DIG_STAND_ASIDE_STEPS;
        fp.swing(InteractionHand.MAIN_HAND, true); // every dig tick swings, as the client's continueDestroyBlock does
        if (!GameConfig.faithfulBreak) {
            destroyAt(() -> fp.gameMode.destroyBlock(cell), cell);
            return;
        }
        digAsPlayer(cell);
    }

    /**
     * One tick of a dig the way a connected player's arrives: the client's {@code MultiPlayerGameMode} drives it and
     * the server's {@link net.minecraft.server.level.ServerPlayerGameMode} judges it. The first tick on a cell sends
     * the start, which the game mode breaks at once when one tick's progress reaches 1 (a crop, a torch) and otherwise
     * starts timing; each later tick adds this tick's {@code getDestroyProgress} (tool, enchantments, haste, the ÷5 off
     * the ground and the ÷5 with the eyes under water), and the tick it reaches 1 sends the stop, which the game mode
     * accepts on its own timing and turns into the break. A finished break leaves the client's five-tick cooldown,
     * spent only on ticks that drive a dig, before the next start.
     */
    private void digAsPlayer(BlockPos cell) {
        if (destroyDelay > 0) {
            destroyDelay--;
            return;
        }
        Direction face = faceToward(cell);
        int top = fp.level().getMaxY();
        if (!cell.equals(breakProgPos)) {
            abortBreak();
            breakProgPos = cell.immutable();
            breakProg = 0f;
            net.minecraft.world.level.block.state.BlockState before = fp.level().getBlockState(cell);
            destroyAt(
                    () -> fp.gameMode.handleBlockBreakAction(
                            cell, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, face, top, ++breakSequence),
                    cell);
            // Broken by the start itself, a one-tick block or any block in creative. What is left can be water (kelp,
            // a waterlogged block), so "changed and now replaceable", not "air": a start that only changes the state
            // (redstone ore lighting up) is still a dig in progress. In creative the client then waits its cooldown.
            net.minecraft.world.level.block.state.BlockState after = fp.level().getBlockState(cell);
            if (after != before && after.canBeReplaced()) {
                breakProgPos = null;
                if (fp.isCreative()) {
                    destroyDelay = DESTROY_DELAY_TICKS;
                }
            }
            return;
        }
        breakProg += fp.level().getBlockState(cell).getDestroyProgress(fp, fp.level(), cell);
        if (breakProg >= 1.0f) {
            destroyAt(
                    () -> fp.gameMode.handleBlockBreakAction(
                            cell, ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, face, top, ++breakSequence),
                    cell);
            breakProgPos = null;
            breakProg = 0f;
            destroyDelay = DESTROY_DELAY_TICKS;
        }
    }

    /** The face of {@code cell} turned toward the eyes, which a client's crosshair would be on. */
    private Direction faceToward(BlockPos cell) {
        Vec3 d = fp.getEyePosition().subtract(Vec3.atCenterOf(cell));
        return Direction.getApproximateNearest(d.x, d.y, d.z);
    }

    /**
     * Break the aimed cell, and say so once if the bot was standing on it.
     *
     * <p>Asked with {@code soleOnSolid}, the reading the navigator's footing guards use, before and after, so there is
     * no second notion of "standing" to keep in sync: sole area {@code > 0} then {@code 0} means the block that
     * vanished was the one carrying this bot. That is a real invariant break — a bot may dig its own floor deliberately
     * (a descent, a shaft), but it must then FALL, and what the log records is the tick the fall becomes owed.
     *
     * <p>Why it earns a line: a bot digging a staircase up to an ore buried in stone regressed on exactly this. The
     * disagreement reading ("airborne but reported as standing") pinned the tick — {@code t=260 soleOnSolid=0.0000
     * y=223.0000 fallSpeed=-0.0784}, i.e. a bot flush at a block boundary whose fall speed is precisely one tick of
     * gravity from rest, so it was resting on that cell the tick before and the cell was gone this tick. Under the old
     * gate vanilla's stale {@code onGround} then handed it a {@code +0.42} it had no standing to take, and that illegal
     * jump was what carried it up the staircase it had just dug out from under itself. This line names the cell and the
     * tick so the next run can say WHICH break did it; without it the evidence stops at "the support was gone" and the
     * planner move stays anonymous.
     */
    private void destroyAt(Runnable breakIt, BlockPos target) {
        // Solid as the pathfinder's views read it: the block stops motion.
        Predicate<BlockPos> solid = c -> fp.level().getBlockState(c).blocksMotion();
        double soleBefore = loggedDugOwnFloor ? 0.0 : BodyGeometry.soleOnSolid(solid, fp);
        // Through the player's own game mode, as a connected player's break arrives: the break event, the tool
        // requirement for drops, Silk Touch and Fortune through Block#playerDestroy with the real held stack, and
        // tool wear through ItemStack#mineBlock. Level#destroyBlock (what this was) dropped through
        // Block.dropResources(..., ItemStack.EMPTY): obsidian by fist, no enchantments, tools that never wore.
        // Drops matter at all because this player is meant to gather: a break that dropped nothing once left
        // MineProcess circling a drop that did not exist. In creative the game mode removes without dropping,
        // as it does for a player, so a scene that banks what it digs pins survival.
        breakIt.run();
        if (soleBefore <= 0.0) {
            return;
        }
        if (BodyGeometry.soleOnSolid(solid, fp) > 0.0) {
            return;
        }
        loggedDugOwnFloor = true;
        Mod.LOG.info(
                "[avatar] dug out its own footing: t={} target={} soleOnSolid {}→0.0000 y={} foot={}",
                fp.level().getGameTime(),
                target.toShortString(),
                String.format(java.util.Locale.ROOT, "%.4f", soleBefore),
                String.format(java.util.Locale.ROOT, "%.4f", fp.getY()),
                fp.blockPosition().toShortString());
    }

    /**
     * Whether a player standing here could actually break that block.
     *
     * <p>{@code ServerPlayerGameMode.destroyBlock} has no reach gate and no visibility gate (the packet handler that a
     * connected player's break passes through first has the reach one), so without this the avatar mines through solid
     * rock. That is not merely unfaithful — it is the reason a playthrough could not gather buried ore. Measured on a
     * mine of three ores, two of them buried under a dirt floor: the bot broke the two under the intact floor and both
     * drops landed in a sealed 1×1×1 pocket, {@code openSides=0}, {@code above=dirt} / {@code above=stone}. No
     * pathfinder reaches those, and two rounds of work went into the navigator and the collect sweep before this
     * measurement existed. The sweep was right to give up; the mine should never have happened.
     *
     * <p>Two conditions, both of which a real dig satisfies for free:
     *
     * <ul>
     *   <li><b>Exposed</b> — at least one of the six neighbours is not a full solid face. A block walled in on all
     *       sides cannot be hit by any ray from any eye position, so this is the cheap exact form of "the client could
     *       have aimed at it".
     *   <li><b>In range</b> — eye to block centre within the player's own {@code blockInteractionRange} attribute, plus
     *       half a block because the range is measured to the nearest face and this measures to the centre. Erring
     *       outward keeps the gate from rejecting digs vanilla allows.
     * </ul>
     *
     * <p>What this deliberately does NOT do is raycast. A ray from the eye can be blocked by the very block being mined
     * and by the corner the bot is leaning around, and vanilla's own server does not raycast either — it trusts the
     * client's aim and checks distance. Exposure plus distance is the honest server-side approximation; it rejects the
     * impossible dig without inventing a stricter rule than the game's.
     *
     * <p><b>The client's crosshair rule is deliberately not applied here.</b> A client bot breaks only the block its
     * crosshair pick lands on ({@code GameConfig.digOnlyUnderCrosshair}): there the game itself computes that pick, and
     * the rule only stops the bot handing the game mode a cell the game would not have chosen. This body has no
     * crosshair and no pick; its aim is an angle the next move packet overwrites, so a visibility gate here would be a
     * rule the bot's own code invents and judges, with nothing in the game to be measured against. The
     * {@link BlockSight} ray the client aims by is dist-neutral, so the gate is one call away if the server bots are
     * ever held to it; the cost is the {@code wd.server*} dig scenes, which were authored against this gate.
     */
    @Override
    public boolean canBreak(BlockPos pos) {
        return canBreakFromHere(pos);
    }

    private boolean canBreakFromHere(BlockPos pos) {
        boolean exposed = false;
        for (Direction d : Direction.values()) {
            BlockPos n = pos.relative(d);
            if (!fp.level().getBlockState(n).isSolidRender()) {
                exposed = true;
                break;
            }
        }
        if (!exposed) {
            return false;
        }
        double reach = fp.blockInteractionRange() + 0.5;
        return fp.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) <= reach * reach;
    }

    @Override
    public boolean breakHeld() {
        return breakHeld;
    }

    // --- container / recipe interaction ---
    @Override
    public net.minecraft.world.item.crafting.RecipeManager recipeManager() {
        return fp.level().getServer().getRecipeManager();
    }

    /**
     * Raw {@code useItemOn} (no holdPlaceable gate): places a held block OR triggers the block's use, and a station's
     * use opens its menu through vanilla's own {@code openMenu}.
     *
     * <p>There is deliberately no fallback when that declines. One existed while the server-side bots were fake players
     * whose {@code openMenu} returned empty: it built the station's menu by hand so a server craft could reach the 3×3
     * grid. On a joined player it never fired once across both loaders' dedicated gates, sixteen menu scenes included,
     * and the only places left for it to fire are the ones vanilla refuses on purpose (a sneaking player holding a
     * block, a blocked chest), where opening the menu anyway would give this bot what a player cannot have.
     */
    @Override
    public void useBlock(BlockPos cell, Direction face) {
        Vec3 hit = new Vec3(
                cell.getX() + 0.5 + face.getStepX() * 0.5,
                cell.getY() + 0.5 + face.getStepY() * 0.5,
                cell.getZ() + 0.5 + face.getStepZ() * 0.5);
        BlockHitResult brh = new BlockHitResult(hit, face, cell, false);
        swingIf(fp.gameMode.useItemOn(fp, fp.level(), fp.getMainHandItem(), InteractionHand.MAIN_HAND, brh));
    }

    @Override
    public void placeRecipe(
            int containerId, net.minecraft.world.item.crafting.RecipeHolder<?> recipe, boolean placeAll) {
        // Mirror ServerGamePacketListenerImpl.handlePlaceRecipe: fill the open menu's
        // grid from inventory. Works for the always-present 2×2 inventory grid and for whatever
        // table menu the player has open.
        if (fp.containerMenu instanceof net.minecraft.world.inventory.RecipeBookMenu rbm
                && fp.containerMenu.containerId == containerId
                && !recipe.value().placementInfo().isImpossibleToPlace()) {
            // handlePlaceRecipe gates on getRecipeBook().contains(recipe);
            // a newly joined player's recipe book is empty (nothing unlocked), so without this the
            // placement silently no-ops. Unlock the recipe first (a real player has it).
            fp.getRecipeBook().add(recipe.id());
            rbm.handlePlacement(placeAll, fp.isCreative(), recipe, fp.level(), fp.getInventory());
        }
    }

    @Override
    public void containerClick(
            int containerId, int slot, int button, net.minecraft.world.inventory.ContainerInput type) {
        if (fp.containerMenu != null && fp.containerMenu.containerId == containerId) {
            fp.containerMenu.clicked(slot, button, type, fp);
        }
    }

    @Override
    public void closeContainer() {
        fp.closeContainer();
    }

    @Override
    public boolean startFallFlying() {
        // The FALL_FLYING flag is server-authoritative on a ServerPlayer — no packet.
        return fp.tryToStartFallFlying();
    }

    @Override
    public net.minecraft.world.InteractionResult useItemInHand() {
        return fp.gameMode.useItem(fp, fp.level(), fp.getMainHandItem(), InteractionHand.MAIN_HAND);
    }

    @Override
    public boolean holdItem(net.minecraft.world.item.Item item) {
        return holdMatching(stk -> stk.is(item));
    }

    @Override
    public void attackEntityUnchecked(net.minecraft.world.entity.Entity target) {
        fp.attack(target); // server-authoritative: applies damage/knockback/crit directly
    }

    @Override
    public void noteAttackRefusal(String why) {
        this.lastAttackRefusal = why;
    }

    @Override
    public String lastAttackRefusal() {
        return lastAttackRefusal;
    }

    /** The forward and left impulses the next step moves on, -1 to 1. */
    public float pendingForward() {
        return pendingForward;
    }

    /** The left impulse the next step moves on; see {@link #pendingForward()}. */
    public float pendingLeft() {
        return pendingLeft;
    }

    @Override
    public boolean dbgForwardImpulse() {
        return pendingForward != 0;
    }

    @Override
    public boolean dbgJumping() {
        return pendingJump;
    }

    @Override
    public boolean dbgSneak() {
        return pendingSneak;
    }

    /** When vanilla's jump gate last let a press through — see {@code BotBody.jumpFromGround}. */
    @Override
    public long dbgLastJumpTick() {
        return fp instanceof BotBody bot ? bot.lastJumpGameTime() : -1;
    }

    /**
     * Advance this player one tick, after the driver has set this tick's input.
     *
     * <p>Vanilla ticks the player ({@code BotBody.pump}), and that step is the player's update for the server tick;
     * this only hands it the input. The jump ask keeps the shape it always had: an edge on land, released after one
     * step unless the caller asks again, and held in water, where a swim upward keeps rising until the caller lets go.
     *
     * <p><b>Why a chunk-map move is part of every step.</b> {@code handleMovePlayer} ends in {@code ChunkSource.move}
     * for every movement packet, and a driven player sends none, so without it the chunk map keeps the section the
     * player joined in: its chunk tickets, its entity tracking and {@code DistanceManager.hasPlayersNearby}, the gate
     * in front of {@code NaturalSpawner}. Measured on the ladder's nether rungs before the move was added: 107 monsters
     * within 128 blocks beside the portal, 2 at a fortress 360 blocks away, 0 for 7200 ticks in a warped forest. The
     * pump does it.
     *
     * @throws IllegalStateException for a player this server did not join, such as the real player {@code JourneyRig}
     *     adopts: its own connection ticks it, and pumping it here would tick it twice
     */
    public void step() {
        if (!(fp instanceof BotBody bot)) {
            throw new IllegalStateException("step() pumps a player this server joined; "
                    + fp.getGameProfile().name() + " is ticked by its own connection");
        }
        // A held attack button digs on every tick it stays held, as the client's continueAttack does; a process that
        // drove the dig itself this tick has already advanced it.
        if (GameConfig.faithfulBreak && breakHeld && aimTarget != null && advancedTick != fp.tickCount) {
            advanceBreak(aimTarget);
        }
        // With the button up and no drive standing in for it, the client's attack pass stops the dig: the progress
        // goes and the game mode hears the abort, so a later dig of the same cell starts from nothing.
        if (GameConfig.faithfulBreak && !breakHeld && breakProgPos != null) {
            if (digStandAside > 0) {
                digStandAside--;
            } else {
                abortBreak();
            }
        }
        boolean grounded = fp.onGround() && !fp.isInWater() && !fp.isInLava();
        bot.pump(pendingLeft, pendingForward, jumpRelease.apply(pendingJump, grounded, true), pendingSneak);
        if (!fp.isInWater()) {
            pendingJump = false;
        }
    }
}
