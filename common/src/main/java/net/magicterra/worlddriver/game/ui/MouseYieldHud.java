package net.magicterra.worlddriver.game.ui;

import net.magicterra.worlddriver.config.GameConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * The on-screen "the bot is driving" badge. Rendered from each loader's HUD hook (Fabric {@code HudRenderCallback},
 * NeoForge {@code RenderGuiEvent.Post}) — both hand us a {@link GuiGraphicsExtractor}, so the drawing itself lives here
 * once.
 *
 * <p>Two lines, top-right: WHAT is driving, and WHO owns the mouse. Top-right because the F3 debug overlay owns the
 * top-left and boss bars the top-centre. It answers the question a released cursor otherwise leaves open — "is the game
 * broken, or is the bot working?" — and advertises the way back in (double-tap ESC).
 */
public final class MouseYieldHud {

    private static final int COLOR_DRIVING = 0xFFFFB300; // amber: the bot is driving the player

    private static final int COLOR_YIELDED = 0xFFB0B0B0; // grey: informational

    private static final int COLOR_RECLAIM = 0xFF7FD98A; // green: you hold the mouse

    private static final int COLOR_BACKDROP = 0x90000000;

    private static final int MARGIN = 4;

    private static final int LINE_H = 10;

    private MouseYieldHud() {}

    /** Draw the badge if the bot is driving. No-op otherwise (and while the HUD is hidden). */
    public static void render(GuiGraphicsExtractor gfx) {
        if (!GameConfig.mouseYieldHud || gfx == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.options == null || mc.options.hideGui) {
            return;
        }
        if (!MouseYield.driving()) {
            return;
        }

        String who = MouseYield.driver();
        Component line1 = who.isEmpty()
                ? Component.translatable("hud.worlddriver.driving")
                : Component.translatable("hud.worlddriver.driving.named", who);
        Component line2;
        int color2;
        if (MouseYield.reclaimed()) {
            line2 = Component.translatable("hud.worlddriver.reclaimed");
            color2 = COLOR_RECLAIM;
        } else if (MouseYield.yielded()) {
            line2 = Component.translatable("hud.worlddriver.yielded");
            color2 = COLOR_YIELDED;
        } else {
            // Driving but nothing released — mouseYield off, or a screen owns the cursor.
            line2 = Component.translatable("hud.worlddriver.escHint");
            color2 = COLOR_YIELDED;
        }

        Font font = mc.font;
        int width = Math.max(font.width(line1), font.width(line2));
        int right = mc.getWindow().getGuiScaledWidth() - MARGIN;
        int x = right - width;
        int y = MARGIN;

        gfx.fill(x - 3, y - 2, right + 2, y + LINE_H * 2 + 1, COLOR_BACKDROP);
        gfx.text(font, line1, x, y, COLOR_DRIVING);
        gfx.text(font, line2, x, y + LINE_H, color2);
    }
}
