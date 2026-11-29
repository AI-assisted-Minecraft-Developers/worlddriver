package net.magicterra.worlddriver.game.body;

import java.util.Optional;
import java.util.function.Predicate;
import net.magicterra.worlddriver.config.GameConfig;
import net.magicterra.worlddriver.config.Mod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;

/**
 * {@link Body} over the client {@code LocalPlayer}. Every method maps 1:1 to the behaviour the Navigator used inline
 * before the seam was extracted, so client movement is unchanged by construction (the zero-regression oracle). Installs
 * the decoupled {@link AvatarInput} lazily, exactly as the old Navigator.tick did (a respawn / dimension change builds
 * a fresh vanilla KeyboardInput).
 */
public final class ClientPlayerBody implements Body, Equipment, Attack, BlockInteraction, Bag, Menus {

    private final Minecraft mc;

    private final LocalPlayer player;

    /**
     * Within-tick only: Navigator.tick builds a fresh ClientPlayerBody every tick, so this field never outlives the
     * call its caller is reading it for — which is the only window anyone should be asking about anyway.
     */
    private String lastAttackRefusal;

    /**
     * The cell {@link #continueDestroy} already drove this client tick, and the tick it drove it on — the pair that
     * keeps one block from being advanced twice in a tick.
     */
    private BlockPos destroyDrivenCell;

    private int destroyDrivenTick = -1;

    /** A body over {@code mc}'s current player, installing its {@link AvatarInput} if a vanilla one is in place. */
    public ClientPlayerBody(Minecraft mc) {
        this.mc = mc;
        this.player = mc.player;
        if (player != null && !(player.input instanceof AvatarInput)) {
            player.input = new AvatarInput(mc.options);
        }
    }

    /**
     * The player's own {@link AvatarInput}, or null when there is no player (a reflex built over a client that is
     * loading, dead or changing dimension commands nothing). The constructor installed it if a respawn or dimension
     * swap had left a vanilla {@code KeyboardInput}.
     */
    private AvatarInput ai() {
        return player != null && player.input instanceof AvatarInput a ? a : null;
    }

    @Override
    public LocalPlayer entity() {
        return player;
    }

    /**
     * The client this player lives on — what the reflex layer reaches for after the scheduler hands it this
     * {@code Body}, since the chains read the local player, the client level and the client-only helpers through it.
     */
    public Minecraft mc() {
        return mc;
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
        return player == null ? null : player.getInventory();
    }

    @Override
    public void commandMove(float left, float forward) {
        AvatarInput a = ai();
        if (a != null) {
            a.commandMove(left, forward);
        }
    }

    @Override
    public void commandForward(float forward) {
        AvatarInput a = ai();
        if (a != null) {
            a.commandForward(forward);
        }
    }

    @Override
    public void commandJump(boolean v) {
        AvatarInput a = ai();
        if (a != null) {
            a.commandJump(v);
        } else if (player != null) {
            Input k = player.input.keyPresses;
            player.input.keyPresses =
                    new Input(k.forward(), k.backward(), k.left(), k.right(), v, k.shift(), k.sprint());
        }
    }

    @Override
    public void commandSneak(boolean v) {
        AvatarInput a = ai();
        if (a != null) {
            a.commandSneak(v);
        } else if (player != null) {
            Input k = player.input.keyPresses;
            player.input.keyPresses =
                    new Input(k.forward(), k.backward(), k.left(), k.right(), k.jump(), v, k.sprint());
        }
    }

    @Override
    public void commandSprint(boolean v) {
        if (player != null) {
            player.setSprinting(v);
        }
    }

    @Override
    public void commandUseItem(boolean hold) {
        ClientIntents.holdUse(hold);
    }

    @Override
    public void requestLookSnap() {
        LookController.requestSnap();
    }

    @Override
    public void releaseControls() {
        BotInteract.releaseKeys();
    }

    @Override
    public java.util.List<BlockPos> takeOwnBreaks() {
        return ClientIntents.takeOwnBreaks();
    }

    @Override
    public boolean holdPlaceable() {
        return BotInteract.ensureHoldingPlaceableAny(mc);
    }

    @Override
    public boolean holdPillarBlock() {
        return BotInteract.ensureHoldingPillarBlock(mc);
    }

    @Override
    public boolean holdThrowawayPlaceable() {
        return BotInteract.ensureHoldingPlaceableAny(mc, true);
    }

    @Override
    public void selectTool(BlockPos cell) {
        BotInteract.selectBestToolFor(mc, cell);
    }

