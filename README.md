# NetherReactor

把 DVdo 的 Minecraft **1.21.5 数据包**《The Nether Reactor》及其**资源包**移植到 **Paper 1.20.1** 的插件。

* 插件：`NetherReactor-1.0.0.jar`（Paper 1.20.1 / Java 17）
* 资源包：`NetherReactor-ResourcePack-1.0.0.zip`（`pack_format 15`，即 1.20.1）
* 源码：`NetherReactor/`

原数据包用 `item_display` 实体 + `interaction` 实体 + 记分板模拟自定义方块；插件把这些换成
真实的方块 + `ItemDisplay` 渲染实体 + 持久化数据，机制逐条对应，逻辑不改。

---

## 1. 安装

1. 把 `NetherReactor-1.0.0.jar` 放进 `plugins/`。
2. 资源包二选一：
   * 直接给玩家 `NetherReactor-ResourcePack-1.0.0.zip`；或
   * 放到服务器上并设置 `server.properties`：
     ```properties
     resource-pack=<资源包直链>
     resource-pack-sha1=<sha1>
     require-resource-pack=true
     ```
   * 也可以在游戏里执行 `/netherreactor pack`，插件会把 jar 里内置的资源包释放到
     `resourcepack/`，并打成
     `plugins/NetherReactor/NetherReactor-ResourcePack.zip`，直接拿去用即可。
3. 重启服务器。控制台应出现：
   ```
   [NetherReactor] NetherReactor enabled - spire template 3019 blocks, 1970 decay rolls, 0 block(s) restored.
   ```

**没装资源包也能玩**：物品名走 `translate` + `fallback`，客户端读不到译文时显示原版英文
（Nether Reactor Core / Glowing Obsidian），贴图则是哭泣的黑曜石——和放下之后的底方块一致。

---

## 2. 玩法（与原数据包一致）

1. 用 **3 个钻石 + 6 个铁锭** 合成下界反应核（配方与原版 `nether_reactor:core` 相同：
   `idi / idi / idi`，获得钻石后解锁，对应 `nether_reactor:learn_core`）。
2. 摆出 3×3×3 结构：底层四角金块、其余（含中层四角、顶层十字）圆石/深板岩圆石/黑石，
   中层四面与顶层四角必须是空气。
3. 手持反应核右键地面放置（射线 5 格，与原版 `place_trace` 的 500×0.01 一致）。
4. 右键反应核 → 结构校验通过后启动：生成下界尖塔、Boss 条、920 tick（46 秒）反应、
   掉落物、僵尸猪灵、以及**无限夜晚**。
5. 结束时反应核变成"熄灭"贴图，周围变成黑曜石，尖塔按 25% 概率衰败。

---

## 3. 数据包 → 插件 对照表

