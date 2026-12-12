# 1.21.1 机器配方查询

装有 JEI 的客户端可查询焓能学的 13 类加工和 7 类发电配方。在 JEI 中对材料使用用途查询，或在机器及工厂的用途页查看其加工目录。原生熔炼与其他 Mekanism 配方继续由 Mekanism 的配方分类展示。 [JEI 官方插件文档](https://github.com/mezz/JustEnoughItems/wiki/Creating-Plugins)

输入和输出采用统一的 18 像素槽框，并按 19 像素间距排列。输出来到四格的配方也能完整显示各槽边框。

加工页显示定量物品、流体和可反复使用的模具或种源。概率产物的提示列出保底份数及额外一份的概率；配方设置经验时显示其基础经验。耗能采用配方基础计量，机器上的等级、升级及增幅参与实际结算。燃料页区分每刻输出与每批总量，附魔燃料另列每级产能和计入等级的上限。

能耗、发电量和每刻输出使用 MEK 当前的能量单位。点击机器原生能量标签切换焦耳与 FE 后，已有 JEI 配方显示随即换算。配方文件中的能量字段继续按 MEK 内部焦耳数值填写。

熔融页的基础耗能使用每刻最低能量向上取整后的值。铸魂部件回炉说明显示在同一页。说明超出窗口宽度时可悬停查看完整文本。

同一酿造分类显示瓶装与整桶两种配方。整桶药剂从当前世界的酿造规则生成，装瓶页从药液类型生成对应药瓶。JEI 按药液携带的药效组件区分流体，查一种药液的用途或配方时可相应筛选。含缺失材料的可选配方和只用于恢复旧进度的加工条目不进入目录。

基础设备页显示采液所需的树干、树叶和土壤，以及集水与挤出所需的相邻水源、岩浆源和冷却块。蜂巢采收同时显示物品与流体。堆肥按每件材料贡献的进度显示，每积满一批产出一个堆肥。数据包的贡献规则优先于原版材料表。捕捞页显示鱼饵、抽样次数、鱼饵消耗概率和实际战利品表 ID，由服务端按条件抽取渔获。扩散试剂页列出可用次数和效果倍率。

回收炉、分选粉碎机和有机灌注器各有催化剂查询页，显示主副产物倍率、基础能耗倍率、概率下限和消耗概率。精密锯木机的 MKE 余料配方单列保底与概率副产物。单机及四档原生锯木工厂共用此分类，原生 JEI 分类里同 ID 的旧展示会隐藏，其他锯木配方继续显示。

JEI 是客户端可选依赖。代码只引用公共 API，构件中没有打包 JEI。独立服使用 Minecraft 和 NeoForge 的现有配方同步。 [JEI 19.20.0.239 NeoForge 构件](https://modrinth.com/mod/jei/version/8CClfqX4)

## 附属机器中文

补齐 Gizmo 的机器与工厂名称、物品说明、JEI 分类和配方页提示。紧凑型机器、Better Fusion 的辐照机、Mekanism Lasers 的设备及精妙储液罐使用对应简体中文。紧凑型硅岩反应堆的统计、页签和按钮，模拟高级化学泵的速率和能耗读数，以及能量升级和产物筛选的提示使用语言文件翻译。 [Gizmo 发行版](https://www.curseforge.com/minecraft/mc-mods/mekanism-gizmo/files/9848229) · [紧凑型硅岩反应堆](https://www.curseforge.com/minecraft/mc-mods/compact-fusion-hephaestus-edition/files/9738581)

Mekanism: Custom Machines 的自定义机器优先使用整合包提供的 `container.<命名空间>.<路径>` 作为面板标题。缺少该词条时，面板显示机器的方块译名。自动生成的说明优先读取 `description.<命名空间>.<路径>`，缺少说明时显示机器译名。 [自定义机器定义](https://github.com/TGMM/mekanism-custom-machines)

打包后的 1.21.1 简体中文客户端使用 JEI `19.32.0.359`，核对 299 个语言键和 17 个机器或器具的悬停名称，打开 12 台实际机器。联合环境检查了 50 个活跃 JEI 分类的标题，并打开 9 类配方页。原始输出和截图分别位于 `run/addon-locale-qa/client-03/client.log` 和 `run/addon-locale-qa/client-03/screenshots/`。

### 配方详情和槽位提示

JEI 的原料标签提示使用相应的中文译名。熔融末影和熔融末影合金在流体合金炉中使用各自的名称，富集核废料的化学品槽也有中文。魔法机械的基础耗时、仪式时间及批量兑换说明使用「刻」。Better Fusion 配方中的燃料消耗率带有 `mB/t`。Gizmo 制冰机的 `20 FE/t`、`100 刻` 和通用资源机的 `5000 J/t` 均按实际配方页复核。 [Better Fusion 发行版](https://modrinth.com/mod/better-fusion-reactor-for-mekanism/version/C7Xjk3uY) · [JEI 插件文档](https://github.com/mezz/JustEnoughItems/wiki/Creating-Plugins)

联合配置中遍历了 58 个活跃 JEI 分类的 3,131 条配方，读取了 10,833 组槽位提示，其中 1,096 处标签提示均解析为中文。能耗、燃料速率和时间按各分类实际展示的数据复核。记录见 `run/addon-locale-qa/client-details-accepted-02/client.log` 和 `run/addon-locale-qa/client-details-accepted-02/jei-details.json`。

## 验收

有机灌注配方以空肥料槽为基础展示。悬停可选肥料会显示所选催化剂下的收成、回种、副产物、基础电费和每批扣料概率。整合包明确要求肥料的配方，会在原料槽悬停注明。药水酿造的输入槽提示对应瓶装加工或进液罐供液。

`0.1.1` 本地验证包使用 JEI `19.32.0.359` 与 Almost Unified、Evolved Mekanism、精妙存储同装。组合客户端读回 `0.1.0` 测试档中的药水和药液，验证高阶工厂安装整合组件，并通过 JEI 的实际槽位提示读到小麦、骨粉消耗概率、电费、数据包必需肥料和两种酿造投料方式。保存退出记录见 `run/polish-1211-qa/client-final.log`。

- `alpha.97` 的 315 项必需 GameTest 通过，最终构建及 JEI `19.20.0.239` 客户端通过。客户端从未安装 JEI 或 Thermal 的打包独立服加载 20 个分类、共 784 条展示记录，包含一条验收数据包配方。机械压制机与四档工厂共用分类，结晶页同时读到 1 份盐和 500 mB 浓缩盐水。长效夜视药液的产物查找按组件匹配。
- 保持客户端在线，将验收数据包的岩石熔融产量由 137 mB 改为 191 mB 并运行 `/reload`。JEI 使用同一配方 ID 更新产量，材料用途查询仍只命中一条验收配方。服务端保存并正常退出。记录位于 `run/chemical-capacity-qa/gametest-alpha97-jei-catalog.log`、`client-alpha97-jei-catalog-verified.log`、`server-alpha97-jei-catalog.log` 及 `jei-catalog-client/screenshots/`。
- `alpha.98` 构建通过，315 项必需 GameTest 通过。JEI `19.20.0.239` 客户端在无 JEI、无 Thermal 的独立服加载新增 11 类、58 条展示记录，其中 2 条来自验收数据包。玄武岩页同时显示岩浆源、蓝冰及灵魂土。橡木页显示 6 木板、1 保底木屑和独立的概率木屑，原生分类里的同 ID 项已隐藏，其他原生锯切可查。自定义鱼饵显示服务端战利品表的 ID，从该表实抽得到鳕鱼与鲑鱼，查询页没有固定产物槽。
- 在线重载将自定义堆肥材料由小麦种子改为甜菜种子。客户端随即更新用途查询，小麦种子恢复原版 300 点贡献，甜菜种子成为自定义规则的输入。独立服保存并正常退出。记录见 `run/chemical-capacity-qa/gametest-alpha98-jei-devices.log`、`client-alpha98-jei-devices-verified.log`、`server-alpha98-jei-devices.log` 及 `jei-devices-client/screenshots/`。

- `alpha.153-dev` 已用真实客户端验收数据包新增的自适应冲压、磨粉、原生熔炼和锯木。冲压页显示保留的模具及五台设备入口。磨粉显示来源的实际数量和物品数据，重载按当前配方显示新成品。工作台拆解配方删除后，对应的自动冲压和解包条目都会移除。 [自适应加工验收](adaptive-processing.md#alpha153-dev-冲压和-jei-验收)
