package net.magicterra.worlddriver.bot.stagewright.scenes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.magicterra.stagewright.test.Game;
import net.magicterra.stagewright.test.Plot;
import net.magicterra.stagewright.test.Scene;
import net.magicterra.worlddriver.api.methods.bot.CombatContracts;
import net.magicterra.worlddriver.api.methods.bot.MoveContracts;
import net.magicterra.worlddriver.api.methods.bot.RouteContracts;
import net.magicterra.worlddriver.bot.stagewright.kit.Calls;
import net.magicterra.worlddriver.bot.stagewright.kit.SceneArena;
import net.magicterra.worlddriver.bot.stagewright.kit.SceneBot;
import net.magicterra.worlddriver.bot.stagewright.kit.Settings;
import net.magicterra.worlddriver.bot.stagewright.kit.Staging;
import net.magicterra.worlddriver.bot.stagewright.kit.Targets;
import net.magicterra.worlddriver.testcontent.TestMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;

/**
 * The N7–N10 hostile-mob family: blaze rod, dragon damage, the flying blaze, the ender pearl, and the staging of the
 * flying blaze's side effect (the futile-search gate under a creeping goal). The subject of each is a mob that has to
 * be fought rather than a block that has to be placed.
 *
 * <p>{@code wd.serverBreaksAnEndCrystal} was dropped: it called vanilla's attack directly, and
 * {@code CrystalBlastTest.crystalBlastOnThePillar} breaks a crystal through the product verb.
 *
 * <p>Each fight is ticked by the test, the bot and the mob in lockstep, inside one server task per kill, so no world
 * tick falls between them.
 */
@Scene("wd.scenes")
class MobFightTest {

    private static final String ONE_DECIMAL = "%.1f";

    private static final String COMMA = ",";

    private static final String SLASH = "/";

    private static final String SEMICOLON_SPACE = "; ";

    private static final String NAVIGATOR_DEBUG = "navigatorDebug";

    private static final int ARM_TICKS = 240;

    /** How high the unreachable quarry hangs: out of reach, and inside the 96 blocks follow looks for a quarry in. */
    private static final int HIGH = 90;

    private static final String MARKER = "minecraft:armor_stand";

    private static final String FUTILE = "futileGate.";

    /**
     * The enderman's loot seed. Its table is one ender_pearl entry with {@code set_count} uniform 0..1 and no looting
     * on the sword, so the count is the seeded random's first {@code nextInt(2)}, which for this seed is 1.
     */
    private static final long PEARL_SEED = 20_261_029L;

    private static final int PEARLS_PER_KILL = 1;

    /** A bot on the arena's centre with nothing in its bag but {@code weapon}. */
    private static SceneBot fighter(Game game, Plot plot, int cx, int floorY, int cz, Item weapon) {
        SceneBot bot = SceneBot.spawn(game, plot.dimension(), cx + 0.5, floorY + 1, cz + 0.5);
        bot.give(weapon, 1);
        // These fights ask whether the fight can be won, not whether the bot survives it: invulnerable, as vanilla
        // makes
        // any player invulnerable.
        bot.onServer(p -> {
            p.getAbilities().invulnerable = true;
            p.onUpdateAbilities();
            return null;
        });
        return bot;
    }

    /** {@code mc.bot.combat} kill on the nearest {@code type}: the fight a caller orders. Server thread. */
    private static void kill(SceneBot bot, String type) {
        Calls.started(
                "combat kill " + type,
                bot.tasks()
                        .combat(new CombatContracts.Params(
                                bot.ref(),
                                CombatContracts.Mode.KILL,
                                Optional.of(new CombatContracts.FoeType(type)),
                                false,
                                0)));
    }

    /**
     * Kill a blaze with a driven bot and pick up the rod — the drop, not the kill, is the question.
     *
     * <p>A blaze rod is one of the very few things on the road to the dragon that vanilla will not give to just
     * anything that lands the killing blow: the loot table carries a {@code killed_by_player} condition, satisfied from
     * {@code lastHurtByPlayer}. A bot that hits hard enough to kill and does not register as a player kills the blaze
     * and gets <b>nothing</b>, and the failure is silent — the mob dies, the fight looks won, and the eye of ender is
     * never craftable. Measured at 11 rods from 24 kills.
     *
     * <p><b>What this test deliberately does NOT cover: flight.</b> The blaze here is pinned — no AI,
     * knockback-resistant, re-pinned each tick — so that a red result means "the drop does not reach a driven bot" and
     * cannot also mean "it flew away". {@link #serverFightsFlyingBlaze} is the other half.
     */
    @Test
    void serverEarnsBlazeRod(
            Game game, @Plot.Centered @Plot.Size(x = 16, y = 24, z = 16) Plot plot, TestReporter reporter) {
        BlockPos o = plot.origin();
        final int cx = o.getX();
        final int cz = o.getZ();
        final int floorY = o.getY();

        Settings.pinUntimed(game).set(NAVIGATOR_DEBUG, false);
        SceneArena.buildFloor(plot, 0, 0, 0);

        // The gamerule first, because it is the one explanation for "nothing dropped" that has
        // nothing to do with the bot.
        reporter.publishEntry(
                "gamerule.doMobLoot",
                String.valueOf(game.<Boolean>onServer(s -> s.getGameRules().get(GameRules.MOB_DROPS))));

        SceneBot bot = fighter(game, plot, cx, floorY, cz, Items.IRON_SWORD);

        // TWENTY-FOUR, and the count is the measurement rather than padding. A blaze rod is a uniform 0..1
        // roll, so ONE kill cannot tell "the player-kill condition failed" from "the die came up zero";
        // eight kills measured 0,0,1,0,0,0,1,0, still far too close to a coin flip. Twenty-four puts an
        // all-zero run out of reach even if the true rate is half that, and the per-kill tally is recorded
        // so a future red says which of the two explanations it is.
        final int kills = 24;
        int rods = 0;
        int killed = 0;
        StringBuilder tally = new StringBuilder();
        for (int i = 0; i < kills; i++) {
            // One server task per kill: the bot, the blaze's own tick and its re-pin in lockstep.
            int[] kill = game.onServer(s -> {
                ServerLevel level = s.getLevel(plot.dimension());
                Blaze blaze = new Blaze(EntityType.BLAZE, level);
                blaze.setPos(cx + 3.5, floorY + 1, cz + 0.5);
                blaze.setNoAi(true);
                blaze.setPersistenceRequired();
                var kbr = blaze.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
                if (kbr != null) {
                    kbr.setBaseValue(1.0);
                }
                level.addFreshEntity(blaze);

                kill(bot, "minecraft:blaze");
                for (int t = 0; t < 1_200 && blaze.isAlive(); t++) {
                    bot.tick();
                    if (blaze.isAlive()) {
                        blaze.tick(); // its hurt-cooldown
                        blaze.setPos(cx + 3.5, floorY + 1, cz + 0.5);
                        blaze.setDeltaMovement(Vec3.ZERO);
                    }
                }
                final int dead = blaze.isAlive() ? 0 : 1;
                bot.tick(10);

                int here = 0;
                for (ItemEntity d :
                        level.getEntitiesOfClass(ItemEntity.class, Staging.entityBox(new BlockPos(cx, floorY, cz)))) {
                    if (d.getItem().is(Items.BLAZE_ROD)) {
                        here += d.getItem().getCount();
                    }
                    d.discard(); // clear the floor so the next kill is read alone
                }
                blaze.discard();
                bot.park();
                return new int[] {dead, here};
            });
            killed += kill[0];
            rods += kill[1];
            tally.append(tally.length() == 0 ? "" : COMMA).append(kill[1]);
        }

        reporter.publishEntry("blaze.killed", killed + SLASH + kills);
        reporter.publishEntry("rods.perKill", tally.toString());
        reporter.publishEntry("rods.total", rods + "");
        assertEquals(kills, killed, "a driven bot can kill a blaze at all");
        // The whole point: vanilla gates the rod on killed_by_player, read from lastHurtByPlayer.
        assertTrue(
                rods >= 1, "the kills count as PLAYER kills, so rods actually drop: " + rods + " rods from " + killed);
    }

