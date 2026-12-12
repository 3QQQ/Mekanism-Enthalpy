# Forge 1.20.1 整合包配置

数据包决定加载哪些自适应配方和每批费用，世界的 Forge 服务端配置决定一台 MEK 设备可以新装哪些热力部件。单人存档也有对应的服务端配置。

## 先试一个数据包

1. 复制 [adaptive-processing](examples/adaptive-processing) 到该存档的 `datapacks` 目录。若压缩成 ZIP，打开 ZIP 后第一层应能看到 `pack.mcmeta` 和 `data`。
2. 编辑包中的 `data/mekenthalpy/mekenthalpy/processing_rules.json`。示例优先选择热力材料，将粉碎转磨粉的费用改为 1,600 FE，把每条产线的加速上限设为每刻 64 次。
3. 在有权限的测试世界执行 `/reload`，查看日志中的 `MKE adaptive recipes added`。重载后通过原机、工厂或 JEI 核对所用配方。若客户端配方查看器仍缓存旧内容，重新进入世界。
4. 移走示例包并重新加载即可恢复默认值。修改前请备份存档，特别是有正在加工的产线时。更改原料、数量、液体或配方费用可能使旧批次不再匹配。

[完整默认规则](../src/main/resources/data/mekenthalpy/mekenthalpy/processing_rules.json) 由模组提供。每次加载都选取优先级最高的同路径文件。缺省字段使用内置默认值。写错字段、使用非布尔开关或越界整数时，日志会记录文件错误，当前服务器继续使用上一次有效设置。第一次加载就出错时先不生成自适应配方。

## 费用与配方来源

下表的 FE 是单批名义值。实际加工还会应用热力机器设置、能效和熔岩回路保护。MEK 原生锯切继续使用 MEK 的能耗配置。所有规则都可在 `rules` 下设置 `enabled`，除 `log_sawing` 外均可用整数 `energy` 将费用设为 1 到 100,000,000 FE。设置前应核对实际机器能否储存并支付费用。

| 规则 | 默认费用 | 适用条件 |
| --- | ---: | --- |
| `mekanism_crushing` | 1,280 FE | 将 MEK 标准固定粉碎配方补到磨粉机。保留数量和产物数据，跳过动态输入和工具 |
| `metal_blasting` | 1,920 FE | 同材料的粉、粗矿或矿石通过高炉产锭时，可补上感应加工，保留原产量和经验 |
| `blasting_to_milling` | 1,280 FE | 必须有同种金属的单粉到单锭配方。锭磨粉费用减半，粗矿有 25% 概率额外出一粉，矿石出两粉并有 20% 概率出碎石 |
| `reversible_packing` | 160 FE | 相同物品 4 或 9 份合成一件，且存在数量和物品完全相反的拆分配方。要求模具可用，排除不唯一的结果和有容器返还的材料 |
| `log_sawing` | MEK 原值 | 用原木无序合成木板时，缺失的锯切产量为工作台产量的 1.5 倍向下取整。每批给一份木屑，另有 25% 概率加一份 |
| `alloy_furnace` | 2,000 FE | 在材料标签齐备时，补充青铜、殷钢、琥珀金和康铜的适用锭粉组合 |
| `tconstruct_melting` | 3,200 FE | 读取匠魂不高于 1,000 度的简单金属熔融配方，排除动态产量、多产物、熔岩和超过 8,000 mB 的配方 |
| `tconstruct_casting` | 500 FE | 读取匠魂固定的锭和杆浇铸，保留实际液量，使用对应的热力可复用模具。排除一次性模具和交换槽位的配方 |

配方按设备原料、模具与流体分别查重。已有专属加工优先，MEK 粉碎优先于金属推导。一个标签中有成员已有专属配方时，其余成员仍可补全。冲压会检查两个方向以及已有模具配方，避免有损往返。不同整合包会生成不同数量。匠魂的部分标签在首次同步前才可解析，日志中的 `MKE completed deferred Tinkers outputs` 记录这一轮新增和未解析数量。

