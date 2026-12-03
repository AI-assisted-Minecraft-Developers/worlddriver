package net.magicterra.worlddriver.bot.control.controller;

import static net.magicterra.worlddriver.bot.control.NavigatorConstants.PILLAR_FUTILE_TICKS;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.magicterra.worlddriver.debug.GridWorldView;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

/**
 * Where a water climb-out may start its foothold, on the positions the client water scenes reach: a pool six deep with
 * a bank at x=5 one block above the water, and a channel one deep.
 */
class WaterClimbFootholdTest {

    private static final int SURFACE = 8;

    private static final BlockPos SHORT_OF_BANK = new BlockPos(3, SURFACE, 0);

    private static final BlockPos AT_BANK = new BlockPos(4, SURFACE, 0);

    private static GridWorldView pool(int depth) {
        GridWorldView g = new GridWorldView(-1, 0, -5, 12, SURFACE + 6, 11);
        g.fill(-1, 0, -5, 10, SURFACE + 1, 5, GridWorldView.SOLID);
        g.fill(0, SURFACE + 1, -4, 4, SURFACE + 1, 4, GridWorldView.AIR);
        g.fill(0, SURFACE + 1 - depth, -4, 4, SURFACE, 4, GridWorldView.WATER);
        return g;
    }

    @Test
    void openWaterShortOfTheBankWaits() {
        assertFalse(WaterClimb.footholdHere(pool(6), SHORT_OF_BANK, AT_BANK), "the node is one more swim away");
        assertFalse(
                WaterClimb.footholdHere(pool(6), SHORT_OF_BANK, AT_BANK.above()),
                "the climb is beside the bot, but its own column has nothing to place against");
    }

    @Test
    void atTheBankItStarts() {
        assertTrue(WaterClimb.footholdHere(pool(6), AT_BANK, AT_BANK.above()), "the climb is on the bot's own column");
        assertTrue(WaterClimb.footholdHere(pool(6), AT_BANK, new BlockPos(5, SURFACE + 2, 0)), "the top of the bank");
    }

    @Test
    void floorOfShallowWaterCarriesTheFoothold() {
        assertTrue(WaterClimb.footholdHere(pool(1), SHORT_OF_BANK, AT_BANK.above()));
        assertTrue(
                WaterClimb.footholdHere(pool(1), SHORT_OF_BANK.above(), AT_BANK.above()),
                "at the top of a bob the foothold is the water cell below the feet");
    }

    @Test
    void ledgeUnderTheSurfaceDoesNotCarryTheFoothold() {
        GridWorldView g = pool(6);
        g.fill(4, SURFACE - 1, -4, 4, SURFACE - 1, 4, GridWorldView.SOLID);
        assertFalse(
                WaterClimb.footholdHere(g, SHORT_OF_BANK.below(), AT_BANK.above()),
                "sunk beside the ledge, but the cell filled is the one at the surface");
    }

    @Test
    void routeSwimmingAlongTheBankIsNoClimb() {
        assertFalse(WaterClimb.footholdHere(pool(6), AT_BANK, new BlockPos(3, SURFACE, 1)));
    }

    @Test
    void climbWithNoFootholdIsWaitedForOnlySoLong() {
        WaterClimb climb = new WaterClimb();
        for (int i = 0; i < PILLAR_FUTILE_TICKS; i++) {
            assertFalse(climb.mayStart(pool(6), SHORT_OF_BANK, AT_BANK.above()), "tick " + i);
        }
        assertTrue(climb.mayStart(pool(6), SHORT_OF_BANK, AT_BANK.above()));
        assertFalse(climb.mayStart(pool(6), SHORT_OF_BANK, AT_BANK), "a route swimming on never times out");
    }
}
