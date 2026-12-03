package net.magicterra.worlddriver.rpc;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

/**
 * The secret both transports ask of every client, as {@code Authorization: Bearer <token>} on the WebSocket upgrade and
 * on every MCP request.
 *
 * <p>The sockets bind loopback, but loopback is shared by every process and every user on the machine, and a connected
 * client can run any code the game can. So a client has to show it can read {@value #FILE_NAME}, which the game writes
 * beside its port files readable by its own user only (POSIX permissions, or an ACL naming only the owner where the
 * file system has ACLs instead), before the port files, so that a client that found a port can find the token. The
 * token is kept across launches, so a client configured with it once keeps working.
 */
public final class AccessToken {

    /** The file in the game's working directory that holds the token. */
    public static final String FILE_NAME = "worlddriver.token";

    /** Sets the token instead of the file's, for a client on another machine that cannot read the file. */
    public static final String PROPERTY = "worlddriver.token";

    /**
     * Sets the token when {@link #PROPERTY} does not: the name the bundled clients read, and how a container is usually
     * handed a secret.
     */
    public static final String ENVIRONMENT = "WORLDDRIVER_TOKEN";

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
     * {@value #ENVIRONMENT} environment variable when set, else the one already in {@value #FILE_NAME}, else a new
     * random one. The file is written whenever it does not already hold the token, and is made readable by its owner
     * only, also when it already held it.
     */
    public static AccessToken load(Path dir) throws IOException {
        String wanted = System.getProperty(PROPERTY);
        return load(dir, wanted != null && !wanted.isBlank() ? wanted : System.getenv(ENVIRONMENT));
    }

    /** {@link #load(Path)} with the chosen token, or null or blank for none chosen. */
    static AccessToken load(Path dir, String wanted) throws IOException {
        Path file = dir.resolve(FILE_NAME);
        String stored = Files.isRegularFile(file) ? Files.readString(file).strip() : "";
        if (wanted != null && !wanted.isBlank()) {
            if (!wanted.strip().equals(stored)) {
                write(dir, file, wanted.strip(), true);
            }
        } else if (stored.isEmpty()) {
            byte[] random = new byte[RANDOM_BYTES];
            new SecureRandom().nextBytes(random);
            // Another game starting in the same directory may write first; then both use its token.
            stored = write(dir, file, Base64.getUrlEncoder().withoutPadding().encodeToString(random), false);
        }
        ownerOnly(file);
        return new AccessToken(wanted != null && !wanted.isBlank() ? wanted.strip() : stored);
    }

    /**
     * Put {@code value} in {@code file}: over what it holds when {@code replace}, else only if there is no file yet.
     * Answers the token the file holds afterwards.
     */
    private static String write(Path dir, Path file, String value, boolean replace) throws IOException {
        // Written to a file of its own, narrowed before the token goes in, and moved or linked into place: a client
        // reading meanwhile sees a whole token, never a missing or empty file, and no one else ever sees it.
        Path partial = Files.createTempFile(dir, FILE_NAME, ".partial");
        try {
            ownerOnly(partial);
            Files.writeString(partial, value);
            if (replace) {
                Files.move(partial, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                return value;
            }
            try {
                // A link fails if the file exists, where a move would overwrite a token another game already uses.
                Files.createLink(file, partial);
            } catch (UnsupportedOperationException e) {
                Files.move(partial, file);
            }
            return value;
        } catch (FileAlreadyExistsException e) {
            return Files.readString(file).strip();
        } finally {
            Files.deleteIfExists(partial);
        }
    }

    /** Leave {@code file} readable and writable by its owner alone, on POSIX and on ACL file systems. */
    private static void ownerOnly(Path file) throws IOException {
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
            return;
        }
        AclFileAttributeView acl = Files.getFileAttributeView(file, AclFileAttributeView.class);
        if (acl != null) {
            acl.setAcl(List.of(AclEntry.newBuilder()
                    .setType(AclEntryType.ALLOW)
                    .setPrincipal(Files.getOwner(file))
                    .setPermissions(EnumSet.allOf(AclEntryPermission.class))
                    .build()));
        }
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
