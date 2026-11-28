package net.magicterra.worlddriver.application.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.Supplier;
import net.magicterra.worlddriver.api.call.CallContext;
import net.magicterra.worlddriver.api.methods.client.ClientContracts.Clicked;
import net.magicterra.worlddriver.api.methods.client.ClientContracts.ClientRefusal;
import net.magicterra.worlddriver.api.methods.client.ClientContracts.ClientReply;
import net.magicterra.worlddriver.api.methods.client.ClientContracts.HotbarSelected;
import net.magicterra.worlddriver.api.methods.client.ClientContracts.KeySent;
import net.magicterra.worlddriver.api.methods.client.ClientContracts.Refused;
import net.magicterra.worlddriver.api.methods.client.ClientContracts.Replaced;
import net.magicterra.worlddriver.api.methods.client.ClientContracts.SliderSet;
import net.magicterra.worlddriver.api.methods.client.ClientContracts.SlidersRead;
import net.magicterra.worlddriver.api.methods.client.ClientContracts.SlotClicked;
import net.magicterra.worlddriver.api.methods.client.ClientContracts.Typed;
import net.magicterra.worlddriver.api.methods.screen.ScreenContracts.ClickParams;
import net.magicterra.worlddriver.api.methods.screen.ScreenContracts.CloseParams;
import net.magicterra.worlddriver.api.methods.screen.ScreenContracts.Closed;
import net.magicterra.worlddriver.api.methods.screen.ScreenContracts.HotbarParams;
import net.magicterra.worlddriver.api.methods.screen.ScreenContracts.InputRoute;
import net.magicterra.worlddriver.api.methods.screen.ScreenContracts.KeyAction;
import net.magicterra.worlddriver.api.methods.screen.ScreenContracts.KeyParams;
import net.magicterra.worlddriver.api.methods.screen.ScreenContracts.KeyRoute;
import net.magicterra.worlddriver.api.methods.screen.ScreenContracts.KeyVia;
import net.magicterra.worlddriver.api.methods.screen.ScreenContracts.Modifier;
import net.magicterra.worlddriver.api.methods.screen.ScreenContracts.MoveParams;
import net.magicterra.worlddriver.api.methods.screen.ScreenContracts.Moved;
import net.magicterra.worlddriver.api.methods.screen.ScreenContracts.ReplaceParams;
import net.magicterra.worlddriver.api.methods.screen.ScreenContracts.ScreenTree;
import net.magicterra.worlddriver.api.methods.screen.ScreenContracts.Slider;
import net.magicterra.worlddriver.api.methods.screen.ScreenContracts.SliderParams;
import net.magicterra.worlddriver.api.methods.screen.ScreenContracts.SlotClickParams;
import net.magicterra.worlddriver.api.methods.screen.ScreenContracts.TypeParams;
import net.magicterra.worlddriver.api.schema.ApiException;
import net.magicterra.worlddriver.api.schema.ApiIssue;
import net.magicterra.worlddriver.api.thread.ServerThreadHop;
import net.magicterra.worlddriver.application.PlayerMenus;
import net.magicterra.worlddriver.game.ClientHop;
import net.magicterra.worlddriver.game.ui.ClientThread;
import net.magicterra.worlddriver.game.ui.FrameClock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.util.Util;
import net.minecraft.world.inventory.ContainerInput;
import org.lwjgl.glfw.GLFW;

/**
 * Input synthesis for {@code mc.client.screen.close} and {@code mc.client.input.*} (click / slotClick / mouseMove /
 * setHotbarSlot / typeText / replaceText / slider / key). Stateless. Each write checks the caller's {@code contextId}
 * on the client thread as its first step, so a refused one has done nothing.
 */
public final class ClientInput {

    /** How long a click waits for the tick that carries its release before reporting it undelivered. */
    private static final long CLICK_RELEASE_MS = 2_000;

    /**
     * How long input at a walker's element waits for the frame that draws the screen with the cursor on it. Over a
     * second: Dynamic FPS draws an unfocused window once a second by default.
     */
    private static final long HOVER_FRAME_MS = 2_500;

