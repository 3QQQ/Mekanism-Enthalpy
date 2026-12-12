# Forge 1.20.1 构建与回归

在项目根目录使用 JDK 17。Windows 下运行以下 PowerShell 命令，Linux 下把 `.\gradlew.bat` 换成 `./gradlew`。首次构建需要访问 Gradle、Forge 和依赖仓库。

## 发布文件

```powershell
.\gradlew.bat build releaseFiles
```

从 `build/release/1.2.0/` 取游戏用 JAR、源码 ZIP 和 `SHA256SUMS.txt`。构建会检查正式包中的 Forge 映射、Mixin 类、版本号、许可文件、工厂注册资源及中英文名称。测试环境的 Gradle 任务使用单独的输出目录，发布时请使用不带测试属性的命令。

要检查源码可重建性，将 ZIP 解压到新目录，再从解压目录执行同一命令并比较两个游戏用 JAR 的 SHA-256。保持 JDK、Gradle Wrapper 和依赖版本一致。

## 自动化服务端测试

```powershell
.\gradlew.bat -Pphase7Profile=bare runPhase7GameTestServer
.\gradlew.bat -Pphase7Profile=foundation runPhase7GameTestServer
.\gradlew.bat -Pphase7Profile=thermal runPhase7GameTestServer
.\gradlew.bat -Pphase7Profile=addons runPhase7GameTestServer
.\gradlew.bat -Pphase7Profile=magic runPhase7GameTestServer
```

| 参数值 | 装载内容 |
| --- | --- |
| `bare` | Mekanism 和本模组 |
| `foundation` | 加入 CoFH Core、Thermal Core、Thermal Foundation |
| `thermal` | 再加入 Thermal Expansion、Thermal Dynamics、Mekanism Generators |
| `addons` | 再加入 Evolved、Extras、More Machine、Compact、Compact Plus、Better Fusion、Magic 及相应前置 |
| `magic` | 再加入 Occultism 与相关依赖，启用对应的 Magic 设备 |

各组合在 `run/phase7-qa/<组合>/` 下使用独立的测试世界。查看日志中的 `MKE_FORGE_PROFILE_OK` 与各专项标记，核对实际装载的设备。没有安装的附属会跳过对应检查。请勿用个人存档覆盖测试目录。

## 客户端自动点击

需要支持图形渲染的本地环境。命令会打开 Minecraft，首次缺少测试世界时先运行对应的 GameTest。检查只使用自动复制的测试世界，完成后退出。

| 测试 | 命令 | 完成标记 |
| --- | --- | --- |
| 热力原机和工厂抽测 4 台 | `.\gradlew.bat -Pphase7Profile=thermal runPhase7ClientCheck` | `MKE_CLIENT_PROFILE_OK devices=4` |
| 热力原机 15 台和工厂 56 台 | `.\gradlew.bat -Pphase7Profile=thermal -Pphase7AllWindows=true runPhase7ClientCheck` | `MKE_CLIENT_PROFILE_OK devices=71` |
| MEK 侧 94 个组件页和 48 件储存物品提示 | `.\gradlew.bat -Pphase7Profile=magic runPhase7ClientCheck` | `MKE_COMPONENT_PROFILE_OK` 与 `MKE_STORAGE_TOOLTIPS_OK` |
| 玩家生存升级及自动化 | `.\gradlew.bat -Pphase7Profile=magic -Pphase7Survival=true runPhase7ClientCheck` | `MKE_SURVIVAL_OK` |

生存场景预置工作台、基础原料、合金、电路、煤、铁镐、一个粗铁块和接收箱。玩家以生存模式采集粗铁块，从箱中取材料，通过工作台完成 19 次合成，放置 MEK 热力发电机、漏斗和红石炉，依次消耗四档安装器。检查所有者、9 个粗铁的产物、实际 FE 以及机器和漏斗是否残留物品。场景不覆盖从开荒到制取所有合金和电路的上游科技链。

## 持续满载

```powershell
.\gradlew.bat -Pphase7Profile=magic -Pphase7SoakTicks=72000 runPhase7GameTestServer
```

启用此参数时只运行满载场景，世界位于对应组合下的 `soak` 子目录。允许 100 到 144000 刻，可先用 300 刻短测。测试摆放 24 台九线终极工厂，红石熔炼、感应和冷冻各 8 台。全部安装上限数量的速度升级，每类有 4 台再装满能量升级。

通过 Forge 接口供料、注水、供电和取出物品，每四刻核对每条产线的消耗与产物。累计供电减去机器存电，必须等于已完成批次费用加上在途已付费用。另核对冷冻模具、罐内余量和各线进度。日志中的 `MKE_SOAK_BALANCE` 记录累计值，`MKE_SOAK_OK` 记录完成刻数与实际采样间隔。GameTest 可以加速运行，72000 个游戏刻对应正常 20 TPS 下的一小时，实际耗时以运行环境为准。

## 发版前实机复核

开发环境使用可读名称，游戏用 JAR 使用 Forge 运行时名称。两者都应测试。将正式 JAR 放到独立的 Forge 47.4.20 实例，装上对应前置，并用同一个 JAR 连接本地专服。

- 只装 MEK 时打开电力熔炼炉，并从备份工厂回收物品。加入 Foundation、JEI 后重复检查。
- 加入 Thermal Expansion 和 JEI，检查冲压模具、冷冻模具、三种感应原料、装瓶余量。缺料或槽楔阻挡时不能扣除背包物品。服务端不装 JEI 时再检查一次配方投料。
- 两名玩家同时打开同一台热力机器，交叉卸下 1 个与剩余 7 个速度升级。确认两个背包共收到 8 个且机器不再持有升级。
- 使用旧存档副本，记录升档前的进度、存电、输入、额外产物、罐存量、待装和退件。执行升级、重载和重启后逐项核对。

## 五档组件和实际扣费

在完整热力测试环境下，`MekTieredPartsGameTest` 逐档检查组件、线圈互斥与能量立方内部吞吐，并把四个能效增幅和线圈写入区块后读回。混装原版能量、速度升级后，最后一刻差 0.0001 J 必须暂停，补足后只完成一次。额外检查反物质整体组件下的五格增幅随 MEK 安装器连升四档，终极熔炼工厂的九条生产线只扣剩余费用。

组件页客户端检查在电力熔炼炉和终极熔炼工厂上实际点选第五格与第三格。再验证原有设备的硬化组件、稳态通量线圈与 48 件储存物品提示。加载新版本前请同步更新客户端和服务端。

## 高速、过滤和发电

- `MekHighSpeedGameTest` 对照单机和九线的真实产出、能源差值、余料和堵塞，并检查换组件后重读区块。核对 `MKE_MEASURED_SPEED`、`MKE_MEASURED_FACTORY`、`MKE_THERMAL_SUBTICK`。短熔炉配方只在测试夹具中加载。
- `MekAutomationGameTest` 和 `FactoryStockPanelsGameTest` 检查原生过滤菜单、模拟与实际输入、设备升档、拆卸、箱柜和自动弹出。组件客户端检查还需看到 `MKE_NATIVE_FILTER_MENUS_OK`。
- `MekGenerationGameTest` 对照氢气和乙烯的能量与燃料消耗，检查生物发电机满载停扣、接收端输出、热量上限，以及相同位置的风光发电能力。测试服短暂设置昼夜并在同一回调内恢复。