| 原数据包 | 插件 |
| --- | --- |
| `nether_reactor:init` | `CustomBlockType`（方块表）、`RecipeService`（配方） |
| `nether_reactor:tick` | `ReactionEngine#tick()`（每 tick 任务） |
| `nether_reactor:message` | `ReactionEngine#message()` + `Messages` |
| `nether_reactor:block/place` | `BlockTracker#place()` |
| `nether_reactor:block/remove` | `BlockTracker#removeBlockAt()` |
| `nether_reactor:block/tick` | `ReactionEngine#tickBlock()` |
| `nether_reactor:block/broken` | `ReactionEngine#destroy()`、`CustomBlockListener#onBreak` |
| `nether_reactor:block/interacted` | `CustomBlockListener#onInteract` → `ReactionEngine#activate` |
| `nether_reactor:block/summon_interact`<br>`nether_reactor:block/tick_interact` | **不再需要**：真方块本身就能接收右键/左键，见第 4 节 |
| `nether_reactor:player/place_check`<br>`nether_reactor:player/place_trace` | `CustomBlockListener#onInteract` + `#raycast` |
| `nether_reactor:player/sees_block` | 同上（交互实体已移除） |
| `nether_reactor:core/activation_check` | `ReactionEngine#activate` |
| `nether_reactor:core/structure_check` | `ReactionEngine#structureCheck` |
| `nether_reactor:core/start` | `ReactionEngine#start` |
| `nether_reactor:core/reaction`（920 步） | `ReactionEngine#advance` |
| `nether_reactor:core/end` | `ReactionEngine#end` |
| `nether_reactor:core/get_bossbar` 等 | `ReactionEngine` 的 `ensureBossBar` / `removeBossBar` / `updateBossBar` |
| `nether_reactor:core/spawn_items` | `ReactionEngine#spawnItems` |
| `nether_reactor:core/spawn_mob(s)` | `ReactionEngine#spawnMobs` / `#spawnMob` |
| `nether_reactor:core/random_spot` | `ReactionEngine#randomSpot` |
| `nether_reactor:core/structure_check` 用的 `#nether_reactor:reactor_base` | `ReactionEngine.REACTOR_BASE` |
| `nether_reactor:anger` | `ReactionEngine#angerPiglins` |
| `nether_reactor:spire` | `SpireBuilder#build` |
| `nether_reactor:decay` / `decay_spire` | `SpireBuilder#decay` |
| `nether_reactor:infinite_night`<br>`infinite_night/0`、`remove_infinite_night` | `NightCycle` |
| `nether_reactor:rewards` 掉落表 | `Rewards` |
| `nether_reactor:core` 配方、`learn_core` 进度 | `RecipeService` |
| 资源包 `assets/nether_reactor/items/*.json`（1.21.5 的 `item_model` 组件） | `assets/minecraft/models/item/crying_obsidian.json` 的 `custom_model_data` 覆盖 |
| 资源包 `assets/nether_reactor/lang/*.json` | 同时复制到 `assets/minecraft/lang/`（两种命名空间客户端都会加载） |

反应步进表（`reaction`）与原文件一一对应：
40 / 60 / 80 三圈发光黑曜石 → 140 替换金块 → 200、260、400（15 掉落 + 2 只猪灵）→
440（0–35 掉落 + 1 只）→ 500（0–40 + 1 只）→ 600/680/720/760/800（0–32/20/24/36/20 掉落）→
860、880、900 三层烧成黑曜石 → 920 结束。

---

## 4. 移植取舍（重要）

**保留原样、没有"修"的地方**

* **无限夜晚**按原逻辑逐行实现，包括那个"卡在午夜"的早期 PE 行为：
  反应期间每 tick `time add 100`，daytime 落入 `18000..18149` 时把 `doDaylightCycle`
  存进 `hadCycle` 后关掉；**只有**某个反应堆跑满 920 tick 且当时没有别的反应堆在跑时
  （`core/end`）才会恢复。所以**拆掉正在运行的反应堆会永久留在午夜**——这是刻意还原的
  原版行为，插件不会自作主张恢复。
* **高度检查是死代码**：`nether_reactor:is_void` 两个分支都 `return fail`，所以
  `~ ~-8 ~` 和 `~ ~30 ~` 两条判定永远不会命中，"tooLow / tooHigh" 提示在原数据包里
  就是不可达的。插件保持这一行为（译文仍然保留在资源包里），没有臆造一条高度规则。
* **反应堆只能激活一次**：`core/start` 会移除 `data."nether_reactor:interact"`，
  之后 `block/interacted` 不再被调用。插件同样只对模型为 `base` 的核心响应右键，
  必须打掉重放才能再次激活。
* **敲掉自定义方块时"该掉什么才掉什么"**：`block/broken` 只有当原地真的掉落了东西时才
  补发自定义物品，插件用 `Block#getDrops(工具)` 复刻。两个自定义方块的底方块都是哭泣的
  黑曜石（见下），它在生存下永远掉自己，所以**生存挖掉一定返还物品，创造模式不掉**。
  原版那条"核心无精准采集就什么都不给"的怪癖随刷怪笼底方块一起去掉了。
