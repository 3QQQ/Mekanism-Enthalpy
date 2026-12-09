# Phase 8 整合包配置

以下配置入口从 Minecraft 1.21.1 NeoForge 的 `0.1.0-alpha.13` 起可用。

## 服务端配置

目标版 NeoForge 默认在实例的 `config/mekenthalpy-server.toml` 中生成配置。要单独为一个存档配置，可在启动前把同名文件放到该存档的 `serverconfig/`，该文件会优先生效。整合包可在实例的 `defaultconfigs/` 提供起始文件，供加载器初始化缺少的配置。开启 NeoForge 文件监听时，保存当前生效路径上的有效 TOML 会在运行中更新限制。

| `[upgrades]` 配置 | 默认值 | 效果 |
| --- | ---: | --- |
| `enabled` | `true` | 控制整体组件和增幅的安装与生效 |
| `allowNativeMekanism` | `true` | 控制注册在 `mekanism` 下的原生机器和工厂能否安装并应用 MKE 部件 |
| `allowSpecializations` | `true` | 控制种源回收、定量灌注、炉渣分选和余热回收等专精增幅 |
| `maxSlots` | `8` | 通用增幅槽上限，实际槽数取服务端和组件规则的较小值。设为 `0` 时也停用弹出专用槽 |
| `maxCapacityMultiplier` | `16.0` | 限制 MKE 整体组件的储能倍率，最小为 `1.0` |
| `minEnergyUsageMultiplier` | `0.0` | 限制通用能效增幅叠加后的耗电倍率，`0.0` 沿用数据包计算结果 |

批量弹出组件使用第九格，通用增幅名额单独计算。专用槽遵循 `allowSpecializations`、适用机器与前置组件规则，要求组件至少解锁一个通用槽。停用的部件留在原槽，可从增幅菜单取回。储能超过新容量时停止额外充入，已经储存的能源仍可用于加工。岩石熔融炉已支付首笔费用的批次会继续使用其锁定费率，新增批次读取当前配置。

整体组件和增幅可用 `machine_types` 指定方块实体类型、用 `machine_tags` 指定方块标签，或用 `machine_kinds` 选择按实际机器类型识别的附属组。三项同时配置时匹配任一项即可。高档组件若省略这三项，就继承父组件的目标。标签或附属组匹配后，还会检查机器实际具备的容量、出料或工厂能力。

`custom_machine` 包含通过 Mekanism: Custom Machines 注册的八种单机。`timed_custom_machine` 只包含有加工进度的七种，用于加工放大器。`magic_machine` 和 `magic_factory` 分别面向 Mekanism Magic 适配的机器及工厂。附属单机、物品工厂和化学类高级工厂仍可用方块标签 `mekenthalpy:addon_processing_machines`、`mekenthalpy:addon_processing_factories` 和 `mekenthalpy:addon_advanced_factories` 定制。

独立流体罐和化学品罐分别使用 `mekenthalpy:fluid_storage_tanks`、`mekenthalpy:chemical_storage_tanks`。整合组件的 `device_tank_multiplier` 乘以已生效增幅的 `fluid_capacity_multiplier` 或 `chemical_capacity_multiplier`，然后计算扩容附魔和服务端容量上限。服务器重载规则后，管道和物品能力按新容量接受输入，已有存量可继续排出。

箱柜使用方块标签 `mekenthalpy:storage_bins`。整合组件 JSON 的 `item_storage_multiplier` 决定箱柜容量倍率，省略时为 1。五档默认值依次为 1.5、2、3、4、6，扩容附魔在组件之后计算。批量弹出组件的 `requests_per_cycle` 包含箱柜的第一笔原生弹出，默认每轮最多 8 笔。`blocked_ticks` 指出口堵塞后的重试间隔，默认 12 刻。

发电机的 `mekenthalpy:mekanism_generators` 方块标签涵盖 MEK Generators、Evolved 和 MoreMachine 对应的原生供电设备。`mekenthalpy:mekanism_renewable_generators` 是其中适用激发场限制器的风力、太阳能和月能机组。太阳能热力发电机需要工作液与冷却剂，使用前一个标签。默认输出线圈的 `energy_export_multiplier` 为 2。

## 样例

运行 `gradlew.bat packAuthoringExample` 可在 `build/examples/` 生成 `mke-pack-balance.zip`。这是可直接放入存档 `datapacks` 的数据包，ZIP 根目录包含 `pack.mcmeta` 和 `data/`。在运行中的服务端放入文件后执行 `/reload`，用 `/datapack list enabled` 查看是否已启用。样例的服务端文件位于 [mekenthalpy-server.toml](../examples/pack-authoring/mekenthalpy-server.toml)。

- 示例数据包将能效增幅设为 `0.75`，适用范围为 MEK 电力熔炼炉、基础熔炼工厂和 MKE 助熔回收炉。覆盖该规则时，`machine_types` 是该增幅的完整适用列表。
- 示例 TOML 把通用能效倍率的下限设为 `0.9`。同时启用样例数据包和配置后，该增幅的实际耗电倍率为 `0.9`。储能上限为 `1.25` 倍，最多开放 1 个增幅槽，专精增幅停用。
- 示例数据包给助熔回收炉新增金铲回收。消耗金铲和一份沙子，支付 3,200 J 后得到 4 颗金粒。

金铲样例登记为 `mekenthalpy:induction_finishing/gold_shovel_example`。助熔回收炉按配方 ID 顺序查找可用配方。该 ID 让带沙的样例在通用金工具规则前匹配。没有沙时金铲仍可走通用回收。

## 可选 KubeJS 样例

