package net.magicterra.worlddriver.rpc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Where the token comes from, and that the file holding it is the owner's alone. */
class AccessTokenTest {

    @TempDir
    Path dir;

    @AfterEach
    void clearProperty() {
        System.clearProperty(AccessToken.PROPERTY);
    }

    @Test
    void aFirstLaunchWritesARandomTokenAndALaterOneKeepsIt() throws Exception {
        AccessToken first = AccessToken.load(dir);
        String written = Files.readString(dir.resolve(AccessToken.FILE_NAME));
        assertTrue(written.length() >= 40, "32 random bytes, base64: " + written.length());
        assertTrue(first.admits("Bearer " + written));

        AccessToken again = AccessToken.load(dir);
        assertTrue(again.admits("Bearer " + written), "a client configured once keeps working");
        assertEquals(written, Files.readString(dir.resolve(AccessToken.FILE_NAME)));
    }

    @Test
    void twoGamesGetDifferentTokens() throws Exception {
        Path a = Files.createDirectory(dir.resolve("a"));
        Path b = Files.createDirectory(dir.resolve("b"));
        AccessToken.load(a);
        AccessToken.load(b);
        assertNotEquals(
                Files.readString(a.resolve(AccessToken.FILE_NAME)), Files.readString(b.resolve(AccessToken.FILE_NAME)));
    }

    @Test
    void thePropertyOverridesTheFileAndIsWrittenToIt() throws Exception {
        AccessToken.load(dir);
        System.setProperty(AccessToken.PROPERTY, "chosen");
        AccessToken token = AccessToken.load(dir);
        assertTrue(token.admits("Bearer chosen"));
        assertEquals("chosen", Files.readString(dir.resolve(AccessToken.FILE_NAME)));
        try (var files = Files.list(dir)) {
            assertEquals(
                    List.of(dir.resolve(AccessToken.FILE_NAME)),
                    files.toList(),
                    "the rewrite leaves nothing beside it");
        }
    }

    @Test
    void theFileIsReadableByItsOwnerOnly() throws Exception {
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            return;
        }
        AccessToken.load(dir);
        assertEquals(
                "rw-------",
                PosixFilePermissions.toString(Files.getPosixFilePermissions(dir.resolve(AccessToken.FILE_NAME))));
    }

    @Test
    void aTokenFileOthersCanReadIsNarrowedAndKept() throws Exception {
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            return;
        }
        Path file = Files.writeString(dir.resolve(AccessToken.FILE_NAME), "by-hand\n");
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-r--r--"));
        assertTrue(AccessToken.load(dir).admits("Bearer by-hand"));
        assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file)));
    }

    @Test
    void gamesStartingTogetherInOneDirectoryShareOneToken() throws Exception {
        int games = 8;
        ExecutorService pool = Executors.newFixedThreadPool(games);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<AccessToken>> loads = new ArrayList<>();
            for (int i = 0; i < games; i++) {
                loads.add(pool.submit(() -> {
                    start.await();
                    return AccessToken.load(dir);
                }));
            }
            start.countDown();
            List<AccessToken> tokens = new ArrayList<>();
            for (Future<AccessToken> load : loads) {
                tokens.add(load.get());
            }
            String header = "Bearer "
                    + Files.readString(dir.resolve(AccessToken.FILE_NAME)).strip();
            for (AccessToken token : tokens) {
                assertTrue(token.admits(header), "every game holds the token in the file");
            }
        } finally {
            pool.shutdownNow();
        }
        try (var files = Files.list(dir)) {
            assertEquals(List.of(dir.resolve(AccessToken.FILE_NAME)), files.toList());
        }
    }

    @Test
    void theTokenNeverPrintsItself() throws Exception {
        AccessToken token = AccessToken.load(dir);
        assertFalse(token.toString().contains(Files.readString(dir.resolve(AccessToken.FILE_NAME))));
    }
}
