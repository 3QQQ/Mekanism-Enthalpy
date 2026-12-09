# Phase 0 源码与版本调查

调查日期为 2026 年 11 月 29 日。源码比对使用固定提交或对应版本的 Maven sources JAR。下面的下载版、源码分支头和游戏内版本分别记录。

## 版本与源码证据

| 项目 | 查阅版本及定位 | 用途 |
| --- | --- | --- |
| Mekanism | 1.21.1 NeoForge，`v1.21.1-10.7.19.85`，`a00109e` | Phase 1 主依赖。上游构建用 NeoForge 21.1.200，运行声明最低 21.1.194，API 常量是 10.7.15。[源码](https://github.com/mekanism/Mekanism/tree/a00109e4856fd38b9c5b3dd7f22ce4a59cd65a80) · [Maven 构件](https://modmaven.dev/mekanism/Mekanism/1.21.1-10.7.19.85/) |
| Mekanism | 1.20.1 Forge 参考分支 `1.20.x`，`96c7362`；相应发行线 10.4.16.80 | Phase 7 的另一条兼容线。该分支构建声明 Forge 47.1.76、最低 47.1.1。发行版的内部挂点以后按对应构件复查。[分支快照](https://github.com/mekanism/Mekanism/tree/96c736241e308a9cf1c73f7dcfa9aa221ea559d3) · [发行版](https://github.com/mekanism/Mekanism/releases/tag/v1.20.1-10.4.16.80) |
| Thermal Expansion | 1.20.1 Forge 发行版 `11.0.1.29`；`1.20.1` 分支快照 `9dc6061` | 加工机器、输出与催化剂。 [源码快照](https://github.com/CoFH/ThermalExpansion/tree/9dc6061173c6732fd3bcdbf4d3c2baf3dc82f089) · [对应源码包](https://nexus.covers1624.net/repository/cofh-releases/com/teamcofh/thermal_expansion/1.20.1-11.0.1.29/thermal_expansion-1.20.1-11.0.1.29-sources.jar) |
| Thermal Foundation | 1.20.1 Forge 发行版 `11.0.6.70`；分支快照 `e47c258` | 基础金属、合金和标签。CurseForge 发行 JAR 的 Jar-in-Jar 元数据指向 Thermal Core `11.0.6.24`。[发行文件](https://www.curseforge.com/minecraft/mc-mods/thermal-foundation/files/5443583) · [源码快照](https://github.com/CoFH/ThermalFoundation/tree/e47c258167b121adb80b9bde57cd8587879f333b) · [对应源码包](https://nexus.covers1624.net/repository/cofh-releases/com/teamcofh/thermal_foundation/1.20.1-11.0.6.70/thermal_foundation-1.20.1-11.0.6.70-sources.jar) |
| Thermal Dynamics | 1.20.1 Forge 发行版 `11.0.1.23`；分支快照 `bd87817` | 能源与流体管网、侧面能力和附件。[源码快照](https://github.com/CoFH/ThermalDynamics/tree/bd8781723843ba5b6d7b39b574ff1a409fc3378c) · [对应源码包](https://nexus.covers1624.net/repository/cofh-releases/com/teamcofh/thermal_dynamics/1.20.1-11.0.1.23/thermal_dynamics-1.20.1-11.0.1.23-sources.jar) |
| CoFH Core | 1.20.1 Forge 发行版 `11.0.2.56`；分支快照 `3e68b8e` | 能源、增幅数据接口、菜单和数据包基础设施。[源码快照](https://github.com/CoFH/CoFHCore/tree/3e68b8e813270d9ffa779a180af531ef64ac46c7) · [对应源码包](https://nexus.covers1624.net/repository/cofh-releases/com/teamcofh/cofh_core/1.20.1-11.0.2.56/cofh_core-1.20.1-11.0.2.56-sources.jar) |
| Thermal Core | 1.20.1 Forge，Foundation 发行包内的构件 `11.0.6.24`；分支快照 `5892f33` | Expansion 的机器基类、配方管理器、整体组件与高阶合金所在模块。[源码快照](https://github.com/CoFH/ThermalCore/tree/5892f3303cbedb19064b364e383531d1351d73f2) · [对应源码包](https://nexus.covers1624.net/repository/cofh-releases/com/teamcofh/thermal_core/1.20.1-11.0.6.24/thermal_core-1.20.1-11.0.6.24-sources.jar) |
| Mekanism: Custom Machines | 1.21.1、NeoForge 21.1.230、Mekanism 10.7.19.85、项目版 1.0.0，`3646c7d` | 阅读注册流水线、KubeJS、配方挂点和 GUI。其 README 将工厂和等级安装器列为未来工作。[源码](https://github.com/TGMM/mekanism-custom-machines/tree/3646c7d08cf7c7852dc87403428f493c8a7ef9fb) |
| Mekanism Extras | 1.21.1，`v1.4.2-1.21.1`，`363552c` | 查阅现有附属的工厂、等级转换、Mixin 和目标 MEK 构件。[源码](https://github.com/lostmyself8/Mekanism-Extras/tree/363552c8bcbcfd718cea47d21bac45a78509f614) |
| Mekanism: Generators / Additions | 与 Mekanism 主体同标签，分别位于 `src/generators` 和 `src/additions` | 官方附属参考。Generators 的模块入口独立注册配置、方块、菜单、方块实体与网络，适合核对附属的启动顺序。[Generators](https://github.com/mekanism/Mekanism/tree/a00109e/src/generators) · [Additions](https://github.com/mekanism/Mekanism/tree/a00109e/src/additions) |

CoFH 五个仓库均有 `1.20.1` 分支。调查时其分支头的 Gradle 配置为 1.20.1/Forge 47.1.3，而 `1.20.x` 分支头的配置是 1.20.4/NeoForge 20.4.237。1.20.1 分支头的 mod 版本配置已到 11.1.0，所以行为核对优先引用上表的发行版源码包。官方文件列表显示 Expansion、Foundation、Dynamics 和 CoFH Core 的可用发行线为 1.20.1，Modrinth 官方项目接口按 1.21.1 过滤均返回零条版本，五个上游 Git 仓库的公开 heads 中也未发现 1.21 线。当前 1.21.1 走原创内容路线，正式开展联动时重新查阅发行渠道。[Team CoFH 下载说明](https://teamcofh.com/downloads/) · [Expansion](https://www.curseforge.com/minecraft/mc-mods/thermal-expansion/files/all) · [Foundation](https://www.curseforge.com/minecraft/mc-mods/thermal-foundation/files/all) · [Dynamics](https://www.curseforge.com/minecraft/mc-mods/thermal-dynamics/files/all) · [CoFH Core](https://www.curseforge.com/minecraft/mc-mods/cofh-core/files/all)

## Mekanism 的可用边界

| 范围 | 目标版本观察 | 对 MKE 的影响 |
| --- | --- | --- |
| 公开 API | `mekanism.api` 包含 `Upgrade`、`IEnergyContainer`、`IChemicalHandler`、`MekanismRecipe`、`CachedRecipe`、输入及输出处理接口。使用 API 时仍须检查 `@ApiStatus.Internal` 等注解。 | 优先使用 `:api` 构件。Java `public` 的内部类仍按版本锁定处理。[API 源码](https://github.com/mekanism/Mekanism/tree/a00109e/src/api/java/mekanism/api) |
| 机器和配方缓存 | `TileEntityConfigurableMachine` 提供侧面配置基础，`TileEntityRecipeMachine` 建立 `RecipeCacheLookupMonitor`，`TileEntityProgressMachine` 保存进度并同步所需 ticks。`TileEntityElectricMachine` 的缓存以原生能源容器提供扣费参数。`MekanismRecipeType` 的构造器在本标签中是 private。 | 自有类型首先验证正常 NeoForge 配方注册和公开缓存组合。直接构造或修改 MEK 内部配方注册器属于适配试验。[机器基类](https://github.com/mekanism/Mekanism/tree/a00109e/src/main/java/mekanism/common/tile/prefab) · [配方实现](https://github.com/mekanism/Mekanism/blob/a00109e/src/main/java/mekanism/common/recipe/MekanismRecipeType.java) |
| 工厂结构与转换 | `FactoryTier` 给出 3/5/7/9。`TileEntityFactory` 保存每线进度、输入输出槽和 `FactoryRecipeCacheLookupMonitor`。原生 `FactoryType` 是固定枚举，每项绑定原生机器。安装器通过 `getUpgradeData`、方块替换及 `parseUpgradeData` 移交数据。 | 自有工厂先验证自有注册和升级属性能复用到哪一层，保持原生等级和体验。组件状态迁移须单独覆盖。固定枚举使任意新增工厂型无法直接按原生工厂表注册。[工厂实现](https://github.com/mekanism/Mekanism/tree/a00109e/src/main/java/mekanism/common/tile/factory) · [工厂类型](https://github.com/mekanism/Mekanism/blob/a00109e/src/main/java/mekanism/common/content/blocktype/FactoryType.java) · [安装器](https://github.com/mekanism/Mekanism/blob/a00109e/src/main/java/mekanism/common/item/ItemTierInstaller.java) |
| 能源与原生升级 | `MachineEnergyContainer` 使用 long 并根据原生升级更新每 tick 能耗与容量。`TileComponentUpgrade` 负责安装、卸载、读写、槽位与 `recalculateUpgrades` 回调。原生类型包括速度、能量、化学品、消音和锚定。 | 倍率从原生计算结果派生。扩容移除、容量钳制、FE 边界与原生升级共存均需测试。[能源容器](https://github.com/mekanism/Mekanism/blob/a00109e/src/main/java/mekanism/common/capabilities/energy/MachineEnergyContainer.java) · [升级组件](https://github.com/mekanism/Mekanism/blob/a00109e/src/main/java/mekanism/common/tile/component/TileComponentUpgrade.java) |
| GUI 与同步 | `GuiUpgradeWindowTab` 和 `GuiUpgradeWindow` 对应原生升级界面。`MekanismContainer` 跟踪槽位和自定义字段并通过容器数据包发送。机器类常同时具有存盘和菜单同步路径。 | MKE 增幅拥有独立入口及菜单，授权和安装以服务端为准。存盘、字段同步和新查看者首帧分别验收。[升级界面](https://github.com/mekanism/Mekanism/blob/a00109e/src/main/java/mekanism/client/gui/element/window/GuiUpgradeWindow.java) · [容器同步](https://github.com/mekanism/Mekanism/blob/a00109e/src/main/java/mekanism/common/inventory/container/MekanismContainer.java) |

## CoFH 与附属模组

- **Expansion 与 Thermal Core。** 发行版的 `MachinePulverizerBlockEntity` 使用催化剂槽、多个输出和独立配方管理器。`MachineSmelterBlockEntity`、`MachineRefineryBlockEntity`、`MachineBottlerBlockEntity` 对应各自的加工输入输出布局。它们继承 Thermal Core 的 `MachineBlockEntity`，以处理能量推进工作量。管理器从 Minecraft 配方管理器刷新索引，部分另建催化剂与转换配方索引。增幅状态集中于 `AugmentableBlockEntity`、`ThermalAugmentRules` 与 `TCoreItems`，已有兼容限制、修正值重算、NBT 和 GUI 包。1.20.1 的能量语义和 MEK ticks 语义需要明确换算并测试。
- **Foundation 与 CoFH Core。** `TFndItems` 注册因瓦等材料，`TCoreItems` 注册信素、流明、末影合金及 `upgrade_augment_1` 至 `upgrade_augment_3`。`IAugmentItem` 与 `AugmentDataHelper` 是附件读取候选接口，稳定性尚未验证。`EnergyStorageCoFH` 使用 int，`ContainerMenuCoFH` 管理增幅槽位。依赖 1.20.1 Forge capability 的联动封装留在 Forge 分支。
- **Dynamics。** `DuctBlockEntity` 接入 `api.grid.IDuct` / `IGridContainer`，按管网和侧面附件包装 capability。MKE 联动优先验证标准 FE、流体和物品能力曝光。管网、格栅和附件 GUI 无需进入 MKE 的机器内核。
- **Custom Machines。** 自有 Java 事件注册机器和配方，KubeJS 启动脚本通过定义管线接入，内部 Mixin 负责扩展 MEK 配方类型。其 README 对构造器可见性的描述和本次 Mekanism 标签源码存在差异，应以被编译构件为准。项目缺少 Phase 4 所需的现成工厂路径。
- **Mekanism Extras。** `TileEntityExtraFactory` 及分类型实现展示了独立工厂注册的工程范围。`MixinFactory` 会改动原生终极工厂的升级路径，配方缓存及能源也有 Mixin。以后测试 MKE 原生安装器和增幅适配时，将 Extras 作为共存用例。

## 新增机器取舍

| 候选 | MEK 对照及原创加工定位 | 工厂化方向 |
| --- | --- | --- |
| 感应炉 | 富集冶炼链已有电力熔炼炉，融合机已有多输入。候选定位是助熔冶炼或冶金回收，明确助熔剂与回收产物的用途，并检查与 Extras 合金加工的配方重叠。 | 适合独立物品输入与副产物槽 |
| 粉碎机 | MEK 已有粉碎机和富集仓。先通过已有粉碎机的增幅验证分级筛分、特定配方的选择性副产物，独立机器待差异成立。 | 先评估原生粉碎工厂适配 |
| 熔岩炉 | 回旋式气液转换机处理化学品与流体转换。候选定位是耗能熔融固体、产出指定流体，逐条核对岩浆及金属熔融的产出与成本。 | 适合每线输入槽及流体输出 |
| 流体转置机 | MEK 流体罐和侧面灌装已支持容器转移。候选定位是配方定义的灌注或提取，例如非普通容器的物品处理。双向配方需检查净物质和净能源。 | 单方向配方先并行，反向另验 |
| 有机灌注器 | MEK 粉碎生物材料和营养液化器覆盖部分链路。候选定位是液体营养介质与作物样本的生长式加工，考察种子催化和循环守恒。 | 适合每线作物与副产物，按需供给营养液 |
| 分馏机 | 回旋式气液转换机是化学品与流体转换，电解分离器面向化学品输出，热力蒸馏塔提供特定流体链。首机建议选择数据包定义的单流体输入、双流体分馏产物，体现独立的流体分离用途。 | 建议首个工厂闭环，每线独立输入与两个输出 |
| 锯木机 | MEK 精密锯木机及锯切工厂已有概率副产物。优先做木材回收、削切配方或锯切专精增幅。 | 优先复用原生锯切工厂 |
| 后续候选 | 例如工业热回收，先核对 MEK 热能力、散热和全链路守恒。 | 确认收益与并行边界后立项 |

## 技术风险与验证点

| 风险 | 验证点 |
| --- | --- |
| MEK 工厂注册受固定类型、菜单和注册表限制 | Phase 4 先做 3 线注册及安装器转换探针，检查升级前后方块实体、生产线、槽位、安全与侧配置 |
| 版本内部挂点与其他附属冲突 | Phase 3 按目标类、方法和调用点写适配记录，分别做纯 MEK 和 Extras 共存测试 |
| 能耗与容量换算溢出，或扩容拆卸造成数据丢失 | 用有界整数、明确舍入与越界策略，测试满仓拆卸、低能量供给、重新加载和自动化边界 |
| 概率产物、自动回流、催化剂返还被重试放大 | 服务端完成点只提交一次，测试输出堵塞、重载、断电、切换配方及双客户端操作 |
| Forge 1.20.1 和 NeoForge 1.21.1 的 API、数据与联动部件漂移 | 两条分支各自固定构件与存档格式迁移策略。分别验证无 Thermal、完整 Thermal 及部分模块组合 |
| 授权、视觉资源与第三方代码来源 | 发布前按文件记录来源和许可，按 [许可证清单](third-party-licenses.md) 核对 |
