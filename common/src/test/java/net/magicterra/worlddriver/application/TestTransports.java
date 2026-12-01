package net.magicterra.worlddriver.application;

import java.io.IOException;
import net.magicterra.worlddriver.mcp.McpServer;
import net.magicterra.worlddriver.rpc.AccessToken;
import net.magicterra.worlddriver.rpc.RpcServer;

/** A transport over {@code app}'s registry and event feed, on an ephemeral loopback port. */
public final class TestTransports {
    /** The token every test server asks for. */
    public static final AccessToken TOKEN = AccessToken.of("test-token");

    /** {@link #TOKEN}'s {@code Authorization} header value, for a test's own HTTP or WebSocket client. */
    public static final String AUTHORIZATION = TOKEN.header();

    private TestTransports() {}

    /** An MCP server over {@code app}, on a free loopback port. */
    public static McpServer mcp(DriverApplication app) throws IOException {
        return new McpServer(app.registry(), app, TOKEN, 0);
    }

    /** An RPC server over {@code app}, on a free loopback port. */
    public static RpcServer rpc(DriverApplication app) {
        return new RpcServer(app.registry(), app, TOKEN, 0);
    }
}