* **爆炸不掉落**、**尖塔衰败为每次 25%**（`random value 0..3 == 0`）都照搬。
* **Boss 条的可见范围**、**猪灵仇恨范围**都用原来的 `dx=14 dy=3 dz=14` 盒子。

**必须改动的地方**

* **没有用 `interaction` 实体**：`block/summon_interact` 和整套 `tick_interact`
  （隐藏碰撞箱、左键攻击、创造模式秒拆）是为了在没有插件的情况下截获点击才存在的。
  插件里方块本身是真实方块，直接用 `PlayerInteractEvent` / `BlockBreakEvent`，
  实体更少、和其它保护类插件兼容性更好。副作用：右键可交互方块（箱子、门…）时不会抢
  点击，除非你潜行。
* **尖塔用逐方块写出**，而不是结构方块：`data/nether_spire.txt` 是从原
  `nether_spire.nbt`（17×34×17，仅下界岩+空气）里提取的 **3019 个非空气方块**，
  坐标已换算成相对反应核的偏移。**空气格刻意不写**——原结构方块整块粘贴会把正在启动的
  反应堆和周围建筑一起抹成空气。`data/spire_decay.txt` 是 `decay_spire` 的 1970 个坐标。
  两个文件都随 jar 发布，加载失败会明确报错。
* **底方块不用刷怪笼**（原 `baseBlock:"minecraft:spawner"`）：原数据包靠 `interaction`
  实体挡右键，但插件里它就是一个真刷怪笼——拿刷怪蛋右键能把它改成僵尸刷怪笼，而且只要
  渲染实体不在（`/kill @e[type=item_display]`、EntityCleaner 这类实体清理、插件被移除、
  区块实体丢失），世界里留下的就是**裸刷怪笼**，直接变成刷怪农场。两个自定义方块的底方块
  现在都是**哭泣的黑曜石**：惰性、无交互、生存可挖、掉落自身，本来也是反应堆烧完变成的
  方块。代价是挖掘速度和原来的发光黑曜石一样（黑曜石硬度）。
* **挖掉自定义方块时会把真方块一起清掉**：原逻辑是"方块先被破坏、下一 tick 由
  `block/tick` 发现是空气再收尾"，而插件为了拦住掉落取消了 `BlockBreakEvent`，真方块
  其实还在。`ReactionEngine#destroy` 现在无论走破坏事件、爆炸还是 tick 路径都会把底方块
  设成空气，不会留下裸方块。
* **物品基材用 `minecraft:crying_obsidian`**：1.21.5 用 `item_model` 组件 +
  `max_stack_size:64`，1.20.1 没有这些组件，得换一个天然 64 堆叠、无右键行为、无耐久条的
  物品。哭泣的黑曜石正好满足，而且**万一插件被移除，玩家手里的物品退化成普通哭泣的黑曜石
  而不是刷怪笼**，和它放下去的底方块是同一个方块。模型仍由资源包覆盖，外观一致。
* **`rarity:uncommon` 用颜色代替**：1.20.1 的 `ItemMeta` 没有 `setRarity`，
  发光黑曜石的名字直接染成稀有度黄色。
* **`core/end` 的 `fill ... obsidian` 会顺手清掉原地残留的自定义方块渲染体**，
  避免粘贴后留下悬空的方块模型。原文件是直接 `fill`，属于可见的小瑕疵。
* **状态持久化**：原版靠 `item_display` 实体 NBT + 记分板 + `command_storage`
  跨重启。插件把方块标记、方块 id、模型变体、反应步数写进实体 PDC（重启/chunk
  重载后自动接管），夜晚开关写进 `plugins/NetherReactor/state.yml`。
* 新增管理员命令 `/netherreactor`（原数据包靠 `/loot`、`/function` 手动操作）。

---

## 5. 命令与权限

权限：`netherreactor.command`（默认 OP）。

