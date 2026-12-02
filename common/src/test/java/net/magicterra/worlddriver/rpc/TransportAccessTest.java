package net.magicterra.worlddriver.rpc;

import static net.magicterra.worlddriver.application.TestTransports.AUTHORIZATION;
import static net.magicterra.worlddriver.application.TestTransports.mcp;
import static net.magicterra.worlddriver.application.TestTransports.rpc;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import net.magicterra.worlddriver.application.DriverApplication;
import net.magicterra.worlddriver.mcp.McpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Both network transports apply one Origin policy and ask for one token.
 *
 * <p>A browser page can open a WebSocket to loopback (WebSockets are outside CORS) and can send an {@code Origin: null}
 * POST from a sandboxed iframe; any other process on the machine can connect without a browser at all. Either reaches
 * {@code mc.script.eval}, which owns the process, so the handshake and the POST are the only places to refuse them.
 */
@Timeout(30)
class TransportAccessTest {

    @Test
    void policyAllowsOnlyAbsentOrLoopbackHttpOrigins() {
        assertTrue(OriginPolicy.isAllowed(null));
        assertTrue(OriginPolicy.isAllowed("http://localhost:3000"));
        assertTrue(OriginPolicy.isAllowed("http://127.0.0.1"));
        assertTrue(OriginPolicy.isAllowed("https://[::1]:8443"));

        assertFalse(OriginPolicy.isAllowed("null"), "the opaque origin of a sandboxed iframe");
        assertFalse(OriginPolicy.isAllowed(""));
        assertFalse(OriginPolicy.isAllowed("https://evil.example"));
        assertFalse(OriginPolicy.isAllowed("http://localhost.evil.example"));
        assertFalse(OriginPolicy.isAllowed("http://127.0.0.1@evil.example"));
        assertFalse(OriginPolicy.isAllowed("file://localhost"));
        assertFalse(OriginPolicy.isAllowed("not a uri"));
    }

    // ------------------------------------------------------------------ WebSocket

    @Test
    void rpcHandshakeFromForeignOriginIsRefused() throws Exception {
        try (RpcServer server = rpc(new DriverApplication())) {
            assertEquals(403, handshakeStatus(server.port(), "https://evil.example", AUTHORIZATION));
        }
    }

    @Test
    void rpcHandshakeFromTheNullOriginIsRefused() throws Exception {
        try (RpcServer server = rpc(new DriverApplication())) {
            assertEquals(403, handshakeStatus(server.port(), "null", AUTHORIZATION));
        }
    }

    @Test
    void rpcHandshakeWithoutOriginOrFromLoopbackIsAccepted() throws Exception {
        try (RpcServer server = rpc(new DriverApplication())) {
            assertEquals(101, handshakeStatus(server.port(), null, AUTHORIZATION));
            assertEquals(101, handshakeStatus(server.port(), "http://127.0.0.1:5173", AUTHORIZATION));
        }
    }

    @Test
    void rpcHandshakeWithoutTheTokenIsRefused() throws Exception {
        try (RpcServer server = rpc(new DriverApplication())) {
            assertEquals(401, handshakeStatus(server.port(), null, null));
            assertEquals(401, handshakeStatus(server.port(), null, "Bearer wrong-token"));
            assertEquals(401, handshakeStatus(server.port(), null, "test-token"), "a token without its scheme");
        }
    }

