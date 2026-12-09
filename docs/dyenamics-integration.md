# 1.21.1 Dyenamics 混凝土装填

使用原样发布的 Dyenamics `1.21.1-3.5.0`。Thermal Integration `11.0.1.27` 的九条装填定义均有对应配方，同时补齐该版本实际注册的另外九色。单个配方仅在附属和对应粉末、混凝土物品都存在时启用。 [Dyenamics 发行构件](https://www.curseforge.com/minecraft/mc-mods/dyenamics/files/9011797) · [Thermal Integration 发行构件](https://modrinth.com/mod/thermal-integration/version/hFWGuy24)

| 对照范围 | 颜色 ID |
| --- | --- |
| Thermal Integration 的九色 | aquamarine、bubblegum、cherenkov、fluorescent、lavender、maroon、mint、peach、persimmon |
| 本轮补充的九色 | amber、conifer、honey、icy_blue、navy、rose、spring_green、ultramarine、wine |

用流体转置机或四档工厂处理，每块粉末消耗 1,000 mB 水、2,000 J 和 40 刻，产出一块同色混凝土及 0.10 点加工经验。机器、液槽与菜单继续沿用现有实现。整合包可覆盖 `data/mekenthalpy/recipe/integration/dyenamics/` 的配方。

## 验收

`0.1.0-alpha.69` 的默认环境和同时安装 Dyenamics、农夫乐事的环境均通过 245 项 GameTest。两座九线工厂经实际 MEK 机械管道各接收 9,000 mB 水，逐线保存并恢复独立颜色及已付十刻。18 条线均按原色完成，共消耗 18,000 mB 水及 36,000 J，管网、机器液槽和能源余量归零。日志位于 `run/dyenamics-qa/gametest.log` 和 `gametest-present.log`。

独立服用 `alpha.68` 保存已付十刻的原版青色批次。升级至 `alpha.69` 后签名与进度一致，补 1,500 J 后产出原版青色混凝土。同一世界的基础转置工厂另存三条 Dyenamics 批次，各有已付十刻与 1,000 mB 水。重启后分别读回，合计补 4,500 J 后各得到一块 cherenkov、amber 和 wine 混凝土，余水与余电归零。日志为 `run/dyenamics-qa/publisher-baseline.log`、`server-alpha69.log` 和 `server-restarted.log`。
