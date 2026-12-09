# 1.21.1 扩容附魔

扩容对应 CoFH 的 Holding。适用装备可在原版附魔台获得，也可用附魔书经铁砧合并。默认有四级，每级在现有容量上增加 50%，四级为原容量的三倍。设备原有的整体组件与增幅先计算，再乘附魔倍率，合计仍受服务端容量上限约束。 [CoFH 发行说明](https://github.com/CoFH/Version/blob/main/thermal/changelog.md) · [Holding 注册源码](https://github.com/CoFH/CoFHCore/blob/1.20.x/src/main/java/cofh/core/common/enchantment/HoldingEnchantment.java)

| 适用器具 | 增加的容量 |
| --- | --- |
| 电容土豆、通量电容、钻头、电锯、磁铁 | 储能 |
| 便携储液罐 | 储液 |
| 药剂注射器、箭袋 | 储能和药液 |
| 经验水晶 | 完整经验点及等量液态经验 |
| 能源矿车、储液矿车 | 车载储能或储液 |
| MEK、Extras 和 Evolved 各四档有限能量立方、流体罐和化学品罐 | 手持和放置后的储能、储液或化学品容量 |
| 上述三个模组各四档有限箱柜 | 手持和放置后的单品种储量，最高 2,147,483,647 件 |

容量降低时，已有物品、电量、流体、药剂和经验仍可取出，先降到新容量内再补给。移动货运矿车时，附魔随车载部件及货物一起从物品传到实体和拆车产物。附魔倍率、附魔等级及适用装备由 `data/mekenthalpy/enchantment/holding.json` 和 `mekenthalpy:enchantable/holding` 标签指定。

放置后的能量立方将整体组件与传输线圈计入容量，再计算扩容。能量立方物品的容量按原生档位和扩容计算，装在方块上的部件随物品搬运。MEK 安装器可带着附魔和存量逐级升档。工作台合成升档先迁移附魔再转移存量，目标容器装不下所有资源时暂缓合成。

独立储罐在物品栏内也使用已安装的储罐部件。默认强化整合组件、对应介质的扩容增幅和扩容 IV 合计提供 9 倍原容量，同时受服务端设置和介质数值上限约束。

## 验收

- `alpha.103` 构建和 333 项必需 GameTest 通过。原版附魔台能直接为电容获得扩容，铁砧能合并扩容 IV。带高通量线圈的硬化电容容量为 6,000,000 FE；液态经验水晶可存 30,000 点；注射器可存 48 瓶且取回原药效。货运矿车实际放置、实体读回和拆车后均保留扩容与完整的 200,000 mB 水。
- 中文客户端连接打包独立服，通过原版铁砧取回容量为 6,000,000 FE 的电容，通过砂轮取回已降至 32,000 mB 容量的便携罐。罐内仍有 90,000 mB 水，试模拟进料被拒但仍可抽出。独立服正常保存退出，原版玩家存档里核对到电容的扩容 IV、线圈及砂轮结果的液量。
- 记录见 `run/chemical-capacity-qa/gametest-alpha103-holding.log`、`client-alpha103-holding.log` 和 `server-alpha103-holding.log`。界面截图位于 `holding-client/screenshots/`。
- `alpha.105` 构建和 341 项必需 GameTest 通过。覆盖四档普通能量立方和储液罐的原版附魔台、铁砧、拆装、三级安装器、工作台升档、砂轮和超容量取出。测试读回 30 亿 J 的能量立方，并验证旧版额外电量字段能恢复到原数量。工作台在可用容量内完整转移资源，超容量的能量合成不会生成结果。
- 中文客户端连接隔离独立服时，原生界面显示 9,500,000／12,000,000 J 和 90,000／96,000 mB。用最终构建重启后，两台设备的扩容 IV、电量和岩浆量均从原区块存档读回。独立服正常保存退出。
- 固定储存记录见 `run/chemical-capacity-qa/gametest-alpha105-native-storage-verified.log`、`client-alpha105-native-holding.log` 和 `server-alpha105-native-storage-restart.log`。