## 调整材料统一和上限

| 字段 | 默认值及用法 |
| --- | --- |
| `enabled` | 默认为 `true`。关闭后移除本轮自动配方，保留原模组配方 |
| `material_priority` | 默认依次选择 `mekanism`、`thermal`、`minecraft`。传入空数组会停止这一步替换 |
| `use_almost_unified` | 默认开启。若已安装 Almost Unified 且提供替代项，优先使用其映射。此开关只控制本模组读取映射的行为 |
| `excluded_sources` | 默认空数组，填入来源模组或完整配方 ID，例如 `["example", "other:crushing/rare_metal"]` |
| `excluded_items` | 默认空数组，按物品完整 ID 排除参与推导的材料 |
| `max_recipes` | 默认 4,096，允许 0 到 32,768。限制自动新增数量 |
| `max_operations_per_tick` | 默认 256，允许 1 到 4,096。限制焓能学新增的加速处理，不能提高原料或供电上限 |

材料规则只在实际拥有相同公共标签的普通材料之间选取替代品。带额外数据的产物和可逆压缩物保留原物品。Almost Unified 若把几个原料改写为相同标签，焓能学会对已适配的热力、MEK、Occultism 和 Evolved 配方缩小重叠的输入范围。若 Almost Unified 已合并两条配方，保留的配方及其经验值由该模组的去重规则决定。

## 限制组件安装

世界首次启动后会生成 `serverconfig/mekenthalpy-server.toml`。修改前关闭测试服。可用 [限制示例](examples/mekenthalpy-server.toml) 在新世界实验。这个示例对可安装部件的限制比默认配置更严格。

| `[components]` 中的字段 | 默认值 | 影响 |
| --- | ---: | --- |
| `enabled` | true | 是否接受新部件 |
| `allowNativeMekanism` | true | 是否将 MEK 本体和 Mekanism Generators 纳入可安装范围 |
| `allowSpecializations` | true | 关闭后只保留整体组件、通量线圈、速度及能效安装 |
| `maxSlots` | 5 | 0 到 5。实际增幅格还受组件等级和设备可用部件限制 |
| `maxSpeedAugments`、`maxEfficiencyAugments` | 4 | 每类 0 到 4 |
| `maxCapacityMultiplier` | 256 | 1 至 256。限制新组合的组件与增幅容量乘积，不计扩容附魔 |
| `minEnergyUsageMultiplier` | 0 | 0 至 1。限制热力能效增幅单独折算后的最低费用比例 |
| `excludedMachines`、`excludedParts` | [] | 分别指定方块和物品的完整注册名 |

这些限制只约束 MEK 设备的新安装。为了保护旧存档，已装部件继续生效并可取回。降为两格后，原有第五格仍可取物，取空后不再开放。热力设备的绿色页签和 MEK 自带升级的数量限制继续由各自模组管理。服务端通过 Forge 同步设置，安装和扣费均以服务端为准。

## 工厂专用增幅标签

- [mekenthalpy:recoverable_seeds](../src/main/resources/data/mekenthalpy/tags/items/recoverable_seeds.json) 决定有机灌注工厂可以保留的原料。默认包含 Forge 种子和四种原版种子。带 NBT 或耐久的物品不参与，避免保留带魔法数据的工具。添加新种子前请核算产量。
- [mekenthalpy:sortable_slag](../src/main/resources/data/mekenthalpy/tags/items/sortable_slag.json) 指定感应工厂可以分选的炉渣。只有概率在 0 到 100% 之间的非锁定副产物才会增加 25 个百分点，最高为 100%。
- 定量灌注只作用于泥土加水得到泥巴的配方，用水量乘 0.8 后向上取整，最低 150 mB，原用量更低时按原值结算。余热回收按产线、原料及配方分别判断，100 刻内有效。两者都在新批次开始时结算折扣。
