package net.magicterra.worlddriver.mixin.client;

import net.magicterra.worlddriver.game.ui.FrameClock;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Counts frames that drew the open screen for {@link FrameClock}: input that needs the screen to have seen the cursor
 * first, as a widget that finds its hovered element while it draws does, has to wait for one of these, and a frame
 * {@code GameRenderer} finished without drawing the screen is not one.
 */
@Mixin(Screen.class)
abstract class ScreenMixin {

    @Inject(method = "renderWithTooltip", at = @At("RETURN"))
    @SuppressWarnings({"PMD.UnusedPrivateMethod", "PMD.UnusedFormalParameter"}) // Mixin calls it; target fixes params
    private void worlddriver$countScreenFrame(
            GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        FrameClock.screenDrawn();
    }
}
