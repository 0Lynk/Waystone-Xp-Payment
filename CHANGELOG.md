# Changelog

All notable changes to this project are documented here.

## 1.0.9 - 2026-12-13

### 变更

- 把 14 个纯逻辑类抽到独立子工程 `core`（包名不变，主工程 import 零改动），并把 12 个对应测试移入该模块；产物仍是单个 jar。
- 新增平台边界门禁：`:core:coreBoundary` 与 `config/checkstyle/checkstyle-core.xml` 禁止 core 引用 `net.minecraft` / `net.neoforged` / `net.blay09` / `dev.ftb` / `org.spongepowered`。
- 新增架构决策记录 `docs/架构/多版本多加载器架构决策.md`：采用 Waystones 的 `common + 每加载器薄壳` 结构、Stonecutter 版本矩阵、老线分支消费 core。

### 说明

- 无用户可见行为变化；测试总数 164 不变（根 75 + core 89）。
- 本轮只验证编译、单测与 jar 内容，未启动客户端验证 core 作为工程依赖被加载（安排在阶段 1）。
## 1.0.8 - 2026-12-12

- 付款改为三段式：源罐 → 目的罐 → 玩家经验；都补不足则拒绝传送且不消耗任何流体与经验。
- 客户端预览按「所有候选罐池之和 + 玩家经验」判定，两个半满罐不再被误判为付不起。
- Checkstyle 接入构建（5 个 error 已清、6 条复杂度 warning 记为债务）；MissingSwitchDefault 按仓内约定降级。
- 文档回正：汇率只由数据包决定（README）、design.md 命令名与状态提示、CHANGELOG 授权范围改为 64 条上限。
## 1.0.7 - 2026-12-12

### 修复

- 罐子界面现在会因为**走远（超过 8 格）**或**罐子被拆**而自动关闭。此前 `bind()` 从未被调用，`stillValid` 恒为 true，
  界面可以停在任意距离上继续操作（旧评审 P1-4 / §4）。

### 内建检查

- 新增 `sourceLint` 任务并挂到 `check`：禁 `System.out`、禁 `printStackTrace`、禁通配 import、行宽 120、
  禁 tab、禁空 catch。首次运行清出 5 处超宽行，已折行。
- `config/checkstyle/checkstyle.xml` 一并入库，供能拉到检查器 jar 的环境使用（本机网络在 13 MB 的
  checkstyle jar 上停滞，插件未接入构建）。
- 删除死代码 `PaymentSplit.isNoop()`（仅测试引用）。
## 1.0.6 - 2026-12-12

### Fixed
- 权限口径回正：`AccessList.allows()` 没有所有者例外，而 `canEdit()` 有。白名单模式下「空列表 + 放置者」求值为拒绝，于是罐子能编辑、却不能用罐里的经验给放置者自己的传送付钱，界面表现就是按钮一直灰。现在放置与首次认领时会把所有者加进白名单；黑名单模式不加，那里的同一条反而是唯一的拒绝来源。
- `XppSettings` 的静默回落改为 WARN：配置未注册时仍使用内置默认值，但日志会写出生效值，配置键改名不再无声无息。
- `client/XpPaymentTankRenderer` 的 `TextureAtlas.LOCATION_BLOCKS`（1.21.1 已弃用）改用 `InventoryMenu.BLOCK_ATLAS`。
- `net/TankPaymentAccess` 的类 javadoc 与实际策略相反（写着未知视为允许，代码是拒绝），已改写。
## 1.0.5 - 2026-12-12

### Fixed
- 访问列表加上 64 条上限。列表原来没有上限，而账本每行都存整份列表、每罐一行、上限 4096 行，巨量玩家服上会按 条目×罐数 放大成数百 MB 的常驻内存。现在第 65 条起被拒绝，编辑者会收到提示；已存在的条目和旧存档里的超限列表都不受影响。共享给大规模人群请用队伍条目，一个队伍只占 1 条。
## 1.0.4 - 2026-12-12

