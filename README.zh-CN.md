<!-- Template credit: https://github.com/othneildrew/Best-README-Template -->

<br />
<p align="center">
  <a href="https://github.com/0Lynk/Waystone-Xp-Payment">
    <img src="docs/img/tank.png" alt="经验流体储罐" width="120" height="120">
  </a>

  <h3 align="center">Waystone XP Payment</h3>

  <p align="center">
    用储罐中储存的经验流体支付传送石碑传送的费用
    <br />
    <a href="docs/"><strong>浏览文档 »</strong></a>
    <br />
    <br />
    <a href="https://github.com/0Lynk/Waystone-Xp-Payment/releases/latest">下载</a>
    ·
    <a href="https://github.com/0Lynk/Waystone-Xp-Payment/issues/new">报告问题</a>
    ·
    <a href="CHANGELOG.md">更新日志</a>
    ·
    <a href="docs/verification.md">已验证内容</a>
    ·
    <a href="README.md">English</a>
  </p>
</p>

<p align="center">
  <a href="https://github.com/0Lynk/Waystone-Xp-Payment/actions/workflows/build.yml">
    <img src="https://github.com/0Lynk/Waystone-Xp-Payment/actions/workflows/build.yml/badge.svg" alt="构建">
  </a>
  <a href="https://github.com/0Lynk/Waystone-Xp-Payment/releases/latest">
    <img src="https://img.shields.io/github/v/release/0Lynk/Waystone-Xp-Payment?label=release" alt="最新版本">
  </a>
  <img src="https://img.shields.io/badge/Minecraft-1.20.1%20%7C%201.21.1%20%7C%201.21.11%20%7C%2026.2-informational" alt="Minecraft 1.20.1、1.21.1、1.21.11 与 26.2">
  <img src="https://img.shields.io/badge/Loaders-Forge%2047.x%20%7C%20NeoForge%2021.x%20%7C%2026.x-informational" alt="Forge 47.x、NeoForge 21.x 与 NeoForge 26.x">
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/license-MIT-blue" alt="MIT">
  </a>
</p>

<!-- 目录 -->
<details open="open">
  <summary>目录</summary>
  <ol>
    <li><a href="#关于本项目">关于本项目</a></li>
    <li><a href="#支持的版本">支持的版本</a></li>
    <li>
      <a href="#快速开始">快速开始</a>
      <ul>
        <li><a href="#要求">要求</a></li>
        <li><a href="#使用">使用</a></li>
        <li><a href="#服务器管理员">服务器管理员</a></li>
        <li><a href="#整合包作者">整合包作者</a></li>
      </ul>
    </li>
    <li><a href="#传送费用如何结算">传送费用如何结算</a></li>
    <li><a href="#储罐界面">储罐界面</a></li>
    <li><a href="#命令">命令</a></li>
    <li><a href="#兼容性">兼容性</a></li>
    <li><a href="#从源码构建">从源码构建</a></li>
    <li><a href="#参与开发">参与开发</a></li>
    <li><a href="#ai-生成内容声明">AI 生成内容声明</a></li>
    <li><a href="#许可证">许可证</a></li>
  </ol>
</details>

<!-- 关于本项目 -->
## 关于本项目

<p align="center">
  <img src="docs/img/tank.png" alt="经验流体储罐" width="360">
</p>