| 命令 | 说明 |
| --- | --- |
| `/nr give <玩家> <core\|glowing_obsidian> [数量]` | 给予反应核 / 发光黑曜石 |
| `/nr place <core\|glowing_obsidian> [x y z]` | 直接放置自定义方块（地图作者/复原建筑用） |
| `/nr activate [x y z]` | 启动反应堆，**跳过**结构校验（自定义结构用） |
| `/nr list` | 列出所有已放置的反应堆方块与当前状态 |
| `/nr stop` | 中止所有正在进行的反应（不做结束时的黑曜石/衰败处理） |
| `/nr pack` | 释放内置资源包并打包成 zip |
| `/nr reload` | 重读 `config.yml` |
| `/nr info` | 插件/尖塔模板/夜晚状态 |

---

## 6. 配置（`plugins/NetherReactor/config.yml`）

```yaml
message-location: actionbar   # actionbar | title | chat（对应 storage nether_reactor:warn loc）
place-sound: true             # minecraft:block.stone.place
place-distance: 5.0           # 500 × 0.01 格
spire:
  enabled: true
  decay-chance: 0.25          # random value 0..3 == 0
reaction:
  spawn-items: true
  spawn-mobs: true
infinite-night:
  enabled: true               # 见第 4 节，默认还原原行为
recipe:
  enabled: true
  unlock-on-diamond: true
persistence:
  restore-on-load: true
debug: false
```

---

## 7. 从源码构建

```cmd
build-netherreactor.cmd
```

使用工作区里的 Maven 3.10.0 + JDK 17（`JAVA_HOME=C:\Program Files\Java\jdk-17`），
本地仓库指向 `.m2repo/` 以避免写 `%USERPROFILE%\.m2`。
产物：`NetherReactor/target/NetherReactor-1.0.0.jar`。

数据/资源包再生脚本（源数据包更新时可重跑）：

```powershell
python _tools\gen_spire.py "The Nether Reactor" NetherReactor\src\main\resources\data
python _tools\gen_rp.py    "The Nether Reactor (Resource Pack)" NetherReactor\src\main\resources\resourcepack
# 之后重新生成 src/main/resources/resourcepack-files.txt
```

---

## 8. 已做的验证

在 Paper 1.20.1（build 196）+ JDK 17 实测通过（改动底方块/物品基材之前的那一轮；
之后只换了材质标识并加了 `destroy` 清方块，逻辑未变）：

* 插件加载无异常，尖塔模板 3019 块 / 衰败 1970 点正确读入；
* `/nr place` → 底方块写入、`item_display` 生成、`/nr list` 识别；
* `/nr activate` → 结构校验通过、尖塔生成且**没有抹掉反应堆本体**；
* 反应进行中：step 181 时 19 个自定义方块（1 核心 + 18 发光黑曜石），
  40 步的底部十字与 140 步的金块四角都变成发光黑曜石；
* 920 tick 结束：顶层/中层环/底层全部黑曜石、核心模型变 `dead`、
  掉落物与僵尸猪灵均已生成、Boss 条移除；
* 无限夜晚：反应中 `doDaylightCycle` 由 `true` → `false`（`Infinite night: engaged`），
  反应结束后自动恢复 `true`；`/nr pack` 正确导出 41 个文件的资源包；
* 全程控制台无异常堆栈。

已知未覆盖：右键放置走 `PlayerInteractEvent`，需要真实客户端才能触发，测试环境用的是
`/nr place`（同一条 `place()` 代码路径）。请你在客户端上重点试一下：
右键放置、右键核心激活、左右键挖掉后是否还会留下裸方块、以及资源包换到
`crying_obsidian.json` 之后的贴图。

---

## 9. 许可与致谢

原数据包与资源包由 **DVdo** 制作（本仓库不含其原始工程，仅含移植产物）。
移植代码按原作品同样的精神提供，请在使用时保留原作者署名。