### Fixed
- 空储罐不再在账本里留行：放置储罐本身就写行，4096 行上限因此可以被一排空罐填满，让真正在用的罐子失去"区块未加载也能付款"的能力。空罐对任何人都是 0 经验，行没有信息量，现在排空即回收，灌液即重建。
## 1.0.3 - 2026-12-12

**The tank saves its contents again (as a mirror), and a whitelist that names an unresolvable team no longer admits
everyone.**

### Fixed

- `/data get block <tank>` shows the tank's fluid again. 1.0.1 dropped `Fluid` from the block entity's saved tag,
  which made the tank unreadable in game and broke the documented verification method for fills, capacity trimming
  and save round trips. The tag is a **mirror**, not an authority: a ledger row still wins on load, so it cannot
  resurrect fluid a payment already spent. `/data merge block <tank> {Fluid:…}` still does not fill a tank — the row
  wins on the next load.
- A tank whose access list is a whitelist naming a team is no longer payable by everyone when the team mod cannot
  answer. 1.0.0 added a "team system unavailable, so allow" escape; a whitelist that cannot be resolved admits
  nobody (`AccessList.allows` ends on `whitelist == listed`).

### Notes

- The client still falls back to the vanilla player-experience rule while it has no answer from the server. The
  owner confirmed this is the intended behaviour on 2026-12-12: a one-frame wrong light is acceptable, a permanently
  grey entry is not.

## 1.0.2 - 2026-12-12

**A loaded tank now answers for itself, and every tank payment leaves an audit line. The built-in rate table is
unchanged.**

### Fixed

- **A payment no longer reads the smaller of the tank and its ledger row.** 1.0.1 made a loaded tank publish on
  every contents change, which turns the row into a copy of that tank - and once a row is a copy it can also be a
  *stale* copy, from an earlier fluid or from a fill only the tag saw. Taking the smaller of the two billed zero mB
  for a full tank, which is how a tank could pay nothing while its neighbour paid every trip. While the chunk is
  loaded the tank is authoritative; the row answers only for a tank that cannot answer for itself.
- **A payment publishes the loaded tank's contents before quoting**, so the row cannot lag behind a fill either.

### Added

- One INFO line per tank payment: cost, planned mB, drained mB, XP actually charged, and whether the loaded tank
  or the ledger answered. A tank's contents exist in two copies, so "the fluid was not taken" is undecidable
  without saying which copy answered.

### Notes

- The built-in `xp_per_bucket` values are the table the README documents (200 for Create Enchantment Industry, 10
  for the rest). They are pack data, not code: a pack reprices a fluid by declaring it. This release deliberately
  changes none of them.

## 1.0.1 - 2026-12-12

**A tank's contents now live in one file, so an interrupted save can no longer refund a payment or empty every tank.**
No protocol change: 1.0.0 clients work unchanged.

### Changed

- **The ledger is the only durable copy of a tank's contents.** The block entity no longer writes its fluid to the
  world file; it publishes to `waystone_xp_payment_ledger.dat` and re-hydrates from it on load. Two files that can
  disagree after a crash are now one.
- **The ledger is written twice**, to `…_ledger.dat` and `…_ledger_mirror.dat`, each carrying the revision it was
  written at. On load the newer readable copy wins and repairs the older one, so a save cut off mid-write no longer
  reads as "every tank is empty".
- **A ledger row always wins over the tank's saved tag** (it is the only writer now). Worlds from 0.6.x and before,
  which kept the fluid in the tag and have no ledger, are seeded from that tag once.
- **A payment reads the smaller of the tank and the ledger row** when both are available, so a chunk that loads
  between the check and the drain cannot be billed for fluid a pipe already took.
- **Sneaking and right-clicking a tank no longer opens its screen**, matching the convention that sneaking means
  "do not open that"; buckets still fill and drain, and a block in hand still lands on the top face.

### Notes

- `/data get block <tank>` no longer shows a `Fluid` key, and `/data merge block <tank> {Fluid:…}` no longer fills
  one: both go through the tag the ledger now overrides. Fill through a pipe, a bucket, or any mod's fluid handler.
## 1.0.0 - 2026-12-12

