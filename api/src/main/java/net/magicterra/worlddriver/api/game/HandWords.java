package net.magicterra.worlddriver.api.game;

import net.magicterra.worlddriver.api.methods.interact.InteractContracts.Hand;
import net.magicterra.worlddriver.api.methods.interact.InteractContracts.Interaction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;

/** Between the game's hands and interaction results and the contracts' words for them. */
public final class HandWords {
    private HandWords() {}

    /** The game's hand for a contract hand; anything but {@link Hand#OFF} is the main hand. */
    public static InteractionHand hand(Hand h) {
        return h == Hand.OFF ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    /**
     * The contract's word for an interaction result. The game's results are records now, not the contract's names: a
     * success swings the hand unless it is a consume, and handing over to the empty hand means this item did nothing.
     * {@link Interaction#SUCCESS_NO_ITEM_USED} and {@link Interaction#CONSUME_PARTIAL} have no counterpart here.
     */
    public static Interaction interaction(InteractionResult r) {
        return switch (r) {
            case InteractionResult.Success s ->
                s.swingSource() == InteractionResult.SwingSource.NONE ? Interaction.CONSUME : Interaction.SUCCESS;
            case InteractionResult.Fail _ -> Interaction.FAIL;
            case InteractionResult.Pass _ -> Interaction.PASS;
            case InteractionResult.TryEmptyHandInteraction _ -> Interaction.PASS;
        };
    }
}