    @Override
    public void setSelectedSlot(int slot) {
        if (player != null) {
            BotInteract.selectHotbar(player, slot);
        }
    }

    @Override
    public void aimAtBlock(BlockPos cell) {
        BotInteract.aimAtBlockSnap(player, cell);
    }

    @Override
    public BlockPos lookingAtBlock() {
        return mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult br ? br.getBlockPos() : null;
    }

    @Override
    public void place(Predicate<BlockPos> solid, BlockPos cell) {
        BotInteract.navigatorPlace(mc, player, solid, cell);
    }

    @Override
    public void placeOn(BlockPos cell, Direction face) {
        BotInteract.clientPlace(mc, player, cell, face);
    }

    @Override
    public boolean placeReady() {
        return BotInteract.placeReady(mc);
    }

    @Override
    public void breakHold(boolean v) {
        ClientIntents.holdDig(v);
    }

    @Override
    public void attackEntityUnchecked(net.minecraft.world.entity.Entity target) {
        if (mc.gameMode != null && player != null) {
            mc.gameMode.attack(player, target);
        }
    }

    @Override
    public void noteAttackRefusal(String why) {
        this.lastAttackRefusal = why;
    }

    @Override
    public String lastAttackRefusal() {
        return lastAttackRefusal;
    }

    @Override
    public boolean breakHeld() {
        return ClientIntents.digHeld();
    }

    /**
     * Whether some point of {@code pos} shows to the eye inside reach: under {@link GameConfig#digOnlyUnderCrosshair}
     * the crosshair has to be on the block to break it, and that is the whole of what can get it there. With the rule
     * off the answer is {@code true}, and the game mode alone decides, as before.
     */
    @Override
    public boolean canBreak(BlockPos pos) {
        return !GameConfig.digOnlyUnderCrosshair
                || player == null
                || BlockSight.visiblePoint(player, pos, player.blockInteractionRange()) != null;
    }

    @Override
    public boolean digRefused() {
        return BotInteract.digRefused(player);
    }

    @Override
    public boolean burnDigCooldown(BlockPos cell) {
        return BotInteract.burnDigCooldown(mc, player, cell);
    }

    @Override
    public void continueDestroy(BlockPos cell) {
        if (mc.gameMode == null || player == null) {
            return;
        }
        // Vanilla drives continueDestroyBlock exactly ONCE per client tick and each call advances
        // destroyProgress by a tick's worth, so a cell driven twice in one tick mines at double
        // speed. Two navigator phases now do exactly that on the committed dig cell — the prelude
        // services the sticky dig, then digAimReassert re-asserts it — and they share one avatar,
        // because Navigator.tick builds a fresh ClientPlayerBody per tick and hands it to every
        // phase. That shared instance is the whole scope of this guard: a process driving the same
        // cell in the same tick holds its own avatar and is not caught here. Same-cell only, on
        // purpose — two phases driving DIFFERENT cells in one tick is a separate bug, and quietly
        // dropping one of them here would hide it.
        if (player.tickCount == destroyDrivenTick && cell.equals(destroyDrivenCell)) {
            return;
        }
        destroyDrivenTick = player.tickCount;
        destroyDrivenCell = cell;
        // Mirror vanilla Minecraft.continueAttack exactly: it swings the main hand on
        // every successful continueDestroyBlock tick. Direct-driven digs without the
        // swing are visibly armless AND emit no ServerboundSwingPacket — third-party
        // servers' anticheat flags "mining without swinging" (user report 2026-07-21).
        // WHO USED TO ZERO THE PROGRESS. Vanilla's own Minecraft.continueAttack runs every client
        // tick and, on any tick it does not have a block under the crosshair, calls
        // stopDestroyBlock() — which sends ABORT and sets destroyProgress = 0 while LEAVING
        // destroyBlockPos alone. sameDestroyTarget() compares only the position and the held item,
        // never isDestroying, so the next direct drive walked straight back into the accumulate
        // branch and started from zero again: a dig that could never finish and never said so.
        // The drive's assertDig is what ends that: MinecraftMixin skips vanilla's next attack pass
        // whole. `before` stays in the row because it is the reading that would show the zeroing
        // coming back — a `before` of 0.0 on every row while ok=true is that regression's signature.
        float before = mc.gameMode.destroyProgress;
        // The drive every client dig shares, so a break the bot completes is noted in one place.
        boolean ok = BotInteract.continueDestroy(mc, player, cell);
        // UNCONDITIONAL (once a second while a dig is running), not gated on navigatorDebug, which no
        // ladder and no gate ever sets: this is the one reading that answers "the bot mines without
        // swinging its arm", and it must be present in every run that could show it. The swing
        // above happens only when `ok`, so an armless dig and a dig that never lands are THE SAME EVENT, and `ok=` is
        // the
        // column that says so. A row per second during a dig is cheaper than another run.
        if (player.tickCount % 20 == 0) {
            Mod.LOG.info(
                    "[dig] cell={} ok={} progress {}->{} isDestroying={} windowActive={} grabbed={} digHeld={} screen={}",
                    cell.toShortString(),
                    ok,
                    before,
                    mc.gameMode.destroyProgress,
                    mc.gameMode.isDestroying(),
                    mc.isWindowActive(),
                    mc.mouseHandler != null && mc.mouseHandler.isMouseGrabbed(),
                    ClientIntents.digHeld(),
                    mc.screen == null ? "none" : mc.screen.getClass().getSimpleName());
        }
    }