**This release replaces the payment engine and breaks the network protocol (5 -> 6).** Update client and server
together; a 0.6.x client gets no quotes from a 1.0.0 server and will offer every destination as "click and see".

### Changed

- **One authoritative ledger replaces the client-side preview.** The 0.6.x line decided whether a warp entry was
  payable from a 250 ms hint cache on the client, while the tank itself (possibly in an unloaded chunk) stayed on the
  server. Every fix in that line was a patch on the split: shrinking the TTL, re-resolving the paying tank per frame,
  treating a missing answer as permission, remembering slots the client had seen, dropping stale answers by revision.
  Those patches caused each other. The server now keeps a revisioned `waystone_xp_payment_ledger` `SavedData` with one
  row per tank position (amount, revision, access list); the tank block entity is a writer and a cache of that row and
  reconciles against it on chunk load; the client subscribes to the tanks its screen shows and paints from the same
  numbers the server will settle with.
- **No chunk loading on settlement.** `remotePaymentChunkLoadsPerTeleport` is gone: the payer is resolved from the
  loaded block entity when there is one and from the ledger row otherwise. `remoteDestinationPayments` now means "the
  ledger may pay for a tank whose chunk is not loaded".
- **Greyed-out entries recover on their own.** A tank moved one block down, broken and rebuilt, drained by a pipe or
  refilled while you were away all reach the screen through the subscription instead of a timer, so an entry no longer
  stays grey for the rest of the session.
- **The settlement and the quote use one code path.** Deduction goes through the ledger and rolls back through it when
  a later requirement refuses the warp, so a failed teleport can no longer leave a tank short.

### Removed

- `XppTankHints`, `TankPoolIndex`, `HintAccessRule`, `XppTankHintPayload`, `XppTankHintQueryPayload` and their tests.
  The per-frame payer resolution, the "no answer means yes" fallback and the stale-slot memory they supported no longer
  exist because nothing has to guess any more.

### Fixed

- **The button follows the tank while the list is open**: a pipe draining the tank used to move the button up to five
  seconds late, and a tank that got its first bucket of XP after the list opened never lit up at all.
- **A remote tank is quoted even when its chunk is not loaded**, which is what makes a destination you have not
  visited yet usable from a tank you left behind.

## 0.6.2 - 2026-11-01

### Added

- **Glowing fluids light the tank and the room**: the block now reports the light level of the fluid it holds, and the
  surface is drawn at full brightness when that level is above zero. Before this every fluid was shaded by the light
  of the surrounding blocks, so an experience fluid that glows in an Ender IO or Create tank looked dull here.
- **The fluid inside the tank is visible**: a block entity renderer draws the top face and the four sides from the
  fluid's own still sprite, so water and lava keep their animation and every fluid keeps its tint. The surface eases
  towards the real level over about half a second (Create does the same; Ender IO does not), and the side texture is
  anchored at the bottom instead of being squashed into the visible band.

### Changed

- **The tank is no longer a solid cube**: it now has a model - twelve frame pieces around six panes of glass, drawn
  with `cutout` so the glass is see-through from both sides. The panes span the full inner opening and tuck into the
  frame instead of floating inside it. Both textures are drawn by the owner; the glass art holds two 14x14 squares -
  one for the four sides, one for the lid and floor - and the model samples each where it was drawn.
- **The tank no longer blocks the light of its neighbours**: the block is registered with `noOcclusion()`. Without it
  the game treated the tank as a full cube and dropped every face touching it, so looking down through the glass floor
  showed the void instead of the block underneath.
- **The item model now inherits display transforms**: the block model parents `minecraft:block/block`, so the tank
  sits correctly in the inventory, in the hand and on the ground. The old model had no parent at all, which is why the
  item rendered at whatever rotation the renderer fell back to.
- **The mod has its own icon**: the list entry used a placeholder image; it now shows a render of the tank.

### Fixed

- **The fluid surface no longer shows its back**: the four side quads were wound clockwise as seen from outside, so
  the front face pointed into the tank and the sprite read mirrored - you saw the back of the texture from outside and
  the front from inside. The `u` coordinates ran the wrong way along the walls for the same reason. Neither mistake
  hid the surface, because the fluid is drawn without culling, so it only showed up to the eye. `TankFacesTest` now
  pins both the winding and the direction the sprite runs.