    /**
     * Can a driven bot hurt the ender dragon at all?
     *
     * <p><b>A dragon does not take damage as itself.</b> {@code EnderDragon.hurt} refuses every direct hit; damage only
     * lands through an {@code EnderDragonPart}, and only the HEAD part takes it undivided — every other part divides it
     * by four and forwards it. So a combat loop that swings at "the nearest entity of type
     * {@code minecraft:ender_dragon}" is aiming at something with no hittable hitbox there, and would report a fight it
     * is winning while the boss bar never moves.
     *
     * <p>This test measures the SEAM rather than the strategy: the bot beside a dragon pinned with no AI and no phase,
     * and whether the driver's own attack path can take health off it. Measured identically on both loaders — 200.0 ->
     * 197.3 from the combat loop.
     */
    @Test
    void serverDamagesTheDragon(
            Game game, @Plot.Centered @Plot.Size(x = 32, y = 24, z = 32) Plot plot, TestReporter reporter) {
        BlockPos o = plot.origin();
        final int cx = o.getX();
        final int cz = o.getZ();
        final int floorY = o.getY();

        Settings.pinUntimed(game).set(NAVIGATOR_DEBUG, false);
        SceneArena.buildFloor(plot, 0, 0, 0);

        EnderDragon dragon = game.onServer(s -> {
            ServerLevel level = s.getLevel(plot.dimension());
            EnderDragon d = new EnderDragon(EntityType.ENDER_DRAGON, level);
            d.setNoAi(true);
            d.setPos(cx + 3.5, floorY + 1, cz + 0.5);
            level.addFreshEntity(d);
            return d;
        });
        game.afterTest(s -> dragon.discard());

        game.await()
                .within(200)
                .as("the dragon is in the level's index")
                .until(() -> !dragon.level()
                        .getEntitiesOfClass(EnderDragon.class, Staging.entityBox(new BlockPos(cx, floorY, cz)))
                        .isEmpty());
        SceneBot bot = fighter(game, plot, cx, floorY, cz, Items.DIAMOND_SWORD);

        float[] hp = game.onServer(s -> {
            float before = dragon.getHealth();
            // What the existing combat loop does, unchanged — the reading that says whether the
            // ladder can reuse it or has to learn the parts.
            kill(bot, "minecraft:ender_dragon");
            for (int t = 0; t < 600; t++) {
                bot.tick();
                dragon.setPos(cx + 3.5, floorY + 1, cz + 0.5);
                dragon.setDeltaMovement(Vec3.ZERO);
                dragon.hurtTime = 0; // its own cooldown, as the other fights do
            }
            return new float[] {before, dragon.getHealth(), dragon.getSubEntities().length};
        });
        reporter.publishEntry("dragon.hp0", String.format(Locale.ROOT, ONE_DECIMAL, hp[0]));
        reporter.publishEntry("dragon.hpAfterCombatProcess", String.format(Locale.ROOT, ONE_DECIMAL, hp[1]));
        reporter.publishEntry("dragon.parts", (int) hp[2] + " parts");
        assertTrue(hp[1] < hp[0], "the existing combat loop takes health off the dragon: " + hp[0] + " → " + hp[1]);
    }

    /**
     * The blaze that is allowed to fly — the half {@link #serverEarnsBlazeRod} pinned away.
     *
     * <p>A blaze hovers, drifts, and shoots from above; a melee loop that can only hit what is standing next to it wins
     * the pinned fight and loses every real one. <b>The bot is invulnerable</b>, so this cannot say whether a real run
     * survives the fireballs — only whether the fight can be WON.
     *
     * <p><b>Measured, and the open-sky answer is NO.</b> Given six thousand ticks the loop took a blaze from 20 health
     * to 8 and never finished it: the mob hovers six to eight blocks above the floor and melee reaches roughly three.
     * So the fight runs in a closed room, which is what a player builds at a spawner.
     *
     * <p><b>A ceiling alone was not enough either.</b> A bare lid over an open floor got the blaze to 2 health and
     * still lost it — it drifted out past the lid's edge and climbed above it. Walls plus a ceiling contain a blaze:
     * sideways first, then up.
     *
     * <p>The futile-search census rows: on 2026-08-24 the bot chased the blaze off the floor, fell to the world bottom
     * and spent most of the fight in searches toward a goal hundreds of blocks up. The door was answered by
     * {@link #serverFutileGateUnderCreepingGoal} (bucket 9, "seeded after a reset"); the rows stay here as the in-situ
     * reading.
     */
    @Test
    void serverFightsFlyingBlaze(
            Game game, @Plot.Centered @Plot.Size(x = 16, y = 32, z = 16) Plot plot, TestReporter reporter) {
        BlockPos o = plot.at(0, -8, 0);
        final int cx = o.getX();
        final int cz = o.getZ();
        final int floorY = o.getY();

        Settings.pinUntimed(game).set(NAVIGATOR_DEBUG, false);
        SceneArena.buildFloor(plot, 0, -8, 0);

        SceneBot bot = fighter(game, plot, cx, floorY, cz, Items.IRON_SWORD);
        final Map<String, Long> futileAtStart = futileSnapshot(bot);

        // A closed room — what a player does at a spawner: not a new engine verb, a different room.
        final int rr = 5;
        final int hh = 4;
        game.runOnServer(s -> {
            ServerLevel level = s.getLevel(plot.dimension());
            for (int dx = -rr; dx <= rr; dx++) {
                for (int dz = -rr; dz <= rr; dz++) {
                    for (int dy = 1; dy <= hh; dy++) {
                        if (Math.abs(dx) == rr || Math.abs(dz) == rr || dy == hh) {
                            level.setBlockAndUpdate(
                                    new BlockPos(cx + dx, floorY + dy, cz + dz), Blocks.STONE.defaultBlockState());
                        }
                    }
                }
            }
        });
        BlazeFightRun roofedRun = game.onServer(
                s -> new BlazeFightRun(s.getLevel(plot.dimension()), bot, cx, cz, floorY, 3_000, "roofed"));
        game.await()
                .within(roofedRun.tickAllowance())
                .as("the roofed fight ends")
                .until(roofedRun::pump);
        final BlazeFight roofed = game.onServer(s -> roofedRun.finish());
        roofedRun.rows.forEach(reporter::publishEntry);
        reporter.publishEntry("futileGate.roofed", futileGateLine(futileAtStart, futileSnapshot(bot)));
        reporter.publishEntry(
                "body.invulnerable",
                "true — so this result shows only that the fight can be" + " won, not that the bot would survive it");
        reporter.publishEntry("summary", "with a roof four blocks high it took " + roofed.ticks + " ticks");
        assertTrue(
                roofed.dead,
                "in a closed room a driven bot kills a blaze that is free to fly: " + roofed.hp + " health left after "
                        + roofed.ticks + " ticks");
    }

    /** One unpinned blaze fight, reported rather than asserted — the caller decides what it means. */
    private record BlazeFight(boolean dead, int ticks, float hp, double rise) {}