    /**
     * {@code MultiPlayerGameMode.destroyProgress} (private in vanilla, opened by {@code worlddriver.accesswidener}) —
     * the only read of how far the current block break has advanced; mining feedback and the navigator's dig-progress
     * stall detector both come through here. −1f means "unknown", which callers treat as "no progress info".
     *
     * <p>This was a {@code getDeclaredField("destroyProgress")} lookup, which resolved in dev and threw in the shipped
     * fabric jar (the owner is remapped to {@code class_636} while the literal stays Mojang-named), latching a flag
     * that made the sensor return −1 forever. A widened field is an ordinary field read that tiny-remapper rewrites
     * with everything else, so there is no lookup left to fail and no degraded path to keep alive.
     */
    @Override
    public void stopDestroy() {
        if (mc.gameMode != null) {
            mc.gameMode.stopDestroyBlock();
        }
    }

    @Override
    public float destroyProgress() {
        return mc.gameMode == null ? -1f : mc.gameMode.destroyProgress;
    }

    @Override
    public net.minecraft.world.item.crafting.RecipeManager recipeManager() {
        // A client is sent recipe displays, not recipes; only a server running in this client holds them.
        var server = mc.getSingleplayerServer();
        return player != null && server != null ? server.getRecipeManager() : null;
    }

    @Override
    public void useBlock(BlockPos cell, Direction face) {
        BotInteract.clientUseItemOn(mc, player, cell, face);
    }

    @Override
    @SuppressWarnings("PMD.CloseResource") // the integrated server is the game's, not this call's to close
    public void placeRecipe(
            int containerId, net.minecraft.world.item.crafting.RecipeHolder<?> recipe, boolean placeAll) {
        var server = mc.getSingleplayerServer();
        if (mc.gameMode == null || server == null) {
            return;
        }
        // The packet names a recipe by the display id its server assigned, the one the client's recipe book shows.
        RecipeDisplayEntry[] first = new RecipeDisplayEntry[1];
        server.getRecipeManager().listDisplaysForRecipe(recipe.id(), entry -> {
            if (first[0] == null) {
                first[0] = entry;
            }
        });
        if (first[0] != null) {
            mc.gameMode.handlePlaceRecipe(containerId, first[0].id(), placeAll);
        }
    }

    @Override
    public void containerClick(
            int containerId, int slot, int button, net.minecraft.world.inventory.ContainerInput type) {
        if (mc.gameMode != null && player != null) {
            mc.gameMode.handleContainerInput(containerId, slot, button, type, player);
        }
    }

    @Override
    public void closeContainer() {
        BotInteract.closeContainer(mc);
    }

    @Override
    public boolean menuOpen() {
        return mc.screen != null;
    }

    @Override
    public boolean holdItem(net.minecraft.world.item.Item item) {
        return BotInteract.ensureHolding(mc, item);
    }

    @Override
    public boolean startFallFlying() {
        if (player == null) {
            return false;
        }
        if (player.tryToStartFallFlying()) {
            if (player.connection != null) {
                player.connection.send(new net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket(
                        player,
                        net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
            }
            return true;
        }
        return false;
    }

    @Override
    public net.minecraft.world.InteractionResult useItemInHand() {
        return mc.gameMode != null && player != null
                ? mc.gameMode.useItem(player, net.minecraft.world.InteractionHand.MAIN_HAND)
                : net.minecraft.world.InteractionResult.PASS;
    }

    @Override
    public boolean dbgForwardImpulse() {
        return player.input.getMoveVector().y != 0;
    }

    @Override
    public boolean dbgJumping() {
        return player.input.keyPresses.jump();
    }

    @Override
    public boolean dbgSneak() {
        return player.input.keyPresses.shift();
    }
}
