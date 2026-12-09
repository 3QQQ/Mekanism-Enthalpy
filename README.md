# Mekanism: Enthalpy

Mekanism: Enthalpy is a two-way add-on for Mekanism and Thermal Series. Official Thermal Series builds are pending for Minecraft 1.21.1, so this version adds Thermal-style machines that run on Mekanism's upgrade, factory, and automation systems.

When official Thermal Series support arrives for 1.21.1, work on that version will immediately shift toward a pure integration add-on. The Forge 1.20.1 integration is still in development and will be released separately once ready.

**This project is primarily written by AI.**

## Features

- Process materials with the Redstone Furnace, Pulverizer, Induction Smelter, Fluid Transposer, and other industrial machines. Eligible machines upgrade to Mekanism-style factories.
- Install integral components and augments on supported machines and factories. The nine-slot component panel includes a dedicated slot for the Bulk Ejection Augment.
- Use power generators, farming equipment, and rechargeable tools alongside Mekanism's energy and logistics systems. JEI can display Enthalpy recipes when installed.

## Installation

Use Minecraft 1.21.1, NeoForge, and Java 21. Place the Enthalpy JAR and the required Mekanism base mod in the instance's mods folder. The Alpha was tested on NeoForge 21.1.267 with Mekanism build 10.7.19.85.

## 通用机械：焓能学

焓能学是 Mekanism 与 Thermal Series 的双向联动附属。由于 1.21.1 暂无官方热力，这一版先用 MEK 的升级、工厂与自动化体系实现了热力风格的机器、整合组件和增幅。官方热力上线 1.21.1 后，该版本会第一时间转为纯联动附属。1.20.1 Forge 适配仍在开发，完成后单独发布。

**本项目主要由 AI 编写。**

模组 ID 为 `mekenthalpy`，当前开发版 `0.1.0-alpha.164-dev`。打开 MEK 原版加工机或工厂，在背包中按住 Shift，依次左击整合组件和增幅即可安装。也可以把部件放到 MEK 自带的升级输入格。支持整合组件的机器会显示右侧「组件与增幅」页，可指定槽位、取回部件，并在适用设备上领取加工经验。悬停机器、组件或增幅并按 MEK 的详情键可查看信息。适用的 MKE 工厂使用 MEK 左侧自动均分页签，槽位封片可让管道和均分跳过相应加工输入槽。工厂充能槽位于左上，流体仪表集中在加工区底部。能源炉可六向放置，模型标明默认连接的燃料口、充能口和线圈送电面。手持 MEK 配置器按 `K` 可查看附近设备的工作范围。创造物品栏的「通用机械：焓能学」分页把单机和它的四档工厂相邻排列，整合组件从硬化依次排到反物质。

模组和数据包新增的熔炼、粉碎、金属高炉、原木制板及可逆压缩配方可以接入对应的单机和工厂。同装 Productive Metalworks 时，熔岩炉和急速冷冻机还可借用其熔融与浇铸配方。整合包可调整来源、耗时和耗能。 [自适应加工规则](docs/adaptive-processing.md) · [ATM10 材料兼容](docs/material-compatibility-atm10.md)

