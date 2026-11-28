package net.magicterra.worlddriver.bot.stagewright.jupiter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import net.magicterra.stagewright.test.Game;
import net.magicterra.stagewright.test.Locks;
import net.magicterra.stagewright.test.Scene;
import net.minecraft.world.level.gamerules.GameRules;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceAccessMode;
import org.junit.jupiter.api.parallel.ResourceLock;

/** A scene that declares no world gets the quiet one: midnight with the clock stopped, clear, nothing spawning. */
@Scene("wd.jupiterSmoke")
class JupiterQuietWorldTest {

    @Test
    @ResourceLock(value = Locks.WORLD_CLOCK, mode = ResourceAccessMode.READ)
    @ResourceLock(value = Locks.WEATHER, mode = ResourceAccessMode.READ)
    @ResourceLock(value = Locks.WORLD_RULES, mode = ResourceAccessMode.READ)
    void anUndeclaredWorldIsTheQuietOne(Game game) {
        game.ticks(20);
        long time = game.onServer(s -> s.overworld().getOverworldClockTime() % 24000);
        assertEquals(18000L, time, "midnight, and still midnight twenty ticks later");
        boolean raining = game.onServer(s -> s.overworld().getWeatherData().isRaining());
        assertFalse(raining);
        boolean spawning = game.onServer(s -> s.getGameRules().get(GameRules.SPAWN_MOBS));
        assertFalse(spawning);
    }
}