装有 KubeJS 的整合包可以把示例数据包的 `data/` 内容放进实例的 `kubejs/data/`，保留内部的命名空间路径。把 [mke_reclaiming.js](../examples/pack-authoring/kubejs/server_scripts/mke_reclaiming.js) 放进 `kubejs/server_scripts/`，可通过 `ServerEvents.recipes` 加入一条金锄回收。金锄和一份沙子消耗 3,000 J，产出 5 颗金粒。脚本和 JSON 可使用 `/reload` 重载。[KubeJS 数据目录](https://kubejs.com/wiki/folder-structure/data) · [KubeJS 配方事件](https://kubejs.com/wiki/tutorials/recipes)

实际验证使用 KubeJS `2101.7.2-build.381` 和 Rhino `2101.2.8-build.91`。从 `kubejs/data/` 读入的能效规则实际生效，脚本配方在独立服务端完成加工。将测试实例中的脚本产量从 5 改为 6 后执行 `/reload`，新批次产出 6 颗金粒。发行 JAR 继续保留现有的 Mekanism 硬依赖。

`alpha.133` 把脚本配方登记为 `mekenthalpy:induction_finishing/gold_hoe_example`，确保金锄加沙先匹配样例。当前打包独立服复验第一次产出 5 颗金粒，修改脚本并执行 `/reload` 后产出 6 颗，两次均扣除 3,000 J。日志位于 `run/chemical-capacity-qa/server-alpha133-final-kubejs.log`。

## 本地发布检查

- `gradlew.bat build packAuthoringExample` 构建正式 JAR 和独立的样例包。JAR 清单保留原硬依赖及许可，测试用的世界、源码和运行配置留在开发环境。
- `gradlew.bat runPhase2GameTestServer` 验证默认行为和服务端约束。测试存档与玩家存档独立。
- 保留最终构件的 SHA-256 与验收记录，方便核对整合包中安装的版本。

| 实测环境 | 结果 |
| --- | --- |
| NeoForge、Mekanism 与 MKE | 34 项 GameTest 通过。独立服务端从样例数据包加工金铲，产出 4 颗金粒 |
| 上述配置加 Mekanism Extras `1.4.1` 和同版 Generators | 34 项 GameTest 通过 |
| 独立服务端热重载 | 同一原铁熔炼配方，样例 `0.75` 按每 tick 向上取整总耗电 7,600 J。写入 `0.9` 下限后，下一批耗电 9,000 J |
| 独立服务端重启并启用单存档覆盖 | 确认加载 `world/serverconfig/mekenthalpy-server.toml`。停用 MEK 原生机器的 MKE 效果后，熔炼耗电为 10,000 J，已安装部件仍在 |
| 装有 KubeJS 和 Rhino 的独立服务端 | `kubejs/data/` 与自定义配方脚本均通过实际加工，脚本重载后产量同步变化 |

| 构件 | SHA-256 |
| --- | --- |
| `mekenthalpy-0.1.0-alpha.13.jar` | `dac8ee7369e314a8415bf2c9addefa6542d00dc052166ca2a27028961e43d986` |
| `mke-pack-balance.zip` | `80c673a871ee2b7e408b2773b59557a3167279a60fef6f537aea4bb489543005` |

## 0.1.0-alpha.14 增幅管理

双手空着潜行右键打开机器的增幅页。空槽会标明是否解锁，已安装的增幅会标明是否生效。倍率使用服务端当前规则，拿起部件点击对应槽位可安装，空手点击已装部件可取回。装入不适用的物品时，面板显示服务端给出的具体原因。

使用 NeoForge `21.1.267` 和 Mekanism `10.7.19` 的独立服务端测试了电力熔炼炉的中文界面和终极助熔回收工厂的英文界面。两台机器都用界面点击完成装卸，确认增幅使每刻能耗降至 80%，整体组件使储能上限升至 150%。错误物品留在鼠标上。运行中停用 MEK 原生机器的 MKE 增幅后，打开的界面切换到仅取回状态，两个部件均能取出。

测试使用 GUI 比例 3，英文界面同时覆盖 240 像素的逻辑窗口高度。本地截图在 `run/phase8-augment-ui/client-zh/screenshots/` 和 `run/phase8-augment-ui/client-en/screenshots/`。IDEA 和 Gradle 构建成功，34 项 GameTest 通过。

`mekenthalpy-0.1.0-alpha.14.jar` 的 SHA-256 为 `8ac031d1176f75a13ca4b8aa26d09007196e612a5ca183e34bbe43fec5e749b9`。

## 0.1.0-alpha.15 工厂加工界面

各生产线按列显示，进料槽在上，产出槽在下，中央使用 Mekanism 的向下进度箭头。流体工厂把各用途的仪表集中在加工区底部。点击列号可以切换仪表读取的生产线，悬停仪表可查看该罐内的流体和数量。助熔回收工厂可悬停在箭头上查看该线的副产物概率。

中英文客户端各验收 13 台机器，覆盖五种单机、五种终极工厂和基础、高级、精英助熔回收工厂。终极流体转置工厂切换第 1 和第 9 线时，仪表分别指向对应的原生罐索引。手动取出第 9 线的泥巴并关掉再打开界面，第 1 线仍保留泥土，第 1 线进液罐和第 9 线出液罐分别保留 1,200 mB 和 350 mB。

本地验收截图在 `run/phase8-processing-ui/client-zh/screenshots/` 和 `run/phase8-processing-ui/client-en/screenshots/`，新版文件均以 `mek-` 开头。

`mekenthalpy-0.1.0-alpha.15.jar` 的 SHA-256 为 `b2f64c3069f3fc230140e0fd187448d2a984aba9d7eb5185fb1fd8ce09fead03`。
