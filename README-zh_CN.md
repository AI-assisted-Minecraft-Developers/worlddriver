# WorldDriver

一个把运行中的 Minecraft 暴露为单一可编程 API 面的模组，共有三条接入途径：

- **进程内 JavaScript** —— 内置 Rhino 引擎，与游戏一同运行
- **WebSocket JSON-RPC** —— 以换行分隔的 JSON，`ws://127.0.0.1:<port>/rpc`
- **Model Context Protocol** —— Streamable HTTP，`http://127.0.0.1:<port>/mcp`

三者都只负责翻译参数，然后调用同一个路由器，因此外部 agent 看到的东西与游戏内脚本看到的
完全一致。

- Minecraft **1.21.1**，同一套源码同时供 Fabric 与 NeoForge（Fabric Loom 与 ModDevGradle）
- Fabric 上需要 Fabric API；NeoForge 上不需要别的模组
- JDK **21**
- Rhino 分支 `dev.latvian.mods:rhino:2101.2.7-build.81`（KubeJS 构建）
- 许可证：[LGPL-3.0-only](COPYING.LESSER)；其所基于的 GPL-3.0 正文见 [`COPYING`](COPYING)

---

## 它提供什么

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

七十余个方法按职责分组。下表用于建立总体印象；逐方法的完整接口，连同参数与返回结构，见
[`docs/guide/capabilities.md`](docs/guide/capabilities.md)，而 schema 本身由
`api/src/main/java/net/magicterra/worlddriver/api/methods/` 里的契约生成。

| 分组 | 用途 |
|---|---|
| `mc.system.*`    | 探查当前运行的构建、取得多数空间类方法默认以之为中心的测试原点，以及等待固定 tick 数。 |
| `mc.script.eval` | 在进程内运行一段 JavaScript。只要一件事本来需要三次以上往返，就应优先用它。 |
| `mc.skill`       | 持久技能库：保存、列出、运行、删除可复用的脚本。 |
| `mc.events`      | 驱动器到 agent 的事件通道，包含轮询某个路由、在谓词翻转时发出事件的上升沿监视器。 |
| `mc.observe.*`   | 只读感知：玩家、敌对生物与来袭弹射物、Boss、危险场景读数、ASCII 空间地图、容器内容，以及事件积压。 |
| `mc.query`       | 在一个立方体内带过滤地扫描方块或实体，并可投影字段。 |
| `mc.action.*`    | 在一个服务端 tick 内改变世界：长方体填充、批量放置，以及操作员级别的原版命令。 |
| `mc.world.*`     | 单格检查，以及连同 block-entity NBT 一起快照与还原某个区域 —— 这正是高风险建造或破坏性测试所需的撤销能力。 |
| `mc.recipe.*`    | 读取游戏自己的配方表（原版加上任何已加载的模组），并把一次请求展开成有序的合成计划。 |
| `mc.plan.acquire`| 目标导向的获取规划：把每一种缺失的原料分派给挖掘、种植、熔炼或合成，并按可执行顺序输出步骤。 |
| `mc.wait.*`      | 长轮询原语：下一条事件、世界加载完成、任意为真的条件，以及取回以后台方式发起的等待的结果。 |
| `mc.client.*`    | 以客户端为准的观察与合成 GUI 输入：界面探查、控件树、鼠标、槽位、按键与文本输入、聊天，以及截图。 |
| `mc.bot.*`       | 自主层，详见下文。 |

在专用服务器上，`mc.client.*` 的各方法返回错误而不是数值；两个仅客户端的感知方法
`mc.observe.threats` 与 `mc.observe.boss` 返回空读数，因为它们读取的状态（客户端实体渲染集合、
苦力怕膨胀、弹射物速度、末影龙的阶段管理器）只存在于客户端。

`mc.client.screenshot` 除元数据文本块之外，还返回一个真正的 MCP `image` 内容块，因此多模态模型
拿到的是作为视觉输入的帧缓冲，而不是塞在文本里的一大段 base64。