    /**
     * The futile-search gate, read on a goal that creeps — the loop {@link #serverFightsFlyingBlaze} only produces by
     * accident.
     *
     * <p><b>What this reproduces.</b> On the 2026-08-24 run that fight chased its blaze off an 11x11 floor; the bot
     * fell 282 blocks to the world bottom and then spent 29 consecutive searches, each ~64k nodes, on a goal 267 blocks
     * straight up. The gate that exists to stop exactly that ({@code navigatorFutileSearchCap}) never fired.
     *
     * <p><b>Why a test rather than another run of the fight.</b> Whether the blaze lures the bot off the floor is a
     * coin toss. The situation itself is three facts — a bot that cannot move, a goal it cannot reach, and a goal that
     * creeps a block every other tick — and all three can simply be staged.
     *
     * <p><b>What it measured, before the fix.</b> {@code still} took 9 searches in 240 ticks; {@code creep} took 240 —
     * one full search every tick — with bucket 6 ("got closer") reading exactly 120, the re-goal count. The counter was
     * wiped by {@code start}, whose {@code reset()} leaves the baseline at {@code +INFINITY}, so the next judged search
     * was trivially "closer" than infinity.
     *
     * <p><b>The quarry is a marker the bot follows.</b> {@code mc.bot.follow} re-aims its navigator whenever the quarry
     * changes block, with the same rule {@code CombatProcess.approach} uses: the same entity in a new cell is
     * {@code retarget}, a different entity is {@code start}. The marker hangs 90 blocks up because follow only sees
     * quarries within 96 blocks, and sways sideways one block every other tick.
     *
     * <p><b>Four arms.</b> {@code still} holds the goal fixed. {@code creepSetGoal} is the recorded baseline, a new
     * quarry on each change ({@code start}). {@code creepRetarget} moves the one quarry ({@code retarget}) at the
     * blaze's rate. {@code chase} is the reverse: a quarry the bot CAN reach, re-goaled at the same rate, where the
     * guard must stay silent. Every arm runs its full 240 ticks and reads the navigator's verdict on every one: an arm
     * that stopped at the first terminal would miss a latched cap that re-reports itself by running another full search
     * every tick.
     */
    @Test
    void serverFutileGateUnderCreepingGoal(
            Game game, @Plot.Centered @Plot.Size(x = 32, y = 100, z = 32) Plot plot, TestReporter reporter) {
        BlockPos o = plot.at(0, plot.min().getY() + 4, 0);
        final int cx = o.getX();
        final int cz = o.getZ();
        final int floorY = o.getY();

        final Settings settings = Settings.pin(game)
                .set(NAVIGATOR_DEBUG, false)
                // The goal has to be UNREACHABLE, not merely far. With either of these left on, the bot
                // pillars up to it or digs its way somewhere, and the gate is never asked its question.
                .set("allowBreak", false)
                .set("allowPlace", false)
                // Small on purpose. Whether the gate counts a search does not depend on how many nodes that
                // search burned; reproducing the COST would spend a minute of every run.
                .set("pathfinder.maxNodes", 2_000);
        SceneArena.buildFloor(plot, 0, plot.min().getY() + 4, 0);

        SceneBot bot = SceneBot.spawn(game, plot.dimension(), cx + 0.5, floorY + 1, cz + 0.5);
        List<ArmReading> arms = game.onServer(s -> {
            ServerLevel level = s.getLevel(plot.dimension());
            return List.of(
                    creepArm(bot, level, "still", cx, floorY, cz, 0, false),
                    creepArm(bot, level, "creepSetGoal", cx, floorY, cz, 2, false),
                    creepArm(bot, level, "creepRetarget", cx, floorY, cz, 2, true),
                    chaseArm(bot, level, cx, floorY, cz));
        });
        ArmReading still = arms.get(0);
        ArmReading setGoalArm = arms.get(1);
        ArmReading retargetArm = arms.get(2);
        ArmReading chase = arms.get(3);
        reporter.publishEntry("gate.still", still.line());
        reporter.publishEntry("gate.creepSetGoal", setGoalArm.line());
        reporter.publishEntry("gate.creepRetarget", retargetArm.line());
        reporter.publishEntry("gate.chase", chase.line());

        List<String> fails = new ArrayList<>();
        // A census that silently counts nothing reads exactly like a gate that judged everything and
        // let it pass, so prove the channel spoke before reading anything else out of it.
        for (ArmReading arm : arms) {
            if (arm.searches() == 0) {
                fails.add("the gate census channel is silent: one arm ran no search at all, so this reading"
                        + " cannot be used to judge anything: " + arm.line());
            }
        }

        // The claim the fix makes, stated as a number the arm can miss. A cap of 5 admits one unjudged
        // seeding search plus the five it counts; anything past that means the bot is still paying for a
        // goal it cannot reach.
        int cap = settings.integer("navigatorFutileSearchCap");
        if (retargetArm.searches() > cap + 2) {
            fails.add("chasing an unreachable goal ran " + retargetArm.searches() + " searches in 240 ticks" + " (cap "
                    + cap + ", allowed " + (cap + 2) + "): " + retargetArm.line());
        }
        if (!retargetArm.noRoute()) {
            fails.add("the gate never fired: chasing a goal " + HIGH + " blocks overhead that can be neither dug to"
                    + " nor built to produced no 'no route progress' within 240 ticks: " + retargetArm.line());
        }
        // The reverse. A guard that fires on a healthy pursuit is worse than one that never fires.
        if (chase.noRoute()) {
            fails.add("the gate fired on a healthy chase: the goal is 8 blocks away on the same floor and"
                    + " the bot kept walking, yet 'no route progress' was reported: " + chase.line());
        }

        String recover = game.onServer(s -> recoverArm(bot, s.getLevel(plot.dimension()), cx, floorY, cz, fails));
        reporter.publishEntry("gate.recover", recover);
        if (!fails.isEmpty()) {
            fail(String.join("\n", fails));
        }
    }

    /**
     * The latch must not outlive the pursuit that earned it.
     *
     * <p>The latch's only key is the bot's displacement, which is right while the pursuit is the same one. It is WRONG
     * across pursuits: a bot latched on an unreachable flying blaze would carry the latch into the walk toward a zombie
     * it could plainly reach, and never start a search again. {@code start} means "new journey" and clears everything;
     * {@code retarget} means "same journey, the cell moved". This arm asserts the engine half of that contract: latch,
     * DON'T move the bot, then replace the quarry with a new one within easy reach, which the follow takes up with
     * {@code start} — searches must resume and the bot must go. Server thread.
     */
    private static String recoverArm(SceneBot bot, ServerLevel level, int cx, int floorY, int cz, List<String> fails) {
        int step = 0;
        ArmorStand quarry = marker(level, cx + 0.5, floorY + HIGH, cz + 0.5);
        follow(bot, cx + 0.5, floorY + 1, cz + 0.5, 2);
        boolean latched = false;
        for (int t = 0; t < ARM_TICKS && !latched; t++) {
            if (t > 0 && t % 2 == 0) {
                quarry.setPos(cx + sway(++step) + 0.5, floorY + HIGH, cz + 0.5);
            }
            bot.tick();
            if (noRoute(verdict(bot))) {
                latched = true;
            }
        }
        final BlockPos stuckAt = bot.player().blockPosition();
        final Map<String, Long> before = futileSnapshot(bot);
        quarry.discard();
        quarry = marker(level, cx + 4.5, floorY + 1, cz + 0.5);
        String verdict = null;
        for (int t = 0; t < ARM_TICKS; t++) {
            bot.tick();
            verdict = verdict(bot);
        }
        Map<String, Long> after = futileSnapshot(bot);
        BlockPos end = bot.player().blockPosition();
        bot.cancel();
        quarry.discard();
        long searches = searchSum(before, after);
        String line = "recover: phase 1 " + (latched ? "latched" : "WARNING: did not latch") + " (bot stopped at "
                + stuckAt.toShortString() + "); without moving the bot, a new quarry 4 blocks away was set;"
                + " after " + ARM_TICKS + " ticks the navigator's verdict was "
                + (verdict == null ? "still walking" : verdict)
                + " with the bot at " + end.toShortString() + SEMICOLON_SPACE + futileGateLine(before, after);

        // Phase 1 not latching would make phase 2 vacuous — it would prove a latch can be cleared
        // that was never set. Say so rather than reporting a pass.
        if (!latched) {
            fails.add("this arm's precondition did not hold: phase 1 failed to latch, so phase 2 proves" + " nothing: "
                    + line);
        } else if (searches == 0) {
            fails.add("the latch outlived the chase that set it: the bot did not move, but after a new"
                    + " reachable quarry 4 blocks away was set, no search started in " + ARM_TICKS
                    + " ticks — a silent freeze with no terminal state and no log: " + line);
        } else if (end.equals(stuckAt)) {
            fails.add("searching resumed but the bot did not move: the new quarry is 4 blocks away on the"
                    + " same floor, and after " + ARM_TICKS + " ticks the bot is still at "
                    + end.toShortString() + ": " + line);
        }
        return line;
    }

