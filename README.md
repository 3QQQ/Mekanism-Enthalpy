# Mekanism: Enthalpy · Forge 1.20.1

**1.1.0** 将 Mekanism 的并行加工和升级带到热力系列，同时让 MEK 设备使用热力组件扩容。原有机器仍使用各自的配方、界面和能量系统。

**For Minecraft 1.20.1 on Forge.** Upgrade 14 Thermal machine families into parallel factories, install Mekanism upgrades on Thermal machines and use Thermal components on supported Mekanism equipment. Install the same JAR on the client and server. Thermal Expansion and its dependencies enable the integration. JEI is optional.

## 安装

把 `mekenthalpy-forge-1.20.1-1.1.0.jar` 放进客户端和服务端的 `mods` 目录。升级时请先备份存档和配置，移出同一模组的旧版 JAR。此构件只适用于 Minecraft 1.20.1 Forge。

| 组件 | 用途 | 本版测试版本 |
| --- | --- | --- |
| Java、Minecraft、Forge | 运行环境 | Java 17、Minecraft 1.20.1、Forge 47.4.20 |
| Mekanism | 必装 | 10.4.16.80 |
| Thermal Expansion | 启用热力加工机、工厂及双向升级 | 11.0.1.29 |
| CoFH Core、Thermal Foundation | 随热力系列安装，并满足它们的前置要求 | 11.0.2.56、11.0.6.70 |
| JEI | 查询配方和向工厂投料，支持仅在客户端安装 | 15.20.0.116 |

没有安装 Thermal Expansion 时，本模组仍可随 MEK 启动。热力联动加工会停用，旧工厂保留取物入口。移除任何模组前请先转出它提供的物品和流体。

## 从红石炉到终极工厂

1. 按 Thermal 的配方制作并放置红石炉，准备 MEK 基础工厂安装器。
2. 手持安装器对机器使用，随后按顺序使用高级、精英和终极安装器。四档分别有 3、5、7、9 条产线。
3. 在原生侧栏设置进出面和自动传输。默认可从上方输入、下方输出。接入 FE 电源或放入可供电物品即可开始加工。
4. 蓝色页签打开 MEK 升级窗口，绿色页签管理热力原生增幅。先检查已有物品、增幅和控制设置是否能转入工厂。无法安全转换时，原机和安装器会保留。

14 个工厂系列包括红石熔炼、磨粉、锯木、感应、流体精炼、灌装、结晶、熔岩、离心分离、热解、冷冻、冲压、有机灌注和酿造。配方合成机沿用原机。15 台热力原生加工机支持速度升级，工厂还支持能量和消音升级，数量上限沿用 MEK 配置。

- **共用槽**按当前并行数和物品单组上限计算可堆叠材料的容量。可复用模具放一件即可。感应工厂每列保留三种输入和三排可取产物，额外缓存会补回同一列。
- **流体**在右侧竖罐进出，每个罐下方都有容器交互槽。能量与流体费用按实际加工批次结算。
- **JEI** 可从进度箭头打开配方。适用配方点击「+」投一批，按住 Shift 可按原料、模具、进液量和空闲产线投多批。纯流体配方请先接通进液。
## MEK 组件页

点击组件页右上角的问号，查看本机接受的部件。整体组件装在上排，通量线圈与能效增幅装在下排。MEK 自带的速度、能量、消音升级仍在原版升级窗口操作。

| 整体组件 | 储能及适用的储罐、箱柜容量 | 支持能效的加工机可用增幅槽 |
| --- | ---: | ---: |
| 硬化 | 2 倍 | 1 |
| 强化 | 3 倍 | 2 |
| 谐振 | 4 倍 | 3 |
| 原子 | 6 倍 | 4 |
| 反物质 | 8.5 倍 | 5 |

前三档使用热力原物品。用原子合金、钋粒和终极控制电路升级谐振组件，再用末影合金板、终极控制电路、原子合金及反物质粒升到第五档。两种新组件只装入 MEK 组件页。箱柜从非正面潜行右击装卸，储罐与箱柜只安装整体组件。

- 同一台设备可选一个线圈。稳态、普通、高通量线圈分别使储能再乘 6、4、2。能量立方的输出上限分别乘 2、4、6。线圈不会扩大工作罐。
- 支持的加工机每装一个热力能效增幅，每刻耗能乘 0.9，最多四件。四件合计保留 65.61% 的原能耗，结算精度为 0.0001 J。
- 空手点击取下增幅，再取整体组件。若取下部件会导致超量，请先用掉或转出多余存量。

## 存档与附属兼容

熔岩工厂用石头、圆石制取熔岩时会在能效折扣后计算最低费用。已经开工的批次保留原费用。可通过物品标签 `mekenthalpy:renewable_lava_inputs` 调整受保护的原料。

保留 56 个工厂注册 ID。旧版工厂若原本没有实际所有者，可由玩家在成功升档或拆下重放时取得所有权。已有真实所有者的公开机器由其他玩家升级后仍归原主。

Evolved Mekanism 和 Mekanism Extras 同装时，MEK 的终极能量立方、流体储罐、化学品储罐和箱柜可选择超频或绝对分支。MEK 风力发电机进入 Evolved 分支的第一步使用工作台。Evolved 的分级太阳能发电机可通过工作台或最大化工厂安装器升档，普通安装器沿用附属原有限制。

本版还覆盖 Mekanism Generators、More Machine、Mekanism Magic、Compact Mekanism Machines、Compact Mekanism Machines Plus、Better Fusion 以及 Thermal Dynamics 的部分设备或传输规则。各项联动随对应依赖启用，按所装版本的实际设备和配方生效。

## 构建与反馈

使用 JDK 17，在项目根目录运行 `gradlew.bat build`。正式构件在 `build/libs`。运行 `gradlew.bat releaseFiles` 会在 `build/release/1.1.0` 中生成游戏用 JAR、可构建的源码 ZIP 和 SHA-256 校验文件。首次构建需要下载依赖。

提交问题时请附上 Forge、MEK、热力与本模组版本，列出相关附属、机器档位和复现步骤。日志请去掉个人信息。

[更新说明](CHANGELOG.md) · [验证命令](docs/testing.md) · [许可与来源](docs/third-party.md) · [开发历史](docs/development-history.md)