**自主层。** `mc.bot.*` 是一个客户端侧 agent，自带 A\* 寻路，目标接口与 Baritone 对齐。它可以
前往某个坐标、某种方块、某个实体、某个已保存的路径点或某个方位；可以挖掘、耕种、建造、清理
区域、立柱、搭桥与睡觉；可以从背包出发解析整棵子配方树、驱动熔炉、给每个部位配上自己拥有的
最好护甲与武器；可以跟随、探索、逃离、战斗、用鞘翅飞行、给自己挖出应急掩体，以及在坑里凿出
楼梯爬上来。长任务是异步的：用 `mc.wait.result` 读取动作结果，或者传 `awaitMs`。`mc.bot.setting` 调节整个
子系统 —— 键有数百个，且由设置注册表生成而非手工罗列，所以该方法的 `inputSchema` 才是权威清
单。其中两个键决定寻路器是否可以改变世界：`allowBreak` 允许它挖穿障碍，`allowPlace` 允许它
搭出一格桥，**两者默认都是开启的**，也就是说除非你关掉它们，否则 `goto` 与 `follow` 会改变地
形。游戏内测试除非某个测试自己要求，否则都把两者关闭，因此在那里走通的路线不能作为默认客户端上的证据。这一层背后的
分层设计见 [`docs/dev/bot-layering.md`](docs/dev/bot-layering.md)。

---

## 快速上手

### 1. 构建，并运行游戏内测试

游戏内测试所依托的测试框架 StageWright 有自己的仓库，在这里以发布到 Maven 的产物形式被
使用：版本锁定在 `gradle.properties` 的 `stagewright_version`，由 StageWright 的持续集成发布到
`https://nexus.gardel.top/repository/maven-releases`。克隆仓库后直接就能构建：

```bash
./gradlew build
```

WorldDriver 发布的 jar 里没有任何 StageWright 类，只有测试源码和开发环境的运行用到它。

每个拉取请求和每次推送到 `master`，持续集成都会构建、运行单元测试，并在 NeoForge 上运行游戏内测试；推送到 `master` 且通过的构建还会以 `0.1.0-alpha.<构建编号>+1.21.1` 发布到同一个 Nexus。
`master` 上还在等待前一次运行结束的运行，遇到更新的推送时会被取消，那次推送不会以自己的编号发布。

每个 loader 一条命令运行游戏内测试（其中一些会启动真客户端，客户端需要显示器；无头主机上
用 `xvfb-run` 运行）：

```bash
./gradlew stagewrightTestNeoforge
./gradlew stagewrightTestFabric
```

每条命令按测试的要求启动游戏 —— 专用服务器、加入了一个客户端的专用服务器、自己托管世界的
客户端 —— 在其中运行 JUnit 测试和 JavaScript 校验脚本，并像任何 Gradle 测试任务一样报告结果。
其余说明见 [`docs/dev/testing.md`](docs/dev/testing.md)。

### 2. 运行客户端并接入 MCP 客户端

```bash
./gradlew :fabric:runClient
```

开发运行已经把 MCP 端点固定在 39800、RPC 端点固定在 39801，所以下面这份配置在重启之后依然
有效。需要让两个客户端共存时，用 `-PagentMcpPort=` 与 `-PagentRpcPort=` 覆盖。在普通安装环境
中端口由操作系统分配，并写入游戏目录下的 `worlddriver-mcp.port` 与 `worlddriver-rpc.port`。

每个客户端都必须带上 `Authorization: Bearer <令牌>`，令牌就是端口文件旁边 `worlddriver.token`
的内容。游戏第一次启动时生成它，只有当前用户可读，之后每次启动沿用同一个；本机其它进程不带令牌
连接会得到 401。随附的客户端会自己读取这个文件。

