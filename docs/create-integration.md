# 1.21.1 Create 工业联动

以 Thermal Integration `11.0.1.27` 中独立的 Create 目录为基准，接入全部 55 条配方。验证使用 NeoForge 上的 Create `6.0.10+mc1.21.1`。黄铜、锌、工业食品和成品直接使用 Create 现有注册。目录中还列有 Create 与沉浸工程同时启用的四条独立定义。 [Thermal Integration 发行构件](https://modrinth.com/mod/thermal-integration/version/hFWGuy24) · [Create 发行构件](https://modrinth.com/mod/create/version/UjX6dr61)

| 设备 | 数量 | 当前行为 |
| --- | ---: | --- |
| 压制 | 10 | 黄铜粒与锭、锭与块、锌粒与锭、锭与块、粗锌与块各按原生九合一往返，单向 400 J |
| 离心 | 8 | 八种粉碎粗矿各产九粒对应金属，另按原比例抽取附产物，每批 1,600 J |
| 助熔 | 13 | 八种粉碎粗矿直接熔为原有金属，另有安山合金、黄铜、异彩化合物、粗锌与锌矿 |
| 分选 | 14 | 下界岩、粗锌和锌矿，以及十一条普通或装饰石材回收 |
| 流体转置 | 8 | 烈焰蛋糕、建筑茶、裹巧克力浆果、蜜苹果、甜卷各用 250 mB 原液。三种药液处理烈焰粉的路线各用 25 mB 药液。每批 2,000 J |
| 冷却 | 1 | 250 mB Create 巧克力冷却为一块巧克力，耗 500 J |
| 植生催化 | 1 | Create 树木肥料接入已有养分、催化和逐批扣量 |

三种药液处理用 NeoForge 组件原料匹配 MKE 药液的夜视、伤害或力量。每个药液组件必须与配方相符。金属粒使用现有材料提供方。配方均位于 `data/mekenthalpy/recipe/integration/create/`，可由整合包逐项覆盖。

### 联动产物归属

粉碎粗铜的离心主产物、粉碎粗镍的离心副产物，以及普通和装饰凝灰岩的分选铜粒优先使用 `create:copper_nugget`。同时安装沉浸工程时，粉碎粗银、粗镍的粒和锭，以及粉碎粗铅的银粒副产物使用沉浸工程的注册项。相应物品缺席时，新批次使用已有的回退材料。

这些配方保留了旧 ID。数据包中的 `"resume_only": {"if_item_exists": "create:copper_nugget"}` 表示该物品存在时，旧配方只供签名吻合的已付批次结算。JEI 展示当前可开工的路线。数量、结算能耗和各产物的抽样概率沿用原值。

## 石材回收

石材的主产物和附产物均在首个付费刻抽样。全空样本也保存已付进度，并按原料和耗电结算。普通石材使用确切原料，装饰组从对应 Create 标签排除同种普通石材，保持每种输入的唯一路线。

| 石材 | 基础概率 |
| --- | --- |
| asurine | 粉碎粗锌、锌粒各 30% |
| crimsite | 粉碎粗铁、铁粒各 40% |
| ochrum | 粉碎粗金、金粒各 20% |
| veridium | 粉碎粗铜、铜粒各 80% |
| 闪长岩组 | 石英 25% |
| 凝灰岩组 | 铜粒、金粒、铁粒、锌粒各独立 10% |

数据包在 `mineral_yield` 里用 `primary_guaranteed: false` 与 `primary_bonus_per_10000` 表示概率主产物。用 `extra_tailings` 定义分选机的第二格共用尾料。工厂两格共用尾料位集中在底部，保留此前槽位的库存索引，升级时一并移位。

## 验收

`alpha.104` 在仅装 Create、以及同时安装 Create 与沉浸工程的专项环境中分别通过 21 项必需 GameTest。迁移用例在两台机器中恢复旧铜离心与凝灰岩分选的十刻已付记录，按旧签名和保留的正向抽样结清剩余能耗，接着用同一批进料里的下一件启动原模组铜粒路线。

`alpha.71` 默认全量回归通过 252 项 GameTest。带 Create 的六项专项回归验收前 44 条。加入石材回收后，`alpha.72` 默认全量回归通过 255 项，带 Create 的七项专项回归全部通过，新增用例逐件验收十一条石材回收的实际原料、概率和已付产物。默认环境另有确定性的空样本、第四产物堵塞和双尾料升级迁移用例。Create 的老模拟玩家场景会触发 Create 同步包校验，实际联动回归分独立命名空间运行。日志在 `run/create-integration-qa/` 的 `complete-gametest.log` 和 `complete-targeted-gametest.log`。

独立服从 `alpha.70` 起保存锇的已付压制，升级后按原进度得一枚锇锭。`alpha.71` 保存黄铜压制、锌离心和锌分选批次，`alpha.72` 读回相同签名和抽样，分别产出一枚黄铜锭、九粒锌和两份粉碎粗锌，既有三份共享砂砾留在原槽。凝灰岩另抽样出一次全空结果，续付余下 5,600 J 后只消耗原料，尾料库存与能量对账一致。

真实客户端确认基础分选工厂共有 15 个机器槽，两个共用尾料位对齐在底部且各显示独立库存。截图为 `run/create-integration-qa/client/screenshots/create-pulverizing-shared-output.png`，独立服与客户端记录为同目录的 `server-alpha70.log`、`server-alpha71.log`、`server-alpha72.log` 和 `client.log`。