## 0.6.1 - 2026-10-31

### Fixed

- **Beyond Dimensions and Sophisticated Core are priced at 10 XP per bucket**: both shipped as placeholders at 1000
  because nobody had measured them. Measured against the same exchanger that produced the other cheap fluids, they
  are worth a full bucket per 10 XP, like Ender IO. Every fluid in the built-in table now has a measured rate behind
  it, and `BuiltinDeclarationsTest` pins these two numbers so a digit change cannot slip through unseen.

### Changed

- **The teleport tooltip says "paid from the tank", not "from the tank below"**: the paying tank can sit under the
  destination, so naming a direction was wrong half the time.
- **One second line instead of two**: the line under that cost used to change shape - nothing at all when the tank
  covered the trip, "the tank covers X of Y (N mB short)" when topping up would help, and "covers at most X; the rest
  is yours" when the fare was beyond a full tank. All three are now the single sentence "the tank covers X XP of the
  Y XP this trip needs", grey when it covers the trip and red when it does not, on both the preview and the server's
  own requirement.

### Notes

- No datapack or config change is needed to upgrade: rates are looked up when a tank is read, so the corrected prices
  apply the moment the jar is swapped. Existing tanks keep their fluid.
- The shortfall hint ("N mB short, top the tank up") is gone with the merge into one sentence. Both numbers still sit
  in the line, so the gap stays readable by subtraction.

## 0.6.0 - 2026-10-31

### Changed

- **Every command reply is translated**: `/waystone_xp_payment access ...` used to answer in hard-coded English while
  the rest of the mod spoke the player's language. All nine replies (tank summary, legacy entries, per-player and
  per-team lines, mode change, add/remove confirmations) are lang keys now, and the tank summary reuses the same
  "Whitelist"/"Blacklist" words the GUI shows instead of a second set of terms. A `LangKeysTest` reads both lang
  files back and fails the build when a key exists on one side only, when a line asks for a different number of
  arguments than its translation, when English carries Chinese, or when a Chinese line was never translated.
- **`access.add_team` in English says "+ Add my team"** again, matching the Chinese "+ 添加我的队伍"; the earlier
  "+ Add teams" read as if it added every team at once.
- **The tank holds 16 buckets instead of 4, and 16000 mB is now the ceiling**: a tank is a wallet, not a storage
  block, and a fare capped at 27 XP is worth 2700 mB of a 10 XP/bucket fluid. **If you already have a config file,
  set `capacityMb = 16000` there yourself** - NeoForge never rewrites a value that is already present, so the new
  default only reaches fresh installs. Capacity is not stored in the world: tanks pick the value up when their block
  entity is rebuilt (re-enter the world or restart the server), and the fluid inside is kept. A config that used to
  allow up to 1,000,000 mB is clamped
  to 16000 on load.
