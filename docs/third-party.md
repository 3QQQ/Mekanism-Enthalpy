# 许可与来源

本项目的自有代码按 [MIT 许可](../LICENSE) 提供。第三方项目保留各自的权利和许可。本模组未获得或声称获得这些项目的官方背书。

## Mekanism

本项目使用 Mekanism 的接口、机器、工厂、容器和界面，并包含对其部分配方的适配。随 JAR 和源码保留 [Mekanism MIT 许可与版权声明](../LICENSE-MEKANISM.txt)。可查阅 [Mekanism 1.20.x](https://github.com/mekanism/Mekanism/tree/1.20.x)。

## Thermal Series 与 CoFH

热力集成通过已安装的模组调用 CoFH 容器、侧栏、槽、能源和配方接口。工厂使用资源位置读取已安装版本的界面边框、背包区域和控件，声音也从依赖读取。对应代码见 [ThermalFactoryScreen](../src/main/java/dev/mekenthalpy/client/ThermalFactoryScreen.java) 和 [FactorySidebarControls](../src/main/java/dev/mekenthalpy/client/FactorySidebarControls.java)。

CoFH 的说明允许开发依赖其代码的附属，并对相关源码的可见性和 GUI 美术复用作出说明。请分别查阅 [CoFH Core](https://github.com/CoFH/CoFHCore/blob/1.20.x/README.md)、[Thermal Core](https://github.com/CoFH/ThermalCore/blob/1.20.x/README.md) 和 [Thermal Expansion](https://github.com/CoFH/ThermalExpansion/blob/1.20.x/README.md)。本项目的 MIT 许可不授予第三方美术或音效的再分发权。

## 可选联动

[JEI](https://github.com/mezz/JustEnoughItems) 提供配方展示及投料 API。其他联动按实际装载的模组启用。项目的配方条件和标签用于减少材料及配方冲突。游戏用 JAR 不内嵌这些依赖。验证用依赖坐标与版本在 [build.gradle](../build.gradle) 中列出。

本项目通过运行时接口读取 [Almost Unified](https://github.com/AlmostReliable/almostunified) 提供的材料映射，以及[匠魂](https://github.com/SlimeKnights/TinkersConstruct) 的简单熔融与浇铸配方。水洗筛分、原子和反物质组件以及相应专精物品使用本项目双版本共用的资源。可选测试模组由测试者另行安装，版本见[验证说明](testing.md)。
