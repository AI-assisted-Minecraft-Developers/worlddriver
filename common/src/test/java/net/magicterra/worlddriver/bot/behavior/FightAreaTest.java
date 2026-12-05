package net.magicterra.worlddriver.bot.behavior;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** The anchors the {@code autoFightAnchor} setting takes. */
class FightAreaTest {

    @Test
    void positionsAndSelectorsAreRead() {
        assertNotNull(FightArea.parse("100,64,-20", 12));
        assertNotNull(FightArea.parse("100, 64.5, -20, minecraft:the_nether", 12));
        assertNotNull(FightArea.parse("Alice", 12));
        assertNotNull(FightArea.parse("minecraft:villager", 12));
    }

    @Test
    void positionThatCannotBeReadIsNoSelector() {
        assertNull(FightArea.parse("100,64", 12));
        assertNull(FightArea.parse("100,64,x", 12));
        assertNull(FightArea.parse("100,64,-20,", 12));
        assertNull(FightArea.parse("100,64,-20,the nether", 12));
        assertNull(FightArea.parse("100 64 -20", 12));
    }
}
