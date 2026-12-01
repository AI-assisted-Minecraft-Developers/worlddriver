package net.magicterra.worlddriver.rpc;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.WriteBufferWaterMark;
import io.netty.channel.group.ChannelGroup;
import io.netty.channel.group.DefaultChannelGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpHeaderValues;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.handler.codec.http.websocketx.PingWebSocketFrame;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketFrameAggregator;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.handler.timeout.IdleState;
import io.netty.handler.timeout.IdleStateEvent;
import io.netty.handler.timeout.IdleStateHandler;
import io.netty.util.AttributeKey;
import io.netty.util.concurrent.GlobalEventExecutor;
import java.io.Closeable;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import net.magicterra.worlddriver.WorldDriverCommon;
import net.magicterra.worlddriver.api.call.CallContext;
import net.magicterra.worlddriver.api.call.CancellationToken;
import net.magicterra.worlddriver.api.call.WaitPermits;
import net.magicterra.worlddriver.api.methods.event.EventContracts;
import net.magicterra.worlddriver.api.methods.shared.CommonTypes;
import net.magicterra.worlddriver.api.methods.shared.EventStreamContracts;
import net.magicterra.worlddriver.api.registry.ApiErrors;
import net.magicterra.worlddriver.api.registry.ApiRegistry;
import net.magicterra.worlddriver.api.registry.EventFeed;
import net.magicterra.worlddriver.api.schema.ApiError;
import net.magicterra.worlddriver.api.schema.DecodeContext;

/**
 * WebSocket RPC server (Netty). Endpoint: ws://host:port/rpc Request frame: {"jsonrpc":"2.0", "id": 1, "method":
 * "mc.observe.player", "params": {...}, "_meta": {"budgetMs": N}} (_meta optional: the caller's remaining budget)
 * Response frame: {"jsonrpc":"2.0", "id": 1, "result": ...} or {"jsonrpc":"2.0", "id": 1|null, "error": {"code": int,
 * "message": "...", "data": ApiError}} Standard JSON-RPC 2.0: the {@code id} key is present on EVERY response, null
 * only when the request did not carry a usable one; {@code error.code} is the JSON-RPC code, and {@code data} carries
 * the API's {@code {code, message, issues, execution}} whenever the API produced the error.
 *
 * <p>Same {@code ApiRegistry.dispatch(method, params, context)} is invoked here AND from in-JVM Rhino calls,
 * guaranteeing structural parity between paths. A call that suspends (an awaited action) hands its worker back; its
 * answer is written when its stage completes.
 *
 * <p>The upgrade request is refused with 403 when its {@code Origin} fails {@link OriginPolicy}, and with 401 when it
 * does not carry the {@link AccessToken}: the same checks the MCP transport applies to every request.
 *
 * <h2>Event push channel (driver→agent)</h2>
 *
 * <p>This WebSocket is JSON-RPC over a custom transport (the spec permits custom transports that preserve the JSON-RPC
 * message format), so the driver→agent event push rides it as standard server→client
 * <b>{@code notifications/message}</b> (the MCP logging notification) — the same shape an MCP-aware agent loop already
 * knows how to consume. A connection opts in with a control frame
 * {@code {"id":N,"method":"mc.events.subscribe","params":{"types":[...]}}} — omit {@code types} (or pass an empty
 * array) for every type; anything other than an array of non-blank strings is rejected with {@code -32602} rather than
 * quietly behaving like "no filter". The ack carries {@code allTypes} so the unfiltered case is not left to be inferred
 * from an empty {@code types}. The server then pushes, unsolicited, one notification per event it emits — threats,
 * damage, death, chat, command results, custom conditions:
 * {@code {"jsonrpc":"2.0","method":"notifications/message","params":{"level","logger":"minecraft.events","data":{seq,timestamp,type,pos,data}}}}.
 * These carry no {@code id}; a client demultiplexes JSON-RPC notifications (have {@code method}, no {@code id}) from
 * responses ({@code result}/{@code error} with {@code id}). {@code mc.events.unsubscribe} stops the stream. Connections
 * that never subscribe (every existing client, incl. the parity harness which opens one socket per call) receive
 * nothing extra — zero regression.
 *
 * <p>Threading: incoming frames arrive on Netty IO threads. {@code route()} internally marshals work to the server tick
 * via {@code server.execute()} plus a bounded {@code future.get} — {@code DriverApplication.SERVER_THREAD_TIMEOUT_MS},
 * 8s by default and settable with {@code -Dworlddriver.serverThreadTimeoutMs=N}. This said 30s, which was the budget
 * before it was lowered; naming the constant instead of a number keeps the two from drifting apart again. which would
 * deadlock the IO thread if we ran it inline. We hop to a bounded worker pool before calling route(); past the
 * per-connection or pool cap in {@link TransportLimits} a request is answered with a busy error instead.
 *
 * <p>Build note: MC ships only netty-codec/transport; netty-codec-http is nested in each loader's jar, and on NeoForge
 * dev runs put on the game's classpath with {@code additionalRuntimeClasspath}. See docs/dev/build.md.
 */
