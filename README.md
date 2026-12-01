# WorldDriver

A Minecraft mod that exposes the running game as one programmable API surface, reachable
three ways:

- **In-process JavaScript** — a bundled Rhino engine that runs alongside the game
- **WebSocket JSON-RPC** — newline-delimited JSON over `ws://127.0.0.1:<port>/rpc`
- **Model Context Protocol** — Streamable HTTP over `http://127.0.0.1:<port>/mcp`

All three translate their parameters and call the same router, so an external agent sees
exactly what an in-game script sees.

- Minecraft **1.21.1**, Fabric and NeoForge from one source tree (Fabric Loom and ModDevGradle)
- Fabric API on Fabric; nothing else on NeoForge
- JDK **21**
- Rhino fork `dev.latvian.mods:rhino:2101.2.7-build.81` (the KubeJS build)
- Licence: [LGPL-3.0-only](COPYING.LESSER); the GPL-3.0 text it builds on is [`COPYING`](COPYING)

---

## What it gives you

```
external MCP client            in-game JS script              external WS client
       │                              │                              │
       ▼                              ▼                              ▼
 HTTP /mcp (port 39800)        Driver.invoke(method,…)         WS  /rpc (port 39801)
       │                              │                              │
       └──────────────────────────────┴──────────────────────────────┘
                                      ▼
                                 ApiRegistry
                       (single source of truth, on the server thread)
                                      ▼
                          live ServerLevel + ClientHooks
```

Something over seventy methods are grouped by concern. The table below is an orientation map;
the method-by-method surface, with parameters and return shapes, is in
[`docs/guide/capabilities.md`](docs/guide/capabilities.md), and the schemas themselves are
generated from the contracts in `api/src/main/java/net/magicterra/worlddriver/api/methods/`.

| Group | What it is for |
|---|---|
| `mc.system.*`    | Probe the running build, fetch the test origin most spatial tools centre on, and wait a fixed number of ticks. |
| `mc.script.eval` | Run a JavaScript snippet in-process. Preferred whenever a task would otherwise cost three or more round trips. |
| `mc.skill`       | A persistent skill library: save, list, run and delete reusable scripts. |
| `mc.events`      | The driver-to-agent event channel, including rising-edge watchers that poll a route and emit when a predicate flips. |
| `mc.observe.*`   | Read-only sensing: the player, hostiles and incoming projectiles, bosses, the hazard scene, an ASCII spatial map, container contents, and the event backlog. |
| `mc.query`       | Filtered scans of blocks or entities in a cube, with field projection. |
| `mc.action.*`    | Mutate the world within one server tick: box fill, batched placement, and operator-level vanilla commands. |
| `mc.world.*`     | Single-cell inspection, plus snapshot and restore of a region including block-entity NBT — the undo a risky build or a destructive test wants. |
| `mc.recipe.*`    | Read the game's own recipe table, vanilla plus any loaded mod, and expand a request into an ordered craft plan. |
| `mc.plan.acquire`| Goal-directed acquisition: route every missing ingredient to mining, farming, smelting or crafting and emit the steps in executable order. |
| `mc.wait.*`      | Long-poll primitives: the next event, world load, an arbitrary truthy condition, and the result of a wait started in the background. |
| `mc.client.*`    | Client-authoritative observation and synthetic GUI input: screen probes, the widget tree, mouse, slot, key and text input, chat, and screenshots. |
| `mc.bot.*`       | The autonomous layer. See below. |

