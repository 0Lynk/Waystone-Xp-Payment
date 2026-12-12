<!-- Template credit: https://github.com/othneildrew/Best-README-Template -->

<br />
<p align="center">
  <a href="https://github.com/0Lynk/Waystone-Xp-Payment">
    <img src="docs/img/tank.png" alt="经验流体储罐" width="120" height="120">
  </a>

  <h3 align="center">Waystone XP Payment</h3>

  <p align="center">
    让一罐经验流体为你的一次次传送石碑旅行买单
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
  <img src="https://img.shields.io/badge/Minecraft-1.21.1-informational" alt="Minecraft 1.21.1">
  <img src="https://img.shields.io/badge/NeoForge-21.1.x-informational" alt="NeoForge 21.1.x">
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
        <li><a href="#玩家安装">玩家安装</a></li>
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

[Waystones](https://github.com/TwelveIterations/Waystones) 会向每位旅行的玩家收取传送费用。在服务器上，这让经验变成一种
**个人资源**：每个人刷自己的经验，刷怪塔的经验付不了别人的路费，而一个公共枢纽也没办法用基地的存量供所有人使用。

Waystone XP Payment 把这笔开销变成**公共的、可自动化**的资源。一座储罐放在传送石碑下方，传送费用就从罐里支付。

- 一罐可以供养一个基地、一个传送枢纽，或整张共享网络；
- 任何科技模组的管道、泵和储罐都能通过 NeoForge 标准流体能力给它供液；
- 谁能从池子里取用，可以按玩家、按 FTB 队伍分别授权；
- 一种流体值多少经验由数据包决定，整合包改价不需要动 Java 代码。

<!-- 支持的版本 -->
## 支持的版本

| Minecraft | Waystone XP Payment | 支持状态 |
|-----------|---------------------|----------|
| 1.21.1    | 1.0.x               | ✅       |
| 1.20.x    | —                   | ❌       |
| 其他版本  | —                   | ❌       |

- ✅ - 在支持范围内，是当前活跃版本，会收到全部修复与新功能。
- ❌ - 不支持；这个版本没有对应构建产物。

本模组面向 NeoForge **21.1.x** 与 Waystones **21.1.45 及以上**（在 21.1.46 上构建并测试）。

<!-- 快速开始 -->
## 快速开始

### 玩家安装

1. 为 Minecraft 1.21.1 安装 NeoForge 21.1.x。
2. 安装 [Waystones](https://modrinth.com/mod/waystones) 21.1.45 及以上；Balm 会随它一起装上。
3. 把 [releases](https://github.com/0Lynk/Waystone-Xp-Payment/releases/latest) 里的
   `waystone_xp_payment-<版本>.jar` 放进 `mods` 文件夹。

同一个 jar 同时服务客户端与服务端。建议客户端也装：储罐界面、工具提示和置灰的传送条目都在客户端侧生效。

可选：[FTB Teams](https://www.curseforge.com/minecraft/mc-mods/ftb-teams-forge)，用于按队伍授权。

用法：放下一个**经验付款储罐**，把传送源**直接放在它上面**——传送石碑、传送板、传送门、共享之石都可以。用被接受的
付款流体把罐子灌满（任意管道，或手持桶），然后照常传送。右键储罐打开界面；**潜行**右键则不会打开，所以你可以放心地
接管或者往上盖方块而不弹界面。

### 服务器管理员

储罐内容只存一份，在 `world/data/waystone_xp_payment_ledger.dat`（同时写一份 `_mirror.dat` 副本）。付款扣的就是这个文件，
所以请把它和世界一起备份：罐里的液体**只存在这里**——单独复制区域文件带不走它。

`config/waystone_xp_payment-common.toml`：

```toml
[payment]
  skipPaymentInCreative = true

[tank]
  capacityMb = 16000               # 16 桶，上限；已有存档保持它自己记录的值
  allowBucketInteraction = true
  # 允许账本代付 *目的地* 的储罐，即使它的区块未加载
  remoteDestinationPayments = true
```

> **注意**
> 汇率不在这里配置。一种流体值多少经验是数据包的问题，这样整合包可以自带一套数字，别的模组新增的流体也不必等新版本
> 就能定价。

### 整合包作者

一种流体只有被 `waystone_xp_payment:xp_fluid` 配方声明过，才算经验流体。模组为它测试过的流体自带声明，普通玩法不需要
额外配置。以下是内置汇率，每一条都是用模组自己的兑换器实测出来的，不是猜的：

| 流体 | 每桶经验 |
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

`xp_per_bucket` 代表一桶（1000 mB）该流体值多少经验，所以 `1000` 表示 1 mB = 1 XP。在更高优先级的数据包里重复声明同一种
流体会**覆盖**先前的汇率——整合包改价就是这么做的——而 `"xp_per_bucket": 0` 则会移除一条内置声明。只匹配精确的流体 id；
流动形态跟随它对应的静止 id，不查标签。

完整契约（数据包之间如何互相覆盖、一种哪儿都没声明的流体会怎样）见
[`docs/数据包契约-经验流体.md`](docs/数据包契约-经验流体.md)。那一页也列出了内置表里的流体，
[`docs/SOP-内置默认数据包.md`](docs/SOP-内置默认数据包.md) 则说明新增一条要走什么流程（先确认精确 id，再实测一桶到底值
多少经验）。

<!-- 付款顺序 -->
## 传送费用如何结算

点击目的地时，费用按这个顺序结算：

1. 你**出发地**石碑下方的储罐；
2. 它付不下的部分，由**目的地**石碑下方的储罐补足；
3. 两边都缺的，由**玩家自己**补；
4. 如果连这样都不够，传送被取消，且**不消耗任何东西**。

当罐子付不起这一趟时，目的地条目会提前置灰，工具提示会说明罐子覆盖多少、这趟需要多少。点击时服务端会重新校验全部
数据，所以过期的读数最多让你白点一次，绝不会让你被多扣钱。

如果出发地的罐子是空的或不存在，模组会去找目的地石碑下方的罐子——`remoteDestinationPayments` 就是为此而设，因为站在
出发地时目的地区块通常没有加载。回答这个问题不需要加载任何区块：服务端维护着一份账本，每个罐子位置一行，所以目的地
的储罐可以按它最后一次记录的内容被报价和扣费。

你看到的报价与实际扣除的金额来自同一份服务端数字，通过订阅在界面打开期间推送。被管道抽干的罐子会在一秒内让条目置灰，
在你背后被灌满的罐子则会重新点亮，不需要重开界面。

<!-- 储罐界面 -->
## 储罐界面

右键储罐打开界面。`+ 添加自己` 会把你自己加进去，`+ 添加我的队伍` 会把你当前所在的每个队伍加进去（不在任何队伍时按钮
不可用），模式按钮在「白名单」与「黑名单」之间切换。

要添加别人，点击过滤框并输入：列表会变成候选——在线玩家（蓝色）与队伍（琥珀色）。**点击只是选中一行**。要对它做事得
打开它的菜单：右键该行，或点它角落的 `···`，再选 *加入列表*、*移出列表* 或 *查看队伍成员*。输入只在客户端过滤已经拿到
的数据，名字不会传到服务端。`Esc` 每次退出一层。

储罐的所有者就是放置它的玩家；只有所有者，以及与他同属一个 FTB 队伍的玩家可以编辑列表。其他人看到同样的界面，但只能
查看。

<!-- 命令 -->
## 命令

管理员（权限等级 2）可以对着储罐使用这些命令，也可以在控制台执行：

```
/waystonexppayment info
/waystonexppayment access mode <whitelist|blacklist>
/waystonexppayment access addplayer <名字>
/waystonexppayment access removeplayer <名字>
/waystonexppayment access addteam <队伍名>
/waystonexppayment access removeteam <队伍名>
```

管理员权限与所有权是两回事：无论这罐子属于谁，管理员都能用。

<!-- 兼容性 -->
## 兼容性

- 储罐暴露标准的 NeoForge `Capabilities.FluidHandler.BLOCK`，所以任何科技模组（Create、Mekanism、Thermal……）的管道
  与储罐都能给它灌液，不需要逐个模组适配。
- 储罐同一时间只装一种流体；未被声明为经验流体的液体会被拒绝。
- 声明了发光等级的流体会照亮罐子周围；没有声明的则不发光。
- 经验**等级**要求（Waystones `warpRequirements` 里的 `ExperienceLevelRequirement`）不在储罐覆盖范围内，仍由玩家自付。
  Waystones 的默认配置只使用经验点数。

<!-- 构建 -->
## 从源码构建

```bash
./gradlew build        # jar 产物在 build/libs
./gradlew test         # 只跑单元测试
./gradlew runServer    # 开发服务端冒烟测试（需要 run/ 下有 eula.txt）
./gradlew runClient
```

构建对离线友好：`GRADLE_USER_HOME` 可以指向预置的缓存目录，`--offline` 可用。

<!-- 参与开发 -->
## 参与开发

欢迎提 issue 和 pull request，尤其是实测过某种流体真实汇率的整合包作者。

开 PR 之前：

1. 比错别字更大的改动先开 issue，让方案先达成一致。
2. 跑 `./gradlew build`，必须通过，包括单元测试。
3. 保持改动自洽：一个分支、一个 PR、一篇 `docs/变更记录/`。
4. 不要直接提交到 `main`。

有两个守卫是故意会大声失败的，请不要移除：`MixinShadowPolicyTest` 检查每个 mixin 的 `@Shadow` 是否仍与其目标类匹配，
`LangKeysTest` 检查两个语言文件是否都有相同的键与相同的参数。

<!-- AI 声明 -->
## AI 生成内容声明

本项目采用一套固定的 AI 辅助开发流程，并设有明确的质量门禁。

**分工。** 仓库所有者做全部设计与验收决策。AI 编码代理（DeepSeek Harness）编写代码、文档与提交信息。未经所有者审阅，
任何东西都不会被合并。

**代码质量约束。** 一次改动在可以合并前必须通过四道门：编译、单元测试（当前 26 个套件、164 个测试，含上面两个守卫）、
开发服务端上的 RCON 冒烟测试，以及在真实整合包里的试玩。任何一道门失败就拒绝合并；「先合再修」在这里不是选项。

**项目管理纪律。** 提交是原子化的并使用约定前缀，文档与它所描述的代码在同一次改动中更新。设计与验收始终由人决定；AI
负责实现，每一处改动落地前都由人审阅。

**可维护性约束。** 模块边界保持明确，模块之间通过事件或窄接口通信。优先使用配置、数据包或 KubeJS，而不是硬编码 Java。
领域词汇与注释在全仓保持一致。核心逻辑的改动必须带测试，已知技术债写在
[`docs/问题修复清单.md`](docs/问题修复清单.md) 里，而不是藏起来。

<!-- 许可证 -->
## 许可证

MIT。见 [LICENSE](LICENSE)。
