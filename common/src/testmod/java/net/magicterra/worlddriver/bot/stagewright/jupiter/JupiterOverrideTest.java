package net.magicterra.worlddriver.bot.stagewright.jupiter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.magicterra.stagewright.test.DependsOn;
import net.magicterra.stagewright.test.Game;
import net.magicterra.stagewright.test.Locks;
import net.magicterra.stagewright.test.Scene;
import net.minecraft.world.level.gamerules.GameRules;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

/** Overrides: refused without their lock, held for the test that made them, and undone when it ends. */
@Scene("wd.jupiterSmoke")
class JupiterOverrideTest {

    private static int fireSpreadBefore;

    @Test
    void anOverrideWithoutItsLockIsRefused(Game game) {
        IllegalStateException e = assertThrows(
                IllegalStateException.class, () -> game.override(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0));
        assertTrue(e.getMessage().contains("@ResourceLock(Locks.WORLD_RULES)"), e.getMessage());
    }

    @Test
    @ResourceLock(Locks.WORLD_RULES)
    void anOverrideHoldsForTheTest(Game game) {
        fireSpreadBefore =
                game.onServer(server -> server.getGameRules().get(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER));
        // The fire-tick switch became this radius; 0 is "off" and 128 its default "on".
        int flipped = fireSpreadBefore == 0 ? 128 : 0;
        game.override(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, flipped);
        game.override(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, fireSpreadBefore);
        game.override(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, flipped);
        int held = game.onServer(server -> server.getGameRules().get(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER));
        assertEquals(flipped, held);
    }

    @Test
    @DependsOn("anOverrideHoldsForTheTest")
    @ResourceLock(Locks.WORLD_RULES)
    void andIsUndoneWhenItEnds(Game game) {
        int after = game.onServer(server -> server.getGameRules().get(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER));
        assertEquals(fireSpreadBefore, after);
    }
}
