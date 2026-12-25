# UltiLogin

[![UltiTools-API](https://img.shields.io/badge/UltiTools--API-7.8.0%2B-blue)](https://github.com/UltiKits/UltiTools-Reborn)
[![License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

UltiLogin 是 UltiTools 插件系统的登录验证模块，为 Minecraft 服务器提供安全的玩家认证系统。

## 功能特性

### 核心功能

- ✅ **玩家注册/登录** - 支持命令和 GUI 两种模式
- ✅ **会话保持** - 同一 IP 短期内免重复登录
- ✅ **密码安全** - SHA-256 + Salt 加密存储
- ✅ **登录保护** - 未登录时限制所有操作
- ✅ **超时踢出** - 登录超时自动踢出

### 安全特性

- ✅ **登录失败保护** - 失败次数限制 + IP/UUID 临时封禁
- ✅ **IP 注册限制** - 同一 IP 最大注册账户数限制
- ✅ **失明效果** - 未登录时添加失明效果防止偷窥

### 管理功能

- ✅ **管理员命令** - 重置密码、强制登录、删除账号
- ✅ **账号查询** - 查看玩家注册信息

### GUI 模式 (可选)

- ✅ **数字键盘界面** - 0-9 数字按钮输入密码
- ✅ **自动密码验证** - 输入完成自动提交
- ✅ **两步注册确认** - 设置密码后需再次确认

## 命令

### 玩家命令

| 命令 | 别名 | 权限 | 描述 |
|------|------|------|------|
| `/login <密码>` | `/l` | 无 | 登录账号 |
| `/register <密码> <确认>` | `/reg` | 无 | 注册账号 |
| `/changepassword <旧密码> <新密码> <确认>` | `/changepw`, `/cpw` | `ultilogin.changepassword` | 修改密码 |
| `/setpassword <新密码> <确认>` | `/setpw` | 无 | 为网页创建、尚无游戏密码的账号设置备用游戏密码 / set the backup game password of an account created on the web |
| `/panel` | — | 无 | 获取 UltiCloud 网页面板链接（登录前可用）/ get an UltiCloud web panel link (usable before `/login`) |

### 管理员命令

| 命令 | 权限 | 描述 |
|------|------|------|
| `/logadmin reset <玩家> [密码]` | `ultilogin.admin` | 重置玩家密码 |
| `/logadmin forcelogin <玩家>` | `ultilogin.admin` | 强制登录玩家 |
| `/logadmin unregister <玩家>` | `ultilogin.admin` | 删除玩家账号 |
| `/logadmin unbindemail <玩家>` | `ultilogin.admin` | 清除玩家绑定的邮箱，不删除账号；玩家可在线或离线，也可在控制台执行 / clear a player's bound email address without deleting the account; the player may be online or offline, and the console can run it |
| `/logadmin info <玩家>` | `ultilogin.admin` | 查看玩家账号信息 |

### 清除玩家绑定的邮箱 / Clearing a bound email address

玩家绑定的邮箱不能用了，或当初绑错了，可以由管理员执行 `/logadmin unbindemail <玩家>` 清除，玩家再用 `/regs <新邮箱>` 绑定。
密码、注册信息和当前登录状态不变。清除前发出的绑定验证码和找回验证码随即作废，包括正在发送的那一封。
玩家自己不能解绑。清除后再绑定，不会再次发放绑定奖励（`reward.enabled`）；即使首次绑定时奖励是关闭的，也不会补发。
控制台会记录谁清除了谁的邮箱，不记录邮箱地址。

When a player's bound address no longer works, or was the wrong one, an administrator can clear it with
`/logadmin unbindemail <player>`; the player then binds a new one with `/regs <new address>`. The password, the
registration details and the current login stay as they are. Binding and recovery codes sent before that stop working,
including one whose email is still being sent. Players cannot remove an address themselves. Binding again after that
does not pay the binding reward (`reward.enabled`) again, nor does it pay a reward that was switched off at the first
binding. The console records who cleared whose address, without the address.

## Web panel sign-in (`/panel`) / 网页面板登录

`/panel` gives the player a clickable UltiCloud link for their own game name on this server. It needs
`ulticloud.enabled: true` in `login.yml` and the server signed in to UltiCloud (`ulticloud login` in
the console). The link is created through UltiTools-API's player-link API and lives for as long as UltiCloud says;
while it is open the login countdown stays paused, for at most ten minutes. Opening the link never logs anyone in by
itself: the web page asks for a proof first, and the player is logged in in game only after the page completes. Nothing
is polled: UltiCloud reports the result and the game acts on it within a few seconds.

The web accepts one of three proofs:

1. **Logged in in game.** The player ran `/login` and then `/panel`. The page may link the game name to the UltiKits
   account the player signs in with (or creates).
2. **Already linked.** The game name is already linked to an UltiKits account on this server. The page asks for that
   account's password, or offers a device the account holder told it to remember (one click; nothing signs in by
   itself). Then the player is logged in in game.
3. **No game account yet.** The name has no UltiLogin account on this server. The page may create a new UltiKits
   account; the game then creates the player's UltiLogin account without a game password and logs them in. A web
   registration counts as an UltiLogin registration, first come first served.

No password and no password digest is ever sent to UltiCloud by this module. A name that has an UltiLogin account but is
neither logged in in game nor linked cannot sign in this way: the player runs `/login` once, then `/panel` again. To
move a game name to another UltiKits account, unlink it in the first account's settings, sign in to the other account,
and run `/panel` again.

What the player sees in game:

| Situation | Message (`language: en`) |
|---|---|
| Link delivered to a player who has not logged in | "Your login countdown is paused while the web panel link is open. You still cannot move or chat until you are logged in." |
| Signed in on the page | "You have been logged in via UltiCloud." |
| A player who was already logged in finishes a web sign-in | "The web panel sign-in is complete." |
| Signed in on the page, but updating the game account reported an error | "You are not logged in: updating your game account reported an error. Run /panel again to log in." |
| Signed in to an account that has no game password (always the case for one created on the web) | the line above, then "Your account has no game password yet. Set a backup password with /setpassword <password> <confirm>: it lets you log in with /login when UltiCloud cannot be reached. Use a password different from your UltiKits account." |
| `/login` or a join, for such an account that is not logged in | "This account was created on the web and has no game password yet. Log in with /panel, then set a backup password with /setpassword <password> <confirm> for when UltiCloud cannot be reached (different from your UltiKits password)." |
| The latest delivered link was cancelled by the plugin or player (`cancelled`) | "You cancelled the web panel sign-in. Run /panel again for a new link." |
| The web user clicked "Not me" on the confirmation page, or "Cancel" on the bind or replace page (`denied`) | "The web panel sign-in was declined. Run /panel again for a new link." |
| A newer `/panel` replaced an earlier link | No message for the earlier link; the newer link stays pending |
| Link expired | "Your web panel link has expired. Run /panel again for a new one." |
| Countdown running again | "Your login countdown has resumed. Log in before it runs out." (with the time that was left, never a fresh full timeout) |
| UltiCloud rate-limited the request | "Too many panel links were requested just now. Wait a minute, then run /panel again." |
| UltiCloud will not issue a link here | "The web panel cannot sign you in from here. If your account has a game password, log in with /login first, then run /panel again." |
| The address has reached `max-register-per-ip` (at `/panel`, and again if it reached it before the web sign-in finished) | "This IP has reached the maximum registration limit!" |
| The server is not signed in to UltiCloud | "Could not create a panel link. The server must be signed in to UltiCloud; ask the server owner to run 'ulticloud login' in the console. If already signed in, check the connection and try again." (no link; the remaining login countdown is restored silently) |
| Any other failure to create the link | "Failed to generate panel link. Please try again later." |
| The web sign-in finished but creating the game account reported an error | "Creating your game account reported an error. Run /panel again to check it and continue." |
| The web sign-in finished after the link you used had ended (you left, the server restarted, or your password changed) and you are online | "Your web panel sign-in finished after the link you used had ended. Run /panel again to log in." |
| The web sign-in finished for a name with no UltiLogin account, and no account was asked for | "You are not registered in game on this server, so the web panel cannot log you in. Use /register <password> <confirm> first." |

**The backup password, `/setpassword <new> <confirm>`.** An account created on the web has no game password, and
`/login` refuses it whatever is typed; a refused try is not counted as a wrong password. The game password of such an
account is a backup for when UltiCloud cannot be reached: the player sets it once, while logged in, with `/setpassword`
(the same password rules as `/register`), and afterwards `/login` works. The player is reminded after every web sign-in
of such an account and on every join or `/login` while not logged in, and should use a password different from the UltiKits account's. A player who never
sets one cannot log in while UltiCloud is unreachable. With `gui-mode.enabled: true` such an account is not shown the number pad at all: it gets the same
message on joining and whenever it is prompted again, so the player can type `/panel` (which is in the shipped
`allowed-commands`). An account that already has a password uses `/changepassword`.

**If the panel is unavailable** and such a player has no backup password yet: with `session-enabled: true` they are
logged in automatically when they rejoin from the same IP within `session-timeout`; otherwise an administrator runs
`/logadmin reset <player> <password>` and tells them the password.

`/panel` 为玩家提供一个可点击的 UltiCloud 链接，对应其在本服务器上的游戏名。需要在
`login.yml` 中设置 `ulticloud.enabled: true`，并且服务器已登录 UltiCloud（在控制台执行 `ulticloud login`）。链接通过 UltiTools-API
的玩家链接接口创建，有效期由 UltiCloud 决定；链接打开期间登录倒计时保持暂停，最长十分钟。仅打开链接不会让任何人登录：网页会先要求一项
证明，只有网页完成后玩家才会在游戏内登录。不再轮询：UltiCloud 报告结果，游戏在几秒内处理。

网页接受以下三种证明之一：

1. **已在游戏内登录。** 玩家先执行 `/login` 再执行 `/panel`。网页可以把游戏名关联到玩家登录（或新建）的 UltiKits 账号。
2. **已关联。** 该游戏名在本服务器上已关联某个 UltiKits 账号。网页要求输入该账号的密码，或提供账号持有人让其记住的设备
   （需点击一次；不会自动登录）。之后玩家在游戏内登录。
3. **尚无游戏账号。** 该名字在本服务器上没有 UltiLogin 账号。网页可以新建 UltiKits 账号；随后游戏为玩家创建一个没有游戏密码的
   UltiLogin 账号并让其登录。网页注册视同 UltiLogin 注册，先到先得。

本模块不会向 UltiCloud 发送任何密码或密码摘要。已有 UltiLogin 账号、但既未在游戏内登录也未关联的名字不能这样登录：玩家先执行一次
`/login`，再执行 `/panel`。要把游戏名移到另一个 UltiKits 账号：在原账号的设置中解除关联，登录另一个账号，再执行 `/panel`。

游戏内可能看到的提示：链接发出时登录倒计时暂停（仍不能移动或聊天）；网页登录成功；已登录的玩家完成网页登录；没有游戏密码的账号登录后提示
用 `/setpassword` 设置备用密码（UltiCloud 连不上时可用 `/login` 登录，请使用与 UltiKits 账号不同的密码）；插件或玩家取消最新已发出的链接时提示重新执行 `/panel`；
网页点击“不是我”，或在绑定／替换页点击“取消”，提示“网页面板登录已被拒绝。请重新执行 /panel 获取新链接。”；被新的 `/panel` 替换的旧链接静默结束；
链接过期；倒计时恢复（按暂停时剩余的时间，绝不重新计满）；请求太频繁；UltiCloud 不允许在此生成链接；
同一 IP 注册数已达上限；服务器未登录 UltiCloud（不发链接，静默恢复倒计时）或其他创建失败；网页登录已完成但游戏账号创建失败，或更新游戏账号时出错（此时不登录，需重新执行 `/panel`）；网页登录在所用链接结束后才完成
（需重新执行 `/panel`）。具体文字见上表（`language: en`）及 `messages/zh.yml`。

**备用密码 `/setpassword <新密码> <确认>`。** 网页创建的账号没有游戏密码，无论输入什么 `/login` 都会拒绝，且不计为密码错误。这类账号的游戏密码是
UltiCloud 连不上时用的备用密码：玩家登录后用 `/setpassword` 设置一次（规则与 `/register` 相同），之后即可用 `/login` 登录。每次这类账号经网页登录后、
以及每次未登录时进服或执行 `/login` 都会提醒玩家，并提示使用与 UltiKits 账号不同的密码。始终不设备用密码的玩家，在 UltiCloud 不可达时无法登录。在 `gui-mode.enabled: true` 下，
这样的账号完全不会弹出数字键盘：进入服务器和每次再次提示时都会收到同一条提示，玩家因此可以输入 `/panel`（它在出厂的 `allowed-commands` 中）。已有密码的账号请使用
`/changepassword`。

**面板不可用时**，若这样的玩家还没有备用密码：在 `session-enabled: true` 下，于 `session-timeout` 内从同一 IP 重进会自动登录；
否则由管理员执行 `/logadmin reset <玩家> <密码>` 并把密码告诉玩家。


### Known limitations / 已知限制

- **Mount protection fails open for an untracked player.** To let Paper restore saved vehicles,
  the listener allows mounts until it marks that connection ready. A fake player without `NPC`
  metadata that never fires a join event, or a player missed when the module loads during the
  join tick, can remain untracked. Vehicle and player movement restrictions still apply.
- **An unauthenticated player above the void keeps falling.** Void damage, like other damage, is suppressed
  while they are not logged in. They keep falling until they log in and normal damage resumes, or the login
  timeout disconnects them.
- **A pending link pauses the login countdown for at most ten minutes.** A player who has not logged in can keep the
  countdown paused by running `/panel` again; each link holds it for at most ten minutes. They still cannot move, chat
  or use commands other than the allowed ones while it is paused.
- **A web sign-in that arrives late can create a requested account, but logs nobody in.** If the player left,
  their password changed or the link had already ended locally, the requesting address is still checked against
  `max-register-per-ip`; a successful creation records that address and has no game password. Nobody is logged in,
  and a player who is online and not logged in is told to run `/panel` again. Addresses are kept in memory until each
  link's local deadline (60 seconds to ten minutes after receipt) plus 25 hours (UltiCloud's 24-hour redelivery
  window and one hour of margin). Newer links do not evict them. If a registration names a different player
  from the recorded requester, UltiLogin rejects the registration without messaging that player, even if they
  already have a game account. A restart clears the record. A requested new account then has an empty address
  and does not count against the limit.
- **A crash between creating the account and UltiTools-API recording the answer makes UltiCloud's redelivery answer
  "account exists".** The account itself is untouched; only the answer UltiCloud receives differs.
- **An existing account that completes a web sign-in keeps its password hash, salt and identity.** Its last IP, last login
  time and login count are updated, as a `/login` would.
- **Registering in game while a web registration is pending keeps the in-game account.** If the player runs `/register`
  before the web registration completes, the account they registered in game is kept untouched (with that game
  password), the web sign-in is answered "account exists" and the player is logged in.
- **A per-IP registration limit also applies to web registrations** (see below). It is checked when `/panel` creates the
  link, so the web page is not offered a registration the game would refuse, and again when the web sign-in finishes: if
  the address reached the limit in between, nothing is created, nobody is logged in and the player sees the limit
  message on the requesting connection. Quitting does not bypass the check; only an unknown address after a restart
  escapes it during the redelivery window (see the late-sign-in limitation above).
- **A session auto-login counts as "logged in in game" for `/panel`.** With `session-enabled: true` (the default), a
  player who rejoins from the same IP within `session-timeout` is logged in without a password, and may then link the
  name to an UltiKits account on the web. On an offline-mode server where players share a public IP, someone else
  joining under a name that is not linked yet, from that IP, within that window, could link it to their own account.
  On such a server turn sessions off (`session-enabled: false`) or link your name early.
- **A password reset run from the panel's remote console is recorded without its password, but its reply shows it on
  the panel page.**
  UltiLogin registers its sensitive commands with the framework, which records `logadmin reset <player> <password>`
  as `logadmin ***`: in its `[Remote command] > ...` echo, blocked/failure lines (console and `logs/latest.log`),
  the `target` in its remote-action audit log (`plugins/UltiTools/security/action.log.<n>`), and the panel log stream.
  The command's reply, which contains the new password, is sent back to the panel page that ran the command. It is not
  written to `logs/latest.log` or to the panel log stream. This is the same with UltiTools-API 7.8.0 and 7.9.0
  (UltiKits/UltiLogin#57, #136; [framework fix](https://github.com/UltiKits/UltiTools-Reborn/pull/868)).
- **A password reset run from the server console shows the new password in its reply.** `logadmin reset <player>`
  (a generated password) and `logadmin reset <player> <password>` both reply with the new password, so the operator
  can pass it on. Run from the server console, that reply is written to `logs/latest.log` and mirrored to the panel log
  stream, with UltiTools-API 7.8.0 and 7.9.0 alike. Run the reset in game: the reply goes only to the operator
  who ran it, and the command line itself is logged as `/logadmin reset ******` (UltiKits/UltiLogin#57).
- **The framework logs the address it sends a code to; UltiTools-API 7.9.0 shortens it.** `/regs <email>` and
  `/recover` send their codes through UltiTools-API, which writes a line to the console and `logs/latest.log` after each
  successful send. With 7.8.0 the line holds the full address: `Email sent successfully to: <address>`; a failed send
  logs the mail server's error, which can also name the full address. With 7.9.0 both lines show only the first
  character and the domain, for example `s***@example.com`. The verification code is not in these lines. In both
  versions `email.debug: true` in UltiTools' `config.yml` prints the whole exchange with the mail server, so keep it off
  in normal use. UltiLogin's log mask covers only command lines, so it hides none of this.
- **One verification email at a time.** While the last email to a player is still being sent, `/regs` and `/recover`
  answer that player "Your last verification email is still being sent. Wait for its result, then try again.", also for
  a code typed meanwhile.


- **未登录的玩家在虚空上方会持续下落。** 登录前，虚空伤害和其他伤害一样被抑制；玩家会继续下落，直到登录后恢复正常伤害，
  或登录超时被断开连接。
- **待处理的链接最多暂停登录倒计时十分钟。** 未登录的玩家可以再次执行 `/panel` 让倒计时继续暂停，每个链接最多十分钟；暂停期间仍
  不能移动、聊天或执行未放行的命令。
- **迟到的网页登录可以按请求建号，但不让任何人登录。** 若玩家已退出、其密码已改，或链接已在本地结束，仍会按请求时的地址检查
  `max-register-per-ip`；允许建号时会记录该地址，账号没有游戏密码，但不会让任何人登录；此刻在线且未登录的玩家会被提示重新执行 `/panel`。
  地址保存在内存中，直到各链接的本地期限（收到链接后 60 秒至十分钟）再加 25 小时（UltiCloud 的 24 小时重投窗口外加一小时余量），不会被新链接挤掉。
  若建号请求中的玩家与记录的链接申请人不同，即使该玩家已有游戏账号，UltiLogin 也会拒绝建号，且不会向该玩家发送消息。
  服务器重启后记录丢失，此时按请求创建的新账号地址为空，不计入上限。
- **建号成功后、UltiTools-API 记下回执前服务器崩溃，UltiCloud 重投时会被回执为"账号已存在"。** 账号本身不受影响，只是 UltiCloud 收到的回执不同。
- **已有账号完成网页登录时，密码哈希、盐和身份保持不变。** 其最后登录 IP、最后登录时间和登录次数会像 `/login` 一样更新。
- **网页注册尚未完成时在游戏内注册，会保留游戏内账号。** 若玩家在网页注册完成前执行了 `/register`，游戏内注册的账号（及其游戏密码）
  保持不变，网页登录回执"账号已存在"，玩家被登录。
- **同一 IP 注册数限制同样适用于网页注册**（见下文）：创建链接时就会检查，网页不会被提供游戏会拒绝的注册；网页登录完成时再检查一次，若这段时间内
  该地址已达上限，则不建号、不登录，请求链接的当前连接会看到上限提示。退出不能绕过检查；重投窗口内只有重启后未知的地址不受此检查（见上面的迟到登录限制）。
- **会话自动登录在 `/panel` 中视为"已在游戏内登录"。** 在 `session-enabled: true`（默认）下，于 `session-timeout` 内从同一 IP
  重进的玩家无需密码即被登录，随后可在网页上把该名字关联到 UltiKits 账号。在玩家共用公网 IP 的离线模式服务器上，他人若在这段
  时间内从该 IP 以尚未关联的名字进入，就可能把它关联到自己的账号。此类服务器请关闭会话（`session-enabled: false`），或尽早关联
  自己的名字。
- **从面板远程控制台执行的密码重置，命令记录不含密码，但回复会在面板页面上显示密码。** UltiLogin 会向框架登记敏感命令，框架因此把
  `logadmin reset <玩家> <密码>` 记录为 `logadmin ***`：覆盖 `[Remote command] > ...` 回显、拦截／失败行
  （控制台与 `logs/latest.log`）、远程操作审计日志（`plugins/UltiTools/security/action.log.<n>`）中的 `target`，以及面板日志流。
  命令的回复含有新密码，只送回执行该命令的面板页面，不会写入 `logs/latest.log`，也不会进入面板日志流。
  UltiTools-API 7.8.0 和 7.9.0 在这一点上相同
  （UltiKits/UltiLogin#57、#136；[框架修复](https://github.com/UltiKits/UltiTools-Reborn/pull/868)）。
- **在服务器控制台执行的密码重置会在回复中显示新密码。** `logadmin reset <玩家>`（随机生成密码）和
  `logadmin reset <玩家> <密码>` 都会在回复中给出新密码，以便管理员转告玩家。在服务器控制台执行时，这条回复会写入 `logs/latest.log`
  并同步到面板日志流，UltiTools-API 7.8.0 和 7.9.0 都是如此。请在游戏内执行重置：回复只发给执行命令的管理员，命令行本身记录为
  `/logadmin reset ******`（UltiKits/UltiLogin#57）。
- **框架会记录验证码邮件的收件地址，UltiTools-API 7.9.0 只显示缩略地址。** `/regs <邮箱>` 和 `/recover` 通过 UltiTools-API
  发送验证码；每次发信成功后，框架会在控制台和 `logs/latest.log` 写入一行日志。使用 7.8.0 时，该行带有完整地址：
  `Email sent successfully to: <地址>`；发信失败时会记录邮件服务器返回的错误，其中也可能带有完整地址。使用 7.9.0 时，
  成功和失败的日志都只显示地址的首字符和域名，例如 `s***@example.com`。这些日志不含验证码。两个版本中，在 UltiTools 的
  `config.yml` 设置 `email.debug: true` 都会输出与邮件服务器的完整通信内容，平时请保持关闭。UltiLogin 的日志遮蔽只处理命令行，不会隐藏这些内容。
- **每名玩家同一时间只发送一封验证码邮件。** 上一封邮件还在发送时，该玩家执行 `/regs` 或 `/recover`（包括此时输入验证码）会收到
  “上一封验证码邮件还在发送中，请等待发送结果后再试。”。

## 配置文件

配置文件位于 `plugins/UltiTools/pluginConfig/UltiLogin/config/login.yml`

```yaml
# ==================== 基础设置 ====================
login-timeout: 60           # 登录超时时间（秒）
session-enabled: true       # 启用会话功能
session-timeout: 30         # 会话过期时间（分钟）
max-register-per-ip: 0      # 同一IP最大注册数（0为不限制，默认关闭；见下方说明）

# ==================== GUI 模式设置 ====================
gui-mode:
  enabled: false            # 启用GUI登录模式
  password-length: 4        # GUI 模式密码长度为 1–9 位，默认 4 位，每位可输入 0–9
  title-login: "&6请输入密码"
  title-register: "&6请设置密码"
  title-confirm: "&6请再次输入密码"

# ==================== 命令模式密码设置 ====================
password:
  min-length: 6             # 密码最小长度，不能大于 max-length
  max-length: 32            # 密码最大长度

# ==================== 登录安全保护 ====================
security:
  max-login-attempts: 5     # 最大登录失败次数（0为不限制）
  lockout-duration: 900     # 封禁时长（秒）
  lockout-type: BOTH        # Pair + distinct-account address protection / 组合及地址防护

# ==================== 位置设置 ====================
spawn-location:
  enabled: false            # 未登录时传送到指定位置
  world: world
  x: 0
  y: 64
  z: 0

# ==================== 其他设置 ====================
allowed-commands:           # 未登录时允许的命令（条目不区分大小写）
  - login
  - l
  - register
  - reg
  - panel
  - regs
  - recover
blind-effect: true          # 未登录时失明效果
```

If `password.min-length` is above `password.max-length`, no password fits in command mode: nobody can register or set a
new password. The module still loads and writes a warning that names both keys to the console, at start-up and after
every reload.

`password.min-length` 大于 `password.max-length` 时，命令模式下任何密码都不符合要求，玩家无法注册，也无法设置新密码。
模块仍会加载，并在启动时和每次重载后向控制台输出警告，指出这两个键。

### Wrong values in the configuration files / 配置文件中写错的值

An empty text or an out-of-range number in `login.yml` or `email.yml` no longer stops the module (UltiKits/UltiLogin#133):

- **At server start** the module loads and players still have to log in. Each such key uses its built-in default, and
  the console shows one warning per key with the file, the key, the value written and what is used instead.
- **On `/ul reload UltiLogin`** the file is refused and the settings in use stay in use, as before. The reply names each
  wrong key and says that the next start would use the defaults for them. A plain `/ul reload` only names the module in
  its reply; the details are in the console.
- **Your file is never changed.** The wrong value stays as you wrote it until you correct it. After correcting it, run
  `/ul reload UltiLogin` or restart.

A number written as text (such as `login-timeout: abc`) and an empty `allowed-commands` list also use the default; those
warnings come from UltiTools-API. If the whole file is not valid YAML, every setting in it runs on its default until the
file is corrected, and the console names the file and the line.

`login.yml` 或 `email.yml` 中文字留空、数字超出范围时，模块不再因此停用（UltiKits/UltiLogin#133）：

- **启动服务器时：** 模块照常加载，玩家仍然必须登录。写错的键改用内置默认值，控制台对每个键输出一条警告，写明文件、键、
  写的值和现在使用的值。
- **执行 `/ul reload UltiLogin` 时：** 和以前一样拒绝这份文件，继续使用原来的设置。回复会列出每个写错的键，并说明下次启动会改用默认值。
  只执行 `/ul reload` 时，回复中只有模块名，详细内容在控制台。
- **不会改动你的文件。** 写错的值会原样保留，直到你改正。改正后执行 `/ul reload UltiLogin` 或重启即可。

数字写成文字（例如 `login-timeout: abc`）或 `allowed-commands` 为空列表时，同样使用默认值，这类警告由 UltiTools-API 输出。
整个文件不是合法的 YAML 时，其中所有设置都使用默认值，直到文件改正；控制台会写明文件和行号。

### Per-IP registration limit / 同一 IP 注册数限制

`max-register-per-ip` ships as `0`, which means no limit. Many players can share one public IP address
(carrier-grade NAT, common in mainland China and on mobile and campus networks), so a limit above `0` can stop
legitimate players from registering. Turn it on only if you know your players do not share addresses. Upgrading
does not change a value already in your `login.yml`: a server that has `max-register-per-ip: 3` keeps `3`; only a
file without the key gets `0`.

When the limit is on, it also applies to an account created on the web through `/panel`. The web page then reports
the registration, but the game refuses to create the account: the player sees "This IP has reached the maximum
registration limit!" and is not logged in.

`max-register-per-ip` 默认为 `0`，即不限制。许多玩家可能共用同一个公网 IP（运营商级 NAT，在中国大陆以及移动网络、校园网中很常见），
设为大于 `0` 的值可能导致正常玩家无法注册；只有确认玩家不共用地址时才建议开启。升级不会改动你 `login.yml` 中已有的值：
已写为 `max-register-per-ip: 3` 的服务器保持 `3`，只有缺少该键的文件才写入 `0`。

开启限制后，它同样适用于通过 `/panel` 在网页上创建的账号：网页会显示注册成功，但游戏内会拒绝创建账号，
玩家看到“该IP已达到最大注册数量！”且不会被登录。

## 权限节点

| 权限 | 默认 | 描述 |
|------|------|------|
| `ultilogin.changepassword` | op | 允许修改密码 |
| `ultilogin.admin` | op | 管理员命令权限 |

默认只有 OP 可以使用 `/changepassword`。普通玩家登录后仍需单独授予
`ultilogin.changepassword` 权限。例如，使用 LuckPerms 时，在控制台执行
`lp group default permission set ultilogin.changepassword true` 可授权默认组。

## 数据存储

账号数据存储在 UltiTools 配置的数据存储中（JSON/SQLite/MySQL），包含以下字段：

| 字段 | 类型 | 描述 |
|------|------|------|
| `player_uuid` | VARCHAR | 玩家 UUID |
| `player_name` | VARCHAR | 玩家名称 |
| `password_hash` | VARCHAR(128) | 密码哈希值 |
| `salt` | VARCHAR(32) | 密码盐值 |
| `last_ip` | VARCHAR(45) | 最后登录 IP |
| `last_login` | BIGINT | 最后登录时间戳 |
| `register_time` | BIGINT | 注册时间戳 |
| `register_ip` | VARCHAR(45) | 注册 IP |
| `email` | VARCHAR(100) | 邮箱（预留） |
| `email_verified` | BOOLEAN | 邮箱验证状态 |
| `login_count` | INT | 登录次数 |
| `failed_attempts` | INT | 失败次数 |
| `last_failed_time` | BIGINT | 最后失败时间 |

存储失败日志会给出 ULTI 码、SQLState 和驱动错误码，请按这些码查找原因。

Storage failure logs give the ULTI code, the SQLState and the driver's error code: look up these codes to find the cause.

## 登录模式说明

### 命令模式（默认）
- 玩家加入后显示文本提示
- 通过 `/login` 和 `/register` 命令操作
- 密码长度可配置（默认 6-32 字符）
- 支持任意字符作为密码

### GUI 模式（可选）

- 玩家加入后自动弹出 GUI 界面
- 通过点击数字按钮 (0-9) 输入密码
- 密码为固定位数的纯数字（默认 4 位）
- 输入完成后自动提交
- 按 Esc 等方式关闭 GUI 后会自动重新打开；点“退出”则不再弹出，留出时间输入 `/login <密码>`

**从命令模式换成 GUI 模式的服务器**：老玩家的旧密码可能带字母，或位数不同，数字键盘输不进去。键盘弹出时的聊天提示、
“退出”按钮的说明，以及每次输错后的提示都会写明：密码不是 N 位数字的，请点退出，再输入 `/login <密码>`（N 为 `gui-mode.password-length`）。
点退出后，本次连接内键盘不再弹出，直到玩家重新进服，或管理员重置了密码。期间玩家仍未登录：移动、聊天、未放行的命令仍被限制，
登录倒计时照常计算；此时发言或执行未放行的命令，收到的是 `/login` 文字提示。
`allowed-commands` 中必须保留 `login` 或 `l`：两个都删掉时玩家无法用命令登录，因此点退出后键盘仍会重新弹出。
已自行修改过 `messages.login-prompt-gui` 的服务器，聊天提示保持你写的文字，可以在其中用 `{LENGTH}` 表示位数。

**Servers that switched from command mode to GUI mode**: an older password can contain letters or have another length, and
the number pad cannot enter it. The chat prompt shown with the keypad, the Exit button and the reply to a wrong try all
say: password not N digits? Click Exit, then type `/login <password>` (N is `gui-mode.password-length`). After Exit the
keypad stays closed for the rest of that connection, until the player joins again or an administrator resets the
password. Closing the keypad in any other way still brings it back. The player is still not logged in: movement, chat
and commands that are not allowed stay blocked, the login timeout keeps running, and a blocked message or command is
answered with the `/login` text prompt. Keep `login` or `l` in `allowed-commands`: without both of them nobody can log in
by command, so the keypad then comes back after Exit. If you wrote your own `messages.login-prompt-gui`, it is shown as
you wrote it; `{LENGTH}` in it stands for the number of digits.

## 安全机制

### 密码加密
使用 SHA-256 算法 + 随机 Salt 进行密码哈希：
1. 每个账号生成唯一的 16 字节随机 Salt
2. 将密码与 Salt 拼接后进行 SHA-256 哈希
3. 哈希结果以 Base64 编码存储

### Failed-login protection / 登录失败保护

`security.max-login-attempts` is the threshold (default `5`; `0` disables new failure counting and locking).
`security.lockout-duration` is the lock duration in seconds (default `900`, or 15 minutes).

- **IP:** count failures and lock the source address. Accounts at that address share the count. A successful
  login does **not** clear it, closing the success-reset bypass (UltiKits/UltiLogin#50).
- **UUID:** count failures and lock the account, regardless of address. Success clears only that account's count.
- **BOTH (default):** count failures per **(source address, account UUID) pair**. Reaching the threshold locks
  only that pair: the same account at another address and a different account at the original address are not
  refused by that pair lock. Separately, reaching the same threshold of **different accounts** with retained
  failures at one address locks that whole address. Success clears only its own pair's count, never the
  address's collection of failed accounts.

IP-mode counts expire `lockout-duration` seconds after the address's latest failure. In BOTH, each account's
membership in an address's collection expires that many seconds after **that account's** latest failure at that
address. Unlocked UUID and pair counts do not time-expire: their own success or their corresponding lock's expiry
resets them. Each lock keeps its recorded unlock time; a success never removes or shortens it. These counts and
locks are in memory and do not survive a server restart. Expired pair locks and their associated counts are
reclaimed on the next failure-protection check or update, even for a different pair; the expired pair does not
need to return. This is activity-driven housekeeping, not a periodic timer: with no further protection activity,
the expired records can remain until shutdown without extending a lock.

**Upgrading:** an existing `login.yml` keeps its `security.lockout-type` value byte for byte, including `IP` or
lowercase `uuid`. Only a missing key gets `BOTH`. To opt in, explicitly set `security.lockout-type: BOTH` and run
`/ul reload UltiLogin`. Values are case-insensitive with surrounding spaces ignored. An unusable value is named in
a warning and uses `BOTH` in memory only; the value on disk is never repaired automatically. Recognised historical
shipped comments refresh to the new explanation; operator-written comments are kept.

**Address limits:** without proxy address forwarding, players share the proxy's observed address. IP locks and
BOTH's whole-address protection can therefore affect those players together. These address limits do not prevent
an attacker from distributing guesses over many addresses.

`security.max-login-attempts` 是阈值（默认 `5`；`0` 不再计入新的失败或建立新封禁）；
`security.lockout-duration` 是封禁秒数（默认 `900`，即 15 分钟）。

- **IP：** 按来源地址计数并封禁，同一地址的账号共用计数；登录成功不再清零，修复 UltiKits/UltiLogin#50 的绕过漏洞。
- **UUID：** 按账号计数并封禁，不区分地址；成功只清除自身账号计数。
- **BOTH（默认）：** 按 **（来源地址、账号 UUID）组合** 计数，达到阈值只封禁该组合，不影响其他地址的同一账号或原地址的其他账号。
  另按每个地址上仍保留失败记录的 **不同账号数** 计数，达到同一阈值则封禁整个地址。成功只清除自身组合计数，不清除地址集合。

IP 计数在该地址最近一次失败的 `lockout-duration` 秒后过期；BOTH 地址集合中的每个账号在该账号于该地址最近一次失败的相同时长后过期。
未封禁的 UUID 和组合计数不随时间过期，只在自身成功或对应封禁到期时重置。每项封禁保留自己的解锁时间，成功不会解除或缩短封禁；
这些计数和封禁只在内存中保存，重启后不保留。过期的组合封禁及其计数会在下一次失败防护检查或更新时回收，即使访问的是另一个组合，
也不需要原组合再次出现。这是随访问执行的清理，不是定时器；若之后完全没有防护活动，过期记录仍可保留至关闭，但不会延长封禁。

**升级：** 现有 `login.yml` 的 `security.lockout-type` 值逐字节保留，包括 `IP`、小写 `uuid`；只有缺少该键时才写入 `BOTH`。
如需采用新默认，请主动设置 `security.lockout-type: BOTH` 并执行 `/ul reload UltiLogin`。值忽略大小写和两端空格；
无法使用的值会被警告指出，仅在内存中按 `BOTH` 执行，绝不自动修改磁盘值。已识别的旧版出厂注释会更新，服主自写注释保留。

**地址限制：** 代理未转发玩家地址时，玩家共用服务器看到的代理地址，因此 IP 封禁和 BOTH 的整地址防护会一起影响这些玩家。
这不能阻止攻击者使用大量不同地址分散猜测。

### Passwords and email codes in the server log / 服务器日志中的密码与邮箱验证码

Paper writes every player command line to the server's own console and `logs/latest.log`. While UltiLogin is enabled it keeps a filter on the server's log (Log4j's root
logger) that replaces the arguments of its password and email-code commands with `******`: `/login`, `/l`,
`/register`, `/reg`, `/changepassword`, `/changepw`, `/cpw`, `/setpassword`, `/setpw`, `/recover`, `/regs` (an email
address or a verification code), and `/logadmin reset` (also `/loginadmin reset`), in any letter case and with or
without a namespace such as `ultitools:`. The console then shows
`Steve issued server command: /login ******`, so a login attempt stays visible without its password. Other commands
are logged unchanged (a command of another plugin with one of these names is masked too). The list comes from the
commands' own declarations, so a new alias is covered automatically. The filter is removed when the module is
unloaded. If the server's logging is not Log4j Core, the module logs a warning at start-up and these lines are not
masked. The cases the filter cannot cover are listed under "Known limitations" above.

The module also registers `/login`, `/l`, `/register`, `/reg`, `/changepassword`, `/changepw`,
`/cpw`, `/setpassword`, `/setpw`, `/recover`, `/logadmin`, `/loginadmin` and `/regs` with the framework, which replaces
their arguments with `***` in everything it sends to UltiCloud (the panel log stream, error reports, chat).
That same registration also masks the framework's own remote-command echo, blocked/failure lines and
remote-action audit targets as `logadmin ***` for a reset. Player-command lines in the local console and log
files use the module's own `******` mask. The command's own reply is unchanged (see "Known limitations").

Paper 会把玩家输入的每条命令写入服务器本地的控制台和 `logs/latest.log`。
UltiLogin 启用期间会在服务器日志（Log4j 根日志器）上挂一个过滤器，把其密码类和邮箱验证码类命令的参数替换为 `******`：`/login`、`/l`、
`/register`、`/reg`、`/changepassword`、`/changepw`、`/cpw`、`/setpassword`、`/setpw`、`/recover`、`/regs`（邮箱地址或验证码）以及 `/logadmin reset`
（也包括 `/loginadmin reset`），不区分大小写，带或不带 `ultitools:` 之类的命名空间前缀均可。控制台上显示为
`Steve issued server command: /login ******`，登录尝试仍然可见，但看不到密码。其他命令照常记录（其他插件中同名的命令也会被遮蔽）。
命令列表取自命令本身的声明，新增别名会自动覆盖。模块卸载时过滤器随之移除。若服务器的日志系统不是 Log4j Core，模块会在启动时
输出一条警告，这些命令行不会被遮蔽。过滤器无法覆盖的情况见上文"已知限制"。

模块还会把 `/login`、`/l`、`/register`、`/reg`、`/changepassword`、`/changepw`、`/cpw`、
`/setpassword`、`/setpw`、`/recover`、`/logadmin`、`/loginadmin` 和 `/regs` 登记到框架，框架发往 UltiCloud 的所有内容
（面板日志流、错误报告、聊天）中，这些命令的参数都会被替换为 `***`。同一份登记也会遮蔽框架自身的
远程命令回显、拦截／失败行与远程操作审计日志的目标字段，重置命令显示为 `logadmin ***`。
玩家命令在本地控制台与日志文件中使用模块自己的 `******` 遮蔽。命令自身的回复不变（见“已知限制”）。

### 会话保持

- 基于 IP + UUID 组合标识会话
- 会话有效期内无需重复登录
- 适用于短时间内重连的情况

## 依赖

- **UltiTools-API 7.8.0 or later / 7.8.0 或更高版本** (required / 必需).
- Install: put `UltiLogin-<version>.jar` into `plugins/UltiTools/plugins/` and restart the server (`/ul reload` only
  reloads configuration; it does not load a new module jar). 安装：将 JAR 放入 `plugins/UltiTools/plugins/` 并重启服务器
  （`/ul reload` 只重载配置，不会加载新的模块 JAR）。

## 升级到 4.0.0 / Upgrading to 4.0.0

- 先把 UltiTools-API 更新到 7.8.0，再替换模块 JAR。旧框架会拒绝加载本模块，此时玩家不会被要求登录。
  Update UltiTools-API to 7.8.0 before replacing the module JAR. An older framework refuses to load the module, and
  players are then not asked to log in.
- 升级前停服，并备份账号数据库和 `plugins/UltiTools/pluginConfig/UltiLogin/`。其中的 `pending-returns/` 记录尚未登录的玩家
  要送回的位置，迁移或还原服务器时请一并保留。
  Stop the server and back up the account database and `plugins/UltiTools/pluginConfig/UltiLogin/` first. Its
  `pending-returns/` folder holds the places that players who have not logged in yet are sent back to; keep it when you
  move or restore the server.
- `/logadmin forcelogin` 需要填写在线玩家的完整名字。
  `/logadmin forcelogin` needs the full name of an online player.

## 升级到 3.x / Upgrading to 3.x

- 旧密码以字面双引号开头时，用原命令文本可能无法登录。请由管理员在游戏内执行 `/logadmin reset <player>` 并私下转交新密码。
  Passwords starting with a double quote may no longer work with the same command text. Have an administrator
  run `/logadmin reset <player>` in game and share the generated password privately.
- `lang/` 下的自定义翻译不会自动迁移。按[迁移对照表](docs/migration-6x-to-7x.md)将它们改成 MiniMessage，
  写入 `plugins/UltiTools/pluginConfig/UltiLogin/messages/<locale>.yml`。
  For custom `lang/` translations, use the [migration table](docs/migration-6x-to-7x.md) to copy them as MiniMessage
  into `plugins/UltiTools/pluginConfig/UltiLogin/messages/<locale>.yml`.

## 版本历史

### v4.0.1 (2026-12-25)

- 修复与改进，最低框架版本不变；完整内容见 [CHANGELOG.md](CHANGELOG.md)。
  Fixes and improvements; the minimum framework version is unchanged. See [CHANGELOG.md](CHANGELOG.md) for everything
  in this version.

### v4.0.0 (2026-12-24)

- 需要 UltiTools-API 7.8.0 或更高版本；完整内容见 [CHANGELOG.md](CHANGELOG.md)。
  Requires UltiTools-API 7.8.0 or later. See [CHANGELOG.md](CHANGELOG.md) for everything in this version.

### v3.0.0 (2026-12-07)

- 该版本要求的最低框架为 UltiTools-API 7.1.0（`api-version: 710`）
- `/panel` 改用 UltiTools-API 的玩家链接接口：不再轮询，结果以事件送达；三种证明、完成结果、重复投递去重、迟到的完成、按原因区分的结束提示
- 网页创建的账号：提示设置“备用游戏密码”（UltiCloud 连不上时使用，不要与 UltiKits 密码相同）
- 建链接前先检查同一 IP 注册数上限
- 敏感命令登记到框架，上云内容中参数被遮蔽
- 被新 `/panel` 取代的旧链接静默结束；链接结束后才完成、因同 IP 注册上限被拒绝的网页注册显示 IP 上限提示

### v1.0.0 (2026-02-15)

- 基础登录/注册功能
- 会话保持功能
- SHA-256 + Salt 密码加密
- 登录超时踢出
- 登录前操作限制
- GUI 数字键盘登录模式（`gui-mode.enabled`）
- 登录失败保护机制（IP/UUID 封禁）
- 管理员命令（reset/forcelogin/unregister/unbindemail/info）
- 密码验证逻辑支持 GUI/命令模式切换
- 邮箱绑定（`/regs`）与密码找回（`/recover`，使用 UltiTools-API 提供的 EmailService）
- 中英文语言文件

## 未来计划

- [ ] 二次验证 (2FA)
- [ ] 登录日志记录
- [ ] Web API 接口