    /**
     * The reverse arm: a quarry the bot CAN reach, re-goaled at the same rate as the creeping one. Same floor, same
     * re-goal call, same tick budget; the only thing that changed is that the goal is eight blocks away instead of
     * ninety straight up. Server thread.
     */
    private static ArmReading chaseArm(SceneBot bot, ServerLevel level, int cx, int floorY, int cz) {
        final Map<String, Long> before = futileSnapshot(bot);
        ArmorStand quarry = marker(level, cx + 4.5, floorY + 1, cz + 0.5);
        follow(bot, cx - 4.5, floorY + 1, cz + 0.5, 1);
        int regoals = 1;
        boolean noRoute = false;
        String verdict = null;
        for (int t = 0; t < ARM_TICKS; t++) {
            if (t > 0 && t % 20 == 0) { // the quarry strolls back along the floor
                quarry.setPos(cx + 4 - (t / 20) % 9 + 0.5, floorY + 1, cz + 0.5);
                regoals++;
            }
            bot.tick();
            verdict = verdict(bot);
            if (noRoute(verdict)) {
                noRoute = true;
            }
        }
        BlockPos end = bot.player().blockPosition();
        Map<String, Long> after = futileSnapshot(bot);
        bot.cancel();
        quarry.discard();
        return new ArmReading(
                "chase: ran the full " + ARM_TICKS + " ticks, moved the quarry " + regoals
                        + " times, last verdict " + (verdict == null ? "still walking" : verdict)
                        + ", bot at " + end.getX() + COMMA + end.getY() + COMMA + end.getZ()
                        + SEMICOLON_SPACE + futileGateLine(before, after),
                searchSum(before, after),
                noRoute);
    }

    /**
     * One arm's reading. The line is for a human; the two numbers are what the test judges on: {@code searches} is the
     * arm's whole share of the gate, terminals included, and {@code noRoute} says whether the guard ever spoke.
     */
    private record ArmReading(String line, long searches, boolean noRoute) {}

    private static long searchSum(Map<String, Long> before, Map<String, Long> after) {
        long sum = 0;
        for (var e : after.entrySet()) {
            sum += e.getValue() - before.getOrDefault(e.getKey(), 0L);
        }
        return sum;
    }

    /** A quarry that hangs where it is put. */
    private static ArmorStand marker(ServerLevel level, double x, double y, double z) {
        ArmorStand m = new ArmorStand(level, x, y, z);
        m.setNoGravity(true);
        level.addFreshEntity(m);
        return m;
    }

    /** Sideways offset of the {@code step}th move: back and forth within 8 of the centre, a new cell every step. */
    private static int sway(int step) {
        int k = Math.floorMod(step, 32);
        return k <= 8 ? k : k <= 24 ? 16 - k : k - 32;
    }

    /**
     * Re-seat the bot on {@code (x, y, z)} and follow the nearest marker, standing off {@code radius}. No idle or
     * progress limit: like the combat approach, the follow keeps pursuing whatever its navigator says.
     */
    private static void follow(SceneBot bot, double x, double y, double z, int radius) {
        bot.player().setPos(x, y, z);
        bot.player().setDeltaMovement(Vec3.ZERO);
        Calls.started(
                "follow the marker",
                bot.tasks()
                        .follow(new MoveContracts.FollowParams(
                                bot.ref(), new MoveContracts.QuarryType(MARKER), radius, 0, 0, Optional.empty(), 0)));
    }

    /** How the navigator's last walk ended, or null while it is still walking; the next re-goal clears it. */
    private static String verdict(SceneBot bot) {
        return bot.navigator().traces().get("walkResult");
    }

    private static boolean noRoute(String verdict) {
        return verdict != null && verdict.contains("no route progress");
    }

    /**
     * One arm: re-seat the bot, have it follow an unreachable quarry, and tick. {@code regoalEvery} zero means the
     * quarry never moves; two means it moves a block every second tick and the follow re-goals each time — the combat
     * approach's idiom at the rate the blaze sank. {@code retarget} picks WHICH re-goal call the arm makes: the same
     * quarry moved ({@code retarget}), or a new quarry in the next cell ({@code start}); the {@code start} arm is a
     * control, its contract still live for {@code CombatProcess.collectSweep}. Server thread.
     */
    private static ArmReading creepArm(
            SceneBot bot,
            ServerLevel level,
            String tag,
            int cx,
            int floorY,
            int cz,
            int regoalEvery,
            boolean retarget) {
        final Map<String, Long> before = futileSnapshot(bot);
        int step = 0;
        ArmorStand quarry = marker(level, cx + 0.5, floorY + HIGH, cz + 0.5);
        follow(bot, cx + 0.5, floorY + 1, cz + 0.5, 2); // every arm starts from the same cell
        int regoals = 1;
        int firstTerminal = -1;
        String firstError = null;
        String verdict = null;
        boolean noRoute = false;
        for (int t = 0; t < ARM_TICKS; t++) {
            if (regoalEvery > 0 && t > 0 && t % regoalEvery == 0) {
                double x = cx + sway(++step) + 0.5;
                if (retarget) {
                    quarry.setPos(x, floorY + HIGH, cz + 0.5);
                } else {
                    quarry.discard();
                    quarry = marker(level, x, floorY + HIGH, cz + 0.5);
                }
                regoals++;
            }
            bot.tick();
            verdict = verdict(bot);
            if (noRoute(verdict)) {
                noRoute = true;
            }
            if (verdict != null && firstTerminal < 0) {
                firstTerminal = t;
                firstError = verdict;
            }
        }
        Map<String, Long> after = futileSnapshot(bot);
        bot.cancel();
        quarry.discard();
        return new ArmReading(
                tag + ": ran the full " + ARM_TICKS + " ticks, set the goal " + regoals + " times, "
                        + (firstTerminal < 0
                                ? "no terminal state during the run"
                                : "first terminal state at t=" + firstTerminal + " (" + firstError + ")")
                        + ", last verdict " + (verdict == null ? "still walking" : verdict) + SEMICOLON_SPACE
                        + futileGateLine(before, after),
                searchSum(before, after),
                noRoute);
    }

    /** The body's futile-gate counters by bucket, from {@code mc.debug.navigator}. */
    private static Map<String, Long> futileSnapshot(SceneBot bot) {
        Map<String, Long> out = new LinkedHashMap<>();
        bot.navigator().counters().forEach((k, v) -> {
            if (k.startsWith(FUTILE)) {
                out.put(k.substring(FUTILE.length()), v);
            }
        });
        return out;
    }

    /**
     * One round's share of the futile-search gate, bucket by bucket. The counters are the body's and outlive one round,
     * so only a DELTA between two snapshots means anything. A zero sum gets its own sentence: all zeros read like "the
     * gate let everything through" when they say the navigator never searched at all.
     */
    private static String futileGateLine(Map<String, Long> before, Map<String, Long> after) {
        long sum = 0;
        StringBuilder sb = new StringBuilder();
        for (var e : after.entrySet()) {
            long v = e.getValue() - before.getOrDefault(e.getKey(), 0L);
            sum += v;
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(e.getKey()).append('=').append(v);
        }
        return sum == 0
                ? "no search at all this round — the navigator never searched for a path, so do not read this"
                        + " line as \"the gate let it through\""
                : sum + " searches this round, gate outcomes: " + sb;
    }

