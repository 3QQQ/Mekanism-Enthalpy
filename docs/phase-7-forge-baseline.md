# Phase 7 Forge 联动基线

1.21.1 的 NeoForge 主线保留原创机器。Team CoFH 的官方发布渠道当前将 Thermal Expansion 的工业机器版列在 Minecraft 1.20.1。Forge 联动在独立的 `forge/1.20.1` 工作树开发。 [Team CoFH 发布渠道](https://teamcofh.com/downloads/) · [Thermal Expansion 官方文件](https://www.curseforge.com/minecraft/mc-mods/thermal-expansion/files/all)

| 依赖 | 固定测试构件 |
| --- | --- |
| Minecraft 与 Java | Minecraft 1.20.1，Java 17 |
| Forge | 47.4.20 |
| Mekanism | 10.4.16.80 |
| CoFH Core | 11.0.2.56 |
| Thermal Foundation 与其中的 Thermal Core | 11.0.6.70 与 11.0.6.24 |
| Thermal Expansion | 11.0.1.29 |
| Thermal Dynamics | 11.0.1.23，管网验收用 | 

完整依赖组合可启动独立服务端。Thermal Foundation 的发布 JAR 已内嵌 Thermal Core，测试目录只放置一份 Foundation JAR。 [Thermal Foundation 发布文件](https://www.curseforge.com/minecraft/mc-mods/thermal-foundation/files/5443583) · [Thermal Dynamics 官方文件](https://www.curseforge.com/minecraft/mc-mods/thermal-dynamics/files/5372747)

`forge-dev.1` 已通过 Gradle 构建。使用同一份构件验证了仅 Mekanism、Mekanism 加 CoFH Core 和 Foundation、以及包含 Expansion 和 Dynamics 的完整组合。三套独立服务端均启动至就绪并正常保存退出。完整组合成功找到三个联动注册项，并实际放置两台机器读取了方块实体。该轮验证覆盖启动和注册表，跨模组装卸与加工验收仍待实施。

## 首个联动闭环

- Thermal 一侧从红石炉 `thermal:machine_furnace` 开始。发行构件的 `MachineBlockEntity` 负责消耗能源推进 `process` 和 `processMax`。速度升级接入时要按工作量语义核对能量与输出，保留 Thermal 原有整体组件和原生增幅。
- MEK 一侧从电力熔炼炉 `mekanism:energized_smelter` 与 Thermal 硬化整体组件 `thermal:upgrade_augment_1` 开始。官方整体组件的注册项存在于 Foundation 内嵌的 Thermal Core。先验证安装门槛、能耗和装卸，随后才接入其他物品以及工厂。
- Forge 以精确的官方物品和方块 ID 限定适配范围，使用 Forge 方块实体能力存储联动槽位。

## 单机联动验收

两台炉子均已通过实际客户端装入、取回、重新装入和独立服务端同步，并从实际区块文件读回。原料为原版铁矿原料，每批均产出 1 块铁锭。

| 机器 | 装配和扣费结果 |
| --- | --- |
| Thermal 红石炉 | 装 8 个 MEK 速度升级后，从投料到出料的对照计时为 107 和 17 tick。两组均扣 2,000 FE |
| MEK 电力熔炼炉 | 热力硬化整体组件 2 倍储能，稳态通量线圈另乘 6。默认从 20,000 J 扩至 240,000 J，仍按原生的 200 tick 和 10,000 J 完成一批 |

红石炉在每次加速推进时支付对应的 FE，单 tick 支付不超过剩余工作量和实际储能。电力熔炼炉在拆件前核对降容后的储能，并保留 MEK 原生的加工、能量接口和升级逻辑。

最终 JAR 已实测在安装和缺少 Thermal Expansion 的独立服务端启动。带 Thermal 的服务端重启后读回客户端此前安装的部件，并再次实际加工。各投入一份粗铁，红石炉由 10,000 FE 降至 8,000 FE，电力熔炼炉由 10,000 J 降至 0 J，两台各产出一块铁锭。

## MEK 熔炼工厂验收

`0.1.0-forge-dev.3` 通过全部三项 Forge GameTest。使用四档 MEK 原生等级安装器逐级转换，现有原料、11 tick 已付进度、超过原生容量的储能及两个联动部件均在第一线承接。每次新开生产线从空状态开始。终极工厂区块读回后，九线共产出 9 块铁锭，扣除剩余的 89,450 J。

## Thermal 基础红石熔炼工厂

`0.1.0-forge-dev.4` 用 MEK 基础等级安装器将 Thermal 红石炉升级为三线工厂。普通右键打开三线菜单，双手空着潜行右键可装卸 1–8 个 MEK 速度升级。三条线共用 200,000 FE 储能和速度升级，每条线独立保存原料、成品和已付 FE。前面与底面接出料，其他侧面接进料，各面支持输入 FE。

加工直接查询 Thermal 的红石炉配方管理器，包括其转换的原版熔炼配方。首版支持单物品输入、固定单物品产出的配方。每线确认出料空间后才扣费，保留断电或堵塞时的已付工作。配方内容或投入类型变化时清除该线旧进度。

单机转换保留朝向、原料、成品、储能、经验、所有者权限、MEK 速度升级及和当前配方一致的已付进度。存在 Thermal 原生增幅、充电物品、自定义侧面、过滤器、自动传输、非默认红石设置或不适用的在途批次时，安装器会保留原机并提示。正常拆下工厂时，机器状态保存在唯一一个掉落方块中。

六项 Forge GameTest 通过。粗铁、鳕鱼、粗金三批合计消耗 5,000 FE。铁线堵塞时，鳕鱼和粗金正常完成，铁线没有被扣费。单机在已付 200 FE 时升级，实际区块读回后只再扣 1,800 FE 完成原批次。另验证所有权限制、普通掉落与重新放置。

最终 JAR 在安装和缺少 Thermal 的独立服务端均启动成功。实际客户端使用基础安装器转换红石炉，原料显示在工厂第一线。塞满铁线输出时，其余两线完成，界面显示剩余 2,000 FE。清空后，三槽分别有铁锭、熟鳕鱼和金锭，已用完总计 5,000 FE。

## Thermal 高档工厂

`0.1.0-forge-dev.5` 补齐高级、精英和终极工厂。基础工厂 ID 和原有存档格式保留。持对应 MEK 等级安装器逐档右键转换，旧线原位继承原料、成品、已付 FE 和配方，各新线留空。整机保留已存 FE、MEK 速度升级、经验、朝向、所有者与权限。

| 工厂 | 生产线 | 共享储能 |
| --- | --- | --- |
| 基础 | 3 | 200,000 FE |
| 高级 | 5 | 300,000 FE |
| 精英 | 7 | 400,000 FE |
| 终极 | 9 | 500,000 FE |

八项 Forge GameTest 通过。逐级迁移在每一档开通后为新线投料，逐线比对既有成品和在途进度。九线区块读回后只扣剩余 FE。满载独立测试同时堵住两条线，分别验证开工前堵塞和在途堵塞。七条未阻塞的线先完成，解堵后九批合计扣除 15,000 FE。

最终独立服务端加载了 `forge-dev.4` 留下的测试存档，客户端实际耗用三个 MEK 等级安装器。旧三线成品和四个速度升级保留，终极工厂菜单显示九条线。九批实测中，第九线堵塞时其余八线完成，解堵后用完剩余的 2,000 FE。未安装 Thermal 的独立服务端也已成功启动并放置终极工厂，读取到 18 个物品槽。

## Thermal Dynamics 管网验收

Forge 独立服务端安装固定版 Dynamics `11.0.1.23`，使用四组隔离管网。每组实际经过两段 Thermal 管道。能源由发送侧的输出配置推动，流体由发送端的 Thermal 伺服器抽取。四条通路使用原生 Forge 能源与流体能力。

| 发送端 | Thermal 管网 | 接收端 | 实测到账 |
| --- | --- | --- | --- |
| Thermal 能源单元 | 能源导管 | MEK 基础能量立方 | 6,000 FE，立方记录为 15,000 J |
| MEK 基础能量立方 | 能源导管 | Thermal 能源单元 | 8,400 FE，立方扣除 21,000 J |
| Thermal 流体单元 | 流体导管与伺服器 | MEK 基础流体储罐 | 2,500 mB 水 |
| MEK 基础流体储罐 | 流体导管与伺服器 | Thermal 流体单元 | 3,200 mB 岩浆，向同一连通管网复测追加 1,000 mB |

首次将预先吸入岩浆的断开网段合并时，接收端没有取得原批流体。上述岩浆数据来自管网接好后的两次独立注入。后续带液合网复验见下节。

在 `forge-dev.6` 重启并读回上述连通管网后，复测又分别传输 1,000 FE、1,000 FE、500 mB 水和 750 mB 岩浆。接收端余额分别为 17,500 J、9,400 FE、3,000 mB 水和 4,950 mB 岩浆。

## 材料标签与配方去重

`forge-dev.6` 沿用双方的 `forge:` 材料标签，可混用两边的锡、铅、青铜等材料。去重覆盖 30 个 MEK 配方 ID，其中 22 个为熔炉或高炉配方，8 个为拆分配方。覆盖范围包括锡和铅的矿石、粗矿和粉末，青铜及铁、铜、金、下界合金的对应矿粉，以及锡、铅和青铜的部分储存块和锭拆分。

Thermal 显式指定这些物品的原有配方保留。MEK 通用同类配方使用 `forge:difference` 排除已由 Thermal 显式处理的物品，原 MEK 输入继续得到 MEK 的原产物、经验和时长。排除列表位于 `data/mekenthalpy/tags/items/thermal_recipe_inputs/`，使用可缺失的 Thermal 注册项。整合包能通过数据包调整这些标签或覆盖配方。

两边原来用中心材料决定产物的九宫格合成继续允许外围混用。实机 GameTest 验证 MEK 电力熔炼炉处理 Thermal 粗铅，产出 Thermal 铅锭。Thermal 工厂处理 MEK 粗锡，产出 MEK 锡锭。十一项 Forge GameTest 全部通过。

最终 JAR 在完整 Thermal、仅 Foundation 与其依赖、以及无 Thermal 三套独立服务端启动。前两套用原版熔炉分别加工 MEK 粗锡、Thermal 粗锡和 Thermal 铅粉，实测得到各自的锡锭和 Thermal 铅锭。无 Thermal 时，MEK 粗锡和金粉仍使用原 MEK 配方，产出 MEK 锡锭和原版金锭。完整环境执行 `/reload` 后，又用高炉验证 Thermal 深层铅矿和 MEK 粗铅各自产出本模组的铅锭。

## 带液网段合并复验

`forge-dev.6` 的两组独立复验都把 MEK 供液罐的 3,200 mB 岩浆全部抽入小网段，然后用一段管连接节点更多的空网段。合并前供液罐和接收罐均为空。将原生 Dynamics 管网能力写入磁盘后读取 `world/data/capabilities.dat`，确认每条小网段确实有 3,200 mB 岩浆。

合并后，两个原空网段分别成为主网。每个新主网的 NBT 仍写着 `Amount: 3200`，但 `FluidName` 都变成了 `minecraft:empty`。打开接收侧后仍无流体可抽取。Forge 把这类空流体栈的可用数量视为 0，原始数字无法恢复液体身份。

`forge-dev.7` 在 Dynamics 的合并路径中，仅调整空主网选取结果流体模板的方式。空主网沿用被并入网段的流体类型和标签，数量继续由 Dynamics 原公式相加。现有不同流体的隔离判断继续由 Dynamics 执行。复验固定使用 [Thermal Dynamics 1.20.1 的官方发布构件](https://modrinth.com/mod/thermal-dynamics/version/11.0.1)。

`gradlew.bat -Pphase7Checks=true -Pphase7DynamicsChecks=true runPhase7GameTestServer` 通过 14 项测试。新增用例验证空主网吸收 3,200 mB 带标签岩浆后完整交给接收罐，两条带有相同流体及标签的网段按 1,100 + 700 = 1,800 mB 合并，水和岩浆仍各留在自己的网段。

两组独立服务端对照均让节点更多的原空网段成为主网。合并前后的数据均读取自磁盘快照，两个端点在合并测量时保持为空。

| 测试版本 | 合并前两组管网的有效岩浆总量 | 合并后两组管网的有效岩浆总量 |
| --- | --- | --- |
| `forge-dev.6` | 6,400 mB | 0 mB，原数字留在空流体记录中 |
| `forge-dev.7` | 6,400 mB | 6,400 mB，每组主网保留 3,200 mB 岩浆 |

修复版服务端重启后，两组主网各读回 3,200 mB 岩浆。随后打开接收侧，两只 Thermal 流体单元各收到 3,200 mB，MEK 供液罐和主网均为空。发布 JAR 也在无 Thermal 的 Forge 独立服务端启动，未安装 Dynamics 的标准 11 项 GameTest 通过。

## 粉碎设备双向联动

`forge-dev.8` 复用原熔炼联动的部件槽。热力磨粉机 `thermal:machine_pulverizer` 继承已接入的 `MachineBlockEntity` 加工扣费入口，MEK 粉碎机 `mekanism:crusher` 和四档粉碎工厂走已有的储能和等级迁移接口。各自的原生配方、产物和概率副产物继续由各自机器处理。完整 Thermal 依赖存在时注册联动槽。

| 验收项 | 结果 |
| --- | --- |
| 热力磨粉机 | 原版圆石加工输出一份砂砾。原生配置 207 刻，装 8 枚原生 MEK 速度升级后 27 刻，两次均扣 4,000 FE。验证装卸、掉落数量和区块读回 |
| MEK 粉碎机 | 安装热力硬化整体组件和稳态通量线圈后容量从 20,000 J 变为 240,000 J，单批 200 刻并扣 10,000 J。验证取回前的容量保护和区块读回 |
| 四档 MEK 粉碎工厂 | 逐档继承两枚部件、第一线的圆石、11 刻已付工作和储能。读回后给九条线补 89,450 J，得到 9 份砂砾 |

含 Dynamics 的 17 项 Forge GameTest 全部通过。打包版分别在 Mekanism 单独依赖和完整 Thermal 同装的独立服启动。同装服保存并重启后读回磨粉机的 8 枚速度升级，以及粉碎机的硬化整体组件和稳态通量线圈。日志位于 Forge 项目的 `run/pulverizing-qa/`。

## 热力磨粉工厂

`forge-dev.9` 可以用 MEK 的四档等级安装器把热力磨粉机依次转成 3、5、7、9 线工厂。各列有独立原料、催化剂与四个产物槽，共用能源、升级和经验。配方、催化剂倍率和档位以目标版本的 Thermal Recipe Manager 与 MEK Factory Tier 为准。工厂在一批开始时锁定其产物与催化剂消耗抽样，遇到堵料保留样本和已付 FE。其他生产线继续结算。

首次转换带走原料、催化剂、已有产物、储能、在途扣费、经验、朝向、权限和联动速度升级。配置过的单机可在取出原生增幅、充电物品和恢复默认侧面、过滤、红石控制后转换。磨粉工厂延用熔炼工厂的安装器入口、槽位迁移与经验领取。新方块保留独立的方块与方块实体 ID，原红石熔炼工厂的旧进度格式仍可读回。

同一批圆石配上燧石，热力原生配方耗电 4,400 FE。单机先付 200 FE，四档升级及区块读回后只需再付 4,200 FE，逐项对账了原有产物、抽样和催化剂。九线同时投入圆石，五条带燧石，合计用 38,000 FE。堵住一列的四个产物槽时，其余八列照常完成，疏通后最后一列按保存的抽样结算。含 Dynamics 的 19 项 Forge GameTest 全过。日志位于 Forge 项目的 `run/thermal-pulverizing-factory-qa/`。

打包独立服用 132,000 FE 连续处理 30 块圆石，得到 30 份砂砾、3 份副产燧石和 5 份沙子，催化剂槽由 30 份燧石降至 23 份，电量归零。中文客户端打开并核对了基础和终极工厂的槽位同步。Mekanism 单独依赖环境也可启动并加载新方块。

## 锯木设备双向联动

`forge-dev.10` 支持热力锯木机安装 MEK 速度升级，MEK 精密锯木机及四档原生锯木工厂可装热力硬化整体组件与稳态通量线圈。热力锯木机经 MEK 安装器升为 3、5、7、9 线热力锯木工厂。每线使用热力官方锯木配方和各自的四个产物槽，锯末抽样随付款与进度一起保存。两边分别产出自己的锯末，使用对应的原生配方和能量计量。 [热力原生锯木机入口](https://github.com/CoFH/ThermalExpansion/blob/1.20.x/src/main/java/cofh/thermal/expansion/common/block/entity/machine/MachineSawmillBlockEntity.java) · [MEK 锯木工厂继承入口](https://github.com/mekanism/Mekanism/blob/v1.20.1-10.4.16.80/src/main/java/mekanism/common/tile/factory/TileEntitySawingFactory.java)

| 设备 | 实测结果 |
| --- | --- |
| 热力锯木机 | 橡木原木产出 6 块木板。装满 8 枚 MEK 速度升级后，从 57 刻缩到 12 刻，每批仍付 1,000 FE。验证部件装卸、掉落和读回 |
| 四档热力锯木工厂 | 单机先付 200 FE，升到终极并读回后只补 800 FE。原料、四个已有产物槽、储能、抽样、经验、权限和速度升级逐档保留。九条线共花 9,000 FE，产出 54 块橡木板。堵住一列后，其余八列可先完成 |
| MEK 精密锯木机与原生锯木工厂 | 两件热力部件将单机储能从 20,000 J 扩至 240,000 J，单批原生消耗为 10,000 J。四档 MEK 安装器保留木板、MEK 锯末、组件和已付进度，终极工厂读回后九条线共新增 54 块橡木板 |

测试覆盖红石、磨粉、锯木与 Dynamics 管网，共 24 项 Forge GameTest。日志位于 Forge 项目的 `run/thermal-sawing-factory-qa/`。

打包独立服在终极热力锯木工厂支付 200 FE 时保存。重启读回六块橡木板和一份热力锯末的已选样本，以及八枚速度升级。补入 800 FE 后结算一次，原有两块木板和三份锯末分别变成八块和四份，余电归零。仅装 Mekanism 的独立服通过启动和新方块读回。

中文客户端用隔离单人存档打开基础与终极工厂。分别核查 176 和 210 像素面板、四排独立产物槽、物品栏和已结算的木板、锯末显示。

## 感应工厂与原生加工机覆盖

`forge-dev.11` 将联动开放到 Thermal Expansion 的 15 台原生加工机，其中四类已有逐档工厂化。MEK 的九种原生加工单机和 36 种原生工厂可安装官方硬化整合组件与稳态通量线圈。灌注设备实测逐档保留热力部件、共享的碳、原料、储能和第一列进度，九次原加工合计消耗 90 单位碳。

感应工厂使用原版热力感应配方管理器的槽位用量、催化剂和概率产物。工厂保存每列三排原料的消费数量以及催化剂和产物抽样，既有单原料工厂的存档格式继续读回。原生单机在转换时锁定后续的工厂抽样；已付进度只转移未结算的工作。若源机已付完且在等出料，工厂可用原有付款完成该批。装有槽楔或原生增幅的设备可先在原机中取出再转换。 [热力感应炉入口](https://github.com/CoFH/ThermalExpansion/blob/1.20.x/src/main/java/cofh/thermal/expansion/common/block/entity/machine/MachineSmelterBlockEntity.java) · [原生配方管理器](https://github.com/CoFH/ThermalCore/blob/1.20.x/src/main/java/cofh/thermal/core/util/managers/machine/SmelterRecipeManager.java)

实测信素在单机已付 200 FE 后，转为基础感应工厂并逐档升到终极。读回只需补 11,800 FE，三种原料各扣原配方数量，原有两锭信素增至六锭。另用九列粗铁和各自的催化剂验收概率副产物，阻塞列保留原料、催化剂、已付 FE 和样本，其余八列正常出料。九批共计 32,800 FE。

隔离中文客户端验证基础和终极工厂，三排原料默认可见，右上角「剂」可切换每列的催化剂。终极面板宽 210、高 240 像素。打包服在仅 Mekanism、仅添加 Thermal Foundation 与核心依赖，以及完整 Thermal 的三个配置启动。完整配置的终极厂实测重启读回 200 FE 的已付批次并在补电后结算。记录位于 Forge 工程的 `run/induction-factory-qa/`。