两个端点都在客户端初始化阶段开启，因此你可以在标题界面、尚未加载任何世界时就连上。需要世界
的方法在存档打开之前返回错误；`mc.client.*` 与 `mc.script.eval` 立即可用。

两者都绑定到 `127.0.0.1`。把 `-Dworlddriver.rpcHost=` 或 `-Dworlddriver.mcpHost=` 设为通配地址
（`0.0.0.0`，IPv6 则是 `::`）或某个具体网卡地址，即可接受来自其它主机的连接。这样做之前请先读
下文「设计」一节里关于脚本的那一条：能运行脚本的端点就能运行任意 Java，所以把任何一个绑定地址
移出回环，等于把整个 JVM 放到了网络上。绑定通配地址时日志仍然打印回环 URL，因为 `0.0.0.0` 与
`::` 本身不是可连接的目标。

把下面这段 `.mcp.json` 放进你启动 MCP 客户端的目录，任何符合规范的客户端都会自动发现这个服务：

```json
{
  "$schema": "https://modelcontextprotocol.io/schemas/mcp.json",
  "mcpServers": {
    "worlddriver": {
      "type": "http",
      "url": "http://127.0.0.1:39800/mcp",
      "headers": {"Authorization": "Bearer <令牌>"}
    }
  }
}
```

只会说 stdio 的客户端需要一个桥接，见 [`docs/guide/mcp-clients.md`](docs/guide/mcp-clients.md)。

### 3. 从 shell 验证一下

```bash
PORT=$(cat fabric/run/worlddriver-mcp.port)
curl -s http://127.0.0.1:$PORT/mcp \
  -H 'Content-Type: application/json' \
  -H "Authorization: Bearer $(cat fabric/run/worlddriver.token)" \
  -d '{"jsonrpc":"2.0","id":1,"method":"tools/call",
       "params":{"name":"mc.system.version","arguments":{}}}' | jq
```

---

## 游戏内命令

挂在 `/worlddriver` 下的 Brigadier 子命令。命令根用的是完整的 mod id，以免在大型整合包里与别的
模组的命令撞名。每个子命令都需要权限等级 2：即管理员，单人世界中则须开启作弊。没有这一权限时，
端点仍可从 `worlddriver-mcp.port` 与 `worlddriver-rpc.port` 读到。

| 命令 | 作用 |
|---|---|
| `/worlddriver port`        | 打印 RPC 端点 |
| `/worlddriver mcp`         | 打印 MCP 端点 |
| `/worlddriver reload`      | 重新加载 `config/worlddriver/scripts/` 下的用户脚本 |
| `/worlddriver server spawn\|goto\|mine\|status\|clear` | 生成并驱动一具服务器端身体 |

JavaScript 校验脚本随 testmod 提供，以 StageWright 脚本测试的形式运行；见
[`docs/dev/testing.md`](docs/dev/testing.md)。

---

## 工程目录

```
worlddriver/
├── api/                 对外契约，单独发布成一个 jar
│   └── src/main/java/net/magicterra/worlddriver/api/
│       ├── methods/        各方法族的参数、返回值与 schema
│       ├── registry/       ApiRegistry，所有传输层都调用的路由器
│       └── thread/         把工作派发到游戏线程
├── api-processor/       生成类型化调用器的注解处理器，只在编译期使用
├── common/              两个 loader 共用的源码
│   ├── src/main/java/net/magicterra/worlddriver/
│   │   ├── application/    每个方法族背后的服务
│   │   ├── bot/            自主层：寻路器、navigator、各种行为
│   │   ├── game/           访问游戏：观察、改世界、身体、客户端界面
│   │   ├── config/         每层一个设置类
│   │   ├── mcp/            MCP HTTP 服务器
│   │   ├── rpc/            Netty WebSocket 服务器与 JSON 编解码
│   │   └── script/         Rhino 接入、求值器、可选的类过滤器
│   ├── src/testmod/     StageWright 运行的游戏内测试，以及 JavaScript 校验脚本
│   └── src/test/        不需要游戏的纯 JVM 测试
├── fabric/              Fabric 入口与客户端侧实现
├── neoforge/            NeoForge 入口与客户端侧实现
├── path-replay/         对录制下来的寻路运行做离线分析
├── docs/                文档；从 docs/README.md 开始读
└── scripts/             源码检查、冒烟驱动脚本，以及 MCP 桥接
```

