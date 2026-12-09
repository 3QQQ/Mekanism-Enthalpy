# 1.21.1 工程炸药、手雷与爆炸矿车

工程组参考 Thermal Foundation `11.0.6.70` 内嵌的 Thermal Core `11.0.6.24`，以及 Thermal Locomotion `11.0.1.19` 的登记。MKE 使用本游戏版本的引线、原生发射器和矿车轨道逻辑，并独立实现效果、配方与纹理。 [热力基础发行包](https://modrinth.com/mod/thermal-foundation/version/44ilyZbi) · [矿车登记](https://github.com/CoFH/ThermalLocomotion/blob/1.20.1/src/main/java/cofh/thermal/locomotion/init/registries/TLocEntities.java)

| 类型 | 效果 |
| --- | --- |
| 扰动 | 创建短时末影场，让非末影生物在可用附近地形中传送，并暂时扰乱末影生物自身的传送 |
| 辉光 | 设置临时光点，伤害并点燃附近的不死生物 |
| 红石脉冲 | 对标签中的红石接收设备临时供电；原版灯和部分 MEK 设备位于默认标签 |
| 黏液 | 给附近生物击退和暂时的落地弹跳能力 |
| 烈焰 | 在可点燃的表面生成火焰，点燃范围内的生物 |
| 霜冻 | 将水源暂时变为霜冰，对附近生物施加缓慢 |
| 雷鸣 | 在有效位置生成原生闪电，附近生物受衰弱效果 |
| 地质 | 使用原生爆炸和掉落结算处理可开采的石土，保留容器等方块实体 |
| 植生 | 对范围内的作物与草方块尝试一次原生骨粉生长 |
| 核能 | 原生爆炸与 Mekanism 辐射。辐射服从 Mekanism 的对应开关 |
| 普通手雷 | 投掷并在碰撞时执行原生爆炸 |

十种效果装药均有方块和矿车。十一种手雷含普通手雷。发行构件保留了核能手雷注册，MKE 另补了生存合成。辉光和红石场使用原生区块计划刻，在约十秒后清理临时节点。可通过数据包修改 `mekenthalpy:excavatable` 和 `mekenthalpy:redstone_pulse_targets`。

## 铺设与引爆

方块使用原生打火、红石和连锁引爆入口。爆炸矿车可以由发射器装上轨道，通电激活轨启动原生矿车引线。遥控器右键标记方块，再次点击会移除该标记。最多保留十六个标记，潜行右键点燃当前维度已加载、距离九十六格以内且有权限操作的方块。引线和标记随实体或物品存档。

## 验收

Gradle 构建和 121 项 GameTest 通过。本轮新增八项，覆盖 32 条合成配方、遥控标记读回、辉光与红石节点超时清理、发射器放车与激活轨点燃、矿车引线读回、手雷实际投掷及各主要效果。地质装药保留了箱子和黑曜石，植生手雷通过原生骨粉接口推进作物生长。

使用本地 `0.1.0-alpha.38` JAR 在独立服验证霜冻矿车。保存前引线为 280 刻，重启后读回到正在倒计时的 265 刻。随后缩短剩余时间，确认矿车消失且水变成霜冰。客户端连接该测试服，核对了黏液矿车、辉光装药及植生手雷的同步和渲染。

本地记录位于 `run/explosives-qa/gametest-verified.log`、`run/explosives-qa/server-before-restart.log`、`run/explosives-qa/server/logs/latest.log` 和 `run/explosives-qa/client.log`。
