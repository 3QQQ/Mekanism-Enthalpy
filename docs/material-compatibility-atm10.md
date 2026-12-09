# 焓能学材料兼容核查 · 官方热力与 ATM10

官方热力 1.20.1 的常规金属配方用 Forge 物品标签接受同材原料，机器按配方记载的物品 ID 出货。ATM10 8.6 另外设定了全包的材料优先级。下文保留 `alpha.151-dev` 的对照数据。工作台压块、机器主副产物和 MEK 化学浆液的修复记录列在前面。

## 1.21.1 修复 · alpha.152-dev

| 场景 | 改动与验证 |
| --- | --- |
| 普通金属主产物 | 上轮仍输出焓能学物品的 85 条里，82 条在 ATM10 8.6 的材料规则下跟随 AllTheOres。剩余 3 条为有方块行为的信素、流明和末影块压制配方 |
| 离心副产物 | 康铜粉、琥珀金粉、殷钢粉分离得到的镍粉或银粉也采用整合包选择。主副产物的数量、概率字段和物品数据各自保留 |
| 压板与合金 | 焓能学或 AllTheOres 的殷钢、银、信素锭都能压成选定来源的板，每枚 1,600 J。铁锭或铁粉搭配镍锭或镍粉，四种组合每次得 3 枚优先来源的殷钢锭，共 4,800 J |
| 工作台与功能块 | 20 条原先九格全吃公共材料的手工压缩配方，依照热力改用八格公共原料加中心本模组物品。另加三种「别家的同材块＋三乘三压块模具」的工作台转换，返回原模具及其物品数据。在冲压机内，九枚 AllTheOres 同材锭加模具也能得到焓能学功能块，每批 400 J |
| 末影材料 | 末影合金的珍珠原料读取 `#c:ender_pearls`。测试数据包加入该标签的物品也能被末影合金原料标签识别 |
| 银、镍浆液 | 检查 AllTheOres 对应的脏浆液、洁净浆液和晶体。三者齐全时，整合包使用 AllTheOres 的溶解入口，焓能学继续处理旧浆液。仅安装 MEK 与焓能学时，焓能学自带的溶解、洗净和结晶链可用。若整合包另行删除外部溶解配方，可在数据包中覆盖相应的 `foundation/<metal>/dissolve_*.json` |
| 在途批次 | 在装有 AllTheOres 与 Almost Unified 的 `alpha.151-dev` 独立服上压板 7 刻后保存并停服。用 `alpha.152-dev` 读取同一存档，剩下 33 刻花费 1,320 J，结算 1 块原定的焓能学殷钢板。再加工 1 枚原料花费 1,600 J，得到 1 块 AllTheOres 殷钢板 |

