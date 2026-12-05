package net.magicterra.worlddriver.bot.behavior.reflex;

import net.magicterra.worlddriver.game.body.Menus;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Items;

/**
 * Puts a shield from the bag in an empty offhand. Only an empty one: whatever else is there was put there on purpose, a
 * totem above all.
 */
final class OffhandShield {

    private OffhandShield() {}

    /** Whether the offhand holds a shield. */
    static boolean held(Player p) {
        return p.getOffhandItem().is(Items.SHIELD);
    }

    /**
     * Moves a shield to the offhand if that is empty; returns whether it moved one. The inventory menu must be open.
     */
    static boolean take(Player p, Menus menus) {
        if (!p.getOffhandItem().isEmpty()) {
            return false;
        }
        var menu = p.inventoryMenu;
        for (int slot = AutoTotem.FIRST_BACKPACK; slot <= AutoTotem.LAST_HOTBAR; slot++) {
            if (menu.getSlot(slot).getItem().is(Items.SHIELD)) {
                menus.containerClick(menu.containerId, slot, AutoTotem.OFFHAND_BUTTON, ContainerInput.SWAP);
                return held(p);
            }
        }
        return false;
    }
}
