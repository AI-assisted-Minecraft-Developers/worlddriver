package net.magicterra.worlddriver.rpc;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;

/**
 * The secret both transports ask of every client, as {@code Authorization: Bearer <token>} on the WebSocket upgrade and
 * on every MCP request.
 *
 * <p>The sockets bind loopback, but loopback is shared by every process and every user on the machine, and a connected
 * client can run any code the game can. So a client has to show it can read {@value #FILE_NAME}, which the game writes
 * beside its port files readable by its own user only, before the port files, so that a client that found a port can
 * find the token. The token is kept across launches, so a client configured with it once keeps working.
 */
public final class AccessToken {

    /** The file in the game's working directory that holds the token. */
    public static final String FILE_NAME = "worlddriver.token";

    /** Sets the token instead of the file's, for a client on another machine that cannot read the file. */
    public static final String PROPERTY = "worlddriver.token";

    private static final String SCHEME = "bearer ";

    private static final int RANDOM_BYTES = 32;

    private final byte[] value;

    private AccessToken(String value) {
        this.value = value.getBytes(StandardCharsets.UTF_8);
    }

    /** A token of exactly {@code value}, which must not be blank. */
    public static AccessToken of(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("an access token must not be blank");
        }
        return new AccessToken(value.strip());
    }

    /**
     * The token for a game whose working directory is {@code dir}: the {@value #PROPERTY} property when set, else the
     * one already in {@value #FILE_NAME}, else a new random one. The file is written whenever it does not already hold
     * the token, readable by the owner only where the file system has POSIX permissions.
     */
    public static AccessToken load(Path dir) throws IOException {
        Path file = dir.resolve(FILE_NAME);
        String wanted = System.getProperty(PROPERTY);
        String stored = Files.isRegularFile(file) ? Files.readString(file).strip() : "";
        String value = wanted != null && !wanted.isBlank() ? wanted.strip() : stored;
        if (value.isEmpty()) {
            byte[] random = new byte[RANDOM_BYTES];
            new SecureRandom().nextBytes(random);
            value = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        }
        if (!value.equals(stored)) {
            write(file, value);
        }
        return new AccessToken(value);
    }

    private static void write(Path file, String value) throws IOException {
        // Written beside it and moved over it, so a client reading it meanwhile sees the old token or the new one,
        // never a missing or empty file.
        Path partial = file.resolveSibling(FILE_NAME + ".partial");
        Files.deleteIfExists(partial);
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            // Created owner-only rather than narrowed after writing, so the token is never readable by others.
            Files.createFile(
                    partial, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        } else {
            Files.createFile(partial);
        }
        Files.writeString(partial, value);
        Files.move(partial, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /** Whether {@code authorization}, an {@code Authorization} header or null, carries this token. */
    public boolean admits(String authorization) {
        if (authorization == null || authorization.length() <= SCHEME.length()) {
            return false;
        }
        String scheme = authorization.substring(0, SCHEME.length()).toLowerCase(Locale.ROOT);
        if (!SCHEME.equals(scheme)) {
            return false;
        }
        byte[] offered = authorization.substring(SCHEME.length()).strip().getBytes(StandardCharsets.UTF_8);
        // Constant time, so how long a wrong token took to refuse says nothing about how much of it was right.
        return MessageDigest.isEqual(value, offered);
    }

    /** The {@code Authorization} header value that carries this token. */
    public String header() {
        return "Bearer " + new String(value, StandardCharsets.UTF_8);
    }

    /** The {@code WWW-Authenticate} header value of a refusal. */
    public static String challenge() {
        return "Bearer realm=\"worlddriver\"";
    }

    @Override
    public String toString() {
        return "AccessToken[hidden]";
    }
}
