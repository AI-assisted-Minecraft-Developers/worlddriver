package net.magicterra.worlddriver.game.ui;

import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * How many frames the client has drawn, and a way to wait for the next one.
 *
 * <p>A capture reads the main render target, which holds whatever was drawn LAST. Nothing in the image says when that
 * was: a screen opened one millisecond ago is not in it until the next frame, and the picture that comes back is the
 * right size, entirely plausible, and shows the world as it was before the thing the caller just did. Two of those were
 * read as evidence before this counter existed, and the second one was misread even by someone who had just been warned
 * about the first.
 *
 * <p>{@code fps} does not settle it either — it only rules out a renderer that has stopped completely. A client drawing
 * at 15 fps still hands back a frame up to 66 ms stale, which is several RPC round-trips.
 *
 * <p>So the count is the measurement: two captures carrying the same {@code frame} are the same image, and a capture
 * taken after this counter moves is of a frame drawn after the caller asked for it. Advanced from the end of
 * {@code GameRenderer.render} — the call that fills the target the capture reads — and not from the window's buffer
 * swap, which vanilla runs even on a tick that drew nothing.
 */
public final class FrameClock {

    private static final Counter FRAMES = new Counter();

    /**
     * Frames that drew the open screen. Not the same count: {@code GameRenderer.render} returns normally from a call
     * that drew nothing when a frame limiter such as Dynamic FPS turns its {@code noRender} read true, and draws an
     * overlay instead of the screen while one is up.
     */
    private static final Counter SCREEN_FRAMES = new Counter();

    private FrameClock() {}

    /** Called at the end of every rendered frame; see {@code GameRendererMixin}. */
    public static void frameDrawn() {
        FRAMES.advance();
    }

    /** The number of frames drawn so far in this JVM. */
    public static long drawn() {
        return FRAMES.count.get();
    }

    /**
     * Completes once a frame is drawn after {@code from}, or {@code timeoutMs} passes, with the count reached either
     * way, so {@code result > from} is the test for "a fresh frame exists". Holds no thread, so it is safe on the
     * client thread too, where it simply completes after this frame.
     */
    public static CompletableFuture<Long> after(long from, long timeoutMs) {
        return FRAMES.after(from, timeoutMs);
    }

    /** Called each time a screen has been drawn; see {@code ScreenMixin}. */
    public static void screenDrawn() {
        SCREEN_FRAMES.advance();
    }

    /** The number of times a screen has been drawn so far in this JVM. */
    public static long screensDrawn() {
        return SCREEN_FRAMES.count.get();
    }

    /** As {@link #after}, for a frame that drew the open screen. */
    public static CompletableFuture<Long> afterScreen(long from, long timeoutMs) {
        return SCREEN_FRAMES.after(from, timeoutMs);
    }

    private static final class Counter {
        final AtomicLong count = new AtomicLong();

        final Queue<CompletableFuture<Long>> waiters = new ConcurrentLinkedQueue<>();

        void advance() {
            long now = count.incrementAndGet();
            CompletableFuture<Long> w;
            while ((w = waiters.poll()) != null) {
                w.complete(now);
            }
        }

        CompletableFuture<Long> after(long from, long timeoutMs) {
            CompletableFuture<Long> f = new CompletableFuture<>();
            waiters.add(f);
            // A frame drawn between the caller reading `from` and the add above polled nothing for us.
            if (count.get() > from) {
                f.complete(count.get());
            }
            CompletableFuture.delayedExecutor(timeoutMs, TimeUnit.MILLISECONDS).execute(() -> {
                if (f.complete(count.get())) {
                    waiters.remove(f);
                }
            });
            return f;
        }
    }
}