On a dedicated server the `mc.client.*` methods fail with `capability_unavailable`, and
the two client-only sensing methods — `mc.observe.threats` and `mc.observe.boss` — return
an empty reading, because the state they read (the client entity render set, creeper swell,
projectile velocity, the dragon's phase manager) only exists on a client.

`mc.client.screenshot` returns a real MCP `image` content block alongside the metadata text
block, so a multimodal model receives the framebuffer as vision input rather than as a large
base64 string inside text.

**The autonomous layer.** `mc.bot.*` is a client-side agent with its own A\* pathfinder,
aligned with Baritone's goal surface. It can travel to a position, a block type, an entity,
a saved waypoint or a bearing; mine, farm, build, clear an area, tower, bridge and sleep;
craft a full sub-recipe tree from what is in the inventory, drive a furnace, and fit the best
armour and weapon it owns; follow, explore, flee, fight, fly with an elytra, dig itself an
emergency shelter, and cut a staircase out of a pit. Long-running verbs are asynchronous:
read the action with `mc.wait.result` or pass `awaitMs`. `mc.bot.setting` tunes the whole subsystem — a few
hundred keys, generated from the settings registry rather than hand-listed, so the
`inputSchema` of that one method is the authoritative list. Two of those keys decide whether
the pathfinder may modify the world: `allowBreak` lets it mine through an obstruction and
`allowPlace` lets it bridge a one-block gap, and **both are on by default**, which means
`goto` and `follow` will change terrain unless you turn them off. The in-game tests turn both
off unless a test asks for them, so a route that works there is not evidence about a default
client. The layering behind
all of this is described in [`docs/dev/bot-layering.md`](docs/dev/bot-layering.md).

---

## Quick start

### 1. Build, and run the in-game tests

StageWright, the in-game test framework the suite runs on, lives in its own repository and is
used here as published Maven artifacts: the exact version set as `stagewright_version` in
`gradle.properties`, which StageWright's CI published to
`https://nexus.gardel.top/repository/maven-releases`. A fresh clone builds:

```bash
./gradlew build
```

WorldDriver's shipped jars contain no StageWright class; only its test sources and development runs
use it.

For every pull request and every push to `master` or to a Minecraft version's branch, such as
`26.1`, CI builds the project, runs the unit tests and runs the in-game tests on NeoForge, and such
a push that passes is published to the same Nexus as `0.1.0-alpha.<build number>+<minecraft>`:
`+1.21.1` from `master`, `+26.1.2` from `26.1`. A run still waiting for an earlier one when a newer
push to its branch arrives is cancelled, and its push is not published under a number of its own.

One command per loader runs the in-game tests (some start a real client, which needs a display;
on a headless host run it under `xvfb-run`):

```bash
./gradlew stagewrightTestNeoforge
./gradlew stagewrightTestFabric
```

Each starts the games the tests ask for — dedicated servers, a dedicated server with a client
joined to it, a client hosting its own world — runs the JUnit tests and the JavaScript validation
scripts in them, and reports like any Gradle test task. [`docs/dev/testing.md`](docs/dev/testing.md)
has the rest.

### 2. Run a client and connect an MCP client

```bash
./gradlew :fabric:runClient
```

The development run pins the MCP endpoint to port 39800 and the RPC endpoint to 39801, so the
configuration below keeps working across restarts. Override them with `-PagentMcpPort=` and
`-PagentRpcPort=` when two clients have to coexist. In an ordinary installation the ports are
chosen by the operating system and written to `worlddriver-mcp.port` and `worlddriver-rpc.port`
in the game directory.

Every client has to send `Authorization: Bearer <token>`, where `<token>` is the content of
`worlddriver.token` beside the port files. The game creates it on first start, readable by its
own user only, and keeps it across launches; any other process on the machine is refused with
401. The bundled clients read the file themselves.

Both endpoints open at client initialisation, so you can connect at the title screen before any
world is loaded. Methods that need a world return an error until a save is open; `mc.client.*`
and `mc.script.eval` work immediately.

Both bind to `127.0.0.1`. Set `-Dworlddriver.rpcHost=` or `-Dworlddriver.mcpHost=` to a wildcard
(`0.0.0.0`, or `::` for IPv6) or to a specific interface address to accept connections from other
hosts. Read the note on scripting under "Design" before you do: an endpoint that can run scripts
can run arbitrary Java, so moving either bind address off loopback puts the whole JVM on the
network. A wildcard bind still logs a loopback URL, because `0.0.0.0` and `::` are not
connectable targets.

Drop this `.mcp.json` into the directory you launch your MCP client from, and any
spec-conformant client discovers the server automatically:

```json
{
  "$schema": "https://modelcontextprotocol.io/schemas/mcp.json",
  "mcpServers": {
    "worlddriver": {
      "type": "http",
      "url": "http://127.0.0.1:39800/mcp",
      "headers": {"Authorization": "Bearer <token>"}
    }
  }
}
```

Clients that speak only stdio need a bridge; see [`docs/guide/mcp-clients.md`](docs/guide/mcp-clients.md).

### 3. Check it from the shell

```bash
PORT=$(cat fabric/run/worlddriver-mcp.port)
curl -s http://127.0.0.1:$PORT/mcp \
  -H 'Content-Type: application/json' \
  -H "Authorization: Bearer $(cat fabric/run/worlddriver.token)" \
  -d '{"jsonrpc":"2.0","id":1,"method":"tools/call",
       "params":{"name":"mc.system.version","arguments":{}}}' | jq
```

---

## In-game commands

Brigadier subcommands of `/worlddriver`. The root is the full mod id so that it cannot
collide with another mod's command in a large pack. Every subcommand requires permission
level 2: an operator, or on a single-player world, one with cheats allowed. Without it, the
endpoints are still in `worlddriver-mcp.port` and `worlddriver-rpc.port`.

| Command | Effect |
|---|---|
| `/worlddriver port`        | Print the RPC endpoint |
| `/worlddriver mcp`         | Print the MCP endpoint |
| `/worlddriver reload`      | Reload user scripts from `config/worlddriver/scripts/` |
| `/worlddriver server spawn\|goto\|mine\|status\|clear` | Spawn and steer a server-side player |

The JavaScript validation scripts ship with the testmod and runs as StageWright script tests;
see [`docs/dev/testing.md`](docs/dev/testing.md).

---

## Project layout

```
worlddriver/
├── api/                 The public contract, published as its own jar
│   └── src/main/java/net/magicterra/worlddriver/api/
│       ├── methods/        Each method family's parameters, results and schema
│       ├── registry/       ApiRegistry, the router every transport calls
│       └── thread/         Getting work onto the game thread
├── api-processor/       Annotation processor that generates the typed callers; compile time only
├── common/              Sources shared by both loaders
│   ├── src/main/java/net/magicterra/worlddriver/
│   │   ├── application/    The service behind each method family
│   │   ├── bot/            The autonomous layer: pathfinder, navigator, behaviours
│   │   ├── game/           Access to the game: observation, world edits, bodies, client screens
│   │   ├── config/         One settings class per layer
│   │   ├── mcp/            The MCP HTTP server
│   │   ├── rpc/            The Netty WebSocket server and the JSON codec
│   │   └── script/         Rhino integration, the evaluator, the optional class filter
│   ├── src/testmod/     The in-game tests StageWright runs, and the JavaScript validation scripts
│   └── src/test/        Plain JVM tests that need no game
├── fabric/              Fabric entry point and client-side implementation
├── neoforge/            NeoForge entry point and client-side implementation
├── path-replay/         Offline analysis of recorded pathfinding runs
├── docs/                Documentation; start at docs/README.md
└── scripts/             The source checks, the smoke drivers, and the MCP bridge
```

---

## Design

- **One router.** `ApiRegistry.route(method, params)` is the only function that runs game
  logic. The MCP server, the WebSocket server and the script bridge each translate
  parameters and call it; none of them may hold behaviour of its own. The validation scripts
  compare the three transports on a sample of methods, so the guarantee comes from the
  single router rather than from an exhaustive comparison.
- **Server-thread discipline.** Writes, and reads that touch the level, are dispatched onto
  the server thread. Scripts run off it, so they may block on a result without deadlocking.
- **Spec-conformant MCP.** Protocol-version negotiation in `initialize`, `Origin` header
  validation against a loopback allowlist as a defence against DNS rebinding, and `image`
  content blocks for screenshots. `McpServer.java` carries the spec citations inline.
- **Scripting is a first-party capability, and it is not sandboxed by default.** A class
  filter exists — `ScriptClassFilter` denies process spawning, reflection, raw file and
  socket access and the JDK internals — but it is **disabled unless the JVM is started with
  `-Dworlddriver.sandbox=on`**, and nothing in the build passes that. This is deliberate:
  restricting what a script may call restricts the driver's own capability, and anything
  that can reach the RPC or MCP endpoint already owns the process, so the trust boundary is
  the endpoint and not the interpreter. Treat both endpoints as you would a shell on the
  machine. `mc.script.eval` additionally enforces a wall-clock deadline through Rhino's
  instruction-count observer, which is a liveness guard, not a security one.
- **One source tree, two loaders.** The same `common/` sources ship on Fabric and NeoForge:
  each loader's build compiles them into its own jar. The loader-specific modules carry the entry point,
  which hooks the shared code up to the loader's own events, and the implementation of the
  client-only calls.

The architecture in full, including the seams and the threading rules, is in
[`docs/dev/architecture.md`](docs/dev/architecture.md).

---

## Status

The mod is usable and under active development; the version number is pre-1.0 and the method
surface still moves.

The in-game tests run on both loaders. Most run on a dedicated server with headless bots; the ones
about the client's own player run on a dedicated server with a real client joined to it over a
socket, which is the shape a production install has and the only one in which an assertion can be
made about the process boundary. A run's test report says how many tests there are; do not take a
count from prose, here or anywhere else.

[`CHANGELOG.md`](CHANGELOG.md) records what each release changed and [`ROADMAP.md`](ROADMAP.md)
what is still ahead.

---

## Pointers

- **Documentation index**: [`docs/README.md`](docs/README.md)
- **Getting started**: [`docs/guide/getting-started.md`](docs/guide/getting-started.md)
- **The three transports, their wire formats and their security**: [`docs/guide/transports.md`](docs/guide/transports.md)
- **Connecting a particular MCP client**: [`docs/guide/mcp-clients.md`](docs/guide/mcp-clients.md)
- **Contributing**: [`CONTRIBUTING.md`](CONTRIBUTING.md)
- **Conventions for AI coding agents working in this repository**: [`AGENTS.md`](AGENTS.md)
- **MCP specification**: <https://modelcontextprotocol.io/specification/2025-06-18>

中文版本请见 [README-zh_CN.md](README-zh_CN.md)。
