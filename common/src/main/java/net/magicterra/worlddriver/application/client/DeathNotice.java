package net.magicterra.worlddriver.application.client;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * The server's word that the client's player died, kept until the next client tick reads it. With the
 * {@code doImmediateRespawn} game rule no death screen opens, and the player may be a new one by that tick. Written and
 * read on the client's main thread.
 */
public record DeathNotice(BlockPos at, Component message) {

    private static DeathNotice pending;

    /** Keeps a death at {@code at} with the server's death message. */
    public static void record(BlockPos at, Component message) {
        pending = new DeathNotice(at, message);
    }

    /** The death since the last call, or null. */
    static DeathNotice take() {
        DeathNotice notice = pending;
        pending = null;
        return notice;
    }
}