支持的加工机和工厂可同时使用 MEK 速度、能量升级和 MKE 整合组件。通量链接放大器与通量效率升级可混装，也可重复装同款，每款默认上限四件，实际数量受组件的增幅槽限制。 [安装数量](docs/thermal-style-expansion.md#alpha141-增幅安装数量)

高速加工可在同一刻结算多批。反物质整合组件配 8 件 MEK 速度升级和 4 件放大器，电力熔炼炉可达到每条产线 3 批/刻。支持的组合按实际速度和库存结算。 [每刻加工批数](docs/thermal-style-expansion.md#alpha142-每刻多批加工)

「组件与增幅」页的九格与快捷栏对齐。最右格专放批量弹出组件。旧档中已装的批量弹出组件会自动移入该格。它使用机器的物品出料配置，空口短间隔检查，堵塞侧单独延后重试。可用于适用的 MEK 机器、焓能学机器和已接入的高级工厂。 [批量出料对照](docs/thermal-style-expansion.md#批量弹出组件)

有机灌注器与工厂用种源、水和电即可培育内置作物。骨粉、堆肥和植育一号可作为催化剂。 [原版配方对齐与验收](docs/thermal-style-expansion.md#alpha140-本体加工配方对齐)

工厂可以按 MEK 原版方式用工作台逐级合成，配方中央放单机或上一档工厂。要在原位置升级正在加工的机器，可直接使用 MEK 等级安装器。

机器左侧的 MEK 能量标签可切换焦耳和 FE。安装 JEI 后，可查看 MKE 机器、工厂及发电机的配方，配方能耗和发电量跟随同一设置。 [使用与验收](docs/jei-machine-recipes.md)

同时安装 Forgebound（铸魂）时，可用急速冷冻机浇铸、多驱冲压机打包，并用感应炉处理铸魂材料。铸魂的电力工具可以用 MKE 能量灌注机充电。 [联动说明](docs/forgebound-integration.md)

## 开发环境

| 项目 | 当前基线 |
| --- | --- |
| Minecraft | 1.21.1 |
| Java | 21，需安装 JDK |
| NeoForge | 21.1.267 |
| ModDevGradle | 2.0.148 |
| Gradle Wrapper | 9.2.1 |
| Mekanism | 游戏内 10.7.19，ModMaven 构件 `1.21.1-10.7.19.85` |

| 操作 | Windows | Linux / macOS |
| --- | --- | --- |
| 构建 | `.\gradlew.bat clean build` | `./gradlew clean build` |
| 开发客户端 | `.\gradlew.bat runClient` | `./gradlew runClient` |
| 开发独立服务端 | `.\gradlew.bat runServer` | `./gradlew runServer` |
| 升级系统 GameTest | `.\gradlew.bat runPhase2GameTestServer` | `./gradlew runPhase2GameTestServer` |

JAR 输出在 `build/libs/`。在普通 NeoForge 实例中，将构建的 JAR 和单独下载的 Mekanism 主模组一同放入 `mods/`。开发客户端和服务端分别使用 `run/client/` 与 `run/server/`。首次启动独立服务端时，按游戏提示阅读 Minecraft EULA，由运行者确认。

IDEA 中可直接运行 Gradle 的 `runClient`。同步 Gradle 项目后，生成的 `Client` 配置也会先运行 `classes`，等已展开的模组元数据写入后再启动。

自动验收与 IDEA 同时运行时，Windows 使用 `./gradle/qa.ps1 baseline --offline runPhase2GameTestServer`。其他平台使用 `./gradlew --project-cache-dir run/qa-gradle-state/baseline --offline runPhase2GameTestServer`。每个并行验收配置取独立名字，Gradle 会将任务历史放在 `run/qa-gradle-state/<名字>`，编译产物和资源放在 `run/qa-build/<名字>`。普通 `Client` 仍从 `build/` 加载本体。

## 设计资料

- [Phase 0 源码与版本调查](docs/phase-0-research.md)
- [许可证与第三方来源](docs/third-party-licenses.md)
- [技术复用矩阵](docs/reuse-matrix.md)
- [架构决策记录](docs/architecture-decisions.md)
- [分阶段任务与验收计划](docs/roadmap.md)
- [Phase 1 验收记录](docs/phase-1-verification.md)
- [Phase 2 数据包与验收](docs/phase-2-upgrades.md)
- [Phase 3 电力熔炼炉与验收](docs/phase-3-smelter.md)
- [Phase 4 双液分馏与验收](docs/phase-4-fractionator.md)
- [Phase 5 有机灌注与验收](docs/phase-5-organic-infuser.md)
- [Phase 5 流体转置与验收](docs/phase-5-fluid-transposer.md)
- [Phase 5 助熔回收与验收](docs/phase-5-induction-reclaimer.md)
- [Phase 5 岩石熔融与材料](docs/phase-5-rock-melter.md)
- [Phase 5 湿式筛分机与洗水回用](docs/phase-5-wet-sieve.md)
- [Phase 5 锯切回收与验收](docs/phase-5-sawing-recovery.md)
- [1.21.1 内容扩展清单](docs/thermal-style-expansion.md)
- [1.21.1 生存升级与停服恢复](docs/survival-progression.md)
- [冷却成型与验收](docs/cold-forming.md)
- [离心分离、热解与验收](docs/centrifuging-pyrolysis.md)
- [压制、盐水结晶和自动酿造](docs/pressing-crystallizing-brewing.md)
- [燃烧发电机和固体燃料配方](docs/combustion-dynamo.md)
- [岩浆发电和液体燃料配方](docs/fluid-dynamos.md)
- [食物与宝石发电](docs/item-dynamos.md)
- [铸币、钱币与附魔发电](docs/advanced-dynamos.md)
- [分区储存、红石出料与发电增幅](docs/buffers-generator-augments.md)
- [储料柜过滤与自动补货](docs/buffer-replenishment.md)
- [大麦、田间种植与有机灌注](docs/barley-cultivation.md)
- [双格玉米、灌注与烤制](docs/corn-cultivation.md)
- [谷物种植与加工](docs/grain-cultivation.md)
- [农业内容与验收](docs/thermal-cultivation.md)
- [热力创新器具与验收](docs/thermal-innovation.md)
- [铁路运输与验收](docs/thermal-locomotion.md)
- [热力基础矿物、合金与验收](docs/thermal-foundation-materials.md)
- [感应合金冶炼](docs/induction-alloys.md)
- [硬化玻璃与感应加工](docs/reinforced-glass.md)
- [矿物回收与催化剂](docs/mineral-recovery.md)
- [感应后处理与加工经验](docs/induction-finishing.md)
- [原生电力熔炼与锯切](docs/native-processing.md)
- [分选粉碎、催化剂和原生粉碎补充](docs/dry-milling.md)
- [压制目录、可逆包装与植物榨胶](docs/press-coverage.md)
- [流体装填、精炼与工厂液槽](docs/fluid-coverage.md)
- [冷却浇铸与水结晶](docs/cold-crystal-coverage.md)
- [离心与热解发行配方](docs/centrifuge-coverage.md)
- [岩石熔融发行配方与管网验收](docs/rock-coverage.md)
- [工程炸药、手雷和爆炸矿车](docs/thermal-engineering-charges.md)
- [橡胶木、油砂、采液和燃油](docs/thermal-organic-resources.md)
- [热力基础元素生物](docs/thermal-elementals.md)
- [工业流体与流体球](docs/thermal-portable-fluids.md)
- [便携储物袋与岩棉](docs/thermal-satchel.md)
- [红图与机器配置](docs/thermal-redprint.md)
- [水源蓄水器与火成挤出机](docs/thermal-environmental-devices.md)
- [蜂巢提取器与水生诱捕器](docs/thermal-harvest-devices.md)
- [批量堆肥器与营养土灌注器](docs/thermal-farming-devices.md)
- [掉落物拾取器与销毁器](docs/thermal-logistics-devices.md)
- [药水扩散器与经验冷凝器](docs/thermal-alchemy-devices.md)
- [充能工作台与改装工作台](docs/thermal-workbenches.md)
- [Phase 6 原生工厂与 Extras 验收](docs/phase-6-native-factories.md)
- [Phase 7 Forge 联动基线](docs/phase-7-forge-baseline.md)
- [Phase 8 整合包配置与样例](docs/phase-8-pack-authoring.md)