    /**
     * The named keys a caller may press, upper case. The modifiers are there under their GLFW names and the short ones:
     * pressing one is NOT how a modified keybind (ALT+Y) is reached, since that match reads the real keyboard (see
     * ClientKeybinds), but a screen shortcut can want the key itself, and refusing the name outright told callers the
     * key did not exist.
     */
    private static final Map<String, Integer> KEY_NAMES = Map.ofEntries(
            Map.entry("ENTER", GLFW.GLFW_KEY_ENTER),
            Map.entry("RETURN", GLFW.GLFW_KEY_ENTER),
            Map.entry("ESCAPE", GLFW.GLFW_KEY_ESCAPE),
            Map.entry("ESC", GLFW.GLFW_KEY_ESCAPE),
            Map.entry("TAB", GLFW.GLFW_KEY_TAB),
            Map.entry("BACKSPACE", GLFW.GLFW_KEY_BACKSPACE),
            Map.entry("DELETE", GLFW.GLFW_KEY_DELETE),
            Map.entry("DEL", GLFW.GLFW_KEY_DELETE),
            Map.entry("SPACE", GLFW.GLFW_KEY_SPACE),
            Map.entry("LEFT", GLFW.GLFW_KEY_LEFT),
            Map.entry("RIGHT", GLFW.GLFW_KEY_RIGHT),
            Map.entry("UP", GLFW.GLFW_KEY_UP),
            Map.entry("DOWN", GLFW.GLFW_KEY_DOWN),
            Map.entry("HOME", GLFW.GLFW_KEY_HOME),
            Map.entry("END", GLFW.GLFW_KEY_END),
            Map.entry("PAGEUP", GLFW.GLFW_KEY_PAGE_UP),
            Map.entry("PAGEDOWN", GLFW.GLFW_KEY_PAGE_DOWN),
            Map.entry("LEFT_ALT", GLFW.GLFW_KEY_LEFT_ALT),
            Map.entry("LALT", GLFW.GLFW_KEY_LEFT_ALT),
            Map.entry("ALT", GLFW.GLFW_KEY_LEFT_ALT),
            Map.entry("RIGHT_ALT", GLFW.GLFW_KEY_RIGHT_ALT),
            Map.entry("RALT", GLFW.GLFW_KEY_RIGHT_ALT),
            Map.entry("LEFT_CONTROL", GLFW.GLFW_KEY_LEFT_CONTROL),
            Map.entry("LCTRL", GLFW.GLFW_KEY_LEFT_CONTROL),
            Map.entry("CTRL", GLFW.GLFW_KEY_LEFT_CONTROL),
            Map.entry("CONTROL", GLFW.GLFW_KEY_LEFT_CONTROL),
            Map.entry("RIGHT_CONTROL", GLFW.GLFW_KEY_RIGHT_CONTROL),
            Map.entry("RCTRL", GLFW.GLFW_KEY_RIGHT_CONTROL),
            Map.entry("LEFT_SHIFT", GLFW.GLFW_KEY_LEFT_SHIFT),
            Map.entry("LSHIFT", GLFW.GLFW_KEY_LEFT_SHIFT),
            Map.entry("SHIFT", GLFW.GLFW_KEY_LEFT_SHIFT),
            Map.entry("RIGHT_SHIFT", GLFW.GLFW_KEY_RIGHT_SHIFT),
            Map.entry("RSHIFT", GLFW.GLFW_KEY_RIGHT_SHIFT),
            Map.entry("LEFT_SUPER", GLFW.GLFW_KEY_LEFT_SUPER),
            Map.entry("LSUPER", GLFW.GLFW_KEY_LEFT_SUPER),
            Map.entry("SUPER", GLFW.GLFW_KEY_LEFT_SUPER),
            Map.entry("META", GLFW.GLFW_KEY_LEFT_SUPER),
            Map.entry("CMD", GLFW.GLFW_KEY_LEFT_SUPER),
            Map.entry("RIGHT_SUPER", GLFW.GLFW_KEY_RIGHT_SUPER),
            Map.entry("RSUPER", GLFW.GLFW_KEY_RIGHT_SUPER));

    private ClientInput() {}

    /** Closes whatever screen is open and names the one that was. */
    public static Closed closeScreen(CloseParams p) {
        return ClientHop.call(() -> {
            ScreenContext.require(p.contextId());
            Minecraft mc = Minecraft.getInstance();
            Optional<String> was =
                    Optional.ofNullable(mc.screen).map(s -> s.getClass().getSimpleName());
            closeScreen(mc);
            return new Closed(was, ScreenContext.current());
        });
    }

    /**
     * Closes the open screen on the client thread. A server menu open under it, its own container screen or one a mod
     * opened over that, closes as Esc closes a container screen, telling the server: left open there, the server's menu
     * lives on, and the close the server sends once it goes stale shuts whatever screen the client has open by then.
     */
    static void closeScreen(Minecraft mc) {
        if (mc.player != null && mc.player.containerMenu != mc.player.inventoryMenu) {
            mc.player.closeContainer();
        }
        if (mc.screen != null) {
            mc.setScreen(null);
        }
    }

    private static Refused noScreen() {
        return new Refused(ClientRefusal.NO_SCREEN, "no screen is open");
    }

    private static Refused noPlayer() {
        return new Refused(ClientRefusal.NO_PLAYER, "no player is in a world on this client");
    }

    /**
     * Clicks the open screen at a widget ref, aimed at the moment of the click, or at GUI {@code x}/{@code y}; the raw
     * route goes through the mouse handler so input listeners outside the screen see it too.
     */
    public static CompletionStage<ClientReply> click(ClickParams p, CallContext ctx) {
        if (p.ref().isEmpty()) {
            return afterMove(p.x().orElseThrow(), p.y().orElseThrow(), p.contextId(), ctx, () -> clickNow(p));
        }
        return afterHover(p.ref(), ctx, () -> clickNow(p));
    }

