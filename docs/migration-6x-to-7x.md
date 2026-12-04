# UltiLogin 6.x API to 7.1 migration

## Before upgrading

Use UltiTools-API 7.1.0, Paper 26.3 and Java 25 for this upgrade. Stop the server and back up the
UltiLogin configuration and account database before replacing the module. Keep the backup outside
the live server directory. UltiLogin still uses the existing account fields and password hashes;
do not reset passwords that still work. For a rollback, restore the pre-upgrade backup rather
than relying on a 6.x framework to read item data written by 7.x.

升级需要 UltiTools-API 7.1.0、Paper 26.3 和 Java 25。停服后备份 UltiLogin 配置和账号数据库，
并将备份保存在运行目录之外，再替换模块。账号字段和密码摘要保持不变；正常使用的密码不需要重置。
如需回退，请还原升级前的备份，不要让 6.x 框架读取 7.x 写出的物品数据。

## Passwords with double quotes

UltiLogin now uses UltiTools-API 7.1.0's default command parser. A double quote at the start of an
argument introduces a quoted value: `/login "ExamplePass"` passes `ExamplePass`, not `"ExamplePass"`.
An unclosed quote is rejected without running the command. The same rules apply to new registrations
and password changes.

If a player's old password contained literal double quotes and their usual login command no longer
works, have an administrator run `/logadmin reset <player>` in game and privately share the generated
password. There is no change to how stored passwords are hashed. See UltiKits/UltiTools-Reborn#1214.

开头的双引号现在用于引用参数，外层引号不会计入密码，没闭合的引号会被拒绝。新注册和改密也使用这套规则。
含字面双引号的旧密码如果无法按原方式登录，请让管理员在游戏内执行 `/logadmin reset <player>` 并私下转交生成的密码。

## Custom translations

Copy any translations you customized into `plugins/UltiTools/pluginConfig/UltiLogin/messages/<locale>.yml`
using the new keys below. Convert legacy color codes to MiniMessage and replace parameters such as
`{PLAYER}` with `<player>`. The module does not import `lang/` overrides automatically.

The old `log_config_default_save_failed` warning is retired because the module no longer writes
translated defaults to `login.yml`.

