# Phase 1 验收记录

2026 年 11 月 29 日，Windows 11、Zulu JDK 21.0.11、Minecraft 1.21.1、NeoForge 21.1.267、Mekanism 10.7.19。两个运行实例均在本项目的忽略目录内，仅加载 MKE 与 Mekanism 主模组作为用户模组。

| 验证项 | 结果 | 实际证据 |
| --- | --- | --- |
| Gradle | 通过 | Gradle Wrapper 9.2.1 执行 `gradlew.bat --console=plain --no-daemon clean build`，返回 0。Wrapper JAR 和 Gradle 发行 ZIP 的 SHA-256 以官方值核对或配置。 |
| 产物 | 通过 | 检查 JAR 的模组元数据、入口、许可和 Java 21 字节码。元数据声明 Minecraft 1.21.1、NeoForge 和双端必需的 Mekanism 10.7.19；JAR 内的文件只有 MKE 入口、元数据、许可和 manifest。产物哈希与独立服务端加载的副本相同。 |
| 客户端 | 通过开发启动 | `gradlew.bat runClient` 识别 MKE 和 Mekanism，完成 OpenGL、声音和材质图集初始化。窗口标题为 `Minecraft NeoForge* 1.21.1`，常规关闭后进程返回 0。 |
| 独立服务端 | 通过发行 JAR 启动 | 官方 NeoForge 安装器建立服务端，`mods/` 中放入 MKE 发行 JAR 和 Mekanism 主 JAR。日志出现 `Done`，TCP 回环连接成功，执行 `stop` 后维度保存且进程返回 0。开发侧的 `prepareServerRun` 也通过。 |
| 双端启动接线及缺少 Thermal | 通过 | 两端都列出 `mekenthalpy` 和 `mekanism`，且 MKE 通用初始化记录 `mekanism:chemical`。测试配置中没有 Thermal、CoFH Core 或其他内容附属。 |

构建文件为 `build/libs/mekenthalpy-0.1.0-alpha.1.jar`。本轮构建 SHA-256 为 `8cc306c4657f92adfd951cfc92aef9054ffcf664c0dc902dd8e370dbf3fa685a`。

本地日志位于 `run/client/logs/latest.log` 和 `run/packaged-server/logs/latest.log`。服务端首轮的超平坦预设缺少地层参数，修正后使用新测试存档重跑。最终服务端日志未出现 ERROR。开发客户端记录上游的声音事件、shader sampler 和资源 URL 警告，窗口与资源初始化均通过。

待后续验证的范围包括普通启动器中的客户端安装、联机玩家登录、其他 NeoForge 补丁版本，以及组件、增幅、机器、工厂迁移、整合包数据和 Thermal 双向联动。这个阶段的测试任务没有游戏逻辑测试源。
