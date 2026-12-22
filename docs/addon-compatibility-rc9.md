# 0.2.0-rc.9 附属兼容与工业压力验收

## 本轮修复

- 扩展工厂等级不再导致 MEK 树脂槽能力注册和 JEI 分类访问空对象。针对已核对的 Extras、Evolved、Mek Energistics 锯切设备注册实际流体出口并配置专精白名单。Extras 的独立锯切缓存使用其实际存在的原生 sawing 调用。新增 Evolved、Extras 真加工和 ME 锯切端口测试。
- 大批量弹出区分焓能学物品管的当刻速率耗尽与接收端真实堵塞。当刻额度耗尽下一刻即可继续传输，真正满仓仍遵循原来的堵塞退避。
- 自动执行类设备复用 MEK 组合输入输出角色。奥术附魔机、材料转换机和流体合成机加入封包核心的实体机器识别范围。奥术附魔机执行了实际封包投料、经验消耗、成品提取和费用核对。后两台使用同一套端口，尚未单独测真实封包订单。

## 实测压力

以 Evolved 1.3.0-fix3、BigStacks 1.1.0、Sophisticated Storage 1.6.24.2256 和 Sophisticated Core 1.5.44.2506 启动隔离服务端。16 台真实多元级熔炼工厂，每台 17 条并行线，原生速度/能量升级、焓能学抗物质组件、四个速度增幅和批量弹出增幅全部安装。分别使用直连、4 节 MEK 物流管和 4 节焓能学物品管向升级后的精妙下界合金箱输送。四台接收箱起始堵塞，稍后解除。逐刻核对投入、工厂库存、MEK 在途和接收量，未完成批次与能量守恒。

| 指标 | 测量结果 |
| --- | ---: |
| 工厂 | 16 |
| 生产线 | 272 |
| 铁锭 | 289,952 |
| 实扣 J | 4,245,187,232 |
| 满载采样刻数 | 280 |
| 平均 MSPT | 11.6954 |
| P95 MSPT | 14.8395 |
| 记录峰值 MSPT | 24.0528 |

数据读取 Minecraft 服务端完成刻耗时历史，含 GameTest 核对开销。测试在本地隔离服务器无真人客户端的条件下执行，不能外推到任意整合包、硬件或无限规模。另有 16 套锅炉/汽轮机和 64 节 MEK 加压管同时运行，消耗 32 个煤、6,400 mB 水，生成并结算 6,400 mB 蒸汽，获得 204,800 J。

复现命令为 gradlew.bat -PmachineChecks=stress runPhase2GameTestServer。兼容测试按各组分开启动以避免互斥附属混装。

## 已验证的兼容组

| 测试组 | 通过项 | 日志 |
| --- | ---: | --- |
| MEK 发电与高阶工厂（Extras、Evolved、MoreMachine、Better Fusion 和紧凑式机组等） | 43 | compat9-extended.log |
| 扩展农业与沉浸工程农业 | 7 | compat9-organicplus.log |
| ME 工厂与单机 | 17 | verify9-mefactories.log |
| AE2 高容量磁盘附属 | 13 | compat9-ae2addons.log |
| Magic、Custom Machines、精妙存储 | 8 | verify9-magic.log |
| Empowered | 28 | compat9-empowered.log |
| Tweaks | 8 | speed9-tweaks.log |
| Unleashed | 8 | speed9-unleashed.log |
| Stack Processor | 8 | speed9-stackprocessor.log |
| 精妙背包 | 5 | compat8-backpacks.log |
| 神化扩容与 AE2 附属 | 5 | compat8-apothic.log |
| 沉浸矿脉 | 7 | compat8-immersive.log |
| 自定义矿脉规则 | 26 | compat8-custom.log |
| ATM/Almost Unified、Forgebound 和金属加工重载 | 1 | compat8-reload.log |
| 满载压力与高阶物流回归 | 5 | accept9-stress.log |
| AE2/封包供应器 | 13 | accept9-packaged.log |
| 新增工业功能综合回归 | 52 | accept9-legacyexpansion.log |
| 基础回归 | 443 | accept9-base.log |

合计 697 项次，含各独立配置重复覆盖的基础用例。材料重载组在 rc.8 基线上完成，后续修改集中于锯切、弹出和自动化组合端口，其余组使用 rc.9 的相应开发状态。最终 JAR 已通过压力、封包、52 项新增工业综合回归及 443 项基础回归。客户端实际加载 Extras 和 Evolved 后打开树脂漏斗 JEI 分类并正确退出，记录有 Evolved 自身缺少模型的上游警告。


## Overclock Upgrades 独立服

Gradle 开发运行中，Overclock Upgrades 1.0.2 初始化缺少 Flux Networks Ultimate Addon 的运行时类。使用 NeoForge 21.1.267 正式发布服务端和同一份 rc.9 JAR 复验，Flux Networks 8.0.0、Flux Networks Ultimate Addon 1.0.22、Parallel API 1.0.3 同装，31 个加工批次全部结算，每批实扣 11,713 J。服务端正常保存停止。此用例不计入上述 GameTest 项次。

## 仍待验收

全部测试均在记录的固定版本组合下执行。真实整合包长期运行、大型工业涡轮规模化平衡、真人多人联机，以及流体合成机和材料转换机的独立封包订单仍待相应环境验收。覆盖板与外观阶段按既定顺序推进。