    private static ClientReply clickNow(ClickParams p) {
        return ClientHop.call(() -> {
            ScreenContext.require(p.contextId());
            Screen s = Minecraft.getInstance().screen;
            if (s == null) {
                return noScreen();
            }
            double x;
            double y;
            if (p.ref().isPresent()) {
                // Aimed now, not when the caller read the tree: the widget may have moved since, and
                // the click goes through the screen at that point exactly as a human's would.
                ScreenIntrospection.Aim aim = ScreenIntrospection.aim(p.ref().get());
                if (aim.refusal().isPresent()) {
                    return new Refused(ClientRefusal.NO_TARGET, aim.refusal().get());
                }
                x = aim.x();
                y = aim.y();
            } else {
                x = p.x().orElseThrow();
                y = p.y().orElseThrow();
            }
            ScreenTree before = ScreenIntrospection.before(p.returnTree());
            Optional<Boolean> handled;
            if (p.route() == InputRoute.RAW) {
                // MouseHandler.onButton is what GLFW's button callback calls: it fires the loaders'
                // input and screen events, which overlays such as JEI's listen on instead of being a
                // widget of the screen, and then hands the click to the screen at xpos/ypos.
                Minecraft mc = Minecraft.getInstance();
                long window = mc.getWindow().handle();
                parkCursor(mc, x, y);
                MouseButtonInfo button = new MouseButtonInfo(p.button(), 0);
                mc.mouseHandler.onButton(window, button, GLFW.GLFW_PRESS);
                mc.mouseHandler.onButton(window, button, GLFW.GLFW_RELEASE);
                handled = Optional.empty();
            } else {
                // Fire mouseMoved first so HoverButton/Tooltip widgets register the
                // cursor over the target before the click lands — otherwise widgets
                // that toggle on hover (e.g. AbstractSelectionList row highlight)
                // miss the state transition and the click looks like it landed on a
                // non-active widget.
                s.mouseMoved(x, y);
                MouseButtonEvent event = new MouseButtonEvent(x, y, new MouseButtonInfo(p.button(), 0));
                handled = Optional.of(s.mouseClicked(event, false));
                s.mouseReleased(event);
            }
            ScreenIntrospection.After after = ScreenIntrospection.after(before);
            return new Clicked(handled, after.changed(), after.tree(), ScreenContext.current());
        });
    }

    /** Sends a container click on the open menu's slot through the game mode, so the server sees a real packet. */
    public static ClientReply slotClick(SlotClickParams p) {
        ContainerInput clickType = PlayerMenus.clickType(p.type());
        return ClientHop.call(() -> {
            ScreenContext.require(p.contextId());
            Minecraft mc = Minecraft.getInstance();
            if (!(mc.screen instanceof AbstractContainerScreen<?> acs)) {
                return new Refused(ClientRefusal.NO_CONTAINER, "the open screen holds no container menu");
            }
            if (mc.player == null || mc.gameMode == null) {
                return noPlayer();
            }
            var menu = acs.getMenu();
            if (p.slot() >= menu.slots.size()) {
                return new Refused(
                        ClientRefusal.NO_TARGET,
                        "slot " + p.slot() + " is past the menu's last slot " + (menu.slots.size() - 1));
            }
            ScreenTree before = ScreenIntrospection.before(p.returnTree());
            // Same path AbstractContainerScreen.slotClicked takes — routes
            // through MultiPlayerGameMode so the server sees a real
            // ServerboundContainerClickPacket and the menu state stays in sync.
            mc.gameMode.handleContainerInput(menu.containerId, p.slot(), p.button(), clickType, mc.player);
            ScreenIntrospection.After after = ScreenIntrospection.after(before);
            return new SlotClicked(
                    p.slot(),
                    p.button(),
                    p.type(),
                    after.changed(),
                    after.tree(),
                    Optional.of(ScreenContext.current()));
        });
    }

    /** Moves the cursor to GUI {@code x}/{@code y} when given and scrolls the wheel, as the mouse handler would. */
    public static Moved mouseMove(MoveParams p) {
        return ClientHop.call(() -> {
            Minecraft mc = Minecraft.getInstance();
            double scale = mc.getWindow().getGuiScale();
            var mh = mc.mouseHandler;
            if (p.x().isPresent()) {
                parkCursor(mc, p.x().get(), p.y().orElseThrow());
            }
            // The handler GLFW's scroll callback calls, so the wheel lands where a human's would:
            // the screen under xpos/ypos, else the hotbar or a spectator's speed, after the
            // player's own sensitivity and discrete-scroll options.
            if (p.scroll() != 0 || p.scrollX() != 0) {
                mh.onScroll(mc.getWindow().handle(), p.scrollX(), p.scroll());
            }
            return new Moved(mh.xpos, mh.ypos, scale);
        });
    }

    /** The first step of input at a ref: the reply when it is done, or the frame count the cursor was put down at. */
    private record Hovered(ClientReply done, long parkedAt) {}

    /**
     * {@code input} at {@code ref}, on the client thread. For an element a mod's walker listed, the cursor is put on it
     * and a frame drawn first, and the input runs in a task after that: such a widget may learn which element is under
     * the cursor only while it draws (LDLib2's ModularUI does, and a click there goes to that element wherever it
     * lands), so a move and a click within one task reach the element hovered before. Any other input runs in the first
     * task, as it always has. No thread waits for the frame.
     */
    private static CompletionStage<ClientReply> afterHover(
            Optional<Integer> ref, CallContext ctx, Supplier<ClientReply> input) {
        return afterFrame(() -> hoverOrRun(ref, input), input, ctx);
    }

    /**
     * {@code input} at GUI {@code x}/{@code y}, on the client thread. A cursor that has to move there is put down and a
     * frame drawn first, for the same reason as {@link #afterHover}: a screen that finds its hovered element while it
     * draws would otherwise take the click at the element under the cursor's previous place.
     */
    private static CompletionStage<ClientReply> afterMove(
            double x, double y, Optional<String> contextId, CallContext ctx, Supplier<ClientReply> input) {
        return afterFrame(() -> moveOrRun(x, y, contextId, input), input, ctx);
    }

    private static CompletionStage<ClientReply> afterFrame(
            Supplier<Hovered> first, Supplier<ClientReply> input, CallContext ctx) {
        ServerThreadHop hop = ClientHop.hop();
        return hop.submit(first, ctx).thenCompose(step -> {
            if (step.done() != null) {
                return CompletableFuture.completedFuture(step.done());
            }
            // A frame of the screen, not any frame: one that drew nothing or only an overlay leaves the hover where it
            // was. A client that draws nothing in that time gets the input anyway; the reply's tree says what it did.
            return FrameClock.afterScreen(step.parkedAt(), HOVER_FRAME_MS)
                    .thenComposeAsync(frame -> hop.submit(input, ctx), Util.backgroundExecutor());
        });
    }