材料优先级由实际加载的 Almost Unified 配置决定。工作台有多个配方同时匹配时，可以用同材块和模具精准取得功能块。ATM10 对照使用其材料配置与 AllTheOres，完整整合包里的 KubeJS 脚本可以继续改变结果。对应服务端记录在 `run/atm10-material-fix/`。 [ATM10 8.6 材料配置](https://github.com/AllTheMods/ATM-10/blob/9aa8831048be1bf48ee0563ac16528aa076f9e00/config/almostunified/unification/materials.json)

## 官方热力怎样处理同种材料

| 实际操作 | 官方 1.20.1 Forge 服务端结果 |
| --- | --- |
| 热力多驱冲压机分别放入一枚 MEK 青铜锭和一枚热力青铜锭 | 两次都消耗 2,400 FE，各得一块 `thermal:bronze_plate` |
| 热力感应炉用原版铁锭或 MEK 铁粉，配热力镍锭或镍粉 | 四种组合都消耗 2 份铁、1 份镍及 4,800 FE，各得 3 枚 `thermal:invar_ingot` |
| 工作台外圈放八枚 MEK 青铜锭，分别用 MEK 或热力青铜锭作中心 | 中心用热力锭时匹配热力青铜块配方，中心用 MEK 锭时该配方不匹配 |

CoFH Core 的机器配方解析器分别读取原料和产物，物品产物通过注册 ID 建立 `ItemStack`。热力自有配方可以指定热力物品，面向沉浸工程的铝板配方则在相应联动开关开启时明确指定沉浸工程的铝锭和铝板。1.21.1 NeoForge 对应的公共标签使用 `c:` 命名空间。 [官方青铜压板配方](https://github.com/CoFH/ThermalFoundation/blob/e47c258167b121adb80b9bde57cd8587879f333b/src/main/resources/data/thermal/recipes/machines/press/press_bronze_ingot_to_plate.json) · [官方殷钢合金配方](https://github.com/CoFH/ThermalFoundation/blob/e47c258167b121adb80b9bde57cd8587879f333b/src/main/resources/data/thermal/recipes/machines/smelter/smelter_alloy_invar.json) · [CoFH Core 对应发行版源码](https://nexus.covers1624.net/repository/cofh-releases/com/teamcofh/cofh_core/1.20.1-11.0.2.56/cofh_core-1.20.1-11.0.2.56-sources.jar)

在九格全占满、至少八格使用同一锭、粒或粗矿标签的工作台配方中，Thermal Foundation 有 20 条、内嵌 Thermal Core 有 6 条使用“八格公共标签＋中心自家物品”。这会限制何时匹配热力自己的结果。热力机器里的九锭打包配方可以直接吃九份标签原料。 [官方青铜块配方](https://github.com/CoFH/ThermalFoundation/blob/e47c258167b121adb80b9bde57cd8587879f333b/src/main/generated/data/thermal/recipes/storage/bronze_block.json)

## 焓能学放进 ATM10 的材料规则后

对照组安装 Mekanism、焓能学和 AllTheOres。实验组在相同组合上加入 Almost Unified，并加载 ATM10 8.6 的四个原样配置文件。该配置的优先顺序从 Minecraft、AllTheOres、Allthemodium、KubeJS 到 Mekanism。每种材料以实际标签成员为候选，同时受配置里的形态、材料清单和排除项限制。ATM 的 KubeJS 还会处理特定配方及标签。 [ATM10 材料统一配置](https://github.com/AllTheMods/ATM-10/blob/9aa8831048be1bf48ee0563ac16528aa076f9e00/config/almostunified/unification/materials.json) · [材料清单](https://github.com/AllTheMods/ATM-10/blob/9aa8831048be1bf48ee0563ac16528aa076f9e00/config/almostunified/placeholders.json)

| 1.21.1 验证项目 | 对照组 | 启用 ATM10 的 Almost Unified 配置 |
| --- | --- | --- |
| 焓能学感应炉，以铁锭或 MEK 铁粉配 AllTheOres 镍锭或镍粉 | 四种组合均出 3 个焓能学殷钢锭 | 四种组合均出 3 个 AllTheOres 殷钢锭，仍耗 4,800 J |
| 焓能学多驱冲压机，任给一枚焓能学或 AllTheOres 的殷钢、银、信素锭 | 六次都出对应焓能学板 | 同样出焓能学板，每次耗 1,600 J，成型模具保留 |
| 工作台，九枚殷钢锭压块 | 两个模组的配方都匹配，产物 ID 不同 | 两个配方 ID 仍匹配，产物均为 AllTheOres 殷钢块 |
| 焓能学信素块、流明块、末影块的配方 | 工作台和冲压打包各有本模组结果 | 工作台配方结果变为 AllTheOres 方块，冲压打包配方结果仍是焓能学方块 |

**输入覆盖。** 在实服加载的锭、粒、粉、板、齿轮、宝石、矿石、粗矿、储存块、硬币、杆、线及四种 MEK 中间物品标签中，有 **94 个具体标签**同时含有焓能学和 AllTheOres 自己注册的物品，这 94 个均命中 ATM10 的统一配置。包括 8 个锭标签、16 个板标签、17 个齿轮标签。一个标签可以容纳多个物品 ID。焓能学有 17 个硬币子标签，ATM10 的默认统一形态没有硬币，玫瑰金也没有列入该版本的材料占位表。硝石还涉及 ATM 脚本将 `c:dusts/saltpeter` 加入 `c:dusts/niter` 的单向关系。 [ATM 的硝石标签脚本](https://github.com/AllTheMods/ATM-10/blob/9aa8831048be1bf48ee0563ac16528aa076f9e00/kubejs/server_scripts/mods/Productive%20Bees/Tags.js)

**机器产物。** 按同一配方 ID 比较两次实际加载结果，对照组中主产物属于上述重叠材质的 298 条焓能学配方里，209 条改出 AllTheOres，4 个 ID 在实验组消失，85 条仍出焓能学。后者分别是 **84 条冲压、1 条朱砂结晶**。另在三条离心配方中读到仍为焓能学的镍粉或银粉副产物。焓能学的感应炉和磨粉配方使用通用工具可识别的 `result`，冲压和结晶使用 `primary`、`secondary`，后两项没有列入该版 Almost Unified 的通用输出键。这组统计按已加载的主产物计算，副产物另计。 [焓能学配方字段](../src/main/java/dev/mekenthalpy/recipe/SolidProcessingRecipe.java) · [Almost Unified 1.4.2 通用字段](https://github.com/AlmostReliable/almostunified/blob/8c2c6b0ec41a3eb6c31e39061b1c189b31cf45a4/Common/src/main/java/com/almostreliable/unified/api/constant/RecipeConstants.java)

**功能块。** 实际放置后，焓能学信素块输出 15 级红石，AllTheOres 信素块输出 0，焓能学流明块亮度 15，对方同材块亮度 0。焓能学末影块还有接触施加相位锚定的代码，实验组的 AllTheOres 末影块为普通 `Block`。工作台与冲压机得到哪种方块，已经会影响玩家搭建的装置。 [功能合金块](../src/main/java/dev/mekenthalpy/material/FunctionalAlloyBlock.java) · [末影接触效果](../src/main/java/dev/mekenthalpy/material/ReinforcedGlassBlock.java)

**手工压块。** 按与官方热力相同的九格筛选条件，焓能学成品中有 22 条，20 条九格都用公共标签，2 条玫瑰金配方固定中心物品。因此殷钢等材料在并装 AllTheOres 时可出现一张网格匹配两个模组的方块配方。启用统一后，殷钢块仍有两个配方 ID，出货已相同。固定中心只能约束本模组配方，其他模组自己的匹配条件也会影响最终可选结果。 [焓能学殷钢块配方](../src/main/resources/data/mekenthalpy/recipe/foundation/invar/invar_block.json)

**银、镍浆液。** 在两套 1.21.1 环境中，同一组 3 个 AllTheOres 粗银都能匹配两条溶解配方，分别给 2,000 单位 `mekenthalpy:dirty_silver` 和 `alltheores:dirty_silver`，镍也一样。洗净与结晶仍按各自化学品 ID 匹配。启用统一后，两条精银浆液路线均能得到 AllTheOres 的银晶体。物品标签处理到了晶体，浆液本身属于 MEK 化学品注册表。ATM 脚本也明确使用 AllTheOres 的银镍浆液 ID 并处理已知路线。 [ATM 的矿物处理脚本](https://github.com/AllTheMods/ATM-10/blob/9aa8831048be1bf48ee0563ac16528aa076f9e00/kubejs/server_scripts/mods/Mekanism/ore_processing.js) · [焓能学银浆液入口](../src/main/resources/data/mekenthalpy/recipe/foundation/silver/dissolve_raw.json)

**一处可直接对齐热力的原料差异。** 官方末影合金感应炉接受 `#forge:ender_pearls` 或珍珠粉。焓能学目前的辅料标签列出 `minecraft:ender_pearl` 和珍珠粉，缺少 NeoForge 已提供的 `#c:ender_pearls`。仅加入公共珍珠标签的第三方物品不会因此进入这条配方。这项由发行配方和标签定义确认。 [热力末影合金配方](https://github.com/CoFH/ThermalExpansion/blob/9dc6061173c6732fd3bcdbf4d3c2baf3dc82f089/src/main/resources/data/thermal/recipes/machines/smelter/smelter_alloy_enderium.json) · [焓能学辅料标签](../src/main/resources/data/mekenthalpy/tags/item/alloy_inputs/ender_material.json)

## 适配取舍

按官方热力的行为，默认配方可以继续接受通用材料、指定自己的产物。与热力对齐的具体工作是补上末影珍珠公共标签，以及逐条挑选需要区分来源的手工压块配方。要支持 ATM 式整包统一，普通材料的主副产物应能交给整合包选择。对接冲压和结晶字段前，应先给三种有功能的合金块保留稳定的制作途径。银、镍浆液需要选择同装时的新加工路线，同时给已有浆液保留出路。

## 验证范围与复核数据

- 官方对照使用 Minecraft 1.20.1、Forge 47.4.20、Thermal Foundation 11.0.6.70、内嵌 Thermal Core 11.0.6.24、Expansion 11.0.1.29、CoFH Core 11.0.2.56 与 Mekanism 10.4.16.80。原生机器实际加工，工作台检查官方配方的匹配结果。
- 两套 Minecraft 1.21.1 独立服均使用 NeoForge 21.1.267、Mekanism 10.7.19.85、焓能学 `alpha.151-dev`、AllTheOres 3.2.0。实验组额外加载 Almost Unified 1.4.2 和 ATM10 8.6 发布标签的四份配置。ATM 的 KubeJS 脚本另行静态核对，完整整合包仍可能有其他配方覆盖。
- 本次受测焓能学 JAR 的 SHA-256 为 `0398cb9463739c44bf19f6261c6f2245308ceddbf3fe0fd045383cf04b3806e9`。本机证据目录为 `run/atm10-material-audit/`。其中 `thermal-original/accepted.log` 是官方热力实机记录，`server-plain/probe.json` 和 `server-unified/probe.json` 是两组 1.21.1 实测结果，`comparison.json` 可逐条查找配方 ID、原产物、统一后产物和重叠标签成员。
