package net.magicterra.worlddriver.bot.stagewright.jupiter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.magicterra.stagewright.test.Game;
import net.magicterra.stagewright.test.Locks;
import net.magicterra.stagewright.test.Scene;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceAccessMode;
import org.junit.jupiter.api.parallel.ResourceLock;

/** The world wd.jupiterDeclaredWorld.yaml declares, setting by setting, as the game ended up with it. */
@Scene("wd.jupiterDeclaredWorld")
class JupiterSceneWorldTest {

    @Test
    void theWorldWasCreatedAsDeclared(Game game) {
        long seed = game.onServer(s -> s.getWorldGenSettings().options().seed());
        assertEquals(5471L, seed);
        boolean structures =
                game.onServer(s -> s.getWorldGenSettings().options().generateStructures());
        assertFalse(structures, "structures were turned off");
        Difficulty difficulty = game.onServer(s -> s.getWorldData().getDifficulty());
        assertEquals(Difficulty.HARD, difficulty);
        // The flat preset's default layers: bedrock, two of dirt, grass on top.
        boolean bedrock = game.onServer(
                s -> s.overworld().getBlockState(new BlockPos(0, -64, 0)).is(Blocks.BEDROCK));
        boolean grass = game.onServer(
                s -> s.overworld().getBlockState(new BlockPos(0, -61, 0)).is(Blocks.GRASS_BLOCK));
        assertTrue(bedrock && grass, "the overworld is flat");
        boolean pack = game.onServer(s -> s.getPackRepository().getSelectedIds().contains("trade_rebalance"));
        assertTrue(pack, "the experimental trade rebalance pack is on");
    }

    @Test
    @ResourceLock(value = Locks.WORLD_CLOCK, mode = ResourceAccessMode.READ)
    @ResourceLock(value = Locks.WEATHER, mode = ResourceAccessMode.READ)
    @ResourceLock(value = Locks.WORLD_RULES, mode = ResourceAccessMode.READ)
    void theLoadedWorldHasTheDeclaredRulesClockAndWeather(Game game) {
        boolean keepInventory = game.onServer(s -> s.getGameRules().get(GameRules.KEEP_INVENTORY));
        assertTrue(keepInventory);
        int randomTickSpeed = game.onServer(s -> s.getGameRules().get(GameRules.RANDOM_TICK_SPEED));
        assertEquals(0, randomTickSpeed);
        game.ticks(20);
        long time = game.onServer(s -> s.overworld().getOverworldClockTime() % 24000);
        assertEquals(6000L, time, "noon, and still noon twenty ticks later");
        boolean raining = game.onServer(s -> s.overworld().getWeatherData().isRaining());
        assertTrue(raining);
        boolean weatherCycle = game.onServer(s -> s.getGameRules().get(GameRules.ADVANCE_WEATHER));
        assertFalse(weatherCycle, "the weather is frozen");
    }
}