    /**
     * A blaze fight spread ACROSS server ticks instead of crammed into one: {@link #pump()} is the await's condition,
     * run once per server tick, and stops starting new iterations once {@link #SLICE_MS} is gone.
     *
     * <p><b>Why.</b> This fight used to be one loop inside a single server tick; on three dedicated-NeoForge runs out
     * of eight the server crossed {@code max-tick-time=60000} and the watchdog killed it. Not a loader difference and
     * not one runaway search: {@code pathfinder.idleSliceMs} is 30 ms and the search spends that idle slice on every
     * tick a bot chases a blaze hovering out of reach; 3000 iterations x ~20 ms is the 60 s.
     *
     * <p><b>⚠️ The budget bounds the ITERATION COUNT per tick, never the tick.</b> The deadline can only be read
     * between iterations, and the untimed pin lifts the planner's budgets so a search is never truncated
     * mid-measurement: a single slow search blows the slice on its own (measured worstIterMs=80.6 against 40). Any
     * overrun is logged the instant it happens, because a tick that kills the server never reaches {@link #finish()}.
     *
     * <p>The {@code blaze.tick()} / {@code bot.tick()} interleaving is a real requirement: the mob and the bot must
     * advance in lockstep or the fight being measured is not the fight the field sees.
     */
    private static final class BlazeFightRun {
        /** Wall clock one server tick may give this fight; under a vanilla 50 ms tick. Not a production number. */
        private static final long SLICE_MS = 40;

        private final SceneBot bot;

        private final ServerPlayer fp;

        private final int floorY;

        private final int budget;

        private final String tag;

        private final Blaze blaze;

        private final ServerLevel level;

        private final int cx;

        private final int cz;

        /** The evidence, published by the test once the round is over. */
        final Map<String, String> rows = new LinkedHashMap<>();

        private double highest;

        private int iterations;

        private long worstIter;

        private long workNanos;

        private long worstPump;

        private int worstAt = -1;

        private int serverTicks;

        /** Server thread. */
        BlazeFightRun(ServerLevel level, SceneBot bot, int cx, int cz, int floorY, int budget, String tag) {
            this.level = level;
            this.bot = bot;
            this.fp = bot.player();
            this.cx = cx;
            this.cz = cz;
            this.floorY = floorY;
            this.budget = budget;
            this.tag = tag;

            blaze = new Blaze(EntityType.BLAZE, level);
            blaze.setPos(cx + 3.5, floorY + 1, cz + 0.5);
            blaze.setPersistenceRequired(); // AI ON: the whole point
            level.addFreshEntity(blaze);
            blaze.setTarget(fp);
            fp.setPos(cx + 0.5, floorY + 1, cz + 0.5);

            kill(bot, "minecraft:blaze");
            highest = blaze.getY();
        }

        /** Ticks the await may wait: worst case one iteration per server tick. */
        int tickAllowance() {
            return budget + 200;
        }

        private boolean done() {
            return iterations >= budget || !blaze.isAlive();
        }

        /** Advance the fight for at most {@link #SLICE_MS}; true when the fight is over. Server thread. */
        boolean pump() {
            serverTicks++;
            long pumpBegan = System.nanoTime();
            long deadline = pumpBegan + SLICE_MS * 1_000_000L;
            do {
                if (done()) {
                    break;
                }
                long iter = System.nanoTime();
                // No per-iteration breadcrumb: at 50-120 iterations per server tick its logging inflated the
                // very timings this fight reports.
                bot.tick();
                if (blaze.isAlive()) {
                    blaze.tick();
                    highest = Math.max(highest, blaze.getY());
                }
                long spent = System.nanoTime() - iter;
                if (spent > worstIter) {
                    worstIter = spent;
                    worstAt = iterations;
                }
                // THE MOMENT IT HAPPENS, not in finish(): if the overrun is the tick the watchdog kills, finish()
                // never runs.
                if (spent > SLICE_MS * 1_000_000L) {
                    TestMod.LOG.warn(
                            "[blazefight] {} SINGLE ITERATION OVERRAN THE SLICE: iter={} took {} ms"
                                    + " > sliceMs={} — bounded iterations, unbounded cost per iteration",
                            tag,
                            iterations,
                            spent / 1_000_000L,
                            SLICE_MS);
                }
                iterations++;
                if (iterations % 200 == 0) {
                    TestMod.LOG.info(
                            "[blazefight] {} iter={} serverTicks={} workMs={} worstIterMs={}",
                            tag,
                            iterations,
                            serverTicks,
                            workNanos / 1_000_000L,
                            worstIter / 1_000_000L);
                }
            } while (System.nanoTime() < deadline);
            long pump = System.nanoTime() - pumpBegan;
            workNanos += pump;
            if (pump > worstPump) {
                worstPump = pump;
            }
            return done();
        }

        /** Record the evidence, clear the arena, and hand back the outcome. Server thread. */
        BlazeFight finish() {
            long workMs = workNanos / 1_000_000L;
            rows.put(
                    tag + ".workMs",
                    workMs + " ms (" + iterations + " iterations, spread over " + serverTicks + " server ticks)");
            rows.put(
                    tag + ".worstServerTickMs",
                    String.format(Locale.ROOT, "%.1f ms (budget %d ms)", worstPump / 1_000_000.0, SLICE_MS));
            rows.put(
                    tag + ".worstIterMs",
                    String.format(Locale.ROOT, "%.1f ms (iteration %d)", worstIter / 1_000_000.0, worstAt));
            rows.put(
                    tag + ".msPerIter",
                    String.format(Locale.ROOT, "%.2f ms", iterations == 0 ? 0.0 : (double) workMs / iterations));
            BlazeFight out = new BlazeFight(!blaze.isAlive(), iterations, blaze.getHealth(), highest - floorY);
            rows.put(tag + ".dead", String.valueOf(out.dead()));
            rows.put(tag + ".ticks", iterations + (iterations >= budget ? " (budget exhausted)" : ""));
            rows.put(tag + ".hpLeft", String.format(Locale.ROOT, ONE_DECIMAL, out.hp()));
            rows.put(tag + ".highestAboveFloor", String.format(Locale.ROOT, ONE_DECIMAL, out.rise()));
            blaze.discard();
            for (ItemEntity d :
                    level.getEntitiesOfClass(ItemEntity.class, Staging.entityBox(new BlockPos(cx, floorY, cz)))) {
                d.discard();
            }
            return out;
        }
    }