    /** Client thread. */
    private static Hovered hoverOrRun(Optional<Integer> ref, Supplier<ClientReply> input) {
        if (ref.isEmpty() || !ScreenIntrospection.listedByWalker(ref.get())) {
            return new Hovered(input.get(), -1);
        }
        ScreenIntrospection.Aim aim = ScreenIntrospection.aim(ref.get());
        if (aim.refusal().isPresent()) {
            return new Hovered(
                    new Refused(ClientRefusal.NO_TARGET, aim.refusal().get()), -1);
        }
        parkCursor(Minecraft.getInstance(), aim.x(), aim.y());
        return new Hovered(null, FrameClock.screensDrawn());
    }

    /** Client thread. */
    private static Hovered moveOrRun(double x, double y, Optional<String> contextId, Supplier<ClientReply> input) {
        // Checked before the cursor moves: a stale call must not hover the screen that replaced the one it read.
        ScreenContext.require(contextId);
        Minecraft mc = Minecraft.getInstance();
        double scale = mc.getWindow().getGuiScale();
        // Within half a window pixel: the cursor callback writes the position back in whole pixels.
        boolean there =
                Math.abs(mc.mouseHandler.xpos - x * scale) < 0.5 && Math.abs(mc.mouseHandler.ypos - y * scale) < 0.5;
        if (mc.screen == null || there) {
            return new Hovered(input.get(), -1);
        }
        parkCursor(mc, x, y);
        return new Hovered(null, FrameClock.screensDrawn());
    }

    /** Put the cursor at GUI {@code x}/{@code y} as a moved mouse would, hover included. Client thread. */
    private static void parkCursor(Minecraft mc, double x, double y) {
        double scale = mc.getWindow().getGuiScale();
        double wx = x * scale;
        double wy = y * scale;
        // 1) Move the real GLFW cursor — drives any "cursor visible"
        //    indicator and is what live users would experience.
        GLFW.glfwSetCursorPos(mc.getWindow().handle(), wx, wy);
        // 2) On Xvfb, glfwSetCursorPos doesn't fire the cursor_pos callback, so
        //    MouseHandler.xpos/ypos stay stale and tooltips render at the *previous*
        //    hover spot. The access widener in :common opens those fields, so this is a
        //    plain field write that tiny-remapper rewrites like any other reference.
        mc.mouseHandler.xpos = wx;
        mc.mouseHandler.ypos = wy;
        if (mc.screen != null) {
            mc.screen.mouseMoved(x, y);
        }
    }

