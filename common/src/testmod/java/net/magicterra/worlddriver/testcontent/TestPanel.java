package net.magicterra.worlddriver.testcontent;

import java.util.List;
import net.magicterra.worlddriver.api.game.ScreenTrees;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

/**
 * A widget that keeps its own element tree, as a UI library's root widget does: to vanilla it is one widget with no
 * children, and it hands each click and character to its elements itself, a click to the one it last drew hovered. Two
 * tabs, a button that opens an overlay, a text field, and the overlay with its close button, hidden until opened. Its
 * walker lists them for screen.tree.
 *
 * <p>Opened on the client by a system message starting {@link #OPEN}, so a test on the server can open it.
 */
public final class TestPanel extends AbstractWidget {

    /** The system message that opens the panel's screen on the client. */
    public static final String OPEN = "wd.panelTest:open";

    /**
     * The system message that covers the screen for the milliseconds after it: frames go on, but none draws the panel,
     * as when a frame limiter such as Dynamic FPS skips them, so its hovered part stays where it was.
     */
    public static final String COVER = "wd.panelTest:cover:";

    static {
        // Registered as the panel's class is first used, so on the client only; a mod registers from its client setup.
        ScreenTrees.register(TestPanel.class, TestPanel::list);
    }

    /** One element: drawn at its box, holding the elements of {@code under}. */
    private static final class Part {
        final String type;

        final String label;

        final int left;

        final int top;

        final int width;

        final int height;

        final List<Part> under;

        Part(String type, String label, int x, int y, int width, int height, List<Part> under) {
            this.type = type;
            this.label = label;
            this.left = x;
            this.top = y;
            this.width = width;
            this.height = height;
            this.under = under;
        }

        boolean at(double px, double py) {
            return px >= left && py >= top && px < left + width && py < top + height;
        }
    }

    private final Part tabA = new Part("PanelTab", "Tab A", 30, 30, 50, 16, List.of());

    private final Part tabB = new Part("PanelTab", "Tab B", 84, 30, 50, 16, List.of());

    private final Part openOverlay = new Part("PanelButton", "Open overlay", 30, 52, 104, 16, List.of());

    private final Part field = new Part("PanelField", "Name", 30, 74, 104, 16, List.of());

    private final Part close = new Part("PanelButton", "Close", 150, 60, 50, 16, List.of());

    private final Part overlay = new Part("PanelOverlay", "Overlay", 144, 30, 62, 60, List.of(close));

    private final List<Part> parts = List.of(tabA, tabB, openOverlay, field, overlay);

    private Part tab = tabA;

    private boolean overlayOpen;

    private boolean typing;

    private Part hovered;

    private final StringBuilder text = new StringBuilder();

    TestPanel() {
        super(20, 20, 200, 90, Component.literal("TestPanel"));
    }

    /** Opens the panel's screen when {@code message} asks to. Client thread. */
    public static void received(String message) {
        if (message.startsWith(OPEN)) {
            Minecraft.getInstance().setScreen(new PanelScreen());
        } else if (message.startsWith(COVER)) {
            long until = Util.getMillis() + Long.parseLong(message.substring(COVER.length()));
            Minecraft.getInstance().setOverlay(new Cover(until));
        }
    }

    /** An overlay that draws nothing and lifts itself at {@code until}; the screen under it is not drawn meanwhile. */
    private static final class Cover extends Overlay {
        private final long until;

        Cover(long until) {
            this.until = until;
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
            if (Util.getMillis() >= until) {
                Minecraft.getInstance().setOverlay(null);
            }
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }

    private void list(ScreenTrees.Sink out) {
        for (Part p : parts) {
            add(out, p, p != overlay || overlayOpen);
        }
    }

    private void add(ScreenTrees.Sink out, Part p, boolean shown) {
        ScreenTrees.Element e = ScreenTrees.Element.of(p.type)
                .box(p.left, p.top, p.width, p.height)
                .visible(shown)
                .label(p.label);
        if (p.type.equals("PanelTab")) {
            e = e.selected(p == tab);
        }
        if (p == field) {
            e = e.value(text.toString()).focused(typing);
        }
        ScreenTrees.Sink inside = out.add(p, e);
        for (Part child : p.under) {
            add(inside, child, shown);
        }
    }

    /** The part under the cursor when the panel last drew, not where a click lands. */
    private Part under(double x, double y) {
        if (overlayOpen && close.at(x, y)) {
            return close;
        }
        for (Part p : List.of(tabA, tabB, openOverlay, field)) {
            if (p.at(x, y)) {
                return p;
            }
        }
        return null;
    }

    /**
     * As LDLib2's ModularUI does: the click goes to the part hovered at the last frame, whatever its coordinates, so
     * input that does not let a frame draw with the cursor on the part first misses it.
     */
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        Part hit = hovered;
        typing = hit == field;
        if (hit == tabA || hit == tabB) {
            tab = hit;
        } else if (hit == openOverlay) {
            overlayOpen = true;
        } else if (hit == close) {
            overlayOpen = false;
        }
        return hit != null;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (!typing) {
            return false;
        }
        text.append(event.codepointAsString());
        return true;
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        hovered = under(mouseX, mouseY);
        g.fill(getX(), getY(), getX() + width, getY() + height, 0xFF202020);
        for (Part p : parts) {
            if (p != overlay || overlayOpen) {
                draw(g, p);
            }
        }
    }

    private void draw(GuiGraphicsExtractor g, Part p) {
        g.fill(p.left, p.top, p.left + p.width, p.top + p.height, p == tab ? 0xFF4060A0 : 0xFF505050);
        String shown = p == field ? text.toString() : p.label;
        g.text(Minecraft.getInstance().font, shown, p.left + 3, p.top + 4, 0xFFFFFFFF);
        for (Part child : p.under) {
            draw(g, child);
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput out) {
        defaultButtonNarrationText(out);
    }

    /** The screen the panel is the only widget of. */
    static final class PanelScreen extends Screen {
        PanelScreen() {
            super(Component.literal("Panel test"));
        }

        @Override
        protected void init() {
            addRenderableWidget(new TestPanel());
        }
    }
}