---

## 设计

- **唯一路由器。** `ApiRegistry.route(method, params)` 是唯一一处真正运行游戏逻辑的函数。MCP
  服务器、WebSocket 服务器与脚本桥各自只翻译参数并调用它，谁都不许自己持有行为。校验脚本在
  一部分方法上比对三条传输的结果，所以这项保证来自唯一的路由器，而不是来自穷举比对。
- **server 线程纪律。** 写操作，以及任何触及 level 的读操作，都派发到 server 线程上执行。脚本
  运行在它之外，因此可以安心阻塞等待结果而不会自锁。
- **符合规范的 MCP。** `initialize` 阶段协商协议版本，按回环白名单校验 `Origin` 头以防御 DNS
  重绑定，截图走 `image` 内容块。`McpServer.java` 在代码内联了对应的规范引用。
- **脚本是第一方能力，默认不做沙箱。** 类过滤器是存在的 —— `ScriptClassFilter` 拒绝进程创建、
  反射、裸文件与套接字访问以及 JDK 内部包 —— 但**除非 JVM 以 `-Dworlddriver.sandbox=on` 启动，
  否则它是关闭的**，而构建中没有任何一处传这个参数。这是刻意的：限制脚本能调用什么，就等于
  限制驱动器自身的能力，而任何能够连上 RPC 或 MCP 端点的一方本来就已经掌握了这个进程，所以
  信任边界在端点上，不在解释器上。请把这两个端点当作这台机器上的一个 shell 来对待。
  `mc.script.eval` 额外通过 Rhino 的指令计数观察器施加一个挂钟超时，那是活性保护，不是安全措施。
- **一套源码，两个 loader。** 同一份 `common/` 源码同时出 Fabric 与 NeoForge：每个 loader 的构建把它编译进自己的 jar。
  loader 专有的模块只承载入口点和仅客户端调用的实现。

完整的架构，包括各处接缝与线程规则，见
[`docs/dev/architecture.md`](docs/dev/architecture.md)。

---

## 当前状态

这个模组可用，并且在持续开发中；版本号尚未到 1.0，方法面仍在变动。

游戏内测试在两个 loader 上都会运行。大多数在专用服务器上用无头 bot 运行；关于客户端自己那名
玩家的测试，运行在一台专用服务器加上一个通过 socket 加入其中的真实客户端上 —— 这正是生产环境
安装时的形态，也是唯一能够对进程边界下断言的形态。测试有多少个，看一次运行的测试报告；不要从
散文里取这个数目，无论是这里还是别处。

[`CHANGELOG.md`](CHANGELOG.md) 记录每次发布改了什么，[`ROADMAP.md`](ROADMAP.md) 记录还剩下什么。

---

## 索引

- **文档索引**：[`docs/README.md`](docs/README.md)
- **上手指南**：[`docs/guide/getting-started.md`](docs/guide/getting-started.md)
- **三条传输、它们的线上格式与安全性**：[`docs/guide/transports.md`](docs/guide/transports.md)
- **接入某一种具体的 MCP 客户端**：[`docs/guide/mcp-clients.md`](docs/guide/mcp-clients.md)
- **贡献指南**：[`CONTRIBUTING.md`](CONTRIBUTING.md)
- **在本仓库工作的 AI 编码 agent 的约定**：[`AGENTS.md`](AGENTS.md)
- **MCP 规范**：<https://modelcontextprotocol.io/specification/2025-06-18>

English version: see [README.md](README.md).
