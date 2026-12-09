# 1.21.1 Refined Storage 石英强化铁

已接入 Thermal Integration `11.0.1.27` 的石英强化铁冶炼，使用实际 Refined Storage `2.0.9` 的产物。Refined Storage 及对应物品存在时，助熔回收炉用三份铁锭或铁粉与一份石英或石英粉，在 80 刻、6,400 J 后交付四枚原生石英强化铁。现有的原生工作台配方继续成品四枚。 [Thermal Integration 发行构件](https://modrinth.com/mod/thermal-integration/version/hFWGuy24) · [Refined Storage 发行构件](https://modrinth.com/mod/refined-storage/version/lHHiI26k)

配方可覆盖 `data/mekenthalpy/recipe/integration/refinedstorage/quartz_enriched_iron.json`。石英输入同时使用实际 Minecraft 石英与 `c:gems/quartz`、`c:dusts/quartz`。

## 验收

`0.1.0-alpha.70` 在默认环境和同时安装 Refined Storage、Dyenamics、农夫乐事的环境均通过 246 项 GameTest。基础回收工厂用一线锭和石英、一线 MEK 铁粉与石英粉，各付十刻并读回相同签名。两线处理完毕共用 12,800 J，取得八枚 Refined Storage 石英强化铁。第三条材料不足的线保持原料与零进度。两线实际产物可直接用于该附属原有的机器外壳配方。日志为 `run/refined-storage-qa/gametest.log` 与 `gametest-present.log`。

仅装 MEK、MKE 和 Refined Storage 的独立服把三枚铁锭、一份 MEK 石英粉加工至已付十刻，随后停服保存。重启读回相同签名与进度，补 5,600 J 后产出四枚石英强化铁，原料与余电结清。日志为 `run/refined-storage-qa/server.log` 与 `server-restarted.log`。
