# Unlock Recipe (`unlockrecipe`)

[![License: LGPL-3.0-only](https://img.shields.io/badge/license-LGPL--3.0--only-blue.svg)](LICENSE)
[![Docs: CC BY-NC-SA 4.0](https://img.shields.io/badge/docs-CC%20BY--NC--SA%204.0-lightgrey.svg)](LICENSE.CC-BY-NC-SA-4.0)

**Minecraft 1.21.1 / NeoForge** 的**服务端**模组：**只要有玩家加入世界，就替这个玩家执行一次
`/recipe give <玩家> *`**，把服务端知道的全部配方解锁给他。

不记录任何人是否来过：**每次加入都会执行**，同一玩家的第二次、第三次也一样。
原版对「已经没有新配方可给」的回答是命令自己的提示（`没有新的配方`），模组照常执行、照常记日志。

```
[Server thread/INFO]: Steve joined -> /recipe give Steve * : 4 -> 1561 of 1585 recipes unlocked for the player
```

**不需要开启作弊、不需要 OP、不需要在服务器控制台手动敲命令**：命令由服务端自己的命令源
（控制台身份，权限等级 4）发出，所以单人存档关掉作弊、多人服务器玩家不是 OP，都照样生效。

---

## 它解决什么问题

原版拿到材料才会解锁对应配方，所以在「新世界/新玩家」场景里，配方书一开始几乎是空的。
想让人人开局就有整本配方书，通常得在控制台一个个敲 `/recipe give <玩家> *`，或者把玩家设成 OP
自己敲（还得开作弊）。

这个模组把这件事变成自动的：**谁进来，就给谁整本配方书**。

---

## 行为细节

| 项目 | 行为 |
| --- | --- |
| 触发 | 玩家加入世界（单人、局域网、独立服务端都一样） |
| 执行 | `/recipe give <玩家名> *`，由控制台命令源发出（权限 4） |
| 记忆 | **没有**。每次加入都执行，不判断是否来过 |
| 已在配方书里 | 原版命令自己回一句「没有新的配方」，无害；模组仍然执行并记日志 |
| 日志 | 每次执行写一行，格式见上（`旧数量 -> 新数量 of 服务端配方总数`） |

### 为什么在加入事件里只记 UUID、等 tick 结束再执行

NeoForge 21.1.268 的 `PlayerEvent.PlayerLoggedInEvent` 在 `PlayerList#placeNewPlayer` **末尾**触发：
此时玩家已经执行过 `players.add(...)` / `playersByUUID.put(...)`，初始配方书也已经发给客户端，
所以按名字查找玩家（`/recipe give Steve *`）已经能成功。

模组仍然把执行推迟到 `ServerTickEvent.Post`：触发时 `placeNewPlayer` 还没有返回，登录流程不算完全结束；
先在事件里记下 UUID，等这一 tick 结束、服务器把加入流程走完之后再查一次玩家列表并执行命令，
既沿用 Fabric 1.0.1 的实现方式，也避免在登录调用栈中间执行命令。玩家中途掉线则跳过。

### 事件与命令 API 的对应关系

| Fabric 1.0.1 | 本 NeoForge 版本 |
| --- | --- |
| `ServerPlayConnectionEvents.JOIN` | `PlayerEvent.PlayerLoggedInEvent`（`NeoForge.EVENT_BUS`） |
| `ServerTickEvents.END_SERVER_TICK` | `ServerTickEvent.Post`（`NeoForge.EVENT_BUS`） |
| `ModInitializer#onInitialize` | `@Mod("unlockrecipe")` 构造器 |
| `server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), ...)` | 同名 API，1.21.1 仍然可用 |

`server.createCommandSourceStack()` 是控制台命令源：权限等级 4、名字 `Server`，不依赖玩家是否是 OP，
也不依赖存档是否开启作弊。

### 为什么入口不限制 `dist`

模组本身**没有任何客户端行为**，纯服务端逻辑；`@Mod` 不写 `dist` 让它同时加载在独立服务端和
客户端进程里。单人/局域网世界跑在客户端进程内的**集成服务端**上，这样同一条代码路径就能覆盖
独立服务端和集成服务端。连别人的服务器时，它只会在自己的集成服务端上工作，不会影响别人的服务器。

---

## 安装

1. Minecraft **1.21.1** + **NeoForge 21.1.268**（需要 Java 21）；
2. 把 `unlockrecipe-1.0.0.jar` 放进**服务端**的 `mods/` 目录；
   单人/局域网则放进客户端实例的 `mods/`（集成服务端在客户端进程里）。

独立服务端、单人存档、局域网世界都支持。模组不注册自定义网络通道，纯服务端逻辑，
所以独立服务端只需要装在服务端；客户端连别人的服务器时也不会受它影响。

## 构建

```bash
./gradlew build           # 产物：build/libs/unlockrecipe-1.0.0.jar
```

- Minecraft **1.21.1** / NeoForge **21.1.268** / Java **21**
- Gradle wrapper **9.2.0** / ModDevGradle **2.0.141**
- 开发环境由 ModDevGradle 提供（官方名，不需要 mappings 配置）；首次构建会下载 NeoForge 与
  Minecraft 依赖，之后走缓存。
- `./gradlew runServer` 只在需要本地调试时使用；正常安装只需要 `build` 出来的 jar。

## 移植状态

- 代码已按 1.21.1 / NeoForge 21.1.268 API 改写，并用 JDK 21 `javac --release 21` 做过静态编译检查
  （`-proc:none`，对 1.21.1 Minecraft + NeoForge 类路径），编译通过。
- 尚未在真实 1.21.1 服务端/客户端里跑运行时测试；加入事件触发时机、命令执行结果和日志格式
  以主 agent 之后的统一测试为准。
- 上游 Fabric 1.0.1 的真实客户端验证记录（26.2/26.3）见
  [MineAgent/unlockRecipe](https://github.com/MineAgent/unlockRecipe) 的 README；那些数据不直接代表
  1.21.1 的配方数量（不同版本配方总数不同）。

## 版本历史

- **1.0.0** — 首个 NeoForge 版本，移植自 Fabric 1.0.1（[上游仓库](https://github.com/MineAgent/unlockRecipe)）。
  目标：Minecraft 1.21.1 / NeoForge 21.1.268 / Java 21。

## 许可证

* **代码**（`src/`、`build.gradle` 等）：**[LGPL-3.0-only](LICENSE)**（完整条款见 [`LICENSE`](LICENSE)，
  它引用的 GPL-3.0 文本见 [`LICENSE.GPL-3.0`](LICENSE.GPL-3.0)）。
* **文档**（本 `README.md` 及仓库内的说明性文字）：**[CC BY-NC-SA 4.0](LICENSE.CC-BY-NC-SA-4.0)**
  （署名—非商业性使用—相同方式共享 4.0 国际，完整文本见
  [`LICENSE.CC-BY-NC-SA-4.0`](LICENSE.CC-BY-NC-SA-4.0)）。