public final class RpcServer implements Closeable {
    /**
     * Per-channel event-type filter; {@code null}/empty means "all types". Stored as a channel attribute so it's GC'd
     * with the connection.
     */
    private static final AttributeKey<Set<String>> FILTER = AttributeKey.valueOf("worlddriver.eventFilter");

    private final EventLoopGroup boss = new NioEventLoopGroup(1, daemonFactory("agent-rpc-boss"));

    private final EventLoopGroup worker = new NioEventLoopGroup(0, daemonFactory("agent-rpc-io"));

    /**
     * A virtual thread per request: a worker spends most of its life parked on a game-thread hop, and a parked virtual
     * thread holds no OS thread. Nothing it blocks on sits inside a monitor — the hops park on a future, and a Netty
     * write off the event loop only enqueues — so it does not pin its carrier.
     */
    private final ExecutorService routeThreads = Executors.newThreadPerTaskExecutor(
            Thread.ofVirtual().name("agent-rpc-handler-", 1).factory());

    private final Semaphore routeSlots = new Semaphore(TransportLimits.RPC_MAX_WORKERS);

    /**
     * No queue: a request either gets a worker now or is refused with a busy error, which a client can act on; a queued
     * one would just time out later.
     */
    private final Executor routeExec = task -> {
        if (!routeSlots.tryAcquire()) {
            throw new RejectedExecutionException("no free RPC worker");
        }
        try {
            routeThreads.execute(() -> {
                try {
                    task.run();
                } finally {
                    routeSlots.release();
                }
            });
        } catch (RejectedExecutionException e) {
            routeSlots.release();
            throw e;
        }
    };

    private final Channel serverChannel;

    private final int port;

    /**
     * Channels that have opted into the event push stream. {@link DefaultChannelGroup} auto-removes a channel when it
     * closes, so there's no inactive-cleanup to do.
     */
    private final ChannelGroup subscribers = new DefaultChannelGroup(GlobalEventExecutor.INSTANCE);

    /**
     * Starts serving on the loopback interface only; a {@code requestedPort} of 0 takes any free port, which
     * {@link #port()} then reports. A bind failure is thrown unchecked.
     */
    // The loopback literal is the security boundary itself: the server must never bind anything else by default.
    @SuppressWarnings("PMD.AvoidUsingHardCodedIP")
    public RpcServer(ApiRegistry api, EventFeed events, AccessToken token, int requestedPort) {
        this(api, events, token, "127.0.0.1", requestedPort);
    }

    /**
     * Starts serving on {@code bindHost} with the default liveness timings and subscribes to {@code events} for the
     * push channel. Binding anything but loopback exposes every method to that network, to whoever has the token.
     */
    public RpcServer(ApiRegistry api, EventFeed events, AccessToken token, String bindHost, int requestedPort) {
        this(
                api,
                events,
                token,
                bindHost,
                requestedPort,
                TransportLimits.WS_PING_INTERVAL_MS,
                TransportLimits.WS_IDLE_CLOSE_MS);
    }