    /** Selects the held hotbar slot and tells the server, answering the slot held before. */
    public static ClientReply setHotbarSlot(HotbarParams p) {
        return ClientHop.call(() -> {
            ScreenContext.require(p.contextId());
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null) {
                return noPlayer();
            }
            int prev = player.getInventory().getSelectedSlot();
            player.getInventory().setSelectedSlot(p.slot());
            // Sync to server so subsequent useItem / useItemOn / attack packets
            // resolve against the new held item. Mirrors how vanilla key
            // 1..9 press dispatches (Inventory.swapPaint → setCarriedItemPacket).
            if (player.connection != null) {
                player.connection.send(new ServerboundSetCarriedItemPacket(p.slot()));
            }
            return new HotbarSelected(p.slot(), prev, ScreenContext.current());
        });
    }

    /** Types text into the focused widget, or into the edit box {@code p.ref()} names after focusing it. */
    public static CompletionStage<ClientReply> typeText(TypeParams p, CallContext ctx) {
        return afterHover(p.ref(), ctx, () -> typeNow(p));
    }

    private static ClientReply typeNow(TypeParams p) {
        String t = p.text();
        return ClientHop.call(() -> {
            ScreenContext.require(p.contextId());
            Minecraft mc = Minecraft.getInstance();
            Screen s = mc.screen;
            if (s == null) {
                return noScreen();
            }
            // An element a mod's walker listed is inside one widget, which takes the focus from a click on it.
            boolean listed = p.ref().isPresent()
                    && ScreenIntrospection.listedByWalker(p.ref().get());
            ScreenIntrospection.Aim aim =
                    listed ? ScreenIntrospection.aim(p.ref().get()) : null;
            if (aim != null && aim.refusal().isPresent()) {
                return new Refused(ClientRefusal.NO_TARGET, aim.refusal().get());
            }
            Box named = listed ? null : p.ref().map(ClientInput::editBox).orElse(null);
            if (named != null && named.refusal().isPresent()) {
                return named.refusal().get();
            }
            ScreenTree before = ScreenIntrospection.before(p.returnTree());
            focus(s, aim, named);
            int typed = 0;
            for (int i = 0; i < t.length(); ) {
                int cp = t.codePointAt(i);
                i += Character.charCount(cp);
                if (p.route() == InputRoute.RAW) {
                    // What GLFW's char callback calls: the loaders' character events first, so an
                    // overlay's focused search box (JEI's) gets the character, then the screen.
                    mc.keyboardHandler.charTyped(mc.getWindow().handle(), new CharacterEvent(cp));
                } else {
                    // A whole codepoint, as GLFW's char callback delivers it, non-BMP ones included.
                    s.charTyped(new CharacterEvent(cp));
                }
                typed++;
            }
            ScreenIntrospection.After after = ScreenIntrospection.after(before);
            return new Typed(typed, t.length(), after.changed(), after.tree(), ScreenContext.current());
        });
    }

    /** Focus what typeText was told to type into: a walker's element by a click at it, a text box directly. */
    private static void focus(Screen s, ScreenIntrospection.Aim aim, Box named) {
        if (aim != null) {
            s.mouseMoved(aim.x(), aim.y());
            MouseButtonEvent event =
                    new MouseButtonEvent(aim.x(), aim.y(), new MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_LEFT, 0));
            s.mouseClicked(event, false);
            s.mouseReleased(event);
        }
        if (named != null) {
            // Focused as a click on it would: the screen's focus moves to the box, and the box
            // takes the characters the screen hands its focused child.
            s.setFocused(named.box());
            named.box().setFocused(true);
        }
    }

    /** The text box {@code ref} names, or the refusal: not on the screen, or not a text box. */
    private record Box(EditBox box, Optional<Refused> refusal) {}

    private static Box editBox(int ref) {
        if (ScreenIntrospection.listedByWalker(ref)) {
            Optional<String> gone = ScreenIntrospection.aim(ref).refusal();
            if (gone.isPresent()) {
                return new Box(null, Optional.of(new Refused(ClientRefusal.NO_TARGET, gone.get())));
            }
            return new Box(
                    null,
                    Optional.of(new Refused(
                            ClientRefusal.NO_TARGET,
                            "ref " + ref + " is an element a mod's walker listed, and only a vanilla text box can have"
                                    + " its text replaced: type into it with typeText at its ref")));
        }
        ScreenIntrospection.Target t = ScreenIntrospection.widget(ref);
        if (t.refusal().isPresent()) {
            return new Box(
                    null,
                    Optional.of(new Refused(ClientRefusal.NO_TARGET, t.refusal().get())));
        }
        if (!(t.widget() instanceof EditBox eb)) {
            return new Box(
                    null, Optional.of(new Refused(ClientRefusal.NO_TARGET, "ref " + ref + " is not a text box")));
        }
        return new Box(eb, Optional.empty());
    }

    /**
     * Replace the entire contents of a text input box: the box {@code ref} names, else the one matched by {@code match}
     * (case-insensitive substring of its message/value), else the focused {@link EditBox}, else the sole EditBox on the
     * screen. Calls {@link EditBox#setValue} so the value-listener fires exactly as if the user had retyped it.
     *
     * <p>This is the missing twin of {@link #typeText}: typeText APPENDS at the cursor (and can't clear a pre-filled
     * field), so to overwrite a field you had to spam BACKSPACE first. setValue is atomic and reliable.
     */
    public static ClientReply replaceText(ReplaceParams p) {
        String m = p.match().map(x -> x.trim().toLowerCase(Locale.ROOT)).orElse("");
        return ClientHop.call(() -> {
            ScreenContext.require(p.contextId());
            Screen s = Minecraft.getInstance().screen;
            if (s == null) {
                return noScreen();
            }
            EditBox target = null;
            List<EditBox> edits = new ArrayList<>();
            // 0) a ref names the box outright
            if (p.ref().isPresent()) {
                Box named = editBox(p.ref().get());
                if (named.refusal().isPresent()) {
                    return named.refusal().get();
                }
                target = named.box();
            } else {
                collectWidgets(s, null, edits);
                if (edits.isEmpty()) {
                    return new Refused(ClientRefusal.NO_TARGET, "no text box on screen");
                }
            }
            // 1) explicit match wins
            if (target == null && !m.isEmpty()) {
                for (EditBox e : edits) {
                    String v = e.getValue() == null ? "" : e.getValue();
                    String msg = e.getMessage() == null ? "" : e.getMessage().getString();
                    if (v.toLowerCase(Locale.ROOT).contains(m)
                            || msg.toLowerCase(Locale.ROOT).contains(m)) {
                        target = e;
                        break;
                    }
                }
                if (target == null) {
                    return new Refused(
                            ClientRefusal.NO_TARGET,
                            "no text box matching '" + p.match().get() + "' (found " + edits.size() + ")");
                }
            }
            // 2) focused box
            if (target == null) {
                for (EditBox e : edits) {
                    if (e.isFocused()) {
                        target = e;
                        break;
                    }
                }
            }
            // 3) sole box
            if (target == null) {
                if (edits.size() == 1) {
                    target = edits.get(0);
                } else {
                    return new Refused(
                            ClientRefusal.AMBIGUOUS, edits.size() + " text boxes and none focused — pass match");
                }
            }
            ScreenTree before = ScreenIntrospection.before(p.returnTree());
            String prev = target.getValue();
            target.setValue(p.text());
            target.moveCursorToEnd(false);
            ScreenIntrospection.After after = ScreenIntrospection.after(before);
            return new Replaced(
                    target.getValue(),
                    prev == null ? "" : prev,
                    after.changed(),
                    after.tree(),
                    ScreenContext.current());
        });
    }

    /**
     * Read or set a GUI slider (an {@link AbstractSliderButton} — render distance, volume, FOV, etc.). With no fraction
     * it just READS every slider (label + current 0..1 value) so the agent can see the live value before touching it.
     * With a fraction it sets the matched slider's value, fires the vanilla {@code applyValue}/{@code updateMessage}
     * hooks (so the option actually applies and the label refreshes), and returns the new label + value.
     *
     * <p>Target selection: the slider {@code ref} names, else explicit {@code match} (case-insensitive substring of the
     * slider's message, e.g. "render") first, else {@code index} into the on-screen slider list, else the sole slider.
     */
    public static ClientReply slider(SliderParams p) {
        String m = p.match().map(x -> x.trim().toLowerCase(Locale.ROOT)).orElse("");
        return ClientHop.call(() -> sliderOnScreen(p, m));
    }

    /** The slider a call picked, or the refusal that says why it picked none; exactly one is set. */
    private record SliderPick(AbstractSliderButton slider, Refused refusal) {
        static SliderPick of(AbstractSliderButton slider) {
            return new SliderPick(slider, null);
        }

        static SliderPick refused(ClientRefusal why, String message) {
            return new SliderPick(null, new Refused(why, message));
        }
    }

    private static ClientReply sliderOnScreen(SliderParams p, String m) {
        ScreenContext.require(p.contextId());
        Screen s = Minecraft.getInstance().screen;
        if (s == null) {
            return noScreen();
        }
        List<AbstractSliderButton> sliders = new ArrayList<>();
        collectWidgets(s, sliders, null);
        if (sliders.isEmpty()) {
            return new Refused(ClientRefusal.NO_TARGET, "no slider on screen");
        }

        AbstractSliderButton named = null;
        if (p.ref().isPresent()) {
            SliderPick pick = namedSlider(p.ref().get());
            if (pick.refusal() != null) {
                return pick.refusal();
            }
            named = pick.slider();
        }

        // READ mode — list every slider with its label + current value so the
        // agent always knows the live value (the value is only meaningful when
        // shown). Render-distance label like "Render Distance: 5 chunks".
        if (p.fraction().isEmpty()) {
            List<Slider> list = new ArrayList<>();
            for (int i = 0; i < sliders.size(); i++) {
                AbstractSliderButton sb = sliders.get(i);
                if (named == null || sb == named) {
                    list.add(new Slider(i, sb.getMessage().getString(), sb.value));
                }
            }
            return new SlidersRead(list, ScreenContext.current());
        }

        SliderPick pick = chooseSlider(p, m, sliders, named);
        if (pick.refusal() != null) {
            return pick.refusal();
        }
        return setSlider(pick.slider(), p);
    }

    /** The slider a {@code ref} names, or why it names none. */
    private static SliderPick namedSlider(int ref) {
        ScreenIntrospection.Target t = ScreenIntrospection.widget(ref);
        if (t.refusal().isPresent()) {
            return SliderPick.refused(ClientRefusal.NO_TARGET, t.refusal().get());
        }
        if (t.widget() instanceof AbstractSliderButton sb) {
            return SliderPick.of(sb);
        }
        return SliderPick.refused(ClientRefusal.NO_TARGET, "ref " + ref + " is not a slider");
    }

    /**
     * The slider to set: the one {@code ref} named, else the {@code match}, else the {@code index}, else the sole one.
     */
    private static SliderPick chooseSlider(
            SliderParams p, String m, List<AbstractSliderButton> sliders, AbstractSliderButton named) {
        if (named != null) {
            return SliderPick.of(named);
        }
        if (!m.isEmpty()) {
            for (AbstractSliderButton sb : sliders) {
                if (sb.getMessage().getString().toLowerCase(Locale.ROOT).contains(m)) {
                    return SliderPick.of(sb);
                }
            }
            return SliderPick.refused(
                    ClientRefusal.NO_TARGET,
                    "no slider matching '" + p.match().get() + "' (found " + sliders.size() + ")");
        }
        if (p.index().isPresent()) {
            int index = p.index().get();
            if (index >= sliders.size()) {
                return SliderPick.refused(
                        ClientRefusal.NO_TARGET,
                        "slider index " + index + " is past the last one, " + (sliders.size() - 1));
            }
            return SliderPick.of(sliders.get(index));
        }
        if (sliders.size() == 1) {
            return SliderPick.of(sliders.get(0));
        }
        return SliderPick.refused(ClientRefusal.AMBIGUOUS, sliders.size() + " sliders — pass match or index");
    }

    private static SliderSet setSlider(AbstractSliderButton target, SliderParams p) {
        final ScreenTree before = ScreenIntrospection.before(p.returnTree());
        final double prev = target.value;
        final String prevLabel = target.getMessage().getString();
        // value/applyValue/updateMessage are protected in vanilla and opened by
        // worlddriver.accesswidener. applyValue() commits the new value to the
        // backing Option; updateMessage() refreshes the displayed label. Both must
        // run, and in that order, or the widget shows a stale caption for a value
        // the Option already has.
        target.value = p.fraction().get();
        target.applyValue();
        target.updateMessage();
        ScreenIntrospection.After after = ScreenIntrospection.after(before);
        return new SliderSet(
                target.getMessage().getString(),
                target.value,
                prevLabel,
                prev,
                after.changed(),
                after.tree(),
                ScreenContext.current());
    }

    /**
     * Depth-first walk of a screen's widget tree collecting sliders and/or text boxes. Recurses through
     * {@link ContainerEventHandler} children so it reaches options-list rows (each {@code OptionsList.Entry} is itself
     * a container holding the actual widgets), not just top-level renderables. Pass {@code null} for a bucket you don't
     * care about.
     */
    private static void collectWidgets(GuiEventListener node, List<AbstractSliderButton> sliders, List<EditBox> edits) {
        if (node instanceof AbstractSliderButton sb && sliders != null) {
            sliders.add(sb);
        }
        if (node instanceof EditBox eb && edits != null) {
            edits.add(eb);
        }
        if (node instanceof ContainerEventHandler c) {
            for (GuiEventListener child : c.children()) {
                if (child != node) {
                    collectWidgets(child, sliders, edits);
                }
            }
        }
    }

    /**
     * One half of a key event: where it went, whether it was handed over at all, and — only when the recipient is a
     * screen, the one recipient that answers — whether it took it.
     *
     * <p>The two are different questions and were once one field. A screen that ignores a key returns false, and so
     * does a key that was never delivered; reporting both as {@code pressed:false} made "ESC did not close this screen"
     * indistinguishable from "ESC was never sent". Vanilla screens in particular almost never consume a key RELEASE, so
     * a correctly delivered click reads as {@code handled:false} on its second half every time.
     */
    private record Half(KeyVia via, boolean delivered, Boolean handled) {}

    /** That half, plus the screen standing open once it had landed, its context, and returnTree's answer. */
    private record Tail(Half half, String screenAfter, String contextId, ScreenIntrospection.After after) {}

    /**
     * The screen open right now, or {@code none}.
     *
     * <p>In every key reply because a keystroke is the thing that opens screens, and the caller's NEXT keystroke is
     * routed by whatever this one left behind: a key sent at a screen that the caller does not know is there comes back
     * {@code via:"screen"} with the screen named here, which is the only field that separates "the verb is broken" from
     * "something else was listening".
     */
    private static String screenName() {
        Screen s = Minecraft.getInstance().screen;
        return s == null ? "none" : s.getClass().getSimpleName();
    }

    /**
     * A key event. A press or a release runs on the client thread; a click's release follows at the next client tick,
     * and no thread is held between the two.
     *
     * <p>A real keystroke spans ticks, and a click that collapses into one does not act like one: the press can open or
     * close a screen, so the release belongs to whatever is open AFTER it, and vanilla only consumes a keybind's click
     * on a tick boundary. So the release is routed again from what is open then.
     */
    public static CompletionStage<ClientReply> key(KeyParams p, CallContext ctx) {
        String kn = p.key().trim().toUpperCase(Locale.ROOT);
        int code = glfwKeyCode(kn);
        if (code < 0) {
            throw ApiException.invalidParam("/key", ApiIssue.Code.INVALID_VALUE, "unknown key name: " + p.key());
        }
        int mods = modifierBits(p.modifiers());
        int scan = GLFW.glfwGetKeyScancode(code);
        CompletableFuture<First> first = ClientHop.hop().submit(() -> firstHalf(p, kn, code, scan, mods), ctx);
        if (p.action() != KeyAction.CLICK) {
            return first.thenApply(First::reply);
        }
        return first.thenCompose(f -> {
            if (!(f.reply() instanceof KeySent pressed)) {
                return CompletableFuture.completedFuture(f.reply());
            }
            // returnTree compares against the tree before the press: the click is the press and the release.
            return ClientThread.nextTick(
                            () -> new Tail(
                                    deliver(code, scan, p.route(), false, mods),
                                    screenName(),
                                    ScreenContext.current(),
                                    ScreenIntrospection.after(f.before())),
                            CLICK_RELEASE_MS)
                    .thenApply(rel -> clicked(p, kn, code, pressed, rel));
        });
    }

    /** The first half's reply, and for a click the tree before it that returnTree compares the release against. */
    private record First(ClientReply reply, ScreenTree before) {}

    /** On the client thread: a press, a release, or a click's press. */
    private static First firstHalf(KeyParams p, String kn, int code, int scan, int mods) {
        boolean down = p.action() != KeyAction.RELEASE;
        ScreenContext.require(p.contextId());
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen == null) {
            if (p.route() == KeyRoute.SCREEN) {
                return new First(
                        new Refused(ClientRefusal.NO_SCREEN, "route screen was asked for, but no screen is open"),
                        null);
            }
            // Between worlds there is neither a screen nor a player; the event would reach
            // nothing, and claiming it was delivered would be false.
            if (mc.player == null) {
                return new First(
                        new Refused(
                                ClientRefusal.NO_PLAYER,
                                "no screen open and no player to receive the key — open a screen or join a world first"),
                        null);
            }
        }
        ScreenTree before = ScreenIntrospection.before(p.returnTree());
        Half h = deliver(code, scan, p.route(), down, mods);
        Optional<Boolean> handled = Optional.ofNullable(h.handled());
        ScreenIntrospection.After after =
                p.action() == KeyAction.CLICK ? ScreenIntrospection.After.NONE : ScreenIntrospection.after(before);
        return new First(
                new KeySent(
                        kn,
                        code,
                        p.action(),
                        p.route(),
                        p.modifiers(),
                        h.via(),
                        down && h.delivered(),
                        !down && h.delivered(),
                        down ? handled : Optional.empty(),
                        down ? Optional.empty() : handled,
                        Optional.empty(),
                        screenName(),
                        Optional.empty(),
                        after.changed(),
                        after.tree(),
                        ScreenContext.current()),
                before);
    }

    /** A click's reply from its press and its release; {@code rel} null when the release tick never came. */
    private static ClientReply clicked(KeyParams p, String kn, int code, KeySent pressed, Tail rel) {
        if (rel == null) {
            return new KeySent(
                    kn,
                    code,
                    p.action(),
                    p.route(),
                    p.modifiers(),
                    pressed.via(),
                    pressed.pressed(),
                    false,
                    pressed.pressHandled(),
                    Optional.empty(),
                    Optional.empty(),
                    pressed.screenAfter(),
                    Optional.of("the client did not tick within " + CLICK_RELEASE_MS
                            + " ms, so the key is still down — send action release once it ticks again"),
                    Optional.empty(),
                    Optional.empty(),
                    pressed.contextId());
        }
        // The press can move the screen out from under the release; say so, because the caller's
        // next read of screen.info is explained by it.
        Optional<KeyVia> releaseVia = rel.half().via() == pressed.via()
                ? Optional.empty()
                : Optional.of(rel.half().via());
        return new KeySent(
                kn,
                code,
                p.action(),
                p.route(),
                p.modifiers(),
                pressed.via(),
                pressed.pressed(),
                rel.half().delivered(),
                pressed.pressHandled(),
                Optional.ofNullable(rel.half().handled()),
                releaseVia,
                rel.screenAfter(),
                Optional.empty(),
                rel.after().changed(),
                rel.after().tree(),
                rel.contextId());
    }

    /**
     * Delivers one half of a key event and says where it went.
     *
     * <p>{@code route} picks the recipient: {@code screen} hands it to the open screen, {@code keybind} to the key
     * mappings, {@code auto} to the screen when one is open and to the key mappings otherwise — which is the routing a
     * real keystroke gets from vanilla.
     *
     * <p>With no screen open the event goes through {@code KeyboardHandler.keyPress} as a raw GLFW event, so vanilla's
     * own handling (ESC opens the pause menu, F3 debug, F5 perspective, Q drop, T chat) runs exactly as it does for a
     * player. That method is package-private in vanilla and opened by worlddriver.accesswidener. Forcing
     * {@code keybind} while a screen IS open cannot use it — vanilla would hand the raw event to that screen — so it
     * sets the mapping directly, which is the same thing minus the screen's veto.
     *
     * <p>{@code raw} always uses {@code KeyboardHandler.keyPress}, screen or not: the loaders' input and screen key
     * events fire there, which is the only place an overlay that is not a widget of the screen (JEI's) hears a key, and
     * vanilla decides between the screen and the bindings.
     */
    private static Half deliver(int code, int scan, KeyRoute route, boolean down, int mods) {
        Minecraft mc = Minecraft.getInstance();
        Screen s = mc.screen;
        KeyEvent event = new KeyEvent(code, scan, mods);
        if (route == KeyRoute.RAW) {
            int glfwAction = down ? GLFW.GLFW_PRESS : GLFW.GLFW_RELEASE;
            mc.keyboardHandler.keyPress(mc.getWindow().handle(), glfwAction, event);
            return new Half(KeyVia.RAW, true, null);
        }
        boolean toScreen = switch (route) {
            case SCREEN -> true;
            case KEYBIND, RAW -> false;
            case AUTO -> s != null;
        };
        if (toScreen) {
            if (s == null) {
                return new Half(KeyVia.SCREEN, false, null);
            }
            boolean took = down ? s.keyPressed(event) : s.keyReleased(event);
            return new Half(KeyVia.SCREEN, true, took);
        }
        // The keybind routes report no `handled`: neither KeyboardHandler.keyPress nor
        // KeyMapping.set answers, and inventing a `true` would claim a consumption nobody checked.
        if (s == null) {
            long window = mc.getWindow().handle();
            int glfwAction = down ? GLFW.GLFW_PRESS : GLFW.GLFW_RELEASE;
            mc.keyboardHandler.keyPress(window, glfwAction, event);
            return new Half(KeyVia.KEYBIND, true, null);
        }
        com.mojang.blaze3d.platform.InputConstants.Key k = com.mojang.blaze3d.platform.InputConstants.getKey(event);
        net.minecraft.client.KeyMapping.set(k, down);
        if (down) {
            net.minecraft.client.KeyMapping.click(k);
        }
        return new Half(KeyVia.KEYBIND, true, null);
    }

    /**
     * GLFW modifier bits.
     *
     * <p>These reach a SCREEN, which is handed them as the {@code modifiers} argument it reads for its own shortcuts.
     * They do not reach a modified key binding: that match asks {@code Screen.hasAltDown()}, which reads the real
     * keyboard, so a bit set here is invisible to it — {@code mc.client.input.keybind} is the verb for those.
     */
    private static int modifierBits(List<Modifier> mods) {
        int bits = 0;
        for (Modifier m : mods) {
            bits |= switch (m) {
                case SHIFT -> GLFW.GLFW_MOD_SHIFT;
                case CTRL -> GLFW.GLFW_MOD_CONTROL;
                case ALT -> GLFW.GLFW_MOD_ALT;
                case SUPER -> GLFW.GLFW_MOD_SUPER;
                case CAPS_LOCK -> GLFW.GLFW_MOD_CAPS_LOCK;
                case NUM_LOCK -> GLFW.GLFW_MOD_NUM_LOCK;
            };
        }
        return bits;
    }

    private static int glfwKeyCode(String name) {
        Integer named = KEY_NAMES.get(name);
        if (named != null) {
            return named;
        }
        // F1..F25
        if (name.length() >= 2 && name.charAt(0) == 'F') {
            try {
                int n = Integer.parseInt(name.substring(1));
                if (n >= 1 && n <= 25) {
                    return GLFW.GLFW_KEY_F1 + n - 1;
                }
            } catch (NumberFormatException ignored) {
                // not F and a number: falls through to the single-character names
            }
        }
        // single A..Z
        if (name.length() == 1) {
            char c = name.charAt(0);
            if (c >= 'A' && c <= 'Z') {
                return GLFW.GLFW_KEY_A + c - 'A';
            }
            if (c >= '0' && c <= '9') {
                return GLFW.GLFW_KEY_0 + c - '0';
            }
        }
        return -1;
    }
}