    /**
     * The ender pearl — a drop from a mob whose defence is to stop being there.
     *
     * <p>Measured on 1.21.1: an enderman teleports when its target player looks at it from within 4 blocks, and when
     * hurt by a source that is not a living entity; the bot's melee is the player's, so it never takes the second path.
     * The first is what lost fights: aiming at it from 3.5 blocks counts as a stare, and the teleport picks a spot
     * within ±32 and walks down to the first solid block, which from a plot 145 blocks above the ground is the ground,
     * where the enderman cannot reach the bot again. A fight after the first started with the bot still facing where
     * the last enderman died, which is where the next one spawns. So the bot wears a carved pumpkin, vanilla's own
     * counter: the stare reaction is gone, and the test measures whether driven melee kills an enderman and the kill
     * reaches its loot table.
     *
     * <p>The box only keeps the fight in one place; it cannot keep a teleport inside, since every destination is
     * outside it. Like the blaze, the bot is invulnerable: the fight can be won, not survived.
     *
     * <p>The bar is "more than one kill out of six", set when stare teleports made the count a spread (6,6,6,4,4,4,3,1
     * over eight archived runs). 0-or-1, the systematic break, still reddens; the speed question is
     * {@code fights.slow}, recorded and not gated, with a {@code fights.stall} row per fight that used the whole
     * budget.
     *
     * <p>The pearl is not a roll: each enderman carries a fixed loot seed, so every kill must yield exactly
     * {@link #PEARLS_PER_KILL}, and a short count means a kill did not reach its loot table.
     */
    @Test
    void serverEarnsAnEnderPearl(
            Game game, @Plot.Centered @Plot.Size(x = 16, y = 24, z = 16) Plot plot, TestReporter reporter) {
        BlockPos o = plot.origin();
        final int cx = o.getX();
        final int cz = o.getZ();
        final int floorY = o.getY();

        Settings.pinUntimed(game).set(NAVIGATOR_DEBUG, false);
        SceneArena.buildFloor(plot, 0, 0, 0);
        // A lid and four walls, five high — tall enough for an enderman; they keep the fight in one place.
        final int r = 5;
        final int h = 5;
        buildEnclosure(game, plot, cx, floorY, cz, r, h);

        SceneBot bot = fighter(game, plot, cx, floorY, cz, Items.DIAMOND_SWORD);
        // Vanilla's counter to the stare reaction; see the javadoc.
        game.runOnServer(s -> bot.player().setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN)));

        final int fights = 6;
        final int fightTicks = 4_000;
        int killed = 0;
        int pearls = 0;
        int slow = 0;
        StringBuilder tally = new StringBuilder();
        StringBuilder ticks = new StringBuilder();
        String[] stalls = {null};
        for (int i = 0; i < fights; i++) {
            final int fightNo = i;
            // One server task per fight: the bot and the enderman's own tick in lockstep.
            int[] fight = game.onServer(
                    s -> enderFight(s.getLevel(plot.dimension()), bot, cx, cz, floorY, fightNo, fightTicks, stalls));
            if (fight[0] == 1) {
                killed++;
            } else {
                slow++;
            }
            pearls += fight[1];
            ticks.append(ticks.length() == 0 ? "" : COMMA).append(fight[2]);
            tally.append(tally.length() == 0 ? "" : COMMA).append(fight[0] == 0 ? "×" : fight[1] + "");
        }

        reporter.publishEntry("enderman.killed", killed + SLASH + fights);
        reporter.publishEntry(
                "fights.slow",
                slow + SLASH + fights + " fights used the full " + fightTicks
                        + "-tick budget without a kill; ticks per fight: " + ticks);
        reporter.publishEntry("pearls.perFight", tally + " (× = not killed)");
        reporter.publishEntry("pearls.total", pearls + "");
        if (stalls[0] != null) {
            reporter.publishEntry("fights.stall", stalls[0]);
        }
        assertTrue(
                killed >= 2,
                "a driven bot wearing a carved pumpkin kills an enderman in more than one of " + fights + " fights: "
                        + killed);
        assertEquals(
                killed * PEARLS_PER_KILL,
                pearls,
                "every seeded kill yields exactly what its seed rolls: " + tally + " (× = not killed)");
    }

    /** Build a lid and four walls of stone around the plot's centre, so a fight stays in one place. */
    private static void buildEnclosure(Game game, Plot plot, int cx, int floorY, int cz, int r, int h) {
        game.runOnServer(s -> {
            ServerLevel level = s.getLevel(plot.dimension());
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    for (int dy = 1; dy <= h; dy++) {
                        boolean wall = Math.abs(dx) == r || Math.abs(dz) == r || dy == h;
                        if (wall) {
                            level.setBlockAndUpdate(
                                    new BlockPos(cx + dx, floorY + dy, cz + dz), Blocks.STONE.defaultBlockState());
                        }
                    }
                }
            }
        });
    }

    /**
     * One enderman fight: spawn a seeded enderman, tick it with the bot until it dies or the budget runs out, then
     * collect its drops. Returns {dead, pearls, ticks}. Server thread.
     */
    @SuppressWarnings("PMD.UseVarargs") // stalls is a one-cell slot the fight writes into, not an argument list
    private static int[] enderFight(
            ServerLevel level, SceneBot bot, int cx, int cz, int floorY, int fightNo, int maxTicks, String[] stalls) {
        final ServerPlayer fp = bot.player();
        EnderMan man = new EnderMan(EntityType.ENDERMAN, level);
        // A fixed loot seed makes the drop a constant, so the test asks "do kills reach the loot table" and
        // not "did this roll come up". Mob reads the seed only beside a DeathLootTable, so both are set;
        // load() goes first so the round trip cannot undo the position or persistence set after it.
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        man.saveWithoutId(out);
        CompoundTag tag = out.buildResult();
        tag.putString("DeathLootTable", "minecraft:entities/enderman");
        tag.putLong("DeathLootTableSeed", PEARL_SEED);
        man.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
        man.setPos(cx + 2.5, floorY + 1, cz + 0.5);
        man.setPersistenceRequired();
        level.addFreshEntity(man);
        man.setTarget(fp);

        final int bagBefore = bot.count(Items.ENDER_PEARL);
        kill(bot, "minecraft:enderman");
        long searchesBefore = searches(bot);
        Vec3 prev = man.position();
        double maxJump = 0;
        int t = 0;
        for (; t < maxTicks && man.isAlive(); t++) {
            bot.tick();
            if (man.isAlive()) {
                man.tick(); // AI ON: it fights back and can still teleport
            }
            maxJump = Math.max(maxJump, man.position().distanceTo(prev));
            prev = man.position();
        }
        final int dead = man.isAlive() ? 0 : 1;
        if (t >= maxTicks) {
            // Target lost (a large jump, a long distance, few searches) or a search storm (searches in the
            // hundreds): the four readings that tell the two apart. Recorded, not gated.
            stalls[0] = (stalls[0] == null ? "" : stalls[0] + SEMICOLON_SPACE) + "fight " + fightNo + ": alive="
                    + man.isAlive() + " removed=" + man.isRemoved()
                    + String.format(Locale.ROOT, " dist=%.1f maxJump=%.1f", man.distanceTo(fp), maxJump)
                    + " searches=" + (searches(bot) - searchesBefore)
                    + " process=" + bot.navigator().process().orElse("none");
        }
        bot.tick(10);

        int here = bot.count(Items.ENDER_PEARL) - bagBefore; // a pearl already picked up still counts
        for (ItemEntity d :
                level.getEntitiesOfClass(ItemEntity.class, Staging.entityBox(new BlockPos(cx, floorY, cz)))) {
            if (d.getItem().is(Items.ENDER_PEARL)) {
                here += d.getItem().getCount();
            }
            d.discard();
        }
        man.discard();
        bot.park();
        return new int[] {dead, here, t};
    }

    /** The searches the bot's running navigator has made, or -1 when it has none. Server thread. */
    private static long searches(SceneBot bot) {
        return bot.navigator().counters().getOrDefault("searches", -1L);
    }

    /**
     * A zombie two blocks from an idle bot with a sword, and no order given: with {@code autoFight} on the bot attacks
     * it. {@code CombatChain.bid}: the top threat scoring at least {@code autoFightThreatThreshold} (0.05; a zombie in
     * sight two blocks away scores about 0.6) bids {@code Priorities.COMBAT} and runs an ENGAGE fight. The same staging
     * is ticked with the setting off first, which must leave the zombie untouched.
     */
    @Test
    void autoFightAttacksHostileInReach(Game game, @Plot.Centered Plot plot, TestReporter reporter) {
        BlockPos o = plot.origin();
        final int cx = o.getX();
        final int cz = o.getZ();
        final int floorY = o.getY();
        Settings settings = Settings.pinUntimed(game).set(NAVIGATOR_DEBUG, false);
        SceneArena.buildFloor(plot, 0, 0, 0);
        SceneBot bot = fighter(game, plot, cx, floorY, cz, Items.IRON_SWORD);
        Zombie zombie = game.onServer(s -> {
            ServerLevel level = s.getLevel(plot.dimension());
            Zombie z = new Zombie(EntityType.ZOMBIE, level);
            z.setNoAi(true);
            z.setPersistenceRequired();
            z.setPos(cx + 2.5, floorY + 1, cz + 0.5);
            level.addFreshEntity(z);
            return z;
        });
        game.afterTest(s -> zombie.discard());

        float off = game.onServer(s -> {
            fightTicks(bot, zombie, cx, cz, floorY, 60);
            return zombie.getHealth();
        });
        settings.set("autoFight", true);
        float[] on = game.onServer(s -> {
            int t = fightTicks(bot, zombie, cx, cz, floorY, 400);
            bot.park();
            return new float[] {zombie.getHealth(), t};
        });
        reporter.publishEntry("zombie.health.off", String.valueOf(off));
        reporter.publishEntry("zombie.health.on/ticks", on[0] + SLASH + (int) on[1]);
        assertEquals(zombie.getMaxHealth(), off, "with autoFight off the idle bot hurt the zombie");
        assertTrue(on[0] < zombie.getMaxHealth(), "with autoFight on the bot did not hurt the zombie in 400 ticks");
    }

    /**
     * A fight leashed to an armour stand eight blocks round kills the zombie inside, leaves the one outside alone, and
     * ends back at the stand; without the leash the same order goes out to the second zombie. A third zombie stands
     * inside behind a wall whose only way round leads out: the bot turns back instead of following it.
     */
    @Test
    void leashedFightStaysByItsAnchor(
            Game game, @Plot.Centered @Plot.Size(x = 64, y = 16, z = 32) Plot plot, TestReporter reporter) {
        Settings.pinUntimed(game).set(NAVIGATOR_DEBUG, false).set("allowBreak", false);
        CombatContracts.Leash leash = leashedArena(game, plot);
        SceneBot bot = fighter(
                game,
                plot,
                plot.at(0, 0, 0).getX(),
                plot.at(0, 0, 0).getY(),
                plot.at(0, 0, 0).getZ(),
                Items.DIAMOND_SWORD);
        Zombie inside = still(game, plot, plot.at(5, 1, 0));
        Zombie outside = still(game, plot, plot.at(18, 1, 0));

        LeashedFight near = leashedFight(game, bot, plot, Optional.of(leash), inside, outside);
        reporter.publishEntry("leashed", near.toString());
        assertTrue(near.over(), "the leashed fight did not end: " + near);
        assertTrue(!inside.isAlive(), "the zombie in the area lived: " + near);
        assertEquals(outside.getMaxHealth(), outside.getHealth(), "the zombie outside was attacked: " + near);
        assertTrue(near.furthest() <= 9.0, "the bot left the area: " + near);
        assertTrue(near.end() <= 4.5, "the fight did not end at the anchor: " + near);

        // A wall north of the anchor, open only past x = 14: the way to the mob behind it leads out.
        plot.fill(-30, 1, -4, 14, 4, -4, Blocks.STONE);
        // The item beside it is bait: a sweep for drops must not go round either.
        Zombie behind = still(game, plot, plot.at(0, 1, -6));
        BlockPos bait = plot.at(2, 1, -6);
        ItemEntity item = game.onServer(s -> {
            ServerLevel level = s.getLevel(plot.dimension());
            ItemEntity e = new ItemEntity(
                    level, bait.getX() + 0.5, bait.getY(), bait.getZ() + 0.5, new ItemStack(Items.PORKCHOP));
            level.addFreshEntity(e);
            return e;
        });
        game.afterTest(s -> item.discard());
        LeashedFight round = leashedFight(game, bot, plot, Optional.of(leash), behind, outside);
        reporter.publishEntry("behindWall", round.toString());
        assertTrue(round.over(), "the fight for the mob behind the wall did not end: " + round);
        assertTrue(round.furthest() <= 12.0, "the bot followed the way round out of the area: " + round);
        assertTrue(round.end() <= 4.5, "the fight did not end at the anchor: " + round);

        game.runOnServer(s -> behind.discard());
        // A kill order whose only match is outside did not do what it was asked.
        game.runOnServer(s -> Calls.started(
                "combat kill zombie",
                bot.tasks()
                        .combat(new CombatContracts.Params(
                                bot.ref(),
                                CombatContracts.Mode.KILL,
                                Optional.of(new CombatContracts.FoeType("minecraft:zombie")),
                                false,
                                Optional.of(leash),
                                0))));
        ticked(game, bot, plot, 600, outside);
        String end = String.valueOf(bot.status().lastProcessEnd());
        assertTrue(end.contains("outside the leash"), "a kill order with no zombie in the area did not fail: " + end);

        LeashedFight free = leashedFight(game, bot, plot, Optional.empty(), outside);
        reporter.publishEntry("free", free.toString());
        assertTrue(!outside.isAlive(), "without the leash the far zombie lived, so the leash proved nothing: " + free);
    }

    /** {@code autoFight} with an anchor: it leaves the far zombie alone and walks back after the near one. */
    @Test
    void autoFightStaysByItsAnchor(
            Game game, @Plot.Centered @Plot.Size(x = 64, y = 16, z = 32) Plot plot, TestReporter reporter) {
        Settings settings =
                Settings.pinUntimed(game).set(NAVIGATOR_DEBUG, false).set("allowBreak", false);
        leashedArena(game, plot);
        BlockPos o = plot.at(0, 0, 0);
        SceneBot bot = fighter(game, plot, o.getX(), o.getY(), o.getZ(), Items.DIAMOND_SWORD);
        Zombie inside = still(game, plot, plot.at(6, 1, 0));
        Zombie outside = still(game, plot, plot.at(14, 1, 0));
        settings.set("autoFightAnchor", MARKER).set("autoFightRadius", 8.0).set("autoFight", true);

        LeashedFight fight = ticked(game, bot, plot, 600, inside, outside);
        reporter.publishEntry("auto", fight.toString());
        assertTrue(!inside.isAlive(), "the zombie in the area lived: " + fight);
        assertEquals(outside.getMaxHealth(), outside.getHealth(), "the zombie outside was attacked: " + fight);
        assertTrue(fight.furthest() <= 9.0, "the bot left the area: " + fight);
        assertTrue(fight.end() <= 4.5, "the bot did not walk back to the anchor: " + fight);
    }

    /** An anchor set while {@code autoFight} is already after a far zombie calls it off. */
    @Test
    void autoFightHeedsAnAnchorSetOnTheWay(
            Game game, @Plot.Centered @Plot.Size(x = 64, y = 16, z = 32) Plot plot, TestReporter reporter) {
        Settings settings =
                Settings.pinUntimed(game).set(NAVIGATOR_DEBUG, false).set("allowBreak", false);
        leashedArena(game, plot);
        BlockPos o = plot.at(0, 0, 0);
        SceneBot bot = fighter(game, plot, o.getX(), o.getY(), o.getZ(), Items.DIAMOND_SWORD);
        Zombie far = still(game, plot, plot.at(14, 1, 0));
        settings.set("autoFightThreatThreshold", 0.0).set("autoFight", true);
        LeashedFight chase = ticked(game, bot, plot, 10, far);
        settings.set("autoFightAnchor", MARKER).set("autoFightRadius", 8.0);
        LeashedFight held = ticked(game, bot, plot, 200, far);
        reporter.publishEntry("chase/held", chase + SLASH + held);
        assertTrue(chase.end() > 1.5, "the bot was not after the zombie yet, so the anchor had nothing to stop");
        assertEquals(far.getMaxHealth(), far.getHealth(), "the zombie outside was attacked: " + held);
        assertTrue(held.furthest() <= 10.0, "the bot went on out of the area: " + held);
    }

    /** A retreat that interrupts {@code autoFight} does not end the guard: healed, the bot walks back to its anchor. */
    @Test
    void autoFightComesBackAfterRetreating(
            Game game, @Plot.Centered @Plot.Size(x = 64, y = 16, z = 32) Plot plot, TestReporter reporter) {
        Settings settings =
                Settings.pinUntimed(game).set(NAVIGATOR_DEBUG, false).set("allowBreak", false);
        leashedArena(game, plot);
        BlockPos o = plot.at(0, 0, 0);
        SceneBot bot = fighter(game, plot, o.getX(), o.getY(), o.getZ(), Items.WOODEN_SWORD);
        Zombie zombie = still(game, plot, plot.at(2, 1, 0));
        settings.set("autoFightAnchor", MARKER).set("autoFightRadius", 8.0).set("autoFight", true);
        game.runOnServer(s -> {
            zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            zombie.setHealth(1000f);
        });
        ticked(game, bot, plot, 20, zombie);
        settings.set("autoRetreat", true);
        bot.onServer(p -> {
            p.setHealth(2f);
            return null;
        });
        LeashedFight fled = ticked(game, bot, plot, 60, zombie);
        game.runOnServer(s -> zombie.discard());
        bot.onServer(p -> {
            p.setHealth(20f);
            return null;
        });
        LeashedFight back = ticked(game, bot, plot, 400);
        reporter.publishEntry("fled/back", fled + SLASH + back);
        assertTrue(fled.end() > 5.0, "the bot did not retreat, so there was nothing to come back from: " + fled);
        assertTrue(back.end() <= 4.5, "the bot did not come back to its anchor: " + back);
    }

    /**
     * A bot healed on a retreat, with the zombie still beside it: with nothing to do it keeps going until it is clear,
     * and with a walk waiting it goes back to the walk.
     */
    @Test
    void retreatGoesOnUntilClearUnlessTaskWaits(
            Game game, @Plot.Centered @Plot.Size(x = 64, y = 16, z = 32) Plot plot, TestReporter reporter) {
        Settings settings =
                Settings.pinUntimed(game).set(NAVIGATOR_DEBUG, false).set("allowBreak", false);
        leashedArena(game, plot);
        BlockPos o = plot.at(0, 0, 0);
        SceneBot bot = fighter(game, plot, o.getX(), o.getY(), o.getZ(), Items.WOODEN_SWORD);
        Zombie zombie = still(game, plot, plot.at(2, 1, 0));
        settings.set("autoRetreat", true);

        double idle = healedOnRetreat(game, bot, plot, zombie);
        reporter.publishEntry("idle", String.format(Locale.ROOT, ONE_DECIMAL, idle));
        assertTrue(idle > 12.0, "the idle bot stopped " + idle + " blocks from the zombie");

        bot.moveTo(plot.at(0, 1, 0));
        BlockPos goal = plot.at(5, 1, 4);
        bot.goTo(Targets.block(goal));
        double waiting = healedOnRetreat(game, bot, plot, zombie);
        reporter.publishEntry("taskWaiting", String.format(Locale.ROOT, ONE_DECIMAL, waiting));
        assertTrue(waiting < 8.0, "the bot did not go back to its walk: " + waiting + " blocks from the zombie");
    }

    /**
     * A healed idle bot penned in glass with a zombie outside it, near but unable to reach it: the retreat ends once
     * ten seconds pass without a hit instead of running the bot round its pen.
     */
    @Test
    void healedRetreatEndsWhenTheMobCannotReach(
            Game game, @Plot.Centered @Plot.Size(x = 32, y = 16, z = 32) Plot plot, TestReporter reporter) {
        Settings settings =
                Settings.pinUntimed(game).set(NAVIGATOR_DEBUG, false).set("allowBreak", false);
        plot.fill(-12, 0, -12, 12, 0, 12, Blocks.STONE);
        plot.fill(-12, 1, -12, 12, 6, 12, Blocks.AIR);
        plot.fill(-3, 1, -3, 3, 4, 3, Blocks.GLASS);
        plot.fill(-2, 1, -2, 2, 4, 2, Blocks.AIR);
        BlockPos o = plot.at(0, 0, 0);
        SceneBot bot = fighter(game, plot, o.getX(), o.getY(), o.getZ(), Items.WOODEN_SWORD);
        Zombie zombie = still(game, plot, plot.at(5, 1, 0));
        settings.set("autoRetreat", true);

        health(bot, 2f);
        ticked(game, bot, plot, 10, zombie);
        assertEquals(
                Optional.of("retreat"),
                bot.status().reflexes().flatMap(r -> r.activeChain()),
                "the bot did not retreat");
        health(bot, 20f);
        ticked(game, bot, plot, 240, zombie);
        Optional<String> active = bot.status().reflexes().flatMap(r -> r.activeChain());
        reporter.publishEntry("active", active.orElse("none"));
        assertTrue(active.isEmpty() || !"retreat".equals(active.get()), "the bot is still retreating in its pen");
    }

    /** Start a retreat from {@code zombie}, heal the bot on it, and let it go on: its distance from the zombie then. */
    private static double healedOnRetreat(Game game, SceneBot bot, Plot plot, Zombie zombie) {
        health(bot, 2f);
        ticked(game, bot, plot, 10, zombie);
        assertEquals(
                Optional.of("retreat"),
                bot.status().reflexes().flatMap(r -> r.activeChain()),
                "the bot did not retreat");
        health(bot, 20f);
        ticked(game, bot, plot, 200, zombie);
        return bot.onServer(p -> (double) p.distanceTo(zombie));
    }

    private static void health(SceneBot bot, float health) {
        bot.onServer(p -> {
            p.setHealth(health);
            return null;
        });
    }

    /** How a fight went: whether it ended, the bot's furthest from the anchor, and where it was at the end. */
    private record LeashedFight(boolean over, double furthest, double end, int ticks) {}

    /** A floor with an armour stand at its centre, and the leash that stays within eight blocks of it. */
    private static CombatContracts.Leash leashedArena(Game game, Plot plot) {
        plot.fill(-30, 0, -14, 30, 0, 14, Blocks.STONE);
        plot.fill(-30, 1, -14, 30, 6, 14, Blocks.AIR);
        BlockPos at = plot.at(0, 1, 0);
        ArmorStand stand =
                game.onServer(s -> marker(s.getLevel(plot.dimension()), at.getX() + 0.5, at.getY(), at.getZ() + 1.5));
        game.afterTest(s -> stand.discard());
        return new CombatContracts.Leash(new RouteContracts.EntityAnchor(MARKER), 8.0);
    }

    /** A zombie that stands still at {@code feet} but can be hurt. */
    private static Zombie still(Game game, Plot plot, BlockPos feet) {
        Zombie zombie = game.onServer(s -> {
            ServerLevel level = s.getLevel(plot.dimension());
            Zombie z = new Zombie(EntityType.ZOMBIE, level);
            z.setNoAi(true);
            z.setPersistenceRequired();
            z.setPos(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
            level.addFreshEntity(z);
            return z;
        });
        game.afterTest(s -> zombie.discard());
        return zombie;
    }

    private static LeashedFight leashedFight(
            Game game, SceneBot bot, Plot plot, Optional<CombatContracts.Leash> leash, Zombie... zombies) {
        game.runOnServer(s -> Calls.started(
                "combat engage",
                bot.tasks()
                        .combat(new CombatContracts.Params(
                                bot.ref(), CombatContracts.Mode.ENGAGE, Optional.empty(), false, leash, 0))));
        return ticked(game, bot, plot, 1200, zombies);
    }

    /** Tick the bot and the zombies in lockstep until the bot is idle, or {@code max} ticks for a bot with no order. */
    private static LeashedFight ticked(Game game, SceneBot bot, Plot plot, int max, Zombie... zombies) {
        Vec3 anchor = Vec3.atBottomCenterOf(plot.at(0, 1, 0)).add(0, 0, 1);
        double[] furthest = {0.0};
        int[] t = {0};
        boolean ordered = game.onServer(s -> bot.busy());
        game.await().within(max + 100).as("the fight").until(() -> {
            bot.tick();
            for (Zombie z : zombies) {
                z.invulnerableTime = 0;
            }
            furthest[0] = Math.max(furthest[0], bot.player().position().distanceTo(anchor));
            return ++t[0] >= max || ordered && !bot.busy();
        });
        return game.onServer(s -> new LeashedFight(
                !bot.busy(), furthest[0], bot.player().position().distanceTo(anchor), t[0]));
    }

    /**
     * Tick the bot and the zombie in lockstep, the zombie held in place, until it is hurt or {@code max} ticks pass;
     * the ticks it took. Server thread.
     */
    private static int fightTicks(SceneBot bot, Zombie zombie, int cx, int cz, int floorY, int max) {
        int t = 0;
        for (; t < max && zombie.getHealth() >= zombie.getMaxHealth(); t++) {
            bot.tick();
            zombie.tick(); // its hurt cooldown
            zombie.setPos(cx + 2.5, floorY + 1, cz + 0.5);
            zombie.setDeltaMovement(Vec3.ZERO);
        }
        return t;
    }
}
