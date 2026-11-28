package net.magicterra.worlddriver.game.body;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;

/**
 * The {@link net.magicterra.worlddriver.bot.control.Navigator}'s movement actuator. Replaces the bot's
 * {@code LocalPlayer.input} so locomotion is driven DIRECTLY at the impulse level (the values vanilla feeds into
 * {@code travel()} via {@code applyInput}'s {@code xxa}/{@code zza}), instead of by simulating key presses that the
 * camera then steers.
 *
 * <p><b>Why.</b> With key-based control the bot moves along the CAMERA yaw ({@code LocalPlayer.travel} rotates the
 * forward impulse by {@code getYRot()}). The Navigator slews the camera toward the heading at only
 * {@link net.magicterra.worlddriver.bot.control.NavigatorConstants#MAX_YAW_SLEW_DEG} °/tick for smooth, jump-free
 * framing — so during a turn the camera lags the intended heading and the forward key drives the bot into a wall (the
 * stall where a block in front holds the bot in place because nothing corrects the heading dynamically). Decoupling
 * fixes this: the Navigator computes the impulse that, AFTER vanilla rotates it by the (lagging) camera yaw, yields
 * motion along the true travel heading. The camera keeps slewing cosmetically; the bot always tracks the target.
 *
 * <p><b>Transparency.</b> Extends {@link KeyboardInput}, so when the Navigator issues no command for a tick this
 * behaves EXACTLY like vanilla — manual play and the Navigator's own key-pressing branches (pillar / bridge / swim /
 * parkour) are unaffected. A command overrides only the horizontal movement vector for that single tick.
 */
public final class AvatarInput extends KeyboardInput {
    private boolean moveCommanded;

    private float cmdForward;

    private float cmdLeft;

    private boolean rawMoveCommanded;

    private float rawForward;

    private boolean jumpCommanded;

    private boolean cmdJump;

    private boolean sneakCommanded;

    private boolean cmdSneak;

    private final JumpRelease jumpRelease = new JumpRelease();

    /** Keyboard input over {@code options}; a {@code command*} call overrides the keys for the tick it is made in. */
    public AvatarInput(Options options) {
        super(options);
    }

    /**
     * Set this tick's RAW forward intent (camera-frame, no decoupling), replacing {@code mc.options.keyUp.setDown(v)} —
     * {@code commandForward(1)} ≡ keyUp held, {@code commandForward(0)} ≡ keyUp released. Unlike {@link #commandMove}
     * (which pre-rotates for camera-decoupled walking) this just drives the bot along the camera, exactly as the
     * keyboard's W key did, for the Navigator's pillar/parkour/ swim/vine branches and the processes' flee/approach
     * loops. Per-tick; the player applies the sneak speed multiplier to it as it does to the keys' vector.
     */
    public void commandForward(float forward) {
        this.rawForward = forward;
        this.rawMoveCommanded = true;
    }

    /**
     * Set this tick's jump intent, replacing {@code mc.options.keyJump.setDown(v)}. Drives {@code keyPresses.jump()}
     * (read by {@code LocalPlayer.aiStep}) DIRECTLY on the player's own input object — so the bot never touches the
     * SHARED global keybind a human's keyboard maps to. Per-tick: consumed and cleared by the next {@link #tick}; an
     * uncommanded tick falls back to the real keyJump, so manual play is untouched the instant the Navigator stops
     * driving (no separate release needed).
     */
    public void commandJump(boolean v) {
        this.cmdJump = v;
        this.jumpCommanded = true;
    }

    /**
     * Set this tick's sneak intent, replacing {@code mc.options.keyShift.setDown(v)}. Drives {@code keyPresses.shift()}
     * directly (see {@link #commandJump}).
     */
    public void commandSneak(boolean v) {
        this.cmdSneak = v;
        this.sneakCommanded = true;
    }

    /**
     * Set this tick's camera-decoupled horizontal movement. {@code left}/{@code forward} are the impulse already
     * pre-rotated from the desired travel heading into the camera frame (see
     * {@link net.magicterra.worlddriver.bot.control.Navigator} for the derivation), so {@code travel()}'s rotate-by-yaw
     * produces motion along the heading no matter how far the slewed camera still has to turn. Consumed (and cleared)
     * by the next {@link #tick}. Jump / sneak / sprint stay on their existing paths — only the movement vector is taken
     * over here.
     */
    public void commandMove(float left, float forward) {
        this.cmdLeft = left;
        this.cmdForward = forward;
        this.moveCommanded = true;
    }

    @Override
    public void tick() {
        // Vanilla pass first: maps keys → move vector and key presses. Keeps manual control and
        // the Navigator's key-driven special branches working, and leaves the forward/back/left/right
        // presses (used by auto-jump / sprint) consistent with the pressed keys.
        super.tick();
        // Full-scale, as the keyboard's vector is: LocalPlayer.applyInput applies the sneak and
        // item-use slow-downs to whatever vector this leaves, so scaling here would apply them twice.
        if (moveCommanded) {
            this.moveVector = new Vec2(cmdLeft, cmdForward);
            moveCommanded = false;
        } else if (rawMoveCommanded) {
            // Raw camera-frame forward (keyUp equivalent): straight along the bot, no
            // decoupling. Left forced to 0 — the bot never strafes, so this also
            // subsumes the old keyLeft/keyRight clears.
            this.moveVector = new Vec2(0f, rawForward);
        }
        rawMoveCommanded = false;
        // Jump / sneak overrides — set the key presses aiStep reads, directly on the
        // player's own input, never the shared global keybind. Per-tick: an uncommanded
        // tick leaves super.tick()'s keyboard-derived value in place (manual play intact). A
        // commanded jump goes through JumpRelease, which lifts a key vanilla's delay is sitting on.
        LocalPlayer p = Minecraft.getInstance().player;
        boolean grounded = p != null && p.input == this && p.onGround() && !p.isInWater() && !p.isInLava();
        Input keys = this.keyPresses;
        boolean jump = jumpRelease.apply(jumpCommanded ? cmdJump : keys.jump(), grounded, jumpCommanded);
        jumpCommanded = false;
        boolean shift = keys.shift();
        if (sneakCommanded) {
            shift = cmdSneak;
            sneakCommanded = false;
        }
        this.keyPresses =
                new Input(keys.forward(), keys.backward(), keys.left(), keys.right(), jump, shift, keys.sprint());
    }
}
