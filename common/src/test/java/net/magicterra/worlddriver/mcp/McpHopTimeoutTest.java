package net.magicterra.worlddriver.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import net.magicterra.worlddriver.TestJson;
import net.magicterra.worlddriver.api.ProbeMethods;
import net.magicterra.worlddriver.api.registry.ApiRegistry;
import net.magicterra.worlddriver.api.thread.ServerThreadHop;
import net.magicterra.worlddriver.application.DriverApplication;
import net.magicterra.worlddriver.application.TestTransports;
import org.junit.jupiter.api.Test;

/**
 * A server-thread hop that gave up reaches an MCP client as a JSON-RPC error carrying one of two codes, not as an
 * ordinary tool error: "not executed" is safe to retry, "outcome unknown" is not, and a client reading only
 * {@code isError} text could not tell them apart from a refused argument. An ordinary tool failure stays an
 * {@code isError} result.
 */
class McpHopTimeoutTest {

    private static final String REPLY = "reply: ";

    @Test
    void theTwoTimeoutsCarryTheirOwnCodesAndOtherFailuresStayToolErrors() throws Exception {
        DriverApplication app = new DriverApplication();
        ApiRegistry api = app.registry();
        ProbeMethods.failing(api, "probe.notExecuted", () -> new ServerThreadHop.NotExecutedException("withdrawn"));
        // A handler may wrap what the hop threw; the classification must survive that.
        ProbeMethods.failing(
                api,
                "probe.outcomeUnknown",
                () -> new RuntimeException(new ServerThreadHop.OutcomeUnknownException("still running")));
        ProbeMethods.failing(api, "probe.badArg", () -> new IllegalArgumentException("bad arg"));
        try (McpServer server = new McpServer(api, app, TestTransports.TOKEN, 0)) {
            HttpClient http = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();

            Map<?, ?> ne = call(http, server.port(), 1, "probe.notExecuted");
            Map<?, ?> neErr = assertInstanceOf(Map.class, ne.get("error"), REPLY + ne);
            assertEquals("-32001", String.valueOf(neErr.get("code")), REPLY + ne);
            assertTrue(String.valueOf(neErr.get("message")).contains("withdrawn"), REPLY + ne);

            Map<?, ?> ou = call(http, server.port(), 2, "probe.outcomeUnknown");
            Map<?, ?> ouErr = assertInstanceOf(Map.class, ou.get("error"), REPLY + ou);
            assertEquals("-32002", String.valueOf(ouErr.get("code")), REPLY + ou);
            assertTrue(String.valueOf(ouErr.get("message")).contains("still running"), REPLY + ou);

            Map<?, ?> bad = call(http, server.port(), 3, "probe.badArg");
            Map<?, ?> result = assertInstanceOf(Map.class, bad.get("result"), REPLY + bad);
            assertEquals(Boolean.TRUE, result.get("isError"), REPLY + bad);
        }
    }

    private static Map<?, ?> call(HttpClient http, int port, int id, String tool) throws Exception {
        String body = "{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"method\":\"tools/call\"," + "\"params\":{\"name\":\""
                + tool + "\",\"arguments\":{}}}";
        HttpRequest req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/mcp"))
                .header("Authorization", TestTransports.AUTHORIZATION)
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        return assertInstanceOf(Map.class, TestJson.plain(resp.body()), "body: " + resp.body());
    }
}
