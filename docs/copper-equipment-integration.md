# 1.21.1 第三方铜装备回收

Copper Equipment 和 Copper Tools & Armor 的发行包使用装备类别标签。MKE 将实际核对的铜装备 ID 作为可选值加入对应的回收标签，同时接受整合包提供的通用铜工具与护甲标签。两套附属均可独立安装。 [Copper Equipment 1.3.5](https://modrinth.com/mod/copper-equipment/version/9p4nSJEO) · [Copper Tools & Armor 1.0.0](https://modrinth.com/mod/copper-tools-and-armour/version/y8cySGC0)

| 可选模组 | 工具与武器 | 护甲 |
| --- | ---: | ---: |
| Copper Equipment | 12 种，含打蜡装备和剪刀 | 9 种，含打蜡护甲和马铠 |
| Copper Tools & Armor | 5 种 | 4 种 |

助熔回收炉每件花费 4,800 J。工具回收一枚铜锭，护甲回收三枚。基础经验分别为 0.20 和 0.60 点。附魔经验沿用助熔回收炉的结算，诅咒贡献为零。两个分组都复用原铜装备配方和各自的标签启用条件。

安装 Copper Equipment 时，一枚 Minecraft 铜锭经工作台只使用该模组的九粒拆分。两种已验证的压缩铜原料继续经通用标签按 MKE 规则拆分。已有 MKE 铜粒与另一模组铜粒可混合，九粒仍合成一枚铜锭。

## 验收

`0.1.0-alpha.64` 的 Gradle 构建成功。装有两套铜装备，以及完全未装铜装备时，分别通过 233 项 GameTest。含附属的回归经机器正常侧面入口逐件送入全部 30 种装备，检查产量、扣费、磨损、附魔经验和诅咒排除。两套回归均检查一枚原版铜锭只有一个九粒产物。含附属的回归同时检查压缩铜、打蜡压缩铜和混合铜粒回锭。日志位于 `run/copper-equipment-qa/final-gametest-absent.log` 与 `final-gametest-present.log`。

独立服在 `alpha.63` 存下两件真实附魔铜装备和一批已付十刻的铁剑。换用 `alpha.64` 后，原铜装备库存直接完成回收。打蜡铜镐产出一枚铜锭和 11.20 点经验，铜头盔产出三枚铜锭和 12.60 点经验，两个原有 4,800 J 余额均结清。铁剑的配方签名和十刻进度完全读回，续充 4,200 J 得到一枚铁锭。日志为 `run/copper-equipment-qa/server-alpha63.log` 和 `server-alpha64.log`。

基础回收工厂另保存一件附魔打蜡铜胸甲。在已付十刻停服重启后，配方签名、装备组件与进度照常读回。再充 4,200 J 得到三枚铜锭和 1.60 点经验。移开两套可选构件后，同一世界成功启动，三个回收位置共七枚铜锭和原回收的一枚铁锭仍可读回。日志为 `server-restarted.log` 和 `server-after-removal.log`。