[Waystones](https://github.com/TwelveIterations/Waystones)（传送石碑）的传送需要消耗玩家的经验值，这意味着在多人游戏中，玩家得自己存一些经验值，以保证随时能够在两个地点之间传送；如果玩家不慎丢失了经验值，就会带来一些烦恼。

这个模组改善了这一问题，它将传送费用变成一种可共享、可自动化的资源。

它增加了一个名为「经验流体储罐」的设备，可以使用其中的流体，代替玩家支付传送费用。可以配置哪些流体可用于支付传送费用，并通过管道、泵等向储罐输入已配置的流体。它还带有权限系统，可以按玩家或 FTB 队伍允许或禁止使用储罐支付传送费用。

一种流体值多少经验值由数据包声明，因此整合包修改价格时不需要修改 Java 代码，其他模组新增的流体也不必等待本模组的新版本即可定价。

<!-- 支持的版本 -->
## 支持的版本

| Minecraft | 加载器           | Waystone XP Payment | 支持状态 |
|-----------|------------------|---------------------|----------|
| 1.20.1    | Forge 47.x       | 1.0.x               | ✅       |
| 1.21.1    | NeoForge 21.1.x  | 1.0.x               | ✅       |
| 1.21.11   | NeoForge 21.11.x | 1.0.x               | ✅       |
| 26.2      | NeoForge 26.2.x  | 1.0.x               | ✅（需要 Shogi） |
| 其他版本  | —                | —                   | ❌       |

- ✅ 表示该版本线受当前多版本分支支持，构建与单元测试通过。
- ❌ 表示尚不支持，没有可用构建产物。

本模组在 1.20.1 上面向 Forge **47.x**（47.2 及以上，构建使用 47.4.0），在 1.21.1 / 1.21.11 / 26.2 上面向 NeoForge
**21.1.x / 21.11.x / 26.2.x**，对应的 Waystones 最低版本为 **14.1.0 / 21.1.45 / 21.11.9 / 26.2.0**（构建使用
14.1.21+1.20.1、21.1.46+1.21.1、21.11.9 与 26.2.0.16，并搭配 Shogi 26.2.0.8）。26.2 接入 Waystones 的 Shogi
规则引擎，需要 Waystones 已带入的 Shogi 前置库；付款通过一行显式 opt-in 规则启用（见下文）。

<!-- 快速开始 -->
## 快速开始

### 要求

- **运行必须**：Waystones（传送石碑）；26.2 还需要其前置库 Shogi（随 Waystones 依赖一并安装）。
- **功能必须**：任意提供经验流体的模组。内置支持：末影接口（Ender IO）、工业先锋（Industrial Foregoing）、机械动力：附魔工业（Create: Enchantment Industry）、超越维度（Beyond Dimensions）、循环（Cyclic）、开放式方块（OpenBlocks Reborn）、精妙核心（Sophisticated Core）。
- **联动模组**：FTB Teams，用于按队伍授权。
- **客户端必须安装**：储罐界面、工具提示以及显示为不可用的传送条目都在客户端侧生效。
- **服务端必须安装**：传送费用的计算与扣除都在服务端完成。

### 使用

1. 合成并放置一个**经验流体储罐**（`waystone_xp_payment:xp_payment_tank`）。
2. 将传送源**直接放置在储罐上方**：传送石碑、传送石盘、传送门、共享石碑都可用作传送源。
3. 用被接受的付款流体将储罐灌满（使用任意管道，或手持桶右键）。
4. 右键储罐配置访问权（详见 [储罐界面](#储罐界面)）。在潜行状态下右键不会打开界面，因此连接管道或在其上方搭建方块时，界面不会弹出。
5. 之后即可照常使用传送石碑传送，费用按 [传送费用如何结算](#传送费用如何结算) 的顺序扣除。

### 服务器管理员

储罐内容由 `world/data/waystone_xp_payment_ledger.dat` 中的账本持有，同时写入一份 `_mirror.dat` 恢复副本。付款扣除与读档都以账本为准，因此请把它与世界一起备份。自 1.0.3 起，方块实体的存档标签也携带一份 `Fluid` 镜像，供 `/data` 查看以及从旧存档迁移；但这份副本不具权威性，读档时账本行优先，修改或复制方块标签不会改变实际扣费。

`config/waystone_xp_payment-common.toml`：

```toml
[payment]
  skipPaymentInCreative = true

[tank]
  capacityMb = 16000               # 16 桶，上限；已有存档保持它自己记录的值
  allowBucketInteraction = true
  # 允许账本代付目的地储罐，即使该储罐所在区块尚未加载
  remoteDestinationPayments = true
```

> **注意**
> 汇率不在此处配置。一种流体值多少经验值由数据包声明，这样整合包可以自带一套数字，其他模组新增的流体也不必等待新版本即可定价。

**Minecraft 26.2（Shogi 规则）。** 付款为显式 opt-in。Waystones 26.2 由 Shogi 规则引擎决定传送需求，本模组随 jar
附带一套完整的命名规则 `waystone_xp_payment:fluid_warp_requirements`。启用方式是在 `config/waystones.rules.json`
（不存在则先创建为 `{}`）中把 Waystones 的传送需求指向它：执行 `/waystonexppayment rules migrate confirm` 可先备份再写入，
或者手工加入：

```json
{
  "waystones:warp_requirements": "use('waystone_xp_payment:fluid_warp_requirements')"
}
```

模组不会自动改写用户文件。修改后执行 `/waystonexppayment rules check`：状态为 `ACTIVE` 表示生效，`INERT` 表示尚未 opt-in，
`CONFLICT` 表示我方流体付款与 Shogi 原生经验扣费会同时成立，`CUSTOM_UNVERIFIED` 表示手写规则引用了无法静态核对的内容，
`ERROR` 表示配置或规则解析失败；报告还会列出与官方模板的差异。运行时若出现冲突，或已 opt-in 的规则存在解析错误，传送会被
阻断并通知管理员，而不是重复扣费或免费传送。附带规则保留了 Waystones 默认规则中的非经验成本：`damage_item(80)`（传送石碑耐久）
与 `cooldown_cost('inventory_button', $inventory_button_cooldown)`（快捷按钮冷却）；修改或关闭它们的方式与后果见
[`docs/26.2-Shogi规则集成.md`](docs/26.2-Shogi规则集成.md)。

### 整合包作者

一种流体只有被 `waystone_xp_payment:xp_fluid` 配方声明过，才算经验流体。模组为它测试过的流体自带声明，常规整合包不需要额外配置。下表是内置汇率，每一条都是用模组自带的兑换器实测得出的，不是估算：

| 流体 | 每桶经验值 |
|---|---|
| `create_enchantment_industry:experience` | 200 |
| `enderio:fluid_xp_juice_still` | 10 |
| `industrialforegoing:essence` | 10 |
| `cyclic:xpjuice` | 10 |
| `openblocks_reborn:xp_juice` | 10 |
| `beyonddimensions:xp_fluid` | 10 |
| `sophisticatedcore:xp_still` | 10 |

```json
{
  "type": "waystone_xp_payment:xp_fluid",
  "fluid": "create_enchantment_industry:experience",
  "xp_per_bucket": 200
}
```

```js
// kubejs/server_scripts/waystone_xp_payment.js
ServerEvents.recipes(event => {
  event.custom({
    type: 'waystone_xp_payment:xp_fluid',
    fluid: 'create_enchantment_industry:experience',
    xp_per_bucket: 200
  })
})
```

`xp_per_bucket` 表示一桶（1000 mB）该流体值多少经验值，因此填 `1000` 即为 1 mB 兑换 1 点经验值。在优先级更高的数据包中重复声明同一种流体，将覆盖先前的汇率，整合包就是通过这种方式修改价格；将 `xp_per_bucket` 填为 `0` 则会移除一条内置声明。匹配只认精确的流体 id：流动形态跟随其对应的静止 id，不查询标签。

完整契约（数据包之间如何互相覆盖、一种在任何地方都没有声明的流体将如何处理）见 [`docs/数据包契约-经验流体.md`](docs/数据包契约-经验流体.md)。该页同时列出了内置表中的全部流体；新增一条声明需要走什么流程，见 [`docs/SOP-内置默认数据包.md`](docs/SOP-内置默认数据包.md)：先确认精确 id，再实测一桶该流体究竟值多少经验值。

<!-- 付款顺序 -->
## 传送费用如何结算

点击目的地后，费用按以下顺序结算：

1. 先由出发地传送石碑下方的储罐支付；
2. 若出发地没有储罐，或该储罐内的流体不足以支付本次传送的全部费用，则不足部分由目的地传送石碑下方的储罐支付；
3. 若目的地储罐仍不足以支付不足部分，则由玩家自己的经验值支付剩余的不足部分；
4. 若依然不足，传送将被取消，且不会产生任何经验值与流体的消耗。

当所有可用储罐加上玩家自身经验仍不足以支付本次传送费用时，传送界面中的目的地条目会提前置灰；工具提示会说明储罐可覆盖的经验值，以及本次传送需要的经验值。点击传送时服务端会重新校验全部数据，因此过期的读数最多导致本次传送被拒绝，不会造成错误扣费。

若出发地储罐为空或不足以支付全部费用，目的地储罐将支付不足部分——但仅在 `remoteDestinationPayments` 开启时如此。玩家站在出发地时目的地区块通常尚未加载，模组不会为报价而加载它：服务端账本为每个储罐位置保留一行，目的地储罐按最后一次记录的内容报价并扣费。关闭该设置后，目的地储罐完全不参与付款，只能由出发地储罐与玩家经验承担。

玩家在界面中看到的报价与实际扣除的金额来自同一份服务端数据。界面打开期间，这些数值通过订阅推送更新：被管道抽走的储罐将在一秒内使其条目不可用；在玩家背后被灌满的储罐将重新使该条目可用，不需要重新打开界面。

<!-- 储罐界面 -->
## 储罐界面

右键储罐会打开它的界面。点击 `+ 添加自己` 会将玩家自己加入列表；点击 `+ 添加我的队伍` 会将玩家当前所在的每个队伍加入列表（玩家不在任何队伍时该按钮不可用）；模式按钮在白名单与黑名单之间切换。

若要添加其他玩家或队伍，点击过滤框并输入名称，列表将变为候选列表：在线玩家显示为蓝色，队伍显示为琥珀色。**点击只表示选中一行。** 要对选中的对象执行操作，需要打开它自己的菜单：右键该行，或点击行角落的 `···`，然后选择「加入列表」「移出列表」或「查看队伍成员」。输入只在客户端对已下发的数据做过滤，名称不会发送到服务端。按 `Esc` 每次退回一层。

储罐的所有者是放置该储罐的玩家。只有所有者，以及与所有者同属一个 FTB 队伍的玩家可以编辑这份列表；其他玩家可以看到相同的界面，但只能查看。

<!-- 命令 -->
## 命令

管理员（权限等级 2）可以对着储罐执行下列命令，也可以在控制台执行：

```
/waystonexppayment info
/waystonexppayment access mode <whitelist|blacklist>
/waystonexppayment access addplayer <名称>
/waystonexppayment access removeplayer <名称>
/waystonexppayment access addteam <队伍名>
/waystonexppayment access removeteam <队伍名>
```

26.2 另有两条管理 Shogi 规则 opt-in 的子命令（预览不写任何文件；`confirm` 写入前先备份）：

```text
/waystonexppayment rules check
/waystonexppayment rules migrate [confirm]
```

管理员权限与所有权是两回事：无论储罐属于谁，管理员都可以执行这些命令。

<!-- 兼容性 -->
## 兼容性

- 储罐按所在版本线暴露标准的方块流体处理器能力：1.20.1 Forge 为 `ForgeCapabilities.FLUID_HANDLER`，1.21.1 NeoForge 为 `Capabilities.FluidHandler.BLOCK`，1.21.11 与 26.2 NeoForge 为 `Capabilities.Fluid.BLOCK`（转移 API）。因此任何科技模组（Create、Mekanism、Thermal 等）的管道与储罐都可以向它灌液，不需要逐个模组适配。
- 储罐同一时间只盛装一种流体；未被声明为经验流体的流体将被拒绝。
- 声明了发光等级的流体将照亮储罐周围的区域；没有声明发光等级的流体不发光。
- 在 1.20.1、1.21.1、1.21.11 上，经验**等级**要求（Waystones `warpRequirements` 中的 `ExperienceLevelRequirement`）不在储罐的覆盖范围内，仍由玩家自行支付。Waystones 的默认配置只使用经验点数，不使用经验等级。
- 在 26.2 上，Waystones 改用 Shogi 规则取代类型化的 `warpRequirements`。等级成本（`shogi:xp_level_cost`）不会被拦截；本模组自带的规则把原生经验点数成本替换为 `waystone_xp_payment:fluid_payment`，优先从储罐支付，不足部分才扣玩家经验余额。其他 Shogi 成本效果（物品、饥饿等）仍由 Shogi 正常结算。详见 [`docs/26.2-Shogi规则集成.md`](docs/26.2-Shogi规则集成.md)。

<!-- 构建 -->
## 从源码构建

```bash
# 构建其他受支持版本线时，把 1.21.1 换成 1.20.1、1.21.11 或 26.2（26.2 需要 JDK 25）。
./gradlew :1.21.1:build             # jar 产物在 versions/1.21.1/build/libs
./gradlew :core:test :1.21.1:test   # 只运行单元测试
./gradlew :1.21.1:runServer         # 开发服务端冒烟测试（需要 run/ 下有 eula.txt）
./gradlew :1.21.1:runClient
```

构建对离线环境友好：`GRADLE_USER_HOME` 可以指向预先准备好的缓存目录，`--offline` 可用。

<!-- 参与开发 -->
## 参与开发

欢迎提交 issue 与 pull request，尤其欢迎实测过某种流体真实汇率的整合包作者。

提交 pull request 之前，请先完成以下几件事：

1. 如果改动大于修正错别字，请先开 issue，让方案先达成一致。
2. 对你改动的每条版本线运行 `./gradlew :<minecraft>:build`（例如 `./gradlew :1.21.1:build`），必须通过，包括其中的单元测试。
3. 保持改动自洽：一个分支、一个 pull request、一篇 `docs/变更记录/`。
4. 不要直接提交到 `main`。

有两个守卫被特意设计为失败时非常显眼，请不要移除：`MixinShadowPolicyTest` 检查每个 mixin 的 `@Shadow` 是否仍与其目标类匹配；`LangKeysTest` 检查两个语言文件是否使用相同的键与相同的参数。

<!-- AI 声明 -->
## AI 生成内容声明

本项目采用一套固定的 AI 辅助开发流程，并设有明确的质量门禁。

**分工。** 仓库所有者作出全部设计与验收决策。AI 编码代理（DeepSeek Harness）负责编写代码、文档与提交信息。任何内容都要经所有者审阅后才会合并。

**代码质量约束。** 一次改动在合并之前必须通过四道门：编译、单元测试（1.21.1/1.21.11/26.2 为 25 个套件、149 个测试，1.20.1 为 143 个测试，其中包含上面提到的两个守卫）、在开发服务端上执行的 RCON 冒烟测试，以及在真实整合包中的试玩。任何一道门失败都会拒绝合并；在本项目中，「先合并、以后再修」不是一个选项。

**项目管理纪律。** 提交是原子化的，并使用约定前缀；文档与它所描述的代码在同一次改动中更新。设计与验收始终由人决定：AI 负责实现，每一处改动在落地前都由人审阅。

**可维护性约束。** 模块边界保持明确，模块之间通过事件或窄接口通信。优先使用配置、数据包或 KubeJS，而不是硬编码 Java。领域词汇与注释在全仓保持一致。核心逻辑的改动必须附带测试；已知的技术债记录在 [`docs/问题修复清单.md`](docs/问题修复清单.md) 中，而不是隐藏起来。

<!-- 许可证 -->
## 许可证

MIT，见 [LICENSE](LICENSE)。