| New key | Old Chinese | Old English |
| --- | --- | --- |
| `login.auth.login_enabled` | `UltiLogin 已启用！` | `UltiLogin has been enabled!` |
| `login.log.runtime_incompatible` | `在 Minecraft 1.21 以下版本运行 UltiLogin 需要 UltiTools 6.4.0 或更高版本（服务端：{SERVER}，UltiTools：{FRAMEWORK}）。请更新 UltiTools。` | `UltiLogin needs UltiTools 6.4.0 or later on Minecraft versions below 1.21 (server: {SERVER}, UltiTools: {FRAMEWORK}). Please update UltiTools.` |
| `login.log.runtime_unknown` | `UltiLogin 无法判断运行环境兼容性（服务端：{SERVER}，UltiTools：{FRAMEWORK}）；将跳过版本门禁并继续启动。` | `UltiLogin cannot determine runtime compatibility (server: {SERVER}, UltiTools: {FRAMEWORK}); continuing without the version gate.` |
| `login.auth.login_success` | `登录成功！欢迎回来！` | `Login successful! Welcome back!` |
| `login.auth.register_success` | `注册成功！欢迎加入服务器！` | `Registration successful! Welcome to the server!` |
| `login.auth.wrong_password` | `&c密码错误！请重试。` | `&cWrong password! Please try again.` |
| `login.auth.already_logged` | `你已经登录了！` | `You are already logged in!` |
| `login.auth.not_registered` | `你还没有注册！请先注册。` | `You are not registered! Please register first.` |
| `login.auth.already_registered` | `你已经注册过了！请直接登录。` | `You are already registered! Please login.` |
| `login.auth.password_mismatch` | `两次输入的密码不一致！` | `Passwords do not match!` |
| `login.auth.password_too_short` | `密码太短！至少需要 {MIN} 个字符。` | `Password too short! At least {MIN} characters required.` |
| `login.auth.password_too_long` | `密码太长！最多 {MAX} 个字符。` | `Password too long! Maximum {MAX} characters allowed.` |
| `login.auth.session_login` | `会话有效，自动登录成功！` | `Session valid, auto-login successful!` |
| `login.auth.timeout_kick` | `登录超时！请重新连接。` | `Login timeout! Please reconnect.` |
| `login.auth.account_locked` | `登录失败次数过多！请在 {TIME} 秒后重试。` | `Too many failed login attempts! Please try again in {TIME} seconds.` |
| `login.auth.attempts_remaining` | `密码错误！剩余尝试次数: {COUNT}` | `Wrong password! Remaining attempts: {COUNT}` |
| `login.auth.ip_limit_reached` | `该IP已达到最大注册数量！` | `This IP has reached the maximum registration limit!` |
| `login.gui.password_invalid` | `密码必须是 {LENGTH} 位数字！` | `Password must be {LENGTH} digits!` |
| `login.gui.enter_password` | `请输入密码` | `Enter Password` |
| `login.gui.set_password` | `请设置密码` | `Set Password` |
| `login.gui.confirm_password` | `请再次输入密码` | `Confirm Password` |
| `login.gui.confirm_button` | `确认` | `Confirm` |
| `login.gui.clear_button` | `清空` | `Clear` |
| `login.gui.exit_button` | `退出` | `Exit` |
| `login.gui.password_display` | `密码输入` | `Password Input` |
| `login.gui.entered` | `已输入 {CURRENT}/{TOTAL} 位` | `Entered {CURRENT}/{TOTAL} digits` |
| `login.auth.login_prompt` | `请使用 /login <密码> 登录` | `Please use /login <password> to login` |
| `login.auth.register_prompt` | `请使用 /register <密码> <确认密码> 注册账号` | `Please use /register <password> <confirm> to register` |
| `login.auth.login_prompt_gui` | `请在弹出的界面中输入密码` | `Please enter your password in the popup` |
| `login.auth.register_prompt_gui` | `请在弹出的界面中设置密码` | `Please set your password in the popup` |
| `login.change.password_success` | `密码修改成功！` | `Password changed successfully!` |
| `login.change.password_wrong` | `原密码错误！` | `Wrong old password!` |
| `login.auth.please_login_first` | `请先登录！` | `Please login first!` |
| `login.admin.password_reset` | `已重置玩家 {PLAYER} 的密码为: {PASSWORD}` | `Reset password for player {PLAYER} to: {PASSWORD}` |
| `login.admin.force_login` | `已强制登录玩家 {PLAYER}` | `Force logged in player {PLAYER}` |
| `login.admin.unregister` | `已删除玩家 {PLAYER} 的账号` | `Deleted account for player {PLAYER}` |
| `login.admin.player_not_found` | `找不到玩家 {PLAYER}` | `Player {PLAYER} not found` |
| `login.admin.account_not_found` | `玩家 {PLAYER} 尚未注册` | `Player {PLAYER} is not registered` |
| `login.admin.player_already_logged` | `玩家 {PLAYER} 已经登录！` | `Player {PLAYER} is already logged in!` |
| `login.admin.reset_failed` | `密码重置失败！` | `Password reset failed!` |
| `login.admin.force_login_failed` | `强制登录失败！` | `Force login failed!` |
| `login.admin.unregister_failed` | `删除账号失败！` | `Account deletion failed!` |
| `login.admin.force_login_notify` | `管理员已帮助你登录！` | `An admin has logged you in!` |
| `login.info.header` | `===== 玩家账号信息 =====` | `===== Player Account Info =====` |
| `login.info.player_name` | `玩家名: ` | `Player Name: ` |
| `login.info.uuid` | `UUID: ` | `UUID: ` |
| `login.info.register_ip` | `注册IP: ` | `Register IP: ` |
| `login.info.last_ip` | `最后IP: ` | `Last IP: ` |
| `login.info.login_count` | `登录次数: ` | `Login Count: ` |
| `login.info.email` | `邮箱: ` | `Email: ` |
| `login.info.email_not_bound` | `未绑定` | `Not bound` |
| `login.info.email_verified` | `邮箱验证: ` | `Email Verified: ` |
| `login.info.verified` | `已验证` | `Verified` |
| `login.info.not_verified` | `未验证` | `Not verified` |
| `login.info.register_time` | `注册时间: ` | `Register Time: ` |
| `login.info.last_login` | `最后登录: ` | `Last Login: ` |
| `login.help.login` | `使用方法: /login <密码>` | `Usage: /login <password>` |
| `login.help.register` | `使用方法: /register <密码> <确认密码>` | `Usage: /register <password> <confirm>` |
| `login.help.change_password` | `使用方法: /changepassword <旧密码> <新密码> <确认新密码>` | `Usage: /changepassword <old> <new> <confirm>` |
| `login.help.setpassword_backup` | `用法：/setpassword <新密码> <确认> - 为网页上创建的账号设置备用游戏密码，UltiCloud 连不上时使用（不要与 UltiKits 账号密码相同）` | `Usage: /setpassword <new> <confirm> - set the backup game password of an account created on the web, used when UltiCloud cannot be reached (not your UltiKits password)` |
| `login.help.admin_header` | `===== UltiLogin 管理命令 =====` | `===== UltiLogin Admin Commands =====` |
| `login.help.admin_reset` | `/logadmin reset <玩家> [密码] - 重置玩家密码` | `/logadmin reset <player> [password] - Reset player password` |
| `login.help.admin_forcelogin` | `/logadmin forcelogin <玩家> - 强制登录玩家` | `/logadmin forcelogin <player> - Force login player` |
| `login.help.admin_unregister` | `/logadmin unregister <玩家> - 删除玩家账号` | `/logadmin unregister <player> - Delete player account` |
| `login.help.admin_info` | `/logadmin info <玩家> - 查看玩家账号信息` | `/logadmin info <player> - View player account info` |
| `login.panel.generating` | `&7正在生成面板链接...` | `&7Generating panel link...` |
| `login.panel.link_sent` | `&a点击打开面板: &n{URL}` | `&aClick here to open the panel: &n{URL}` |
| `login.panel.not_enabled` | `&c此服务器未启用UltiCloud集成。` | `&cUltiCloud integration is not enabled on this server.` |
| `login.panel.error` | `&c生成面板链接失败，请稍后再试。` | `&cFailed to generate panel link. Please try again later.` |
| `login.panel.outcome_expired` | `&c你的网页面板链接已过期，请重新执行 /panel 获取新链接。` | `&cYour web panel link has expired. Run /panel again for a new one.` |
| `login.panel.link_declined` | `&c网页面板登录已被拒绝。请重新执行 /panel 获取新链接。` | `&cThe web panel sign-in was declined. Run /panel again for a new link.` |
| `login.panel.link_cancelled` | `&e你取消了网页面板登录。如需继续，请重新执行 /panel 获取新链接。` | `&eYou cancelled the web panel sign-in. Run /panel again for a new link.` |
| `login.panel.account_create_failed` | `&c无法创建你的游戏账号。请重新执行 /panel 重试。` | `&cYour game account could not be created. Run /panel again to retry.` |
| `login.panel.late_completion` | `&e你的网页面板登录在所用链接结束后才完成。请重新执行 /panel 登录。` | `&eYour web panel sign-in finished after the link you used had ended. Run /panel again to log in.` |
| `login.panel.timeout_paused` | `&7网页面板链接有效期间，登录倒计时已暂停。登录前你仍然无法移动或聊天。` | `&7Your login countdown is paused while the web panel link is open. You still cannot move or chat until you are logged in.` |
| `login.panel.timeout_resumed` | `&e登录倒计时已恢复，请在倒计时结束前登录。` | `&eYour login countdown has resumed. Log in before it runs out.` |
| `login.panel.link_error` | `&c无法生成面板链接。服务器必须先登录 UltiCloud；请服主在控制台运行 'ulticloud login'。若已登录，请检查连接后重试。` | `&cCould not create a panel link. The server must be signed in to UltiCloud; ask the server owner to run 'ulticloud login' in the console. If already signed in, check the connection and try again.` |
| `login.panel.create_rate_limited` | `&c刚才请求的面板链接太多了。请等一分钟再执行 /panel。` | `&cToo many panel links were requested just now. Wait a minute, then run /panel again.` |
| `login.panel.create_not_permitted` | `&c网页面板无法在这里为你登录。如果你的账号有游戏密码，请先用 /login 登录，再执行 /panel。` | `&cThe web panel cannot sign you in from here. If your account has a game password, log in with /login first, then run /panel again.` |
| `login.panel.not_registered_in_game` | `&c你尚未在本服务器的游戏内注册，网页面板无法为你登录。请先使用 /register <密码> <确认密码> 注册。` | `&cYou are not registered in game on this server, so the web panel cannot log you in. Use /register <password> <confirm> first.` |
| `login.panel.backup_password_hint` | `&e你的账号还没有游戏密码。请用 /setpassword <密码> <确认> 设置一个备用密码：UltiCloud 连不上时，可以用它 /login 登录。请不要使用与 UltiKits 账号相同的密码。` | `&eYour account has no game password yet. Set a backup password with /setpassword <password> <confirm>: it lets you log in with /login when UltiCloud cannot be reached. Use a password different from your UltiKits account.` |
| `login.panel.signed_in` | `&a已通过 UltiCloud 登录。` | `&aYou have been logged in via UltiCloud.` |
| `login.panel.web_signin_complete` | `&a网页面板登录已完成。` | `&aThe web panel sign-in is complete.` |
| `login.email.not_enabled` | `&c邮件服务未启用！请联系管理员配置。` | `&cEmail service is not enabled! Please contact an administrator.` |
| `login.email.bind_prompt` | `&e已向 &f{EMAIL} &e发送验证码，请使用 &f/regs <验证码> &e完成绑定。` | `&eA verification code has been sent to &f{EMAIL}&e. Use &f/regs <code> &eto complete binding.` |
| `login.email.bind_success` | `&a邮箱绑定成功！` | `&aEmail bound successfully!` |
| `login.email.already_bound` | `&e你已经绑定了邮箱：{EMAIL}` | `&eYou have already bound an email: {EMAIL}` |
| `login.email.invalid_format` | `&c邮箱格式不正确！` | `&cInvalid email format!` |
| `login.email.domain_blocked` | `&c不支持该邮箱域名！请使用主流邮箱服务。` | `&cThis email domain is not allowed! Please use a mainstream email provider.` |
| `login.email.max_accounts` | `&c该邮箱已绑定 {MAX} 个账号，无法继续绑定。` | `&cThis email has already been bound to {MAX} account(s).` |
| `login.email.cooldown` | `&c请等待 {TIME} 秒后再发送验证码。` | `&cPlease wait {TIME} seconds before requesting another code.` |
| `login.email.send_failed` | `&c验证码发送失败，请稍后再试。` | `&cFailed to send verification code. Please try again later.` |
| `login.email.code_expired` | `&c验证码已过期，请重新发送。` | `&cVerification code has expired. Please request a new one.` |
| `login.email.code_invalid` | `&c验证码错误！剩余尝试次数: {COUNT}` | `&cInvalid verification code! Remaining attempts: {COUNT}` |
| `login.email.code_max_attempts` | `&c验证码尝试次数已用完，请重新发送。` | `&cToo many failed attempts. Please request a new code.` |
| `login.email.no_pending` | `&c没有待验证的请求。` | `&cNo pending verification request found.` |
| `login.recover.no_email` | `&c你尚未绑定邮箱，无法找回密码。请联系管理员重置密码。` | `&cNo email bound to your account. Please contact an admin to reset your password.` |
| `login.recover.email_sent` | `&e已向你绑定的邮箱发送验证码，请使用 &f/recover <验证码> <新密码> <确认密码> &e重置密码。` | `&eA verification code has been sent to your bound email. Use &f/recover <code> <new_password> <confirm> &eto reset.` |
| `login.recover.success` | `&a密码重置成功！已自动登录。` | `&aPassword reset successful! You have been logged in.` |
| `login.recover.failed` | `&c密码重置失败，请重试。` | `&cPassword reset failed. Please try again.` |
| `login.recover.already_logged` | `&e你已经登录了，无需找回密码。如需修改密码请使用 /changepassword` | `&eYou are already logged in. Use /changepassword to change your password.` |
| `login.recover.not_registered` | `&c你还没有注册，无法找回密码。` | `&cYou are not registered. Cannot recover password.` |
| `login.help.email_bind` | `/regs <邮箱> - 绑定邮箱` | `/regs <email> - Bind email address` |
| `login.help.email_verify` | `/regs <验证码> - 验证邮箱` | `/regs <code> - Verify email` |
| `login.help.recover` | `/recover - 发送找回密码验证码` | `/recover - Request password recovery code` |
| `login.help.recover_reset` | `/recover <验证码> <新密码> <确认密码> - 重置密码` | `/recover <code> <new_password> <confirm> - Reset password` |
| `login.change.password_mismatch` | `&c两次输入的新密码不一致！` | `&cThe two new passwords do not match!` |
| `login.setpassword.success` | `&a游戏密码已设置，今后也可以用 /login 登录。` | `&aYour game password is set. From now on you can also log in with /login.` |
| `login.setpassword.already_set` | `&c你已经有游戏密码了。如需修改，请使用 /changepassword <旧密码> <新密码> <确认密码>。` | `&cYou already have a game password. Use /changepassword <old> <new> <confirm> to change it.` |
| `login.setpassword.failed` | `&c游戏密码保存失败，请重试或联系管理员。` | `&cYour game password could not be saved. Please try again or ask an administrator.` |
| `login.auth.login_no_game_password_backup` | `&c这个账号是在网页上创建的，还没有游戏密码。请先用 /panel 登录，再用 /setpassword <密码> <确认> 设置一个 UltiCloud 连不上时使用的备用密码（不要与 UltiKits 账号密码相同）。` | `&cThis account was created on the web and has no game password yet. Log in with /panel, then set a backup password with /setpassword <password> <confirm> for when UltiCloud cannot be reached (different from your UltiKits password).` |
| `login.help.password_digits` | `&7密码必须是 {LENGTH} 位数字` | `&7The password must be {LENGTH} digits` |
| `login.help.password_length` | `&7密码长度: {MIN}-{MAX} 字符` | `&7Password length: {MIN}-{MAX} characters` |
| `login.help.panel` | `&e使用方法: /panel - 打开 UltiCloud 网页面板` | `&eUsage: /panel - Open the UltiCloud web panel` |
| `login.panel.hover` | `&7点击打开面板` | `&7Click to open panel` |
| `login.auth.register_failed` | `&c注册失败！请联系管理员。` | `&cRegistration failed! Please contact an administrator.` |
| `login.command.login.description` | `登录账号` | `Log in to your account` |
| `login.command.register.description` | `注册账号` | `Register an account` |
| `login.command.changepassword.description` | `修改密码` | `Change your password` |
| `login.command.logadmin.description` | `登录系统管理命令` | `Login system administration` |
| `login.command.regs.description` | `绑定邮箱` | `Bind an email address` |
| `login.command.recover.description` | `找回密码` | `Recover your password` |
| `login.command.panel.description` | `打开 UltiCloud 网页面板` | `Open the UltiCloud web panel` |
| `login.command.setpassword.description` | `为网页创建的账号设置游戏密码` | `Set a game password for an account created on the web` |
| `login.gui.login_confirm_button` | `确认登录` | `Confirm Login` |
| `login.gui.login_confirm_lore` | `点击确认登录` | `Click to confirm login` |
| `login.gui.clear_lore` | `点击清空已输入的密码` | `Click to clear the entered password` |
| `login.gui.login_exit_lore` | `点击退出登录界面` | `Click to leave the login screen` |
| `login.gui.login_exit_warning` | `注意: 你仍需要登录才能游玩` | `Note: you still need to log in to play` |
| `login.gui.register_confirm_prompt` | `&e请再次输入密码进行确认` | `&ePlease enter the password again to confirm` |
| `login.gui.display_confirm` | `确认密码` | `Confirm Password` |
| `login.gui.display_set` | `设置密码` | `Set Password` |
| `login.gui.register_repeat_hint` | `请再次输入刚才的密码` | `Enter the same password again` |
| `login.gui.register_digits_hint` | `请输入 {LENGTH} 位数字密码` | `Enter a {LENGTH}-digit password` |
| `login.gui.register_confirm_lore` | `点击确认当前输入` | `Click to confirm the current input` |
| `login.gui.register_exit_lore` | `点击退出注册界面` | `Click to leave the registration screen` |
| `login.gui.register_exit_warning` | `注意: 你需要注册才能游玩` | `Note: you need to register to play` |
| `login.log.removed_key_check_failed` | `无法检查 {FILE} 中已移除的配置项；模块在不做此检查的情况下继续运行。` | `Could not check {FILE} for removed configuration keys; the module continues without that check.` |
| `login.log.unusable_lockout_type` | `{FILE}：'{KEY}' 的值为 '{VALUE}'，本模块无法使用（可选 IP、UUID 或 BOTH）；在改正前，登录封禁按默认值 {DEFAULT} 执行。` | `{FILE}: '{KEY}' is '{VALUE}', which this module cannot use (it takes IP, UUID or BOTH); the lockout uses the default, {DEFAULT}, until the value is corrected.` |
| `login.log.prompt_skipped_disabling` | `插件正在停用，已跳过向 {PLAYER} 显示登录或注册提示` | `Skipped presenting the credential prompt to {PLAYER} because the plugin is disabling` |
| `login.log.account_email_update_failed` | `更新账号邮箱失败` | `Failed to update account email` |
| `login.log.account_update_failed` | `更新账号失败` | `Failed to update account` |
| `login.log.password_reset_failed` | `重置密码失败` | `Failed to reset password` |
| `login.log.panel_link_failed` | `请求面板链接失败：{ERROR}` | `Failed to request panel link: {ERROR}` |
| `login.log.web_account_create_failed` | `网页注册后为 {PLAYER} 创建游戏账号失败：{ERROR}` | `Failed to create the game account of {PLAYER} after a web registration: {ERROR}` |
| `login.log.panel_link_handler_unavailable` | `UltiCloud 玩家链接无法把登录结果交给 UltiLogin（UltiTools 尚未就绪，或由其他模块接收）：在重新加载 UltiLogin 之前，/panel 不会让任何人登录。` | `UltiCloud player links could not deliver sign-ins to UltiLogin (UltiTools is not ready, or another module receives them): /panel will log nobody in until UltiLogin is loaded again.` |
| `login.log.panel_completion_failed` | `处理网页面板登录失败，UltiCloud 会再次发送：{ERROR}` | `Failed to handle a web panel sign-in; UltiCloud will deliver it again: {ERROR}` |
| `login.log.account_update_after_panel_failed` | `面板登录后更新账号失败` | `Failed to update account after panel login` |
| `login.removed.key_warning` | `{FILE} 仍包含 '{KEY}'，此版本的 UltiLogin 已不再读取它。{REASON} 从文件中删除该键即可消除此警告。` | `{FILE} still contains '{KEY}', which this version of UltiLogin no longer reads. {REASON} Delete the key from the file to silence this warning.` |
| `login.removed.key_reason_wrong_password` | `它的值从未显示给玩家。输入错误密码时的回复现在来自本模块语言文件（lang/<语言>.json，与 config/login.yml 位于同一模块文件夹）中的 'wrong_password' 条目，因此会跟随服务器的语言设置；要自定义它，请把该文件复制为以其语言代码加连字符开头的文件（例如 lang/zh-myserver.json），在副本中修改 'wrong_password'，并在 plugins/UltiTools/config.yml 中设置 language: zh-myserver；直接修改官方文件的改动会在下次启动或模块重载时被恢复（UltiKits/UltiLogin#23）。` | `Its value was never shown to players. The reply to a wrong password now comes from the 'wrong_password' entry of this module's language file (lang/<language>.json, in the same module folder as config/login.yml), so it follows the server's language setting; to customise it, copy that file to one whose name starts with its language code and a hyphen (for example lang/en-myserver.json), edit 'wrong_password' there and set language: en-myserver in plugins/UltiTools/config.yml; an edit made in the official file itself is restored at the next start or module reload (UltiKits/UltiLogin#23).` |
| `login.config.comment.login.timeout` | `登录超时时间（秒），超时将被踢出` | `Login timeout in seconds; players who have not logged in by then are kicked` |
| `login.config.comment.session.enabled` | `启用会话功能（同一IP短期内无需重新登录）` | `Enable sessions (the same IP does not need to log in again for a short time)` |
| `login.config.comment.session.timeout` | `会话过期时间（分钟）` | `Session expiry in minutes` |
| `login.config.comment.max.register.per.ip` | `同一IP最大注册账户数（0为不限制，默认值）。许多玩家可能共用同一个公网 IP（运营商级 NAT，在中国大陆以及移动网络、校园网中很常见），设为大于 0 的值可能导致正常玩家无法注册。设置后也适用于通过 /panel 在网页上创建的账号` | `Maximum accounts that can be registered from one IP (0 = unlimited, the default). Many players can share one public IP (carrier-grade NAT, common in mainland China and on mobile and campus networks), so a limit above 0 can stop legitimate players from registering. When set, it also applies to accounts created on the web through /panel` |
| `login.config.comment.gui.mode.enabled` | `启用GUI登录模式（数字键盘界面）` | `Enable the GUI login mode (number-pad interface)` |
| `login.config.comment.gui.mode.password.length` | `GUI模式密码位数（1-9数字，推荐4-6位）` | `Password length in GUI mode (1-9 digits, 4-6 recommended)` |
| `login.config.comment.gui.mode.title.login` | `GUI登录界面标题` | `Title of the GUI login screen` |
| `login.config.comment.gui.mode.title.register` | `GUI注册界面标题` | `Title of the GUI register screen` |
| `login.config.comment.gui.mode.title.confirm` | `GUI确认密码界面标题` | `Title of the GUI confirm-password screen` |
| `login.config.comment.password.min.length` | `命令模式密码最小长度` | `Minimum password length in command mode` |
| `login.config.comment.password.max.length` | `命令模式密码最大长度` | `Maximum password length in command mode` |
| `login.config.comment.security.max.login.attempts` | `最大登录失败次数（0为不限制）` | `Maximum failed login attempts (0 = unlimited)` |
| `login.config.comment.security.lockout.duration` | `登录失败封禁时长（秒）` | `Lockout duration after too many failed logins, in seconds` |
| `login.config.comment.security.lockout.type` | `封禁类型：IP / UUID / BOTH（默认 BOTH）。IP 按地址计数并封禁；登录成功不会清除失败计数，计数在最近一次失败的 lockout-duration 秒后过期。UUID 按账号计数并封禁，成功清除自身账号计数。BOTH 在同一地址的同一账号失败达到 max-login-attempts 次时封禁该组合，在同一地址失败的不同账号达到 max-login-attempts 个时封禁整个地址；成功只清除自身组合计数，不清除地址集合。集合中每个账号在其最近一次失败的 lockout-duration 秒后过期。未封禁的组合和 UUID 计数不会随时间过期；每项封禁保留自身解锁时间，过期时重置对应计数` | `Lockout type: IP / UUID / BOTH (default: BOTH). IP counts and locks per address; a success does not clear its failures, which expire lockout-duration seconds after the latest failure. UUID counts and locks per account; success clears its own account count. BOTH locks one account at one address after max-login-attempts failures, and locks the whole address after max-login-attempts different accounts fail there; success clears only its own pair, not the address collection. Each distinct-account entry expires lockout-duration seconds after its latest failure. Unlocked pair and UUID counts do not expire with time; every lock keeps its unlock time and resets its count when it expires` |
| `login.config.comment.spawn.location.enabled` | `未登录时传送到指定位置` | `Teleport players who are not logged in to a fixed location` |
| `login.config.comment.spawn.location.world` | `出生点世界` | `World of the spawn location` |
| `login.config.comment.spawn.location.x` | `出生点X` | `Spawn location X` |
| `login.config.comment.spawn.location.y` | `出生点Y` | `Spawn location Y` |
| `login.config.comment.spawn.location.z` | `出生点Z` | `Spawn location Z` |
| `login.config.comment.allowed.commands` | `未登录时允许执行的命令` | `Commands players may run before logging in` |
| `login.config.comment.blind.effect` | `未登录时给予失明效果` | `Give players who are not logged in the blindness effect` |
| `login.config.comment.messages.register.prompt` | `注册提示（命令模式）` | `Register prompt (command mode)` |
| `login.config.comment.messages.register.prompt.gui` | `注册提示（GUI模式）` | `Register prompt (GUI mode)` |
| `login.config.comment.messages.login.prompt` | `登录提示（命令模式）` | `Login prompt (command mode)` |
| `login.config.comment.messages.login.prompt.gui` | `登录提示（GUI模式）` | `Login prompt (GUI mode)` |
| `login.config.comment.messages.register.success` | `注册成功` | `Registration succeeded` |
| `login.config.comment.messages.login.success` | `登录成功` | `Login succeeded` |
| `login.config.comment.messages.already.logged` | `已经登录` | `Already logged in` |
| `login.config.comment.messages.not.registered` | `未注册` | `Not registered` |
| `login.config.comment.messages.already.registered` | `已注册` | `Already registered` |
| `login.config.comment.messages.password.mismatch` | `密码不匹配` | `Passwords do not match` |
| `login.config.comment.messages.password.too.short` | `密码太短` | `Password too short` |
| `login.config.comment.messages.password.too.long` | `密码太长` | `Password too long` |
| `login.config.comment.messages.timeout.kick` | `超时踢出` | `Kicked after the login timeout` |
| `login.config.comment.messages.account.locked` | `账户被锁定` | `Account locked` |
| `login.config.comment.messages.attempts.remaining` | `剩余尝试次数` | `Remaining attempts` |
| `login.config.comment.messages.gui.password.invalid` | `GUI密码无效` | `GUI password invalid` |
| `login.config.comment.messages.admin.password.reset` | `管理员重置密码成功` | `Administrator reset a password successfully` |
| `login.config.comment.messages.admin.force.login` | `管理员强制登录` | `Administrator forced a login` |
| `login.config.comment.messages.admin.unregister` | `管理员删除账号` | `Administrator deleted an account` |
| `login.config.comment.messages.admin.player.not.found` | `玩家不存在` | `Player does not exist` |
| `login.config.comment.messages.admin.account.not.found` | `账号不存在` | `Account does not exist` |
| `login.config.comment.email.verification.code.length` | `验证码长度 (4-8)` | `Verification code length (4-8)` |
| `login.config.comment.email.verification.code.expiry.seconds` | `验证码有效期（秒）` | `Verification code validity in seconds` |
| `login.config.comment.email.verification.max.attempts` | `每个验证码最大尝试次数` | `Maximum attempts per verification code` |
| `login.config.comment.email.verification.cooldown.seconds` | `重新发送验证码冷却时间（秒）` | `Cooldown before a verification code can be sent again, in seconds` |
| `login.config.comment.email.domain.blacklist` | `邮箱域名黑名单（临时邮箱）` | `Blocked email domains (disposable email services)` |
| `login.config.comment.email.max.accounts.per.email` | `每个邮箱最多绑定账号数` | `Maximum accounts that can be bound to one email address` |
| `login.config.comment.email.reward.enabled` | `启用绑定邮箱奖励` | `Enable the reward for binding an email address` |
| `login.config.comment.email.reward.commands` | `绑定奖励命令（%player% 替换为玩家名）` | `Commands run as the binding reward (%player% is replaced with the player name)` |
| `login.log.equipment_swap_hook_unavailable` | `专用装备槽交换登录保护钩子不可用：此服务器未提供 PlayerSwapWithEquipmentSlotEvent。其他可用的登录保护仍然生效；普通右键装备操作仍由核心交互保护阻止。` | `Dedicated equipment-slot-swap login protection hook is unavailable: this server does not provide PlayerSwapWithEquipmentSlotEvent. Other available login protections remain active; ordinary right-click equipment use is still blocked by the core interaction protection.` |
| `login.log.mount_hook_unavailable` | `乘骑登录保护钩子不可用：此服务器既没有可用的 org.bukkit.event.entity.EntityMountEvent，也没有可用的 org.spigotmc.event.entity.EntityMountEvent。其他可用的登录保护仍然生效。` | `Mount login protection hook is unavailable: this server provides neither a usable org.bukkit.event.entity.EntityMountEvent nor org.spigotmc.event.entity.EntityMountEvent. Other available login protections remain active.` |
| `login.log.pick_item_hook_unavailable` | `选取物品登录保护钩子不可用：此服务器未提供可用的 PlayerPickItemEvent，且没有完整覆盖选取物品的旧版等价钩子。其他可用的登录保护仍然生效。` | `Item-pick login protection hook is unavailable: this server does not provide a usable PlayerPickItemEvent, and no equivalent older hook covers item picking. Other available login protections remain active.` |
| `login.log.open_sign_hook_unavailable` | `告示牌编辑器打开登录保护钩子不可用：此服务器未提供可用的 PlayerOpenSignEvent，且没有完整覆盖打开编辑器的旧版等价钩子。写入告示牌仍由 SignChangeEvent 阻止；其他可用的登录保护仍然生效。` | `Sign-editor-open login protection hook is unavailable: this server does not provide a usable PlayerOpenSignEvent, and no equivalent older hook covers opening the editor. Sign writing is still blocked by SignChangeEvent; other available login protections remain active.` |
| `login.log.account_row_gone` | `已存储的账号记录已不存在，未写入任何内容` | `The stored account row no longer exists, so nothing was written` |
| `login.log.password_filter_unavailable` | `无法安装用于遮蔽 /login、/register 等密码命令的服务器日志过滤器（{REASON}）；在安装成功之前，这些命令行会以明文写入控制台和 logs/latest.log。` | `Could not install the server log filter that masks passwords in /login, /register and the other password commands ({REASON}); until it is installed, those command lines are written to the console and logs/latest.log in plain text.` |
| `login.log.password_filter_removal_failed` | `无法移除用于遮蔽密码命令的服务器日志过滤器（{REASON}）。` | `Could not remove the server log filter that masks password commands ({REASON}).` |
