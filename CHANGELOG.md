# Changelog

All notable changes to this project are documented in this file.
Format based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

本文件记录本项目的所有重要更改，格式基于 [Keep a Changelog](https://keepachangelog.com/en/1.1.0/)。

## [5.1.1] - 2027-01-01

UltiLogin 5.1.1 requires UltiTools-API 7.15.0 or later. To upgrade from 5.1.0, stop the server, back up your configuration and account data, replace the UltiLogin JAR and restart. No settings or saved data need changes.

### Fixed

- If you click Confirm after registration has moved to the second step, an empty keypad reminds you to repeat the password. You no longer have to start over. Entering a different password still resets registration.
- Pressing Confirm as the keypad submits a wrong login password counts as one failed attempt.
- Clear cancels pending submissions, even if the player enters the same digits again. Players with shorter numeric passwords can still use Confirm to log in.

UltiLogin 5.1.1 需要 UltiTools-API 7.15.0 或更高版本。从 5.1.0 升级时，请先停服，备份配置和账号数据，替换 UltiLogin JAR 后再启动。配置和已保存的数据无需改动。

### 修复

- 注册进入第二步后，空着点确认会提示再次输入密码，保留第一次输入的密码。输入不同的密码仍会退回第一步。
- 登录密码输错时，自动提交和手动确认同时触发也只计一次失败。
- 清空输入会取消待提交的内容，即使重新输入相同数字也会重新计时。旧密码位数较少的玩家仍可点确认登录。

## [5.1.0] - 2027-01-01

UltiLogin 5.1.0 requires UltiTools-API 7.15.0 or later. To upgrade from 5.0.0, stop the server, back up your configuration and account data, replace the UltiLogin JAR and start the server again. Your settings and saved data need no changes. If you use an earlier version, read the 5.0.0 section first.

### Numeric keypads

- The login keypad and both registration steps now have centered digits. Lapis lazuli represents 1–9 and an ender pearl represents 0. Hover over an item to read the digit.
- The bottom row now holds Exit, Clear, masked password progress and Confirm, from left to right.
- Default keypad titles are now dark for better contrast. Custom titles keep their formatting. Dialog colors are unchanged.

UltiLogin 5.1.0 需要 UltiTools-API 7.15.0 或更高版本。从 5.0.0 升级时，请先停服，备份配置和账号数据，替换 UltiLogin JAR 后再启动。设置和已保存的数据无需改动。从更早版本升级，请先阅读下方的 5.0.0 一节。

### 数字键盘

- 登录、设置密码和再次输入密码时，键盘上的数字都改为居中排列。青金石代表 1–9，末影珍珠代表 0，鼠标悬停即可查看数字。
- 底栏从左到右依次为退出、清空、用掩码显示的输入进度和确认。
- 键盘默认标题改为深色，更容易辨认。自定义标题的格式不会被覆盖，对话框配色保持不变。

## [5.0.0] - 2026-12-31

UltiLogin 5.0.0 requires UltiTools-API 7.15.0 or later. Stop the server and back up your configuration and account data.
Replace both the UltiTools and UltiLogin JARs, then start the server. Upgrading from 4.0.3 requires no changes
to settings, accounts or passwords. If you run an earlier version, first read the sections below that are newer than
your version, in order. See 4.0.2 for email reward commands and 4.0.3 for short keypad passwords.

1. [2.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.3/CHANGELOG.md#200---2026-10-21)
2. [2.1.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.3/CHANGELOG.md#210---2026-11-09)
3. [3.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.3/CHANGELOG.md#300---2026-12-07)
4. [4.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.3/CHANGELOG.md#400---2026-12-24)
5. [4.0.2](https://github.com/UltiKits/UltiLogin/blob/v4.0.3/CHANGELOG.md#402---2026-12-25)
6. [4.0.3](https://github.com/UltiKits/UltiLogin/blob/v4.0.3/CHANGELOG.md#403---2026-12-26)

### Login and registration

- Login and registration dialogs are **off by default**. To enable them, set `dialog-enabled: true` and
  `gui-mode.enabled: false` in `config/login.yml`. Command and numeric keypad defaults are unchanged.
- **Passwords are visible in plain text as you type.** Keep server DEBUG logging off because it can record submitted passwords.
  Choose **Use commands** to continue in chat.
- The dialogs have plain and panel views. The panels feature a lit gate, a gold submit button and a fixed area for
  feedback. The login panel shows the configured time limit until feedback replaces it.

### Optional resource pack

Once someone opens a panel or dialog on the server for the first time, players may be offered a resource pack on
subsequent joins. The optional login and registration dialogs count, but standalone forms do not. Players who decline
can still use plain dialogs.
To turn off panels, open `plugins/UltiTools/config.yml` and set `mode: "off"` under `dialog-panel`, keeping the quotes.
If you upgraded from an older framework and the section is missing, add it yourself. Save the file and run `/ul reload`.

### Custom translations

New keys in `messages/<locale>.yml`:

`login.config.comment.dialog.enabled`, `login.dialog.welcome`, `login.dialog.create`, `login.dialog.timeout`, `login.dialog.warning`, `login.dialog.commands`, `login.dialog.commands_unavailable`, `login.dialog.login_alias`, `login.dialog.register_alias`, `login.dialog.password`, `login.dialog.confirm`, `login.dialog.login`, `login.dialog.register`

---

UltiLogin 5.0.0 需要 UltiTools-API 7.15.0 或更高版本。先停服，备份配置和账号数据，再替换 UltiTools 和 UltiLogin 两个 JAR，然后启动服务器。
从 4.0.3 升级无需修改设置、账号或密码。从更早版本升级时，请先按顺序阅读下列更新日志中比你当前版本新的各节。
4.0.2 说明了如何检查邮箱奖励命令，4.0.3 说明了如何处理位数不足的数字键盘密码。

1. [2.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.3/CHANGELOG.md#200---2026-10-21)
2. [2.1.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.3/CHANGELOG.md#210---2026-11-09)
3. [3.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.3/CHANGELOG.md#300---2026-12-07)
4. [4.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.3/CHANGELOG.md#400---2026-12-24)
5. [4.0.2](https://github.com/UltiKits/UltiLogin/blob/v4.0.3/CHANGELOG.md#402---2026-12-25)
6. [4.0.3](https://github.com/UltiKits/UltiLogin/blob/v4.0.3/CHANGELOG.md#403---2026-12-26)

### 登录与注册

- 登录和注册对话框**默认关闭**。要启用，请在 `config/login.yml` 中设置 `dialog-enabled: true` 和 `gui-mode.enabled: false`。命令和数字键盘的默认行为不变。
- **输入的密码会以明文显示。** 请关闭服务器 DEBUG 日志，避免记录提交的密码。点「改用命令」可在聊天栏继续。
- 对话框有普通版和面板版。面板上有亮灯的大门、金色提交按钮和固定的反馈区。登录面板先显示配置的登录时限，有反馈时原位显示反馈信息。

### 可选材质包

服务器上第一次有人打开面板或对话框后，玩家再次进服时才可能收到启用材质包的询问。可选的登录和注册对话框会触发这一机制，单独的表单不会。
拒绝材质包后仍可使用普通对话框。要关闭面板，请在 `plugins/UltiTools/config.yml` 的
`dialog-panel` 下设置 `mode: "off"`（保留引号）。从旧版框架升级后，如果配置中没有这一节，请自行添加。保存后执行 `/ul reload`。

### 自定义翻译

`messages/<locale>.yml` 新增以下键：

`login.config.comment.dialog.enabled`, `login.dialog.welcome`, `login.dialog.create`, `login.dialog.timeout`, `login.dialog.warning`, `login.dialog.commands`, `login.dialog.commands_unavailable`, `login.dialog.login_alias`, `login.dialog.register_alias`, `login.dialog.password`, `login.dialog.confirm`, `login.dialog.login`, `login.dialog.register`

## [4.0.3] - 2026-12-26

UltiLogin 4.0.3 requires UltiTools-API 7.8.0 or later. When updating from a version before 4.0.0, first read each of
these changelog sections that is newer than your version, in this order:

1. [2.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.3/CHANGELOG.md#200---2026-10-21)
2. [2.1.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.3/CHANGELOG.md#210---2026-11-09)
3. [3.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.3/CHANGELOG.md#300---2026-12-07)
4. [4.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.3/CHANGELOG.md#400---2026-12-24)

UltiLogin 4.0.3 需要 UltiTools-API 7.8.0 或更高版本。从 4.0.0 以前的版本升级时，请先按顺序阅读下列更新日志中比你当前版本新的各节：

1. [2.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.3/CHANGELOG.md#200---2026-10-21)
2. [2.1.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.3/CHANGELOG.md#210---2026-11-09)
3. [3.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.3/CHANGELOG.md#300---2026-12-07)
4. [4.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.3/CHANGELOG.md#400---2026-12-24)

### Upgrade notes / 升级说明

- No configuration change is needed, and existing accounts and passwords stay as they are.
- 不需要修改配置，已有的账号和密码保持不变。

### Changed

- An administrator in creative mode is now in survival mode until they have logged in, and then back in creative mode.
  One who was flying keeps hovering meanwhile and flies again afterwards. Leaving without logging in, a crash or a
  restart changes nothing about that, and a remembered session keeps creative mode without any change. If you set
  creative mode for them while they wait, it takes effect at the login; adventure or spectator mode takes effect at once
  and stays. To leave them in survival mode, set it after they have logged in. An administrator who was in adventure or
  spectator mode and leaves without logging in keeps that mode; set creative mode again after they have logged in. A
  creative player who becomes an administrator while they wait is in survival mode within a second and gets creative
  mode back at the login.
- 创造模式的管理员登录前暂时是生存模式，登录后恢复创造模式。原来在飞的会保持悬停，登录后继续飞行。没登录就退出、服务器崩溃或重启都不影响恢复；
  会话自动登录的玩家一直是创造模式，不会变化。等待登录期间把其改成创造模式，登录后生效；改成冒险或旁观模式，立即生效并保持不变。
  想让其登录后留在生存模式，请等登录后再改。原来是冒险或旁观模式的管理员没登录就退出的，保持原来的模式，需要时请等其登录后再改成创造模式。
  创造模式的玩家在等待登录期间成为管理员的，一秒内变为生存模式，登录后恢复创造模式。
- Players who are not logged in cannot attack mobs, players, paintings, item frames, armor stands, end crystals, boats
  and minecarts, or break a lead tied to a fence.
- 未登录的玩家不能攻击生物、玩家、画、展示框、盔甲架、末影水晶、船和矿车，也不能打掉拴在栅栏上的拴绳。
- Players who are not logged in do not pick up arrows, tridents or experience, and their items do not wear.
- 未登录的玩家不会捡起箭、三叉戟和经验，身上的物品也不会损耗耐久。
- When a login is revoked by a password change or reset or by deleting the account, an open container closes, an item in
  use (such as a drawn bow) is put down, and a spectator returns to their own view.
- 修改或重置密码、删除账号使登录失效时，已经打开的容器会关闭，正在使用的物品（例如拉开的弓）会放下，旁观者会回到自己的视角。
- Players who are not logged in cannot change their game mode or game rules, and in spectator mode they cannot teleport
  to an entity or take its view. Game modes, game rules and teleports set by the console, an administrator or another
  plugin work as before.
- 未登录的玩家不能改变自己的游戏模式和游戏规则；处于旁观模式时，不能传送到实体，也不能进入实体视角。控制台、管理员或其他插件设置的
  游戏模式、游戏规则和传送照常生效。
- While a player is online and logged in, a connection under the same name from another address is refused, and the
  player stays online. From the same address the new connection takes over, so a player whose connection dropped can
  come straight back. With `session-enabled: false` it is refused too: a player whose connection dropped then waits
  about 30 seconds before joining again. The refused side sees the reason and what to do, and the console names the
  player and the refused address at most once a minute. Servers in online mode are not affected. When the proxy
  verifies premium accounts and the backend server has `online-mode=false`, the backend server applies this rule.
- 玩家在线并已登录时，另一个地址用同一个名字连接会被拒绝，在线的玩家不受影响。同一地址的新连接会接替旧连接，掉线后可以马上重进。
  `session-enabled: false` 时，同一地址的新连接也会被拒绝：掉线的玩家要等约 30 秒再进。被拒绝的一方会看到原因和该怎么做，
  控制台会记录玩家名和被拒绝的地址，同一玩家每分钟最多一行。开启正版验证的服务器不受影响；由代理端验证正版、后端服务器
  `online-mode=false` 时，后端服务器仍按本规则处理。
- Registering needs a password of the configured length on the keypad too: with too few digits, Confirm shows the
  required number of digits and the player goes on typing. Existing accounts log in whatever the length of their
  password. Ask players whose keypad password is shorter than the configured length to set a new one with
  `/changepassword <old password> <new password> <confirm>` (permission `ultilogin.changepassword`), or set it for them
  with `/logadmin reset <player> <password>`.
- 用数字键盘注册时，密码同样必须是配置的位数：位数不够时点确认，会提示需要几位数字，玩家可以接着输入。已有账号不论密码长短，都照常登录。
  键盘密码的位数少于配置的玩家，请让其用 `/changepassword <旧密码> <新密码> <确认>` 重新设一个密码（需要 `ultilogin.changepassword` 权限），
  或由管理员执行 `/logadmin reset <玩家> <密码>` 重设。
- When `gui-mode.enabled` is turned off by `/ul reload UltiLogin`, a player who closes an open keypad gets the chat prompt
  and goes on with `/register` or `/login`.
- 用 `/ul reload UltiLogin` 关闭 `gui-mode.enabled` 后，玩家关掉已经打开的键盘，会收到聊天提示，改用 `/register` 或 `/login`。
- `verification.cooldown-seconds` in `email.yml` now also applies after a verification email that could not be sent, for
  `/regs` and `/recover`. A code from an earlier email stays usable.
- 验证码邮件发送失败后，`email.yml` 的 `verification.cooldown-seconds` 同样生效，`/regs` 和 `/recover` 都一样。之前邮件中的验证码仍然可用。
- Registration pauses while a server that has had accounts reads none from its storage, so that players do not register
  a second account while the first one cannot be read for a time. Players read that registration is not
  available right now, and the console says what to do. UltiLogin notes that a server has had accounts in
  `plugins/UltiTools/pluginConfig/UltiLogin/accounts-exist.txt`. If you clear all accounts on purpose or copy the whole
  plugin folder for a new server, also delete that file. When the storage is replaced by an old backup that is not
  empty, registration does not pause. See "Registration pauses while the storage holds no account" in `README.md`.
- 有过账号的服务器从存储里读不到任何账号时会暂停注册，免得账号只是暂时读不到时，玩家重新注册出另一份。玩家会看到现在不能注册，
  控制台会写出处理方法。UltiLogin 用 `plugins/UltiTools/pluginConfig/UltiLogin/accounts-exist.txt` 记下服务器有过账号。
  有意清空账号，或把整个插件文件夹复制给新服务器时，还要删除这个文件。存储被换成一份不是空的旧备份时，不会暂停注册。
  详见 `README.md` 的「存储里没有账号时暂停注册」。
- Items that a player leaves in the crafting grid of their inventory when they disconnect now drop where they stood. They
  were lost before. An item on the cursor drops there too.
- 玩家断线时留在背包合成格里的物品，现在会掉在下线的位置。之前这些物品会丢失。
  鼠标上拿着的物品也掉在那里。

## [4.0.2] - 2026-12-25

UltiLogin 4.0.2 requires UltiTools-API 7.8.0 or later. When updating from a version before 4.0.0, first read each of
these changelog sections that is newer than your version, in this order:

1. [2.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.2/CHANGELOG.md#200---2026-10-21)
2. [2.1.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.2/CHANGELOG.md#210---2026-11-09)
3. [3.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.2/CHANGELOG.md#300---2026-12-07)
4. [4.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.2/CHANGELOG.md#400---2026-12-24)

UltiLogin 4.0.2 需要 UltiTools-API 7.8.0 或更高版本。从 4.0.0 以前的版本升级时，请先按顺序阅读下列更新日志中比你当前版本新的各节：

1. [2.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.2/CHANGELOG.md#200---2026-10-21)
2. [2.1.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.2/CHANGELOG.md#210---2026-11-09)
3. [3.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.2/CHANGELOG.md#300---2026-12-07)
4. [4.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.2/CHANGELOG.md#400---2026-12-24)

### Check after updating / 升级后请检查

- The reward commands in an existing `email.yml` are not changed; only the default comment above them is updated at the
  first start. If the file still has `givemoney %player% 500` and no plugin on your server provides `givemoney`, change
  that line yourself, then run `/ul reload UltiLogin` (#132).
- 已有 `email.yml` 中的奖励命令不会自动修改，只有它上方的默认注释会在首次启动时更新。如果文件里仍是 `givemoney %player% 500`，
  而服务器上没有插件提供 `givemoney`，请自己改这一行，再执行 `/ul reload UltiLogin`（#132）。
- If an empty text or an out-of-range number in `login.yml` or `email.yml` kept the module from starting before, it now
  starts and uses the built-in default for that key. Look for the keys listed in the console and correct them in the
  file; the new values apply after `/ul reload UltiLogin` or a restart (#133).
- 如果以前因为 `login.yml` 或 `email.yml` 中文字留空或数字超出范围而导致模块停用，升级后模块会启用，写错的键改用内置默认值。
  请查看控制台列出的键，并在文件中改正；改完执行 `/ul reload UltiLogin` 或重启后生效（#133）。

### Added

- `/logadmin unbindemail <player>` clears the email address bound to a player's account and leaves the rest of the
  account as it is, so that the player can bind a new address with `/regs`. It works for online and offline players and
  from the console. Codes sent to the old address stop working, binding again pays no second binding reward, and the
  console records who cleared whose address (#131).
- 新增 `/logadmin unbindemail <玩家>`：清除玩家账号绑定的邮箱，账号的其他内容不变，玩家可以再用 `/regs` 绑定新邮箱。
  玩家在线或离线都可以，也可以在控制台执行。发到旧邮箱的验证码随即作废，再次绑定不会重复发放绑定奖励，
  控制台会记录谁清除了谁的邮箱（#131）。

### Changed

- In GUI mode the login keypad now tells players whose password it cannot enter what to do: click Exit, then type
  `/login <password>`. The built-in chat prompt, the Exit button and the reply to a wrong try say so; if you changed
  `messages.login-prompt-gui` yourself, the chat prompt keeps your text. After Exit the keypad stays closed until the
  player joins again or their password is reset, instead of coming back after half a second; the player is still not
  logged in and is still kicked when the login timeout ends. Closing the keypad with Esc still brings it back. When
  `allowed-commands` does not contain `login`, these texts do not mention the command and Exit brings the keypad back
  too (#134).
- GUI 模式下，登录键盘会告诉密码无法用键盘输入的玩家该怎么做：点退出，再输入 `/login <密码>`。内置的聊天提示、退出按钮和输错后的
  提示都会写明；自己改过 `messages.login-prompt-gui` 的服务器，聊天提示保持自己的文字。点退出后键盘不再于半秒后重新弹出，
  直到玩家重新进服或密码被重置；玩家仍未登录，登录超时后仍会被踢出。按 Esc 关闭键盘时，仍会重新弹出。
  `allowed-commands` 中没有 `login` 时，这些提示不会提到该命令，点退出后键盘也会重新弹出（#134）。
- The default binding reward in a newly generated `email.yml` is now `eco give %player% 500`, the command of the
  UltiEconomy module. **The reward commands in an existing `email.yml` are not changed**: if yours still has
  `givemoney %player% 500` and no plugin on your server provides `givemoney`, edit that line yourself, then run
  `/ul reload UltiLogin` (#132).
- 新生成的 `email.yml` 中，默认绑定奖励改为 `eco give %player% 500`，这是 UltiEconomy 模块的命令。**已有 `email.yml` 中的奖励命令不会自动修改**：
  如果其中仍是 `givemoney %player% 500`，而服务器上没有插件提供 `givemoney`，请自己改这一行，
  再执行 `/ul reload UltiLogin`（#132）。

### Fixed

- An empty text or an out-of-range number in `login.yml` or `email.yml` no longer stops the module at the next start.
  The key uses its built-in default, the console names each wrong key, the value written and what is used instead, and
  the wrong value stays in the file as you wrote it. A reload still refuses such a file and keeps that file's settings
  in use; the console and the reply to `/ul reload UltiLogin` now name the keys and say what the next start would
  do (#133).
- `login.yml` 或 `email.yml` 中留空的文字或超出范围的数字，不再让模块在下次启动时停用。写错的键改用内置默认值，控制台会写明
  键名、写的值和现在使用的值，写错的值会原样留在文件里。重载时仍会拒绝这样的文件，并继续使用该文件原来的设置；
  控制台和 `/ul reload UltiLogin` 的回复现在会列出写错的键，并说明下次启动会怎样处理（#133）。
- A binding reward command that does not exist on the server is no longer skipped silently. The address is still bound,
  and the console shows one warning with the command, the `reward.commands` key and the player who did not get the
  reward; a command that throws an exception gets one line too. A command that runs but only replies that it failed is
  not detected (#132).
- 服务器上不存在的绑定奖励命令不再被悄悄跳过：邮箱照常绑定，控制台会输出一条警告，写明是哪条命令、配置键 `reward.commands`
  和没有得到奖励的玩家；命令执行时抛出异常也会输出一条。
  命令能执行、只在自己的回复里说失败的，检测不到（#132）。

## [4.0.1] - 2026-12-25

UltiLogin 4.0.1 requires UltiTools-API 7.8.0 or later. When updating from a version before 4.0.0, first read each of
these changelog sections that is newer than your version, in this order:

1. [2.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.1/CHANGELOG.md#200---2026-10-21)
2. [2.1.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.1/CHANGELOG.md#210---2026-11-09)
3. [3.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.1/CHANGELOG.md#300---2026-12-07)
4. [4.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.1/CHANGELOG.md#400---2026-12-24)

UltiLogin 4.0.1 需要 UltiTools-API 7.8.0 或更高版本。从 4.0.0 以前的版本升级时，请先按顺序阅读下列更新日志中比你当前版本新的各节：

1. [2.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.1/CHANGELOG.md#200---2026-10-21)
2. [2.1.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.1/CHANGELOG.md#210---2026-11-09)
3. [3.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.1/CHANGELOG.md#300---2026-12-07)
4. [4.0.0](https://github.com/UltiKits/UltiLogin/blob/v4.0.1/CHANGELOG.md#400---2026-12-24)

### Changed

- `/regs` and `/recover` no longer make the server wait for the mail server. The player gets the result when the email
  has been sent or has failed, and a new request or a code typed before that is answered with "still being sent" (#128).
- `/regs` 和 `/recover` 不再让服务器等待邮件服务器响应。邮件发送成功或失败后玩家才收到结果；在此之前再次请求或输入验证码，
  会提示邮件还在发送中（#128）。
- The module now warns at start-up and after every reload when `password.min-length` is above `password.max-length`,
  a setting with which no password is accepted in command mode. It still loads (#135).
- `password.min-length` 大于 `password.max-length` 时，命令模式下任何密码都不会被接受；模块现在会在启动时和每次重载后输出警告，
  但仍会加载（#135）。

### Fixed

- Verifying an email address no longer reports success or runs the reward commands when the account record was not
  updated. The player is told that the address was not bound (#129).
- 账号记录没有更新时，验证邮箱不再提示成功，也不再执行奖励命令；玩家会收到邮箱未绑定的提示（#129）。
- Entries in `allowed-commands` now match in any letter case: `Login` allows `/login` (#130).
- `allowed-commands` 中的条目现在不区分大小写：写成 `Login` 也会放行 `/login`（#130）。
- When saving a web panel sign-in reports a storage error, the player now stays logged out and is asked to run `/panel`
  again, instead of being logged in without a message (#137).
- 网页面板登录在保存账号时出现存储错误，玩家现在保持未登录，并收到重新执行 `/panel` 的提示，不再毫无提示地登录（#137）。
- The README now describes what UltiTools-API 7.8.0 and 7.9.0 write to the log for remote-console password resets and
  verification emails (#136).
- README 现在分别说明 UltiTools-API 7.8.0 和 7.9.0 对远程控制台重置密码和验证码邮件会记录哪些内容（#136）。

## [4.0.0] - 2026-12-24

### Upgrade notes

- Before upgrading, stop the server and back up the account database and
  `plugins/UltiTools/pluginConfig/UltiLogin/`. That folder now also holds `pending-returns/`, the places that players
  who have not logged in yet are sent back to. Keep it when you move or restore the server. If you go back to 3.0.0,
  players still waiting there stay at the login spawn.
- 升级前请停服，并备份账号数据库和 `plugins/UltiTools/pluginConfig/UltiLogin/`。该目录现在还包含 `pending-returns/`，
  记录尚未登录的玩家要送回的位置，迁移或还原服务器时请一并保留。换回 3.0.0 后，仍在等待的玩家会留在登录出生点。
- `/logadmin forcelogin` now needs the full name of an online player (upper or lower case does not matter). Change any
  script or habit that uses a shortened name (#112).
- `/logadmin forcelogin` 现在需要填写在线玩家的完整名字（不区分大小写）。请修改使用简写的脚本和习惯（#112）。

### Changed

- The minimum framework version is now UltiTools-API 7.8.0 (`api-version: 780`). An older framework refuses to load
  the module, and players are then not asked to log in: update UltiTools-API before replacing the module JAR.
- 最低框架版本提高到 UltiTools-API 7.8.0（`api-version: 780`）。更旧的框架会拒绝加载本模块，此时玩家不会被要求登录：
  请先更新 UltiTools-API，再替换模块 JAR。
- Existing accounts, passwords and `login.yml` settings are unchanged, and so are the double-quote rules for
  passwords typed in commands.
- 已有账号、密码和 `login.yml` 设置不变，命令中输入密码的双引号规则也不变。
- With SQLite, UltiTools-API 7.8.0 no longer syncs every commit to disk by default. A power loss or operating system
  crash can lose the last few account changes, such as a password reset. Set `sqlite.synchronous: FULL` in UltiTools'
  `config.yml` and restart to keep syncing every commit.
- 使用 SQLite 时，UltiTools-API 7.8.0 默认不再对每次提交都同步落盘。断电或操作系统崩溃可能丢失最后几次账号改动，例如刚重置的密码。
  如需保持每次提交都落盘，请在 UltiTools 的 `config.yml` 中设置 `sqlite.synchronous: FULL` 并重启。
- Storage failure logs now contain only the error type and codes, with the operation that failed. After a web sign-in
  whose account creation reported an error, the player is asked to run `/panel` again to check the account.
- 存储失败日志现在只包含错误类型、错误码和出错的操作。网页登录后创建账号时如果出现错误，会提示玩家重新执行 `/panel` 确认账号。

### Fixed

- A player who quits before logging in, or is still waiting when the server stops, is now returned to where they were
  after their next login instead of staying at the login spawn (#109).
- 登录前退出，或停服时仍未登录的玩家，下次登录后会回到原来的位置，不再留在登录出生点（#109）。
- Logging in no longer moves a player back after an administrator or another plugin teleported them, when the login
  spawn is disabled (#110).
- 未启用登录出生点时，登录不再把已被管理员或其他插件传送走的玩家拉回原处（#110）。
- Both keypads now have a `0` button, so passwords containing zero can be entered (#111). A fast double-click no
  longer enters an extra digit.
- 注册和登录的数字键盘都新增 `0` 键，可以输入含 0 的密码（#111）。快速双击不再多输入一位。
- After a quick reconnect, a keypad or prompt left over from the previous connection no longer opens (#87).
- 快速重连后，不再弹出上一次连接遗留的键盘或提示（#87）。
- For plugins: calling `requestPanelLink` on the server thread now fails at once instead of stalling the server for
  45 seconds (#74).
- 对其他插件：在服务器主线程调用 `requestPanelLink` 现在会立即失败，不再让服务器停顿 45 秒（#74）。
- A successful `/recover` now counts as a login: it adds one to the login count and updates the last login time and
  IP address, as `/login` does (#100).
- 通过 `/recover` 成功找回密码现在算一次登录：登录次数加一，并更新最后登录时间和 IP，与 `/login` 一致（#100）。
- The logged command line of `/regs` now reads `/regs ******`, so the console and `logs/latest.log` no longer show the
  email address or verification code typed there. The framework still logs the recipient's address when it sends the
  message; see "Known limitations" in the README (#100).
- `/regs` 的命令行在控制台和 `logs/latest.log` 中现在记录为 `/regs ******`，不再显示玩家在命令里输入的邮箱地址或验证码。
  框架发送邮件时仍会记录收件地址，见 README“已知限制”（#100）。

### Removed

- Remove compatibility code for server versions this release line cannot run on. The mount, pick-item, sign-editor and
  equipment-swap protections are unchanged. The class `com.ultikits.plugins.login.util.RuntimeCompatibility`
  is gone; code that calls it must drop the call (#100).
- 移除本版本系列无法运行的旧服务端兼容代码。骑乘、选取方块、告示牌编辑和装备交换的登录前防护不变。
  类 `com.ultikits.plugins.login.util.RuntimeCompatibility` 随之移除，调用它的代码需去掉该调用（#100）。

## [3.0.0] - 2026-12-07

- Migrate to UltiTools-API 7.1.0. Built-in login messages and keypad titles follow the recipient's language;
  the module no longer writes translated defaults into `login.yml`. Custom values in that file keep their
  legacy color codes and placeholders.
- 迁移至 UltiTools-API 7.1.0。内置登录文案和键盘标题随收件者语言显示，不再把译文写回 `login.yml`。
  该文件中的自定义值继续使用原有颜色码和占位符。
- Credential commands now use the UltiTools-API 7.1.0 argument rules: a double quote at the start of an argument
  opens a quoted value, which loses the surrounding quotes; an unclosed quote is rejected. An existing account
  with a password starting with a double quote may no longer be able to log in using the same command text.
  An administrator can use `/logadmin reset <player>` to generate a replacement. Registration and password changes
  use the new rules as well. See UltiKits/UltiTools-Reborn#1214.
- 凭据命令采用 UltiTools-API 7.1.0 的参数规则：参数开头的双引号会开启引号内容，成对的外层引号不计入值，未闭合的引号会被拒绝。
  旧账户的密码如果以字面双引号开头，升级后用原命令文本可能无法登录。管理员可用 `/logadmin reset <player>` 生成替代密码。
  新注册和改密也使用新规则。见 UltiKits/UltiTools-Reborn#1214。
- The login and registration keypads use the public Paper inventory API so rapid clicks on the same digit still count
  individually. UltiTools-API 7.1.0's Grid suppresses a second left click on the same slot within 250 ms
  (UltiKits/UltiTools-Reborn#1213). The player inventory stays locked until authentication.
- 登录和注册数字键盘使用 Paper 公开背包 API，快速连点同一数字时仍逐次录入。UltiTools-API 7.1.0 的 Grid 会忽略同一格
  250 毫秒内的第二次左键点击（UltiKits/UltiTools-Reborn#1213）。未登录前仍无法操作自己的背包。
- Custom `lang/` translations are not imported. Use the [migration table](docs/migration-6x-to-7x.md) to copy
  them as MiniMessage into `plugins/UltiTools/pluginConfig/UltiLogin/messages/<locale>.yml`.
- `lang/` 中的自定义翻译不会自动导入。请按[迁移对照表](docs/migration-6x-to-7x.md)改成 MiniMessage，
  写入 `plugins/UltiTools/pluginConfig/UltiLogin/messages/<locale>.yml`。

## [2.1.0] - 2026-11-09

### Added

- On Minecraft versions below 1.21 the module now needs UltiTools-API 6.4.0 or later. With an older UltiTools-API it
  refuses to start before any of its commands, listeners or tasks is registered and logs "UltiLogin needs UltiTools 6.4.0
  or later on Minecraft versions below 1.21 (server: …, UltiTools: …). Please update UltiTools."; the core plugin keeps
  running. On Minecraft 1.21 or later the requirement stays UltiTools-API 6.3.1 or later (UltiKits/UltiTools-Reborn#655).
- 在 Minecraft 1.21 以下版本上，本模块现在需要 UltiTools-API 6.4.0 或更高版本。UltiTools-API 较旧时，模块会在注册任何命令、监听器或任务之前
  拒绝启动，并记录“在 Minecraft 1.21 以下版本运行 UltiLogin 需要 UltiTools 6.4.0 或更高版本（服务端：…，UltiTools：…）。请更新 UltiTools。”；
  核心插件照常运行。在 Minecraft 1.21 及以上版本，要求仍为 UltiTools-API 6.3.1 或更高版本（UltiKits/UltiTools-Reborn#655）。
- The project is published under the MIT licence.
- 本项目以 MIT 许可证发布。
- On UltiTools-API 6.3.1 the module registers `/login`, `/l`, `/register`, `/reg`, `/changepassword`, `/changepw`,
  `/cpw`, `/setpassword`, `/setpw`, `/recover`, `/logadmin`, `/loginadmin` and `/regs` with the framework's
  sensitive-command registry when it is enabled, so their arguments are replaced with `***` in everything the
  framework sends to UltiCloud (the panel console, error reports and chat). The list is taken from the commands' own
  declarations: every alias of every command that takes arguments. The local console and log files keep the module's
  own `******` mask, which is unchanged.
- 在 UltiTools-API 6.3.1 上，模块启用时会把 `/login`、`/l`、`/register`、`/reg`、`/changepassword`、`/changepw`、`/cpw`、
  `/setpassword`、`/setpw`、`/recover`、`/logadmin`、`/loginadmin` 和 `/regs` 登记到框架的敏感命令表，框架发往 UltiCloud 的所有内容
  （面板控制台、错误报告、聊天）中，这些命令的参数都会被替换为 `***`。列表取自命令本身的声明：凡是带参数的命令，其全部别名都会登记。
  本地控制台与日志文件仍使用模块自己的 `******` 遮蔽，规则不变。

### Changed

- When a second `/panel` replaces a link before the first one reached the player, the older link now ends silently
  instead of printing "Failed to generate panel link" next to the working link. A web registration that finishes after
  its link ended and is refused by `max-register-per-ip` now shows the address-limit message instead of asking the
  player to run `/panel` again (UltiKits/UltiLogin#74).
- 连续两次执行 `/panel` 时，若较早的链接在送达玩家前已被新链接取代，现在会静默结束，不再在可用链接旁显示“生成面板链接失败”。
  链接结束后才完成、并因 `max-register-per-ip` 被拒绝的网页注册，现在显示 IP 注册上限提示，而不是让玩家重新执行 `/panel`
  （UltiKits/UltiLogin#74）。
- Declining a web sign-in with "Not me" now uses neutral wording and asks the player to run `/panel` again. The bind
  and replace pages' "Cancel" buttons give the same declined message; the unused old refusal text is no longer shipped.
- 在网页登录页点击“不是我”时，现在使用中性的拒绝提示，并说明需重新执行 `/panel`。绑定页和替换页的“取消”按钮也显示同一条提示；不再随模块提供无人读取的旧拒绝文字。
- Requires UltiTools-API 6.3.1 or later. `api-version` rises from 630 to 631, so UltiTools-API 6.3.0 refuses this
  version at load with a warning that the UltiTools version is outdated.
- 需要 UltiTools-API 6.3.1 或更高版本。`api-version` 从 630 提高到 631，UltiTools-API 6.3.0 会在加载时拒绝此版本，并警告
  UltiTools 版本过旧。
- `/panel` now creates its link through UltiTools-API 6.3.1's player-link API instead of the module's own HTTP request, and
  nothing is polled any more: UltiCloud reports the result as an event. All three proofs still work (logged in in game, an
  already linked account, a web registration). A sign-in that completes is answered to UltiCloud (account created, account
  already exists, not requested, registration rejected, login plugin unavailable); a repeated delivery of the same sign-in
  creates and logs in nothing twice; a sign-in that arrives after the player left, the server restarted or the link ended
  creates a requested account but logs nobody in, and tells a player who is online to run `/panel` again. A link ends when
  UltiCloud says so (expired, cancelled, declined) or at its own expiry time, which holds the login countdown for at most
  ten minutes.
- Messages changed. New: "You have been logged in via UltiCloud." (no more "(Player)" or "(Server Owner)"), "The web panel
  sign-in is complete.", a cancelled link now says to run `/panel` again (cancelling is final), the rate-limit and
  link-not-permitted answers, "Your game account could not be created. Run /panel again to retry.", and the late sign-in
  line. The refusal reasons the old protocol gave are gone: clicking "Not me" now says "The web panel sign-in was
  declined. Run /panel again for a new link."
- A game password set with `/setpassword` is now described as a backup for when UltiCloud cannot be reached, and the
  player is told to use a password different from their UltiKits account. The reminder follows every web sign-in of an
  account that has no game password and every join, `/login` and re-prompt in which that account is not logged in; the
  `/login` refusal and `/setpassword`'s help text say the same.
- `/panel` for a name without an account is refused before any link is requested when its address has already reached
  `max-register-per-ip`, so the web side no longer creates an UltiKits account the game would refuse. The limit is checked
  again when the web sign-in finishes.
- 现在 `/panel` 通过 UltiTools-API 6.3.1 的玩家链接接口创建链接，不再使用模块自己的 HTTP 请求，也不再轮询：UltiCloud 以事件报告结果。三种证明仍然
  可用（已在游戏内登录、已关联账号、网页注册）。完成的网页登录会回执给 UltiCloud（账号已创建、账号已存在、未要求、注册被拒绝、登录插件不可用）；
  同一次登录重复投递不会重复建号或登录；玩家已退出、服务器已重启或链接已结束后才到达的登录会创建被要求的账号但不让任何人登录，并提示在线的玩家重新
  执行 `/panel`。链接在 UltiCloud 报告结束（过期、取消、拒绝）时，或到自己的过期时间时结束，对登录倒计时的暂停最长十分钟。
- 提示文字有变化。新增：“You have been logged in via UltiCloud.”（不再区分 Player／Server Owner）、网页登录完成提示、取消后需重新执行 `/panel`（取消是终态）、
  请求太频繁和不允许生成链接的提示、游戏账号创建失败提示，以及迟到登录的提示。旧协议给出的各种拒绝原因已取消，点击“不是我”会提示“网页面板登录已被拒绝。请重新执行 /panel 获取新链接。”。
- 用 `/setpassword` 设置的游戏密码现在被说明为 UltiCloud 连不上时用的备用密码，并提醒玩家使用与 UltiKits 账号不同的密码。每次没有游戏密码的账号经网页登录后，
  以及该账号未登录时的每次进服、`/login` 和再次提示，都会提醒；`/login` 的拒绝提示和 `/setpassword` 的帮助文字同样如此。
- 名字没有账号时，若其地址已达 `max-register-per-ip`，`/panel` 在请求链接前就会拒绝，网页不再建出游戏会拒绝的 UltiKits 账号；网页登录完成时会再检查一次。

### Removed

- UltiLogin 2.0.0's `/panel` request path (the HTTP call to UltiCloud, the three-second polling, the owner/player
  distinction in the sign-in message, the four refusal reasons and the credential-refused message) is gone, with no
  bridge: UltiLogin 2.0.0's `/panel` does not work on UltiTools-API 6.3.1, so update to this version. Players can still
  use `/login`.
- UltiLogin 2.0.0 的 `/panel` 请求路径（对 UltiCloud 的 HTTP 请求、三秒轮询、登录提示中服主／玩家的区分、四种拒绝原因以及凭据被拒绝的提示）已移除，且没有
  兼容桥接：UltiLogin 2.0.0 的 `/panel` 在 UltiTools-API 6.3.1 上不能使用，请更新到此版本。玩家仍可使用 `/login`。

### Fixed

- On a Paper version that lacks an event one of the login protections uses, the other protections are still registered.
  The mount guard falls back to the older mount event; the item-pick, sign-opening and equipment-slot-swap guards are each
  skipped with one console warning naming the missing hook when the server has no equivalent event. Before, one missing
  event could stop the remaining Paper-specific protections from registering (UltiKits/UltiLogin#83).
- 在缺少某个登录保护所用事件的 Paper 版本上，其余保护仍会注册。骑乘保护会改用旧的骑乘事件；服务端没有等价事件时，拾取方块、打开告示牌和装备栏交换保护
  会各自跳过，并在控制台给出一条指明缺失钩子的警告。此前缺少一个事件可能导致其余 Paper 专属保护都无法注册（UltiKits/UltiLogin#83）。
- A player who is not logged in and slides sideways off a block edge is now put back at the centre of the block column
  they stood in, at the lowest height where their bounding box does not collide with the real block shapes (full blocks
  and slabs alike); when no such height exists the player stays where they were (UltiKits/UltiLogin#74).
- 未登录玩家从方块边缘横向滑落时，现在会被放回原所在方块列的中心，高度取其碰撞箱不与实际方块形状（完整方块与台阶均按实际形状）相交的最低位置；
  找不到这样的高度时玩家留在原处（UltiKits/UltiLogin#74）。
- Expired failed-login locks (per address, per account and per address-and-account pair) of players who never return
  are now cleared by the regular failed-login housekeeping instead of staying in memory until shutdown
  (UltiKits/UltiLogin#65, UltiKits/UltiLogin#88).
- 从未再回来的玩家留下的已过期登录失败锁定（按地址、按账号、按地址与账号组合）现在会在常规的登录失败清理中移除，不再一直留在内存中直到关服
  （UltiKits/UltiLogin#65、UltiKits/UltiLogin#88）。

## [2.0.0] - 2026-10-21

### Added

- `/setpassword <new> <confirm>` (alias `/setpw`) sets the first game password of an account created on the web
  through `/panel`. It works only while the player is logged in and the account has no game password, and it follows
  the same password rules as `/register`; afterwards `/login` works with it. An account that already has a password
  is told to use `/changepassword`.
- `/setpassword <新密码> <确认>`（别名 `/setpw`）为通过 `/panel` 在网页上创建的账号设置第一个游戏密码。仅在玩家已登录且账号没有
  游戏密码时可用，密码规则与 `/register` 相同；之后即可用 `/login` 登录。已有密码的账号会被提示使用 `/changepassword`。

- A web registration counts as an UltiLogin registration. When a player whose name has no UltiLogin account on this
  server creates a new UltiKits account on the `/panel` page, the game creates their UltiLogin account without a game
  password, logs them in and tells them once to set one with `/setpassword`. `/login` refuses such an account, whatever
  is typed, until a game password is set, and the refused try is not counted as a wrong password. If the player
  registers in game first, that account is kept untouched. A `max-register-per-ip` limit, when set, applies to it too.
  With `gui-mode.enabled: true` such an account is never shown the number pad, which no digits could satisfy: on
  joining and at every re-prompt the player is told to log in with `/panel` and then set a game password.
- 网页注册视同 UltiLogin 注册。名字在本服务器上没有 UltiLogin 账号的玩家在 `/panel` 页面上新建 UltiKits 账号后，游戏会为其创建
  一个没有游戏密码的 UltiLogin 账号、让其登录，并提示一次用 `/setpassword` 设置游戏密码。在设置游戏密码之前，无论输入什么
  `/login` 都会拒绝该账号，且不计为密码错误。若玩家先在游戏内注册，则保留该账号不变。设置了 `max-register-per-ip` 时同样适用。
  在 `gui-mode.enabled: true` 下，这样的账号不会弹出任何数字都无法通过的数字键盘：进入服务器及每次再次提示时，玩家都会被告知
  用 `/panel` 登录，然后设置游戏密码。

- Every web outcome of a `/panel` link is shown in game: cancelled on the page, refused by the web (with the reason),
  expired, signed in, or the server's UltiCloud credential refused (also logged to the console). While a player who
  has not logged in holds a pending link, the login countdown is paused; it resumes with the time that was left when
  the link is cancelled, refused or expires, never with a fresh full timeout. The other restrictions stay. A player who
  leaves the server loses their pending links, so a sign-in completed on the web after they left logs nobody in.
- `/panel` 链接在网页上的每种结果都会在游戏内显示：网页取消、网页拒绝（附原因）、链接过期、登录成功，或服务器的 UltiCloud 凭据被
  拒绝（同时写入控制台）。未登录的玩家持有待处理链接期间，登录倒计时暂停；链接被取消、拒绝或过期后，按暂停时剩余的时间继续，
  绝不重新计满。其他限制保持不变。玩家离开服务器后其待处理链接作废，
  此后在网页上完成的登录不会让任何人登录。

### Changed

- **Lockout redesign (UltiKits/UltiLogin#50):** BOTH now counts and locks each (address, account UUID) pair,
  independently of that account at other addresses, and separately locks an address after `max-login-attempts`
  different accounts fail there. Success clears only its own pair, never the address's failed-account memberships.
  IP-mode successes no longer clear the shared address count, closing the success-reset bypass. IP counts and
  each BOTH address membership expire `lockout-duration` seconds after their latest failure; unlocked UUID/pair
  counts still reset only on their own success or corresponding lock expiry. BOTH is the new fresh/missing-key
  default. Existing operator values (including IP and lowercase uuid) stay byte for byte; unusable values warn and
  fall back to BOTH only in memory. Recognised old shipped comments refresh without overwriting custom comments.
- **登录封禁重构（UltiKits/UltiLogin#50）：** BOTH 改为按（地址、账号 UUID）组合计数并封禁，同一账号在其他地址不受该组合封禁影响；
  同一地址失败的不同账号数达到 `max-login-attempts` 时另封禁整个地址。成功只清除自身组合计数，不清除地址集合。
  IP 模式成功不再清除共用地址计数，修复成功登录清零绕过；IP 计数和 BOTH 的每个地址集合成员在最近一次失败的 `lockout-duration` 秒后过期。
  未封禁的 UUID/组合计数仍只在自身成功或对应封禁到期时重置。新文件或缺少键时默认 BOTH；现有值（含 IP、小写 uuid）逐字节保留，
  无效值只警告并在内存回退到 BOTH。已识别的旧出厂注释更新，自写注释不覆盖。

- **`/panel` requires the server to be signed in to UltiCloud.** Create and poll both use the server owner's
  credential; there is no anonymous fallback or grace period for older plugins. If the server is not signed in,
  no link is created: the player is told to ask the owner to run `ulticloud login` in the console. A failed creation
  restores the remaining login countdown silently; it does not grant a new timeout. A refused credential (HTTP
  401/403) is reported in game and in the console, never retried without it. Opening a link never logs the player
  in by itself: the page asks for the linked account's password, a device that account told it to remember (one
  click), confirmation by a signed-in account (only for a player logged in in game), or a new account (only for a
  name without an UltiLogin account). A name with an UltiLogin account that is neither logged in in game nor linked
  is refused until the player runs `/login` once. Normal website account login, browser link verification,
  completion and cancellation, and game `/login` remain available.
- **`/panel` 要求服务器先登录 UltiCloud。** 创建和轮询链接都使用服务器所有者的凭据；没有匿名回退，也不为旧插件保留宽限期。
  服务器未登录时不生成链接，玩家会被提示请服主在控制台执行 `ulticloud login`。创建失败会按剩余时间静默恢复登录倒计时，
  不会重新给予完整超时。凭据被拒绝（HTTP 401/403）时会在游戏内及控制台提示，绝不改用无凭据请求重试。仅打开链接不会让玩家登录：
  网页会要求输入关联账号的密码、使用该账号让其记住的设备（点击一次）、由已登录账号确认（仅限已在游戏内登录的玩家），或新建账号
  （仅限没有 UltiLogin 账号的名字）。已有 UltiLogin 账号、但既未在游戏内登录也未关联的名字会被拒绝，直到玩家先执行一次 `/login`。
  正常网站账号登录、浏览器链接验证／完成／取消，以及游戏 `/login` 均保留。

- UltiLogin 2.0.0 requires UltiTools-API 6.3.0 or later and raises `api-version` in `plugin.yml` from `620`
  (the last released version, 1.0.0) to `630`. Older frameworks cannot load this module; upgrade UltiTools before
  installing it. A new module JAR needs a server restart; `/ul reload` only reloads configuration
  (UltiKits/UltiTools-Reborn#544).
- UltiLogin 2.0.0 需要 UltiTools-API 6.3.0 或更高版本，`plugin.yml` 中的 `api-version` 从上一个发布版本 1.0.0 的 `620`
  提高到 `630`。更早的框架无法加载本模块；请先升级 UltiTools，再安装本模块。新的模块 JAR 需要重启服务器，`/ul reload` 只会
  重载配置（UltiKits/UltiTools-Reborn#544）。

- `plugin.yml` now declares `identify-string: ultilogin`, the key of this module's entry in the UltiCloud catalogue.
  The framework's update check and `/upm update` skip a module that does not declare it, so this module now takes part
  in both: a later published version carrying the same key is reported at startup and can be installed with
  `/upm update` (UltiKits/UltiTools-Reborn#474).
- `plugin.yml` 现在声明 `identify-string: ultilogin`，即本模块在 UltiCloud 模块目录中的条目键。框架的更新检查和 `/upm update`
  会跳过未声明该键的模块，因此本模块现在会参与两者：带有同一键的更高发布版本会在启动时提示，并可用 `/upm update` 安装
  （UltiKits/UltiTools-Reborn#474）。

- `max-register-per-ip` in `config/login.yml` now ships as `0` (no per-IP registration limit) instead of `3`. Many
  players can share one public IP address (carrier-grade NAT, common in mainland China and on mobile and campus
  networks), so a limit can stop legitimate players from registering; the comment above the key now says so. Only a
  file without the key gets the new default: a value already in your file, including `3`, is kept, and only the comment
  earlier versions wrote above it is replaced. When you set a limit, it also applies to an account created on the web
  through `/panel`: the web page reports the registration, but the game refuses the account and the player sees the
  IP-limit message.
- `config/login.yml` 中的 `max-register-per-ip` 出厂值由 `3` 改为 `0`（不限制同一 IP 的注册数）。许多玩家可能共用同一个公网
  IP（运营商级 NAT，在中国大陆以及移动网络、校园网中很常见），限制可能导致正常玩家无法注册；该键上方的注释现已写明这一点。
  只有缺少该键的文件才写入新默认值：文件中已有的值（包括 `3`）保持不变，只替换旧版本写在其上方的注释。设置限制后，它同样
  适用于通过 `/panel` 在网页上创建的账号：网页会显示注册成功，但游戏内拒绝创建账号，玩家会看到 IP 上限提示。

- `allowed-commands: []` (or `~`) in `config/login.yml` no longer refuses every command to a player who has not
  logged in. The setting is declared `@NotEmpty`, and from UltiTools 6.3.0 the framework treats an empty value of such a
  list as unusable: the module runs on the shipped list (`login, l, register, reg, panel, regs, recover`) and logs one
  WARNING naming `allowed-commands`, the value as written and that default. The file is left exactly as you wrote it.
  Before, `[]` was loaded as an empty list, so `/login` and `/register` were refused too; `~` ran the default list but
  the file was rewritten. To allow fewer commands, list them; to allow more, add them (UltiKits/UltiLogin#52).
- `config/login.yml` 中的 `allowed-commands: []`（或 `~`）不再让未登录玩家的所有命令都被拒绝。该设置声明了 `@NotEmpty`，
  自 UltiTools 6.3.0 起框架把此类列表的空值视为不可用：模块改用出厂列表（`login, l, register, reg, panel, regs,
  recover`），并记录一条 WARNING，写明 `allowed-commands`、你写下的值与该默认值；文件保持你写的原样。此前 `[]` 按空列表
  加载，连 `/login` 与 `/register` 也会被拒绝；`~` 会使用默认列表，但文件会被改写。想放行更少的命令，请逐条列出；
  想放行更多，请追加（UltiKits/UltiLogin#52）。

- Message and title settings in `config/login.yml` — the three GUI titles (`gui-mode.title-login`,
  `gui-mode.title-register`, `gui-mode.title-confirm`) and the twenty-one messages (`messages.register-prompt`,
  `register-prompt-gui`, `login-prompt`, `login-prompt-gui`, `register-success`, `login-success`, `already-logged`,
  `not-registered`, `already-registered`, `password-mismatch`, `password-too-short`, `password-too-long`,
  `timeout-kick`, `account-locked`, `attempts-remaining`, `gui-password-invalid`, and `messages.admin.password-reset`,
  `force-login`, `unregister`, `player-not-found`, `account-not-found`) — are written in the server's language when
  the module starts, and the file is what the module shows (for example `messages.login-success:
  '&aLogin successful! Welcome back!'` under `language: en`); previously they were fixed Chinese text, so
  `language: en` had no effect on them. A setting that is still built-in text — in any language, or a default an
  earlier version shipped — follows `language`: it is rewritten when the module starts or after `/ul reload`. A
  setting you edited is kept. To keep a built-in text but stop it following `language`, change at least one
  character (UltiKits/UltiLogin#20). The text written is this module's built-in text: edit these settings in `config/login.yml`; an edit of the extracted
  language file does not change them (earlier versions never read them from the language file either).
- `config/login.yml` 中的消息与标题设置——三个界面标题（`gui-mode.title-login`、`gui-mode.title-register`、
  `gui-mode.title-confirm`）与二十一条消息（`messages.register-prompt`、`register-prompt-gui`、`login-prompt`、
  `login-prompt-gui`、`register-success`、`login-success`、`already-logged`、`not-registered`、`already-registered`、
  `password-mismatch`、`password-too-short`、`password-too-long`、`timeout-kick`、`account-locked`、`attempts-remaining`、
  `gui-password-invalid`，以及 `messages.admin.password-reset`、`force-login`、`unregister`、`player-not-found`、
  `account-not-found`）——在模块启动时按服务器语言写入，文件内容即模块显示的内容；此前它们是写死的中文，`language: en`
  对它们不起作用。仍为内置文本（任一语言的内置文本，或旧版本的出厂默认值）的设置会跟随 `language`：模块启动或执行
  `/ul reload` 后改写为当前语言的文本。你改过的设置保持不变。若想保留内置文本又不让它跟随语言，请至少改动一个字符
  （UltiKits/UltiLogin#20）。写入的是本模块的内置文本：请在 `config/login.yml` 中修改这些设置；修改已解压的语言文件不会改变它们（旧版本同样从不从语言文件读取它们）。

- `language: en` now applies to everything this module shows or logs: the help of `/login`,
  `/register`, `/changepassword`, `/logadmin` and `/panel`, the `/changepassword` and `/logadmin`
  replies, the `/logadmin info` block, the registration refusal when an IP has reached its limit,
  the session auto-login line, the login and registration keypads (item names, lore, the
  confirmation step and the registration failure), the seven command descriptions, and the console
  lines. Most of this was fixed Chinese text in every language, although the language files already
  held English text for much of it that no code read; the console lines were fixed English text and
  now follow `language: zh` too (UltiKits/UltiLogin#20).
- The login and registration keypads' buttons now work under every language and under titles you
  have customised; how the keypads are recognised is in the UltiKits/UltiLogin#35 entry under
  `### Fixed`. They used to be
  recognised by whether the inventory title contained the Chinese word for "password", "login" or
  "register": a keypad whose title contained none of them cancelled every click, which with the
  titles now following `language` would have included the English ones, and another plugin's
  inventory whose title happened to contain one of those words could be clicked by a player who had
  not logged in (UltiKits/UltiLogin#20).
- `language: en` 现在对本模块显示或记录的全部内容生效：`/login`、`/register`、`/changepassword`、`/logadmin`、`/panel`
  的帮助，`/changepassword` 与 `/logadmin` 的回复，`/logadmin info` 信息块，IP 注册数达到上限时的拒绝提示，会话自动登录
  提示，登录与注册数字键盘（物品名称、说明、确认步骤与注册失败提示），七个命令描述以及控制台日志。其中大部分原先在任何
  语言下都是写死的中文，而语言文件中其实已有其中许多内容的无人读取的英文文本；控制台日志原先写死为英文，现在也跟随
  `language: zh`（UltiKits/UltiLogin#20）。
- 登录与注册数字键盘的按钮现在在任何语言以及你自定义的标题下都能正常使用；键盘如何识别见 `### Fixed` 中 UltiKits/UltiLogin#35
  一条。此前的识别方式是
  物品栏标题是否包含"密码"、"登录"或"注册"：标题不含这些词的键盘会取消每一次点击——标题跟随 `language` 后英文标题也会如此；
  而其他插件的物品栏只要标题恰好含有其中一个词，未登录的玩家就能在其中点击（UltiKits/UltiLogin#20）。

- A wrong code in `/recover <code> <password> <confirm>` now says how many attempts are left, for
  example `Invalid verification code! Remaining attempts: 2`. It used to show the placeholder itself,
  `Remaining attempts: {COUNT}`, because the recovery path never filled it in; `/regs <code>`
  already did (UltiKits/UltiLogin#21).
- `/recover <验证码> <密码> <确认密码>` 输错验证码时，现在会显示剩余尝试次数，例如 `验证码错误！剩余尝试次数: 2`。
  此前找回密码流程从未填入该值，直接显示占位符 `{COUNT}`；`/regs <验证码>` 一直是正常的（UltiKits/UltiLogin#21）。

- A player who has not logged in can no longer equip or remove an armor stand's items, interact with
  an entity at a precise point on its body, or swap their main hand and off hand. All three were
  still allowed: the login protection already refused ordinary entity interaction, but Bukkit
  delivers each of these through a separate event, so the existing guards never saw them.
  Armor-stand equipping is the one that was reported and reproduced — an unauthenticated player
  placed a block onto an armor stand and their held stack went down by one.
- Writing a sign is now refused before login. Another plugin can open a sign editor for a player who
  has not logged in yet, which follows no interaction of the player's own, so nothing else refused
  it. Opening the editor is refused as well as the write.
- Writing a book is now refused before login. A player who has not logged in really can reach the
  book editor — the client opens it without asking the server, so no guard can stop it opening — and
  the write then reaches the server on its own, where nothing else refused it. The editor still
  opens; the text and the signature no longer do anything, and the book stays blank.
- Also refused before login, though no way to reach it was demonstrated and none may exist: dragging
  items inside an inventory, middle-click item pick, swapping the held item with an equipment slot,
  and recipe-book clicks. These are refused explicitly rather than left resting on the expectation
  that other guards make them unreachable (UltiKits/UltiLogin#24).
- 未登录的玩家现在无法再为盔甲架穿脱物品、对实体身体的精确位置进行交互，也无法交换主手与副手的物品。此前这三种
  操作均可执行：登录保护已经拦截了普通的实体交互，但 Bukkit 通过各自独立的事件分发上述操作，因此原有的拦截从未
  收到它们。其中被报告并复现的是盔甲架穿戴——未登录玩家成功把一个方块装备到盔甲架上，其手持物品数量随之减少一个。
- 登录前书写告示牌现在会被拒绝。其他插件可以为尚未登录的玩家打开告示牌编辑界面，这一路径不经过该玩家自身的任何
  交互，因此此前没有任何拦截。除写入之外，打开编辑界面本身也会被拒绝。
- 登录前书写成书现在会被拒绝。未登录玩家确实能打开成书编辑界面——该界面由客户端自行打开，不询问服务器，因此
  任何拦截都无法阻止它打开——写入随后会独立到达服务器，而此前没有任何拦截。编辑界面仍会打开，但输入的正文与
  签名不再产生任何效果，成书保持空白。
- 以下操作在登录前同样会被拒绝，但并未证实存在可触发的路径，也可能本就不存在：在物品栏内拖拽物品、中键取物、
  将手持物品与装备栏互换，以及配方书点击。此处选择明确拒绝，而不是继续依赖"其他拦截使其无法触发"这一预期
  （UltiKits/UltiLogin#24）。
- After `/upm uninstall UltiLogin`, this module's commands (`/login`, `/register`,
  `/changepassword`, `/logadmin`, `/recover`, `/regs`, `/panel`) are now really removed and its
  `LoginProtectionListener` stops firing. Previously this module replaced the framework's unload
  method with one that only logged a line, so both stayed active until the server restarted
  (UltiKits/UltiLogin#29).
- 执行 `/upm uninstall UltiLogin` 后，本模块的命令（`/login`、`/register`、`/changepassword`、
  `/logadmin`、`/recover`、`/regs`、`/panel`）现在会被真正移除，其 `LoginProtectionListener` 监听器也不再
  触发。此前本模块用一个只打印日志的方法替换了框架的卸载方法，因此两者都会一直保持生效，直到服务器重启
  （UltiKits/UltiLogin#29）。
- With `security.max-login-attempts: 0` (unlimited attempts), a wrong password now replies "Wrong password! Please
  try again." instead of claiming the account was locked when nothing was locked. This reply uses `wrong_password`
  in the module's language catalogue and follows `language`. With a limit, a wrong password shows the remaining
  attempts until a lock is actually reached, then shows `messages.account-locked` (UltiKits/UltiLogin#23).
- 设置 `security.max-login-attempts: 0`（不限制尝试次数）时，输错密码现在回复“密码错误！请重试。”，不再在实际未封禁时声称
  账号已锁定。该回复取自本模块语言文件的 `wrong_password`，跟随 `language`。设置次数上限时，输错密码会显示剩余次数，
  只有实际达到封禁条件时才显示 `messages.account-locked`（UltiKits/UltiLogin#23）。

### Removed

- `lang/en.yml` and `lang/zh.yml`. The framework reads only `lang/en.json` and `lang/zh.json`, and
  every entry in the two YAML files was a copy of an entry in the JSON file of the same language, so
  editing them never changed anything. If you customised `lang/*.yml` on disk, carry those edits into a
  custom language file, not into the official `lang/*.json`: copy the official file in the same `lang/` folder to a name that starts with its language code and a hyphen,
  keeping the extension (for example `lang/en-myserver.json`), and set `language: en-myserver` in `plugins/UltiTools/config.yml`.
  An edit made in an official file is undone when the file is restored, at every start and module reload,
  and survives only in its `.bak` (UltiKits/UltiTools-Reborn#616).
- The `email_bind_reward` and `panel_auth_success` language entries. No code ever read them, so
  removing them changes nothing players see.
- 移除 `lang/en.yml` 与 `lang/zh.yml`。框架只读取 `lang/en.json` 与 `lang/zh.json`，两个 YAML 文件中的每一条都是同语言
  JSON 文件中某一条的副本，因此修改它们从未产生任何效果。若你在磁盘上自定义过 `lang/*.yml`，请把这些修改放进自定义语言文件，
  而不是官方的 `lang/*.json`：在同一 `lang/` 目录中把官方文件复制为以其语言代码加连字符开头、扩展名不变的文件
  （例如 `lang/zh-myserver.json`），并在 `plugins/UltiTools/config.yml` 中设置 `language: zh-myserver`。在官方文件中
  做的修改会在每次启动和模块重载恢复该文件时被撤销，只保留在其 `.bak` 中（UltiKits/UltiTools-Reborn#616）。
- 移除 `email_bind_reward` 与 `panel_auth_success` 两个语言条目。从未有代码读取它们，因此移除它们不会改变玩家看到的任何内容。

- The module's own `UltiLogin 已禁用！` ("UltiLogin disabled!") console line on unload and its own
  `UltiLogin 配置已重载！` ("UltiLogin configuration reloaded!") console line on `/ul reload UltiLogin`
  (both printed in Chinese under either `language` setting), and the never-read `login_disabled` and
  `login_reloaded` language keys that described them. UltiTools 6.3.0 logs one reload line per module
  (`Module 'UltiLogin' reloaded.`). Reloading still re-reads `login.yml` into the running module,
  exactly as before: that was already done by the framework's reload method, which this module's
  override called first (UltiKits/UltiLogin#29).
- 移除本模块卸载时输出的"UltiLogin 已禁用！"控制台行、`/ul reload UltiLogin` 时输出的
  "UltiLogin 配置已重载！"控制台行，以及未被读取的 `login_disabled`、`login_reloaded` 语言键。
  UltiTools 6.3.0 会为每个模块输出一行重载日志（`Module 'UltiLogin' reloaded.`）。重载仍会像以前一样把
  `login.yml` 重新读入运行中的模块：此前本模块的重载方法已先调用框架的重载方法完成这一步
  （UltiKits/UltiLogin#29）。
- The `messages.wrong-password` setting in `config/login.yml`. It never took effect in any version:
  no code read it, so editing it never changed what a player saw. The wrong-password reply that
  now exists (see `### Fixed`) takes its text from this module's language file instead — entry
  `wrong_password` in `lang/<language>.json`, beside the `config` folder — so it follows the
  server's `language` setting. To customise it, copy the official language file to one whose name starts
  with its language code and a hyphen (for example `lang/en-myserver.json`), edit `wrong_password` there
  and set `language: en-myserver` in `plugins/UltiTools/config.yml`; an edit made in the official file
  itself is restored at the next start or module reload, the edited file kept as `.bak` (UltiKits/UltiTools-Reborn#616).
  A server upgraded from an earlier version keeps the key in its `login.yml`, because the framework
  never deletes a key from an operator's file; while it is there, the module logs one warning at
  startup and on every reload of this module (`/ul reload` or `/ul reload UltiLogin`), naming the
  file and the key, and the key can simply
  be deleted (UltiKits/UltiLogin#23).
- 移除 `config/login.yml` 中的 `messages.wrong-password` 设置项。它在任何版本中都从未生效：没有任何代码读取它，
  修改它从未改变玩家看到的内容。现在新增的"密码错误"回复（见 `### Fixed`）改为从本模块的语言文件读取文本——
  `config` 文件夹旁 `lang/<语言>.json` 中的 `wrong_password` 条目——因此会跟随服务器的 `language` 设置，
  要自定义它，请把官方语言文件复制为以其语言代码加连字符开头的文件（例如 `lang/zh-myserver.json`），在副本中修改
  `wrong_password`，并在 `plugins/UltiTools/config.yml` 中设置 `language: zh-myserver`；直接修改官方文件的改动会在
  下次启动或模块重载时被恢复，修改过的文件保留为 `.bak`（UltiKits/UltiTools-Reborn#616）。
  从旧版本升级的服务器，其 `login.yml` 中仍会保留该键，因为框架从不删除运维文件中的键；只要该键还在，
  本模块会在启动时以及每次重载本模块时（`/ul reload` 或 `/ul reload UltiLogin`）记录一条警告，指出文件与键名，直接删除该键即可
  （UltiKits/UltiLogin#23）。

### Fixed

- Passwords no longer reach the server log in plain text. Paper writes every player command line to the console and
  `logs/latest.log`, and UltiTools-API 6.3.0 mirrors the console to the UltiPanel log stream, so `/login`, `/register`,
  `/changepassword`, `/setpassword`, `/recover` and `/logadmin reset`, with every alias, used to be recorded with the
  password. While the module is enabled a filter on the server's Log4j root logger now replaces their arguments with
  `******` (`Steve issued server command: /login ******`), in any letter case and with any namespace prefix; other
  commands are logged unchanged, and the filter is removed when the module is unloaded. The filter itself does not
  cover the framework's remote-command records or the reply to `logadmin reset` run from the console
  (UltiKits/UltiLogin#57). As of UltiTools-API 6.4.0, the module's existing sensitive-command registration
  makes the framework record a remote reset as `logadmin ***` in its echo, blocked/failure lines, remote-action audit
  target and panel log stream (UltiKits/UltiTools-Reborn#868); 6.3.x still records the command in plain text.
  Update the framework or reset passwords in game. The command's own reply is unchanged; see README Known limitations.
- 密码不再以明文进入服务器日志。Paper 会把玩家输入的每条命令写入控制台和 `logs/latest.log`，UltiTools-API 6.3.0 还会把控制台同步到
  UltiPanel 面板日志流，因此 `/login`、`/register`、`/changepassword`、`/setpassword`、`/recover` 和 `/logadmin reset`
  （含所有别名）过去会连同密码一起被记录。现在模块启用期间，服务器 Log4j 根日志器上的过滤器会把这些命令的参数替换为 `******`
  （`Steve issued server command: /login ******`），不区分大小写、带任何命名空间前缀均可；其他命令照常记录，模块卸载时过滤器随之
  移除。过滤器本身不覆盖框架的远程命令记录，也不覆盖在控制台执行 `logadmin reset` 时的回复（UltiKits/UltiLogin#57）。
  自 UltiTools-API 6.4.0 起，模块已有的敏感命令登记会让框架把远程重置记录为 `logadmin ***`，覆盖回显、拦截／失败行、
  远程操作审计日志的目标字段与面板日志流（UltiKits/UltiTools-Reborn#868）；6.3.x 仍记录明文命令，请升级框架或在游戏内重置密码。
  命令自身的回复不变，详见 README 的“已知限制”。
- The failed-login count now follows what `security.lockout-type` locks. With `UUID` it is kept per account, so
  one account's lock no longer leaves every other account at the same address one wrong password away from being
  locked, and one account's wrong passwords no longer count against another's; `messages.attempts-remaining`
  is per account too. With `IP` it stays per address (accounts behind one address share it, by design). With
  `BOTH`, failures are counted per (address, account UUID) pair and separately by different failing accounts at
  each address, as described in the lockout redesign above; remaining attempts follow the pair's count
  (UltiKits/UltiLogin#48, UltiKits/UltiLogin#45).
- 失败登录次数现在按 `security.lockout-type` 所封禁的对象计数。使用 `UUID` 时按账号计数：一个账号被封禁后，同一地址上
  的其他账号不再只差一次输错就被封禁，一个账号输错密码也不再算到另一个账号头上；`messages.attempts-remaining`
  同样按账号。使用 `IP` 时仍按地址计数（同一地址背后的账号共用，设计如此）。使用 `BOTH` 时按（地址、账号 UUID）组合计数，
  另统计每个地址上失败的不同账号数，详见上面的登录封禁重构；显示的剩余次数按组合计数
  （UltiKits/UltiLogin#48、UltiKits/UltiLogin#45）。
- An account write whose stored row no longer exists is now reported as failed on every storage type. On a
  database shared by several servers, another server's `/logadmin unregister` between this module's read and
  its write used to leave the write silently lost. Each of the six writes (login, panel login, `/changepassword`,
  an admin password reset, a recovery password reset, an email bind) now logs its own error line followed by
  "The stored account row no longer exists, so nothing was written" and takes the result it already has for a
  failed write: an admin or recovery reset hands out no new password and `/changepassword` does not change
  anything, while a login, a panel login and an email bind carry on as they do for a failed write (a player
  whose bind was lost is still told it succeeded and still receives the reward) (UltiKits/UltiLogin#47).
- 账号记录已不存在时的写入，现在在所有存储类型上都按失败处理。多台服务器共用数据库时，另一台服务器的
  `/logadmin unregister` 恰好发生在本模块读与写之间，过去这次写入会悄悄落空。六处写入（登录、面板登录、`/changepassword`、
  管理员重置密码、找回密码重置、绑定邮箱）现在都会先输出该处原有的错误日志，再附上“已存储的账号记录已不存在，未写入任何内容”，
  并沿用该处对失败写入原有的结果：管理员或找回重置不会给出新密码，`/changepassword` 不会改动任何内容；登录、面板登录和
  绑定邮箱则和写入失败时一样继续（绑定丢失的玩家仍会被告知绑定成功并领取奖励）（UltiKits/UltiLogin#47）。
- The comments above the keys of `config/login.yml` (42) and `config/email.yml` (8) now come from the
  module's language files: a server set to `language: en` writes English comments on a fresh install
  (earlier versions wrote Chinese-only comments in every language). The comments the framework wrote on
  these keys, the Chinese ones earlier versions wrote included (the old comment above `security.lockout-type`
  too, UltiKits/UltiLogin#51), switch to the server's language at the next start, and after you change
  `language` and run a bare `/ul reload`; values are untouched, and a comment you wrote yourself is kept as you
  wrote it (UltiKits/UltiTools-Reborn#611). The comment above `security.lockout-type` now also says
  what each type counts and locks (see the failed-login count entry) (UltiKits/UltiLogin#46, UltiKits/UltiLogin#45).
- `config/login.yml` 与 `config/email.yml` 中各配置项上方的注释（分别 42 条和 8 条）现在取自模块的语言文件：
  `language: en` 的服务器全新安装时写入英文注释（此前所有语言下都写入纯中文注释）。框架在这些项上写下的注释（包括旧版本写下的
  中文注释，`security.lockout-type` 上方的旧注释也在内，UltiKits/UltiLogin#51）会在下次启动时、以及你修改 `language` 并执行
  不带参数的 `/ul reload` 后切换为服务器语言；配置值不变，你自己写的注释保持原样（UltiKits/UltiTools-Reborn#611）。`security.lockout-type` 上方的注释同时写明各类型计数和封禁的对象（见失败登录次数一条）（UltiKits/UltiLogin#46、UltiKits/UltiLogin#45）。
- The console warning about a setting this version no longer reads names the file exactly as it is: a
  server installed under a directory whose name contains `{KEY}` or `{REASON}` used to get a path that does
  not exist, because the path was inserted before those placeholders were filled. Every placeholder of the
  line is now filled in one pass (the same fix as UltiKits/UltiMail#37).
- 关于本版本已不再读取的配置项的控制台警告现在按原样给出文件路径：此前路径先于 `{KEY}`、`{REASON}` 占位符插入，
  安装目录名含这两个占位符的服务器会看到不存在的路径。现在同一行的所有占位符一次性替换（与 UltiKits/UltiMail#37 相同的修复）。

- Plugin NPCs are no longer treated as unauthenticated players: a player-type NPC carrying the `NPC`
  metadata that NPC plugins such as Citizens set is left alone by the whole login protection — it can take
  damage, ride and move, and it is not prompted or timed out. Before, such an NPC was invulnerable, could not
  ride and was dropped from moving vehicles (UltiKits/UltiLogin#42).
- 插件 NPC 不再被当作未登录玩家：带有 Citizens 等 NPC 插件所设 `NPC` 元数据的玩家型 NPC 不受登录保护的任何限制——可以受伤、乘骑和移动，
  也不会收到登录提示或因超时被踢出。此前这样的 NPC 无敌、无法乘骑，行驶中的载具还会让其下车（UltiKits/UltiLogin#42）。

- With `security.lockout-type: UUID`, a player whose lockout has expired gets the full
  `security.max-login-attempts` again. Before, the failure count was kept, so the first wrong password
  after the lockout locked the account again at once (UltiKits/UltiLogin#38).
- 在 `security.lockout-type: UUID` 下，封禁到期后玩家重新获得完整的 `security.max-login-attempts` 次机会。
  此前失败计数被保留，封禁结束后第一次输错密码就会立即再次锁定（UltiKits/UltiLogin#38）。

- An unusable `security.lockout-type` in `config/login.yml` (anything other than `IP`, `UUID` or `BOTH`, ignoring
  letter case and surrounding spaces) now falls back to `BOTH` in memory only. The module names the original value
  in a console warning at start-up and on `/ul reload`; the file is unchanged. Before, an unrecognised value switched
  lockout off while the wrong-password reply still claimed the account was locked (UltiKits/UltiLogin#37).
- `config/login.yml` 中无法使用的 `security.lockout-type`（忽略大小写及两端空格后，仍不是 `IP`、`UUID` 或 `BOTH` 的值）现在仅在
  内存中回退到 `BOTH`。模块在启动和 `/ul reload` 时会在控制台警告中原样引用该值，文件不变。此前无法识别的值会关闭登录封禁，
  而密码错误的回复仍称账号已被锁定（UltiKits/UltiLogin#37）。

- The registration window (`gui-mode.enabled: true`) now shows `gui-mode.title-confirm` once the first
  password is entered, and `gui-mode.title-register` again after a mismatch: the page re-opens its window
  with the new title, keeping what was entered. Before, the title was stored but the open window kept its
  first title, so both stages looked the same (UltiKits/UltiLogin#25).
- 注册窗口（`gui-mode.enabled: true`）在输入第一次密码后会显示 `gui-mode.title-confirm`，密码不一致后重新显示
  `gui-mode.title-register`：页面以新标题重新打开窗口，已输入的内容保留。此前标题只被记录，已打开的窗口仍显示最初的标题，
  两个阶段看起来一样（UltiKits/UltiLogin#25）。

- On the login screen an unauthenticated player can no longer rearrange their own inventory. While
  the login or registration keypad was open, clicks in the player's own inventory rows were allowed,
  because the keypad was recognised by the title of the whole window, and that window includes the
  player's own rows. The keypad is now recognised by which window is open — this module's own login
  or registration page, whatever its title says — and only clicks on the keypad itself are allowed;
  another inventory whose title reads like the keypad's no longer opens for a player who has not
  logged in (UltiKits/UltiLogin#35).
- 修复：未登录玩家不能再在登录界面整理自己的背包。登录或注册数字键盘打开时，玩家自己背包那几行的点击此前是被允许的，因为键盘是按
  整个窗口的标题识别的，而窗口包含玩家自己的背包行。现在按打开的是哪个窗口识别——本模块自己的登录或注册页面，无论标题如何——并且
  只允许点击键盘本身；标题看起来像键盘的其他物品栏不再对未登录玩家打开（UltiKits/UltiLogin#35）。
- A player who has not logged in can no longer be carried by a vehicle. A minecart rider, a boat's
  second-seat passenger or anyone carried by rails or water was moved across blocks while not
  logged in, because only a player steering a vehicle is held in place, and a player who quit while
  riding a moving minecart was put back in it on rejoin and carried on. A player who has not logged
  in now rides nothing: getting into a vehicle is refused, a player who quit while riding is taken
  off the vehicle one tick after rejoining (the vehicle stays where it is), a player whose login is
  revoked while riding is dismounted, and a moving minecart or boat drops such a passenger. After
  logging in they can get back in (UltiKits/UltiLogin#41).
- 修复：未登录玩家不能再被载具带着移动。此前矿车乘客、船的第二座乘客、被铁轨或水流带着走的玩家会在未登录状态下跨方块移动，
  因为只有操控载具的玩家会被拦住；坐在行驶中的矿车里下线的玩家重进时会被放回矿车并继续移动。现在未登录玩家不乘坐任何载具：
  上载具被拒绝，坐着下线的玩家重进后一刻会被请下载具（载具留在原处），登录被撤销时会下载具，行驶中的矿车或船会让这样的乘客下车。
  登录后可以重新上载具（UltiKits/UltiLogin#41）。