    /** Liveness timings as parameters so a test can run them in seconds. */
    RpcServer(
            ApiRegistry api,
            EventFeed events,
            AccessToken token,
            String bindHost,
            int requestedPort,
            long pingIntervalMs,
            long idleCloseMs) {
        ServerBootstrap b = new ServerBootstrap();
        final ChannelGroup subs = this.subscribers;
        b.group(boss, worker)
                .channel(NioServerSocketChannel.class)
                .childOption(
                        ChannelOption.WRITE_BUFFER_WATER_MARK,
                        new WriteBufferWaterMark(
                                TransportLimits.WS_WRITE_BUFFER_LOW_BYTES, TransportLimits.WS_WRITE_BUFFER_HIGH_BYTES))
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.pipeline()
                                // First, so any inbound byte counts, a pong included: the protocol
                                // handler consumes pongs before any later handler could see them.
                                .addLast(new IdleStateHandler(pingIntervalMs, 0, 0, TimeUnit.MILLISECONDS))
                                .addLast(new HttpServerCodec())
                                .addLast(new HttpObjectAggregator(1 << 20))
                                .addLast(new AccessGate(token))
                                .addLast(new WebSocketServerProtocolHandler(
                                        "/rpc", null, true, RequestLimits.MAX_REQUEST_BYTES))
                                // A fragmented message reaches FrameHandler as one frame; without this
                                // the first fragment was parsed alone and the continuations dropped.
                                .addLast(new WebSocketFrameAggregator(RequestLimits.MAX_REQUEST_BYTES))
                                .addLast(new PeerLiveness(pingIntervalMs, idleCloseMs))
                                .addLast(new FrameHandler(api, routeExec, subs));
                    }
                });
        try {
            this.serverChannel = b.bind(bindHost, requestedPort).sync().channel();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            shutdown();
            throw new IllegalStateException("interrupted while binding RPC server", e);
        } catch (RuntimeException | Error e) {
            shutdown();
            throw e;
        } catch (Throwable e) {
            // Throwable, not RuntimeException: sync() rethrows the checked BindException
            // undeclared, and missing it here leaked both event loops on every taken port.
            shutdown();
            throw new IllegalStateException(
                    "could not bind RPC server to " + bindHost + ":" + requestedPort + ": " + e.getMessage(), e);
        }
        this.port = ((InetSocketAddress) serverChannel.localAddress()).getPort();
        events.addEventListener(this::onEvent);
    }

    /** The port actually bound, which differs from the one asked for when that was 0. */
    public int port() {
        return port;
    }

    /**
     * Fan one emitted event out to every subscribed channel whose filter accepts its type. Runs on the host's
     * single-thread event-dispatch executor; Netty's {@code writeAndFlush} is itself thread-safe and async, so this
     * never blocks the game thread that produced the event.
     */
    private void onEvent(EventContracts.Event e) {
        if (subscribers.isEmpty()) {
            return;
        }
        // No mutedEvents check here: the host applies the per-type opt-out before it
        // calls any listener, so every transport gets the same policy for free.
        String frame = eventFrame(e);
        for (Channel ch : subscribers) {
            if (!ch.isActive()) {
                continue;
            }
            Set<String> filter = ch.attr(FILTER).get();
            if (filter != null && !filter.isEmpty() && !filter.contains(e.type())) {
                continue;
            }
            // Async is not bounded: a peer that stops reading would keep every frame in
            // the outbound buffer. Close instead of dropping, as the SSE side does, so the
            // client can tell it missed events and replay them from its cursor.
            if (!ch.isWritable()) {
                WorldDriverCommon.LOG.warn(
                        "[rpc] event subscriber {} is not reading (over {} bytes queued) — "
                                + "closing it; reconnect and replay with mc.observe.eventsSince{cursor}",
                        ch.remoteAddress(),
                        TransportLimits.WS_WRITE_BUFFER_HIGH_BYTES);
                ch.close();
                continue;
            }
            ch.writeAndFlush(new TextWebSocketFrame(frame));
        }
    }

    /**
     * Frame an event as the shared MCP {@code notifications/message} (identical on the WS and MCP-HTTP transports — see
     * {@link EventNotifications}).
     */
    private static String eventFrame(EventContracts.Event e) {
        return EventNotifications.frame(e);
    }

    @Override
    public void close() {
        try {
            serverChannel.close().sync();
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        shutdown();
    }

    private void shutdown() {
        boss.shutdownGracefully();
        worker.shutdownGracefully();
        routeThreads.shutdown();
    }

    private static ThreadFactory daemonFactory(String prefix) {
        return Thread.ofPlatform().name(prefix + "-", 1).daemon().factory();
    }

    /**
     * Refuses the upgrade request of a browser page from a foreign origin, and of any client without the token.
     * WebSockets are outside CORS, so without the first any page the user opens can drive the socket; without the
     * second, any process on the machine can.
     */
    private static final class AccessGate extends ChannelInboundHandlerAdapter {
        private final AccessToken token;

        AccessGate(AccessToken token) {
            this.token = token;
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            if (msg instanceof FullHttpRequest req) {
                String origin = req.headers().get(HttpHeaderNames.ORIGIN);
                if (!OriginPolicy.isAllowed(origin)) {
                    req.release();
                    refuse(ctx, HttpResponseStatus.FORBIDDEN, "forbidden origin: " + origin);
                    return;
                }
                if (!token.admits(req.headers().get(HttpHeaderNames.AUTHORIZATION))) {
                    req.release();
                    refuse(
                            ctx,
                            HttpResponseStatus.UNAUTHORIZED,
                            "missing or wrong token: see " + AccessToken.FILE_NAME);
                    return;
                }
            }
            ctx.fireChannelRead(msg);
        }

        private static void refuse(ChannelHandlerContext ctx, HttpResponseStatus status, String text) {
            FullHttpResponse res = new DefaultFullHttpResponse(
                    HttpVersion.HTTP_1_1, status, Unpooled.copiedBuffer(text, StandardCharsets.UTF_8));
            res.headers().set(HttpHeaderNames.CONTENT_TYPE, "text/plain; charset=utf-8");
            res.headers().setInt(HttpHeaderNames.CONTENT_LENGTH, res.content().readableBytes());
            res.headers().set(HttpHeaderNames.CONNECTION, HttpHeaderValues.CLOSE);
            if (status == HttpResponseStatus.UNAUTHORIZED) {
                res.headers().set(HttpHeaderNames.WWW_AUTHENTICATE, AccessToken.challenge());
            }
            ctx.writeAndFlush(res).addListener(ChannelFutureListener.CLOSE);
        }
    }

    /**
     * Pings a quiet peer and closes one that has sent nothing, pong included, for the whole window. A half-open peer
     * never fails a write the kernel can still buffer, so nothing else would ever reclaim its connection or its event
     * subscription.
     */
    private static final class PeerLiveness extends ChannelInboundHandlerAdapter {
        private final long pingIntervalMs;

        private final long idleCloseMs;

        private boolean upgraded;

        private long quietMs;

        PeerLiveness(long pingIntervalMs, long idleCloseMs) {
            this.pingIntervalMs = pingIntervalMs;
            this.idleCloseMs = idleCloseMs;
        }

        @Override
        public void userEventTriggered(ChannelHandlerContext ctx, Object evt) throws Exception {
            if (evt instanceof WebSocketServerProtocolHandler.HandshakeComplete) {
                upgraded = true;
            } else if (evt instanceof IdleStateEvent idle && idle.state() == IdleState.READER_IDLE) {
                // isFirst marks the first idle event since the last read, which resets the count.
                quietMs = idle.isFirst() ? pingIntervalMs : quietMs + pingIntervalMs;
                if (quietMs >= idleCloseMs) {
                    ctx.close();
                } else if (upgraded) {
                    ctx.channel().writeAndFlush(new PingWebSocketFrame());
                }
                return;
            }
            super.userEventTriggered(ctx, evt);
        }
    }

    private static final class FrameHandler extends SimpleChannelInboundHandler<TextWebSocketFrame> {
        /** Suspended waits across every connection of this JVM's RPC servers. */
        private static final WaitPermits GLOBAL_WAITS = WaitPermits.bounded(TransportLimits.RPC_MAX_WAITS);

        private final ApiRegistry api;

        private final Executor routeExec;

        private final ChannelGroup subscribers;

        /**
         * Requests of THIS connection that hold a worker; one handler per channel. A request that suspends (an awaited
         * action, a wait) gives its worker back and holds a wait permit instead, so a connection with its waits
         * outstanding can still observe and cancel.
         */
        private final AtomicInteger inFlight = new AtomicInteger();

        /** Cancelled when the socket closes: every wait it left suspended ends then, nothing it started does. */
        private final CancellationToken.Source gone = new CancellationToken.Source();

        private final WaitPermits waits =
                WaitPermits.both(GLOBAL_WAITS, WaitPermits.bounded(TransportLimits.RPC_MAX_WAITS_PER_CONNECTION));

        FrameHandler(ApiRegistry api, Executor routeExec, ChannelGroup subscribers) {
            this.api = api;
            this.routeExec = routeExec;
            this.subscribers = subscribers;
        }

        @Override
        public void channelInactive(ChannelHandlerContext ctx) throws Exception {
            gone.cancel();
            super.channelInactive(ctx);
        }

        @Override
        protected void channelRead0(ChannelHandlerContext ctx, TextWebSocketFrame msg) {
            String text = msg.text();
            Channel ch = ctx.channel();
            if (inFlight.incrementAndGet() > TransportLimits.RPC_MAX_IN_FLIGHT_PER_CONNECTION) {
                inFlight.decrementAndGet();
                ch.writeAndFlush(new TextWebSocketFrame(busyFrame(
                        text,
                        "this connection already has " + TransportLimits.RPC_MAX_IN_FLIGHT_PER_CONNECTION
                                + " requests running")));
                return;
            }
            try {
                routeExec.execute(() -> {
                    try {
                        handleRequest(text, ch);
                    } finally {
                        inFlight.decrementAndGet();
                    }
                });
            } catch (RejectedExecutionException full) {
                inFlight.decrementAndGet();
                ch.writeAndFlush(new TextWebSocketFrame(
                        busyFrame(text, "all " + TransportLimits.RPC_MAX_WORKERS + " RPC workers are busy")));
            }
        }

        /** A refusal that still carries the request's id, so the caller can correlate it. */
        private static String busyFrame(String line, String why) {
            JsonElement id = null;
            try {
                if (JsonParser.parseString(line) instanceof JsonObject req && JsonRpcFrames.validId(req.get("id"))) {
                    id = req.get("id");
                }
            } catch (Throwable ignored) {
                /* unreadable: answer with a null id */
            }
            ApiError busy = ApiError.of(ApiError.Code.SERVER_BUSY, "server busy: " + why + "; retry later");
            return encode(JsonRpcFrames.error(id, busy.code().rpcCode, busy.message(), ApiErrors.toTree(busy)));
        }

        /**
         * Answer one frame. The answer is written when the call's stage completes, which for an awaited action is after
         * this worker has returned; the stage arrives already encoded, off any game thread (see
         * {@code ApiRegistry.dispatch}).
         */
        private void handleRequest(String line, Channel ch) {
            JsonElement decoded;
            try {
                decoded = JsonParser.parseString(line);
            } catch (Throwable err) {
                write(ch, JsonRpcFrames.error(null, JsonRpcFrames.PARSE_ERROR, "parse: " + err.getMessage(), null));
                return;
            }
            if (!(decoded instanceof JsonObject req)) {
                write(
                        ch,
                        JsonRpcFrames.error(
                                null, JsonRpcFrames.INVALID_REQUEST, "request must be a JSON object", null));
                return;
            }
            JsonElement id = req.get("id");
            if (!JsonRpcFrames.validId(id)) {
                write(
                        ch,
                        JsonRpcFrames.error(
                                null,
                                JsonRpcFrames.INVALID_REQUEST,
                                "invalid request: id must be a string, an integer or null",
                                null));
                return;
            }
            JsonElement rawMethod = req.get("method");
            if (!(rawMethod instanceof JsonPrimitive mp && mp.isString())) {
                write(
                        ch,
                        JsonRpcFrames.error(
                                id,
                                JsonRpcFrames.INVALID_REQUEST,
                                "invalid request: 'method' must be a string, got " + DecodeContext.describe(rawMethod),
                                null));
                return;
            }
            String method = mp.getAsString();
            JsonElement params = req.get("params");
            // Event-stream subscription is per-connection state, so it's handled at the transport
            // layer: it controls which frames THIS socket receives, not any game behavior.
            if (EventStreamContracts.SUBSCRIBE.equals(method) || EventStreamContracts.UNSUBSCRIBE.equals(method)) {
                write(ch, subscriptionControl(method, params, ch, id));
                return;
            }
            CallContext context = CallContext.withBudget(budgetOf(req), gone, waits);
            CompletionStage<JsonElement> call;
            try {
                call = api.dispatch(method, params, context);
            } catch (Throwable t) {
                writeInternal(ch, id, t);
                return;
            }
            call.whenComplete((result, failure) -> {
                // A throw in here is swallowed by the stage, and the caller would wait out its own
                // timeout for a frame that never comes — seen when a republished jar under a live
                // client made every class this path had not loaded yet unloadable.
                try {
                    if (failure == null) {
                        write(ch, JsonRpcFrames.result(id, result));
                    } else {
                        ApiError e = ApiRegistry.asApi(failure).error();
                        write(ch, JsonRpcFrames.error(id, e.code().rpcCode, e.message(), ApiErrors.toTree(e)));
                    }
                } catch (Throwable t) {
                    writeInternal(ch, id, t);
                }
            });
        }

        /** The last-resort answer when building the real one failed; nothing more can be done if this fails too. */
        private static void writeInternal(Channel ch, JsonElement id, Throwable t) {
            try {
                write(ch, JsonRpcFrames.error(id, JsonRpcFrames.INTERNAL_ERROR, "internal: " + t, null));
            } catch (Throwable ignored) {
                /* the frame classes themselves are unusable */
            }
        }

        /**
         * The caller's remaining budget in ms, from {@code _meta.budgetMs} beside the params (never inside them), else
         * the server's own cap. A remote client's local timeout is not something this server can know unless it is
         * sent.
         */
        private static long budgetOf(JsonObject req) {
            if (req.get("_meta") instanceof JsonObject meta
                    && meta.get("budgetMs") instanceof JsonPrimitive n
                    && n.isNumber()) {
                long ms = n.getAsNumber().longValue();
                if (ms > 0) {
                    return Math.min(ms, CallContext.SERVER_CAP_MS);
                }
            }
            return CallContext.SERVER_CAP_MS;
        }

        private static void write(Channel ch, JsonObject frame) {
            if (!ch.isActive()) {
                return;
            }
            ch.writeAndFlush(new TextWebSocketFrame(encode(frame)));
        }

        private static String encode(JsonObject frame) {
            return frame.toString();
        }

        /**
         * The two connection-control calls, decoded by their own contract: a malformed filter is an invalid_params
         * error, never a silent "every type" (it used to fail open that way).
         */
        private JsonObject subscriptionControl(String method, JsonElement params, Channel ch, JsonElement id) {
            try {
                JsonElement tree = params == null ? new JsonObject() : params;
                if (EventStreamContracts.SUBSCRIBE.equals(method)) {
                    EventStreamContracts.SubscribeParams p = EventStreamContracts.SUBSCRIBE_PARAMS.decode(tree);
                    Set<String> types = new LinkedHashSet<>(p.types().orElse(List.of()));
                    // Event type names are open-world (scripts mint their own), so an unknown name
                    // cannot be rejected; the ack echoes what was installed, and allTypes says
                    // outright that an empty filter means every type.
                    ch.attr(FILTER).set(types.isEmpty() ? null : types);
                    subscribers.add(ch);
                    return JsonRpcFrames.result(
                            id,
                            EventStreamContracts.SUBSCRIPTION.encode(
                                    new EventStreamContracts.Subscription(true, List.copyOf(types), types.isEmpty())));
                }
                CommonTypes.NO_PARAMS.decode(tree);
                subscribers.remove(ch);
                ch.attr(FILTER).set(null);
                return JsonRpcFrames.result(
                        id, EventStreamContracts.UNSUBSCRIBED.encode(new EventStreamContracts.Unsubscribed(false)));
            } catch (RuntimeException bad) {
                ApiError e = ApiRegistry.asApi(bad).error();
                return JsonRpcFrames.error(id, e.code().rpcCode, e.message(), ApiErrors.toTree(e));
            }
        }
    }
}