    /**
     * Status code of a raw RFC 6455 upgrade request; a null {@code origin} or {@code authorization} sends no such
     * header.
     */
    static int handshakeStatus(int port, String origin, String authorization) throws Exception {
        try (Socket s = new Socket("127.0.0.1", port)) {
            s.setSoTimeout(10_000);
            StringBuilder req = new StringBuilder()
                    .append("GET /rpc HTTP/1.1\r\n")
                    .append("Host: 127.0.0.1:")
                    .append(port)
                    .append("\r\n")
                    .append("Upgrade: websocket\r\n")
                    .append("Connection: Upgrade\r\n")
                    .append("Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\n")
                    .append("Sec-WebSocket-Version: 13\r\n");
            if (origin != null) {
                req.append("Origin: ").append(origin).append("\r\n");
            }
            if (authorization != null) {
                req.append("Authorization: ").append(authorization).append("\r\n");
            }
            req.append("\r\n");
            OutputStream os = s.getOutputStream();
            os.write(req.toString().getBytes(StandardCharsets.US_ASCII));
            os.flush();
            String status =
                    new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.US_ASCII)).readLine();
            if (status == null) {
                throw new IllegalStateException("connection closed without a status line");
            }
            return Integer.parseInt(status.split(" ")[1]);
        }
    }

    // ------------------------------------------------------------------ MCP HTTP

    @Test
    void mcpPostFromForeignOriginIsRefused() throws Exception {
        try (McpServer server = mcp(new DriverApplication())) {
            assertEquals(
                    403,
                    ping(server.port(), "https://evil.example", AUTHORIZATION).statusCode());
        }
    }

    @Test
    void mcpPostFromTheNullOriginIsRefused() throws Exception {
        try (McpServer server = mcp(new DriverApplication())) {
            assertEquals(403, ping(server.port(), "null", AUTHORIZATION).statusCode());
        }
    }

    @Test
    void mcpPostWithoutOriginOrFromLoopbackIsAccepted() throws Exception {
        try (McpServer server = mcp(new DriverApplication())) {
            assertEquals(200, ping(server.port(), null, AUTHORIZATION).statusCode());
            assertEquals(
                    200,
                    ping(server.port(), "http://localhost:6274", AUTHORIZATION).statusCode());
        }
    }

    @Test
    void mcpPostWithoutTheTokenIsRefusedWithAChallenge() throws Exception {
        try (McpServer server = mcp(new DriverApplication())) {
            HttpResponse<String> none = ping(server.port(), null, null);
            assertEquals(401, none.statusCode());
            assertTrue(none.headers().firstValue("WWW-Authenticate").orElse("").startsWith("Bearer"));
            assertEquals(401, ping(server.port(), null, "Bearer wrong-token").statusCode());
            assertEquals(401, ping(server.port(), null, "bearer").statusCode(), "a scheme without a token");
        }
    }

    @Test
    void theToolPageIsOpenAndNoOtherPathAnswers() throws Exception {
        try (McpServer server = mcp(new DriverApplication())) {
            HttpClient client = HttpClient.newHttpClient();
            URI base = URI.create("http://127.0.0.1:" + server.port());
            assertEquals(
                    200,
                    client.send(
                                    HttpRequest.newBuilder(base.resolve("/")).build(),
                                    HttpResponse.BodyHandlers.discarding())
                            .statusCode());
            // Where a client answered 401 looks for OAuth metadata: there is none.
            assertEquals(
                    404,
                    client.send(
                                    HttpRequest.newBuilder(base.resolve("/.well-known/oauth-protected-resource"))
                                            .build(),
                                    HttpResponse.BodyHandlers.discarding())
                            .statusCode());
        }
    }

    @Test
    void tokenSchemeIsCaseInsensitive() {
        AccessToken token = AccessToken.of("test-token");
        assertTrue(token.admits("Bearer test-token"));
        assertTrue(token.admits("bearer test-token"));
        assertFalse(token.admits("Basic test-token"));
        assertFalse(token.admits("Bearer test-token-and-more"));
        assertFalse(token.admits(null));
    }

    private static HttpResponse<String> ping(int port, String origin, String authorization) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/mcp"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"ping\"}"));
        if (origin != null) {
            b.header("Origin", origin);
        }
        if (authorization != null) {
            b.header("Authorization", authorization);
        }
        return HttpClient.newHttpClient().send(b.build(), HttpResponse.BodyHandlers.ofString());
    }
}
