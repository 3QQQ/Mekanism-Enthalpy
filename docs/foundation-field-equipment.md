# 1.21.1 野外装备

这组装备对应 Thermal Foundation `11.0.6.24` 的防护套装和低速便携储能。三套护具各有一种织物和四个部件。电容土豆可用土豆、铜锭、锡锭和红石制成。 [Thermal Foundation 发行构件](https://modrinth.com/mod/thermal-foundation/version/44ilyZbi) · [CoFH 版本记录](https://github.com/CoFH/Version/blob/main/thermal/changelog.md)

| 装备 | 实际用途 |
| --- | --- |
| 养蜂服 | 每件减去四分之一的蜂蜇、仙人掌和甜浆果丛剩余伤害。穿齐可挡住蜜蜂在蜇人后施加的中毒。蜜蜂照常消耗毒刺，装备消耗耐久。 |
| 潜水服 | 头盔提供 4 点氧气加成。胸甲、护腿和靴子合计使游速变为基础值的 2 倍，胸甲还将基础水下挖掘倍率从 0.2 提高到 1。加成使用原版与 NeoForge 属性。 |
| 环境防护服 | 每件减去四分之一的火焰、冻结及闪电剩余伤害，并提供四分之一概率拦截新的中毒、凋零、寒冷或电击。触发防护消耗耐久。头盔提供 2 点氧气加成，靴子增加 6 格安全跌落距离。 |
| 电容土豆 | 储能 100,000 FE，基础单次输入和输出均为 40 FE。可在 MEK 能量立方的充放电槽或充能工作台补能，随物品保存。便携储能可用既有硬化组件及线圈扩充。随身携带时保持被动。 |

每件护具使用同组织物修复。防护在原生减伤后结算，整套可以抵消指定伤害。护具可按对应部位附魔。整合包可修改三类配方，或扩充 `mekenthalpy:sting_hazards` 和 `mekenthalpy:field_hazards` 对应的伤害类型标签，以及 `mekenthalpy:field_hazards` 状态效果标签。

三套护具各有一张织物图标和四张装备图标。养蜂服使用米白帆布与透网蜂帽，潜水服使用青绿胶布与黄铜舷窗，环境防护服使用橘红涂层布与双滤芯面罩。穿戴效果由原生人形护甲模型加载项目自己的内外层贴图。

## 验收

- `alpha.95` 构建通过，313 项必需 GameTest 在同一轮完成。新增三项覆盖 16 条生存配方、修理材料、真实蜜蜂毒刺、完整与不完整的防护、已穿护具的属性更新，以及 MEK 两个原生能源槽的往返守恒。电容土豆的 80 FE 经过物品存档读回后，回到原生槽仍是 200 J。记录见 `run/chemical-capacity-qa/gametest-alpha95-field-equipment-verified.log`。
- 最终构件的四个部位标签归入原版护甲标签，打包后在同一次独立服运行中验证十二件护具均命中各自的部位附魔与耐久附魔标签。独立服加载 Mekanism 和 MKE，充电槽用 200 J 得到 80 FE，另一立方的放电槽用 80 FE 得到 200 J，测试世界正常保存并退出。记录见 `run/chemical-capacity-qa/build-alpha95-field-equipment-final.log` 和 `run/chemical-capacity-qa/server-alpha95-field-equipment.log`。