- **A tank that cannot cover a trip now says which of two things is wrong**: if the missing fluid still fits, the
  tooltip keeps "(%s mB short)" — topping the tank up fixes it. If the fare is beyond what a full tank is worth (only
  possible once `max_xp_cost` is raised past a full tank's value), it says how much the tank covers and that the rest
  is the player's to pay, instead of sending someone to fill a tank that is already full.
- **Fluid rates now come from a datapack, not from the config file**: a `waystone_xp_payment:xp_fluid` recipe is the
  only way to teach the mod that a fluid is experience, and it now speaks **XP per bucket** (`xp_per_bucket`, a
  decimal) instead of millibuckets per XP. The old unit could not express a fluid worth more than 1 XP per mB, and a
  rounded rate there over- or undercharged every teleport without a single log line. The mod ships declarations for
  the fluids it has been tested against, so existing setups keep working.
- **Network protocol 4 -> 5**: the rate on the wire changed unit with the datapack format, so server and clients must
  run the same version.
- **Built-in rates corrected against measurement**: Create: Enchantment Industry's liquid experience is worth
  **200 XP per bucket**, not 1000 - measured as 10 XP for 50 mB. Six more fluids sit at 10 XP per bucket (10 XP for a
  full bucket): Industrial Foregoing `essence`, Cyclic `xpjuice`, OpenBlocks Reborn `xp_juice`, Ender IO
  `fluid_xp_juice_still`, Beyond Dimensions `xp_fluid` and Sophisticated Core `xp_still`. A tank of Create liquid
  experience therefore pays a fifth of what it paid in 0.3.x; raise the rate in a datapack if your pack prices it
  differently.
- **Still/flowing variants resolve in three naming styles**: `x` / `flowing_x`, `x_still` / `x_flowing` and
  `x_flowing` / `x_still`. Ender IO and Sophisticated Core use the suffixed pair, which previously fell through and
  left a tank holding the flowing variant worthless.

### Fixed

- **A fluid is now identified by the fluid object, not by its id string**: `FluidIds.canonical` asks a
  `FlowingFluid` for its still form (`getSource()`), which is the only answer that cannot be wrong. Name matching
  stays as the fallback for fluid implementations that are not `FlowingFluid`. Nothing in the payment path compares
  raw ids any more.
- **Tanks store the still form**: a pipe pouring `...:flowing_experience` into a tank no longer leaves it holding a
  fluid that no datapack declared. Tanks saved by older versions are rewritten in place on load; amount and XP value
  are unchanged, and the tank's own drain side still hands out whatever it stores.
- **A grey entry now says why in numbers**: when the tank cannot cover a trip, its tooltip adds how much the tank is
  worth, how much the trip costs, and how many mB are missing. A tank of a 10 XP/bucket fluid holding 1000 mB is worth
  10 XP, not 1000, and that is now visible instead of looking like a broken tank. One `PoolQuote` computes the split
  for the button, the tooltip, the tank screen and the bill, so they cannot disagree.
- **Datapack declarations are attributed to the pack they came from again**: `sourcePackOf` was building
  `data/<ns>/data/recipe/...`, which never matched, so every declaration logged `via unknown:` and pack priority fell
  back to recipe-id order.
- **The server's "cannot pay" warning reports mB, not a guess**: it used to suggest the fluid was undeclared even when
  a declared fluid simply held less than one XP's worth.

### Removed

- **`fluidConversions`, `mbPerXp`, `acceptUndeclaredFluids` and `acceptExperienceNamedFluids` are gone** from
  `config/waystone_xp_payment-common.toml`; a rate read from a config file could disagree with the datapack the
  server actually runs. Tags are no longer a way to declare a fluid either - only exact ids, with flowing variants
  following their still id. A pack that relied on `#c:experience` must declare the fluids it cares about.
- **Name guessing is gone**: a fluid whose id contains "xp" or "experience" is no longer accepted on that basis.

### Known limits

- A tank of a fluid that no pack declares is worth nothing and cannot pay; the fluid stays in the tank, the player
  pays from their own experience, and the server logs one warning per attempt with the fluid that was rejected.
- A tank that already holds such a fluid when a server upgrades keeps the fluid but cannot spend it, contrary to the
  design note that expected it to be cleared.
- The stored pool index of a pre-upgrade world is converted on load, so a remembered distant tank stays quotable.

## 0.3.0 - 2026-10-17

### Added

- **Remote destination tanks pay too**: a tank directly below the *destination* waystone now counts as a payer even
  when its chunk is not loaded. The server keeps a slot index of the tank positions it has seen (pool amount and
  conversion rate only, 30-second freshness) and answers the client's question about the destination slots, so the
  teleport buttons no longer go dark just because nobody has loaded the far end yet. The server still performs the
  real split on teleport, and a payout that the index could only estimate is re-checked against the loaded tank.
- **No quote without permission**: every tank hint carries an access state - allowed, denied, or unknown. A player
  who may not use a tank is told so and gets no pool amount at all; the client treats "denied" as "not a payer",
  so a locked tank can no longer light up a teleport button that the server would have refused.
- **Mod icon**: `src/main/resources/waystone_xp_payment.png` - the file `META-INF/neoforge.mods.toml` has pointed
  `logoFile` at since the first release but which had never existed. Mod lists and the mod-detail screen show it now.
  The artwork is built from the mod's own in-game textures: the 16x16 tank block texture is projected onto the
  three visible faces of an orthographic cube (front as drawn, top x1.12, right x0.72), sitting on one 16x16 frame
  of the experience fluid's `experience_still.png` (2x scaled, tiled, dimmed to 0.8). It is reproducible:
  `node tools/make_icon.mjs <output.png>` rebuilds the 256x256 PNG - no dependencies, because the fluid frame is
  embedded in the script while the block texture is read from the repository.

### Changed

- **Network protocol 3 -> 4**: the tank hint gained its access field, so server and clients must run the same
  version. A 0.2.0 client is refused at the handshake instead of misreading the packet.
- **One name chain**: the access list and the team member list now share `PlayerNames` - live name, then the name
  the profile cache remembers after logout, then the first eight characters of the id. Blank names count as no
  name, so a row can no longer render as an empty line.
- **One place for wire limits**: list sizes, hint counts and text lengths are capped in `XppWireLimits` and applied
  when the packet is built, not only when it is read.

### Fixed

- An operator (permission level 2) opening somebody else's tank got every button greyed out: the server accepted the
  edit while the screen had been told otherwise. Both sides now ask the same `canEditOrOp` rule.
- A member of the access list who logged off turned into a raw 36-character UUID on their row; they keep their name.
- One malformed UUID in a stored list no longer makes the whole list unopenable - the bad entry is dropped and
  logged, and the remaining entries still load.
- Packet readers reject counts and sizes above their limits before allocating, so a hostile or corrupt packet
  cannot make the client reserve an unbounded array.
- A tank loaded from a world whose `capacityMb` had been lowered is clamped on load instead of silently holding
  more than it can, and the repeated warnings for the same broken entry were reduced to one line each.
- The remote-destination design document no longer contradicts the code in three places, its two dead references
  are gone, and the fix list's line numbers point at the code they describe again.

### Compatibility

- Minecraft 1.21.1 with NeoForge 21.1.x.
- Waystones **21.1.45 or newer**.
- FTB Teams and KubeJS are optional.
- **0.3.0 changes the network protocol**: a 0.3.0 server refuses a 0.2.0 client and the other way round. Update the
  server and every client together.
- **Upgrading from 0.2.0** needs no world or config migration: the new data is either a network field or a cache the
  server rebuilds by looking at tanks, and no saved data changed shape.

### Known limitations

- The remote preview can only repeat what the index last saw. A tank whose chunk has been unloaded for longer than
  the freshness window is priced from a stale amount, so the final split can differ from what the button promised
  by one purchase.
- Editing or reading a tank still has no range check: a screen that was opened next to a tank keeps working after
  the player is teleported away. Planned for the next round.
- A team row for a team the viewer is not in still falls back to the full team UUID - FTB Teams has no name cache
  to ask.
- The FTB Teams member panel and the payload-registration handshake have still not been exercised on a machine with
  FTB Teams installed.

### Tests

- 101 unit tests (0.2.0: 55), including the hint's three access states, the access decision, the wire caps, the
  pool-amount choice, the name chain and the edit rights.

## 0.2.0 - 2026-10-11

### Added

- **Owner-gated access list**: a tank remembers the player who placed it (NBT `XppOwner`/`XppOwnerName`). Only that
  player, a player who shares an FTB team with them, or an operator (permission level 2) may change the list; the
  screen says whose tank it is and opens read-only for everybody else. A tank placed before this release (or by
  something that is not a player) has no owner yet: it stays editable until the first successful edit, which
  claims it for whoever made it, and that player is told so.
- **UUID-backed access list**: players and teams are stored as UUIDs (`playerUuids`/`teamUuids`, int-array NBT)
  instead of names, so renaming a player or a team no longer breaks an entry. The server accepts a player entry
  only for the sender's own UUID, and a team entry only for a team the sender is actually in. Entries saved by an
  older version by name are kept as read-only legacy entries and still grant access (matching order: player UUID,
  then the UUID of the team they are in, then the legacy name).
- **In-screen picker**: focusing the filter box turns the list into candidates - online players (blue) and teams
  (amber). The client only filters what the server sent and submits the UUID that came with the row, so a typed
  name is never parsed on the server.
- **Row menu**: every row has a menu (right-click it, or click the `···` at its right end) with *Add to list*,
  *Remove from list* and *View team members*. A left click only selects a row, so no single stray click can remove
  an entry any more; an item that cannot be used stays visible but disabled rather than disappearing.
- **Team member panel** (*View team members*): lists a team's members and how many of them are online. Teams are
  read from FTB Teams reflectively; offline names come from the server's profile cache, falling back to the first
  eight characters of the UUID. The panel tells loading, empty, "the server has no team mod", "that team no longer
  exists", "not allowed" and "timed out" (the last one with a click-to-retry) apart.

### Changed

- **Localisation**: every user-visible string the mod adds is now a translation key - 46 of them, in `en_us` and
  `zh_cn` alike. (The 0.1.0 access screen was hardcoded English; the English-only limitation listed under 0.1.0 is
  resolved.)
- The access screen gained a status line (*Sending…* / *Applied* / *Refused by the server* / *No answer from the
  server*), so a rejected or lost edit is visible instead of being guessed at, and `Esc` now backs out one layer at
  a time: an open menu first, then the member panel, then the filter, and only then the screen.
- The tank screen no longer reads the synchronised state before the first snapshot has arrived, and the client no
  longer decides anything from a cached copy of a server-side value.

### Fixed

- **Opening the waystone teleport list for the first time disconnected the client.** The client mixin around
  Waystones' teleport button declared `@Shadow protected boolean active`, but `active` is declared by
  `AbstractWidget`, so the mixin could not be applied:
  `InvalidMixinException @Shadow field active was not located in the target class
  net.blay09.mods.waystones.client.gui.widget.WaystoneButton`. The field is now written through the parent class
  (`((AbstractWidget) (Object) this).active = false`), and a guard test (`MixinShadowPolicyTest`) fails the build
  if any `@Shadow` in this repository stops matching its target class.
- Typing into the access screen's filter box did nothing.
- Opening the tank screen could throw `NullPointerException: Cannot invoke "XppStatePayload.ownTeams()" because
  "this.state" is null` out of the payload handler, because the screen drew its buttons from a state that had not
  arrived yet; NeoForge treats an exception escaping a payload handler as a protocol error and disconnects the
  client. The screen now waits for its first snapshot (the `Waiting for the server…` line) instead of reading a
  state that is not there yet.
- `gradlew` is executable in the repository again, so a fresh clone can build without a manual `chmod +x`.

### Compatibility

- Minecraft 1.21.1 with NeoForge 21.1.x.
- Waystones **21.1.45 or newer**. The addon is compiled against 21.1.46, but every Waystones API it uses was
  checked with `javap` against the 21.1.45 jar, so the older patch release loads too.
- FTB Teams and KubeJS are optional. Without FTB Teams, access control is player-only, and the member panel and
  the "add my teams" button both report that no team mod is installed.
- **Upgrading from 0.1.0**: existing tanks and their access lists keep working - no world or config migration is
  needed. A tank placed by 0.1.0 has no owner until somebody edits its list, and name-based entries keep granting
  access as legacy entries.

### Known limitations

- The team member panel reads FTB Teams reflectively, so an FTB Teams release that renames its API degrades to
  "player entries only" (logged as a warning) instead of failing to load; team members cannot be listed in that
  case. A member who has never been seen by the server's profile cache is shown as a UUID prefix.
- XP *level* requirements are not paid from the tank (only XP points are). The stock Waystones configuration uses
  XP points.
- Breaking a tank drops the block but discards the fluid inside it.
- A tank's capacity is fixed when it is placed; changing `capacityMb` later only affects newly placed tanks.
- The FTB Teams member panel and the `registrar("2")` payload-registration handshake have still not been exercised
  on a machine with FTB Teams installed; everything else was play-tested by hand on a real 1.21.1 client (that is
  how the teleport-list disconnect and the dead filter box were found) and on a dedicated dev server over RCON
  for everything that does not need a player. See `docs/verification.md`.

### Tests

- 55 unit tests (0.1.0: 25), including new pure-logic coverage for the row-menu placement, the pending-request
  state, the member status and the mixin shadow guard.

## 0.1.0 - 2026-10-10

### Added

- **XP Payment Tank** (`waystone_xp_payment:xp_payment_tank`): a block with a 4-bucket internal tank that
  exposes the standard NeoForge `Capabilities.FluidHandler.BLOCK` capability, so any tech mod's pipes can
  fill it, plus bucket interaction by right-click.
- **Teleport payment**: when the teleport source (waystone, warp plate, warp portal, sharestone) sits directly
  above a tank, the teleport's XP cost is paid from the tank first and from the player's XP for the remainder.
  If neither covers the cost, the teleport is cancelled and nothing is consumed.
- **Access control**: the shared pool is protected by a whitelist or blacklist of players and teams
  (FTB Teams when installed; player-only otherwise).
- **Access screen**: right-clicking a tank opens a screen that shows the pool and edits the access list
  (mode toggle, "add me"/"remove me", and a toggle per FTB team the player is in). The server revalidates every
  request and answers with a fresh snapshot.
- **Commands**: `/waystonexppayment info` and `/waystonexppayment access ...` for the tank the caller looks at.
- **Configuration** (`config/waystone_xp_payment-common.toml`): conversion rate, tank capacity, bucket
  interaction, creative-mode exemption, and the accepted-fluid list.
- **Data-driven fluid declarations**: the `waystone_xp_payment:xp_fluid` recipe type accepts a fluid id or a
  fluid tag with a mB-per-XP rate, usable from a datapack or KubeJS.
- **Clickable teleport previews**: Waystones decides *client-side* whether its teleport buttons can be pressed,
  based on the config-resolved XP requirement, so a client-only mixin wraps that requirement and treats the tank
  below the source as a payer. Without it, a player whose own XP is short could not even start a teleport that
  the tank would have paid for. The server stays authoritative: it performs the real split on teleport.
- **Either end of the trip can pay**: the tank below the *destination* waystone pays as well, so arriving
  somewhere can be funded by that place's pool; the source tank is preferred when both exist.
- **More forgiving fluid matching**: a declared still fluid also covers its `flowing_` counterpart, and fluids
  whose id contains a whole `xp`/`experience` word (`some_mod:xp_fluid`, `some_mod:flowing_xp_still`,
  `some_mod:liquid_experience`, ...) count as experience fluid at `mbPerXp` unless `acceptExperienceNamedFluids`
  is turned off.
- **Self-explaining diagnostics**: `/waystonexppayment info` prints the tank fluid id, why it was accepted (or
  that it was not) and which tags matched; every tank-paid teleport logs one line with the same detail.

### Compatibility

- Minecraft 1.21.1 with NeoForge 21.1.x.
- Waystones **21.1.45 or newer**. The addon is compiled against 21.1.46, but every Waystones API it uses was
  checked with `javap` against the 21.1.45 jar, so the older patch release loads too.
- FTB Teams and KubeJS are optional; the tank works without them (player-only access control, config-declared
  fluids only).

### Known limitations

- The access screen's own labels are English-only for now (its feature strings are hardcoded rather than
  translated).
- XP *level* requirements are not paid from the tank (only XP points are). The stock Waystones configuration
  uses XP points.
- Breaking a tank drops the block but discards the fluid inside it.
- A tank's capacity is fixed when it is placed; changing `capacityMb` later only affects newly placed tanks.
- FTB Teams support is reflective, so an FTB Teams release that renames its API degrades to "player entries
  only" (logged as a warning) instead of failing to load.
- The tank has been smoke-tested on a dedicated dev server for everything that does not need a player: block and
  block-entity registration, NBT round-trip (fluid + access list), datapack-declared fluid rates and config
  generation. The in-game payment path, the access screen and the FTB Teams path still need a real client or a
  GameTest — see `docs/verification.md`, section 3, for the evidence and the exact list of what is not covered.
