package com.ultikits.plugins.login.config;

import java.util.Arrays;
import java.util.List;

import com.ultikits.ultitools.annotations.ConfigEntity;
import com.ultikits.ultitools.annotations.ConfigEntry;
import com.ultikits.ultitools.annotations.config.NotEmpty;
import com.ultikits.ultitools.annotations.config.Range;

import lombok.Getter;
import lombok.Setter;

/**
 * Configuration for UltiLogin.
 *
 * @author wisdomme
 * @version 1.1.0
 */
@Getter
@Setter
@ConfigEntity(LoginConfig.CONFIG_FILE)
public class LoginConfig extends DefaultingConfigEntity {

    /**
     * This entity's file, relative to the module's folder. The one place the path is written: the
     * annotation above, the constructor and the removed-key check in {@code UltiLogin} all read it
     * from here, so they cannot drift apart (UltiKits/UltiLogin#23).
     */
    public static final String CONFIG_FILE = "config/login.yml";
    
    // ==================== 基础设置 ====================

    @Range(min = 10, max = 600)
    @ConfigEntry(path = "login-timeout", comment = "{login.config.comment.login.timeout}")
    private int loginTimeout = 60;

    @ConfigEntry(path = "session-enabled", comment = "{login.config.comment.session.enabled}")
    private boolean sessionEnabled = true;

    @Range(min = 1, max = 1440)
    @ConfigEntry(path = "session-timeout", comment = "{login.config.comment.session.timeout}")
    private int sessionTimeout = 30;

    // Shipped disabled (0): many players can share one public IP address (carrier-grade NAT, notably in
    // mainland China), so a limit can stop legitimate players from registering (maintainer decision
    // 2026-10-09). The default reaches only a file without this key; an existing value is never rewritten.
    // previousComments: the comment earlier versions wrote here, so an upgraded file gets the warning.
    @Range(min = 0, max = 100)
    @ConfigEntry(path = "max-register-per-ip", comment = "{login.config.comment.max.register.per.ip}",
            previousComments = {"Maximum accounts that can be registered from one IP (0 = unlimited)",
                    "同一IP最大注册账户数（0为不限制）"})
    private int maxRegisterPerIp = 0;
    
    // ==================== GUI 模式设置 ====================

    @ConfigEntry(path = "dialog-enabled", comment = "{login.config.comment.dialog.enabled}")
    private boolean dialogEnabled = false;

    /** An existing keypad configuration always keeps its numeric password policy. */
    public boolean useDialog() {
        return dialogEnabled && !guiModeEnabled;
    }

    @ConfigEntry(path = "gui-mode.enabled", comment = "{login.config.comment.gui.mode.enabled}")
    private boolean guiModeEnabled = false;

    @Range(min = 1, max = 9)
    @ConfigEntry(path = "gui-mode.password-length", comment = "{login.config.comment.gui.mode.password.length}")
    private int guiPasswordLength = 4;

    @NotEmpty
    @ConfigEntry(path = "gui-mode.title-login", comment = "{login.config.comment.gui.mode.title.login}")
    private String guiLoginTitle = SHIPPED_GUI_LOGIN_TITLE;

    @NotEmpty
    @ConfigEntry(path = "gui-mode.title-register", comment = "{login.config.comment.gui.mode.title.register}")
    private String guiRegisterTitle = SHIPPED_GUI_REGISTER_TITLE;

    @NotEmpty
    @ConfigEntry(path = "gui-mode.title-confirm", comment = "{login.config.comment.gui.mode.title.confirm}")
    private String guiConfirmTitle = SHIPPED_GUI_CONFIRM_TITLE;
    
    // ==================== 命令模式密码设置 ====================

    @Range(min = 4, max = 32)
    @ConfigEntry(path = "password.min-length", comment = "{login.config.comment.password.min.length}")
    private int minPasswordLength = 6;

    @Range(min = 6, max = 128)
    @ConfigEntry(path = "password.max-length", comment = "{login.config.comment.password.max.length}")
    private int maxPasswordLength = 32;
    
    // ==================== 登录安全保护 ====================

    @Range(min = 0, max = 20)
    @ConfigEntry(path = "security.max-login-attempts", comment = "{login.config.comment.security.max.login.attempts}")
    private int maxLoginAttempts = 5;

    @Range(min = 60, max = 86400)
    @ConfigEntry(path = "security.lockout-duration", comment = "{login.config.comment.security.lockout.duration}")
    private int lockoutDuration = 900;

    // Only recognised shipped comments are refreshed; values and operator comments are never replaced.
    @NotEmpty
    @ConfigEntry(path = "security.lockout-type", comment = "{login.config.comment.security.lockout.type}",
            previousComments = {"封禁类型：IP / UUID / BOTH",
                    "Lockout type: IP / UUID / BOTH. Failed logins are counted by the same key the type locks: IP counts and locks per IP address (accounts behind one address share the count, and one player's wrong passwords can lock the others out); UUID counts and locks per account; BOTH keeps both counts and locks the address when its count reaches the limit and the account when its own count does",
                    "封禁类型：IP / UUID / BOTH。失败次数按与封禁相同的键计数：IP 按 IP 地址计数并封禁（同一地址的账号共用计数，一名玩家输错密码可能把其他人一起锁住）；UUID 按账号计数并封禁；BOTH 两种计数都保留，地址的计数达到上限时封禁该地址，账号自己的计数达到上限时封禁该账号"})
    private String lockoutType = LOCKOUT_TYPE_DEFAULT;

    /**
     * Default for a missing or unusable lockout type. The module never writes this key: the
     * framework inserts defaults only when missing, and refreshes only recognised shipped comments.
     * Existing operator-written values, including unusable ones, stay byte for byte on disk.
     */
    public static final String LOCKOUT_TYPE_DEFAULT = "BOTH";

    /**
     * Whether {@code value} is a {@code security.lockout-type} this module can use: {@code IP},
     * {@code UUID} or {@code BOTH}, in any letter case, ignoring surrounding spaces.
     *
     * @param value the value as written in the file
     * @return true if the lockout understands it
     */
    public static boolean isUsableLockoutType(String value) {
        if (value == null) {
            return false;
        }
        String normalised = value.trim().toUpperCase(java.util.Locale.ROOT);
        return "IP".equals(normalised) || "UUID".equals(normalised) || "BOTH".equals(normalised);
    }

    /**
     * The lockout type the module applies for {@code value}: the value itself when it is usable,
     * otherwise the default {@code BOTH}. An unusable value used to switch the lockout off while the
     * reply still said the account was locked (UltiKits/UltiLogin#37); the maintainer's rule is that
     * a value the module cannot use falls back to the default and is named in a warning. The file
     * keeps what the operator wrote. The module never rewrites the key; the framework only inserts
     * a missing default and refreshes recognised shipped comments, not operator-written values.
     *
     * @param value the value as written in the file
     * @return {@code IP}, {@code UUID} or {@code BOTH}
     */
    public static String lockoutTypeOrDefault(String value) {
        return isUsableLockoutType(value) ? value.trim().toUpperCase(java.util.Locale.ROOT) : LOCKOUT_TYPE_DEFAULT;
    }
    
    // ==================== 位置设置 ====================

    @ConfigEntry(path = "spawn-location.enabled", comment = "{login.config.comment.spawn.location.enabled}")
    private boolean spawnLocationEnabled = false;

    @NotEmpty
    @ConfigEntry(path = "spawn-location.world", comment = "{login.config.comment.spawn.location.world}")
    private String spawnWorld = "world";

    @ConfigEntry(path = "spawn-location.x", comment = "{login.config.comment.spawn.location.x}")
    private double spawnX = 0;

    @Range(min = -64, max = 320)
    @ConfigEntry(path = "spawn-location.y", comment = "{login.config.comment.spawn.location.y}")
    private double spawnY = 64;

    @ConfigEntry(path = "spawn-location.z", comment = "{login.config.comment.spawn.location.z}")
    private double spawnZ = 0;
    
    // ==================== 其他设置 ====================

    @NotEmpty
    @ConfigEntry(path = "allowed-commands", comment = "{login.config.comment.allowed.commands}")
    private List<String> allowedCommands = Arrays.asList("login", "l", "register", "reg", "panel", "regs", "recover");

    @ConfigEntry(path = "blind-effect", comment = "{login.config.comment.blind.effect}")
    private boolean blindEffect = true;

    // ==================== UltiCloud 集成 ====================

    @ConfigEntry(path = "ulticloud.enabled", comment = "Enable UltiCloud integration for web panel login")
    private boolean ulticloudEnabled = false;

    // ==================== 消息配置 ====================

    @NotEmpty
    @ConfigEntry(path = "messages.register-prompt", comment = "{login.config.comment.messages.register.prompt}")
    private String registerPrompt = SHIPPED_REGISTER_PROMPT;

    @NotEmpty
    @ConfigEntry(path = "messages.register-prompt-gui", comment = "{login.config.comment.messages.register.prompt.gui}")
    private String registerPromptGui = SHIPPED_REGISTER_PROMPT_GUI;

    @NotEmpty
    @ConfigEntry(path = "messages.login-prompt", comment = "{login.config.comment.messages.login.prompt}")
    private String loginPrompt = SHIPPED_LOGIN_PROMPT;

    @NotEmpty
    @ConfigEntry(path = "messages.login-prompt-gui", comment = "{login.config.comment.messages.login.prompt.gui}")
    private String loginPromptGui = SHIPPED_LOGIN_PROMPT_GUI;

    @NotEmpty
    @ConfigEntry(path = "messages.register-success", comment = "{login.config.comment.messages.register.success}")
    private String registerSuccess = SHIPPED_REGISTER_SUCCESS;

    @NotEmpty
    @ConfigEntry(path = "messages.login-success", comment = "{login.config.comment.messages.login.success}")
    private String loginSuccess = SHIPPED_LOGIN_SUCCESS;

    @NotEmpty
    @ConfigEntry(path = "messages.already-logged", comment = "{login.config.comment.messages.already.logged}")
    private String alreadyLogged = SHIPPED_ALREADY_LOGGED;

    @NotEmpty
    @ConfigEntry(path = "messages.not-registered", comment = "{login.config.comment.messages.not.registered}")
    private String notRegistered = SHIPPED_NOT_REGISTERED;

    @NotEmpty
    @ConfigEntry(path = "messages.already-registered", comment = "{login.config.comment.messages.already.registered}")
    private String alreadyRegistered = SHIPPED_ALREADY_REGISTERED;

    @NotEmpty
    @ConfigEntry(path = "messages.password-mismatch", comment = "{login.config.comment.messages.password.mismatch}")
    private String passwordMismatch = SHIPPED_PASSWORD_MISMATCH;

    @NotEmpty
    @ConfigEntry(path = "messages.password-too-short", comment = "{login.config.comment.messages.password.too.short}")
    private String passwordTooShort = SHIPPED_PASSWORD_TOO_SHORT;

    @NotEmpty
    @ConfigEntry(path = "messages.password-too-long", comment = "{login.config.comment.messages.password.too.long}")
    private String passwordTooLong = SHIPPED_PASSWORD_TOO_LONG;

    @NotEmpty
    @ConfigEntry(path = "messages.timeout-kick", comment = "{login.config.comment.messages.timeout.kick}")
    private String timeoutKick = SHIPPED_TIMEOUT_KICK;

    @NotEmpty
    @ConfigEntry(path = "messages.account-locked", comment = "{login.config.comment.messages.account.locked}")
    private String accountLocked = SHIPPED_ACCOUNT_LOCKED;

    @NotEmpty
    @ConfigEntry(path = "messages.attempts-remaining", comment = "{login.config.comment.messages.attempts.remaining}")
    private String attemptsRemaining = SHIPPED_ATTEMPTS_REMAINING;

    @NotEmpty
    @ConfigEntry(path = "messages.gui-password-invalid", comment = "{login.config.comment.messages.gui.password.invalid}")
    private String guiPasswordInvalid = SHIPPED_GUI_PASSWORD_INVALID;

    // ==================== 管理员消息 ====================

    @NotEmpty
    @ConfigEntry(path = "messages.admin.password-reset", comment = "{login.config.comment.messages.admin.password.reset}")
    private String adminPasswordReset = SHIPPED_ADMIN_PASSWORD_RESET;

    @NotEmpty
    @ConfigEntry(path = "messages.admin.force-login", comment = "{login.config.comment.messages.admin.force.login}")
    private String adminForceLogin = SHIPPED_ADMIN_FORCE_LOGIN;

    @NotEmpty
    @ConfigEntry(path = "messages.admin.unregister", comment = "{login.config.comment.messages.admin.unregister}")
    private String adminUnregister = SHIPPED_ADMIN_UNREGISTER;

    @NotEmpty
    @ConfigEntry(path = "messages.admin.player-not-found", comment = "{login.config.comment.messages.admin.player.not.found}")
    private String adminPlayerNotFound = SHIPPED_ADMIN_PLAYER_NOT_FOUND;

    @NotEmpty
    @ConfigEntry(path = "messages.admin.account-not-found", comment = "{login.config.comment.messages.admin.account.not.found}")
    private String adminAccountNotFound = SHIPPED_ADMIN_ACCOUNT_NOT_FOUND;
    
    // ==================== Text defaults an earlier version shipped ====================
    /** The default every earlier version shipped for {@code gui-mode.title-login}; the Java default, compared byte for byte. */
    static final String SHIPPED_GUI_LOGIN_TITLE = "&6请输入密码";

    /** The default every earlier version shipped for {@code gui-mode.title-register}; the Java default, compared byte for byte. */
    static final String SHIPPED_GUI_REGISTER_TITLE = "&6请设置密码";

    /** The default every earlier version shipped for {@code gui-mode.title-confirm}; the Java default, compared byte for byte. */
    static final String SHIPPED_GUI_CONFIRM_TITLE = "&6请再次输入密码";

    /** The default every earlier version shipped for {@code messages.register-prompt}; the Java default, compared byte for byte. */
    static final String SHIPPED_REGISTER_PROMPT = "&e请使用 /register <密码> <确认密码> 注册账号";

    /** The default every earlier version shipped for {@code messages.register-prompt-gui}; the Java default, compared byte for byte. */
    static final String SHIPPED_REGISTER_PROMPT_GUI = "&e请在弹出的界面中设置密码";

    /** The default every earlier version shipped for {@code messages.login-prompt}; the Java default, compared byte for byte. */
    static final String SHIPPED_LOGIN_PROMPT = "&e请使用 /login <密码> 登录";

    /** The default every earlier version shipped for {@code messages.login-prompt-gui}; the Java default, compared byte for byte. */
    static final String SHIPPED_LOGIN_PROMPT_GUI = "&e请在弹出的界面中输入密码";

    /** The default every earlier version shipped for {@code messages.register-success}; the Java default, compared byte for byte. */
    static final String SHIPPED_REGISTER_SUCCESS = "&a注册成功！欢迎加入服务器！";

    /** The default every earlier version shipped for {@code messages.login-success}; the Java default, compared byte for byte. */
    static final String SHIPPED_LOGIN_SUCCESS = "&a登录成功！欢迎回来！";

    /** The default every earlier version shipped for {@code messages.already-logged}; the Java default, compared byte for byte. */
    static final String SHIPPED_ALREADY_LOGGED = "&e你已经登录了！";

    /** The default every earlier version shipped for {@code messages.not-registered}; the Java default, compared byte for byte. */
    static final String SHIPPED_NOT_REGISTERED = "&c你还没有注册！请先注册。";

    /** The default every earlier version shipped for {@code messages.already-registered}; the Java default, compared byte for byte. */
    static final String SHIPPED_ALREADY_REGISTERED = "&c你已经注册过了！请直接登录。";

    /** The default every earlier version shipped for {@code messages.password-mismatch}; the Java default, compared byte for byte. */
    static final String SHIPPED_PASSWORD_MISMATCH = "&c两次输入的密码不一致！";

    /** The default every earlier version shipped for {@code messages.password-too-short}; the Java default, compared byte for byte. */
    static final String SHIPPED_PASSWORD_TOO_SHORT = "&c密码太短！至少需要 {MIN} 个字符。";

    /** The default every earlier version shipped for {@code messages.password-too-long}; the Java default, compared byte for byte. */
    static final String SHIPPED_PASSWORD_TOO_LONG = "&c密码太长！最多 {MAX} 个字符。";

    /** The default every earlier version shipped for {@code messages.timeout-kick}; the Java default, compared byte for byte. */
    static final String SHIPPED_TIMEOUT_KICK = "&c登录超时！请重新连接。";

    /** The default every earlier version shipped for {@code messages.account-locked}; the Java default, compared byte for byte. */
    static final String SHIPPED_ACCOUNT_LOCKED = "&c登录失败次数过多！请在 {TIME} 秒后重试。";

    /** The default every earlier version shipped for {@code messages.attempts-remaining}; the Java default, compared byte for byte. */
    static final String SHIPPED_ATTEMPTS_REMAINING = "&c密码错误！剩余尝试次数: {COUNT}";

    /** The default every earlier version shipped for {@code messages.gui-password-invalid}; the Java default, compared byte for byte. */
    static final String SHIPPED_GUI_PASSWORD_INVALID = "&c密码必须是 {LENGTH} 位数字！";

    /** The default every earlier version shipped for {@code messages.admin.password-reset}; the Java default, compared byte for byte. */
    static final String SHIPPED_ADMIN_PASSWORD_RESET = "&a已重置玩家 {PLAYER} 的密码为: {PASSWORD}";

    /** The default every earlier version shipped for {@code messages.admin.force-login}; the Java default, compared byte for byte. */
    static final String SHIPPED_ADMIN_FORCE_LOGIN = "&a已强制登录玩家 {PLAYER}";

    /** The default every earlier version shipped for {@code messages.admin.unregister}; the Java default, compared byte for byte. */
    static final String SHIPPED_ADMIN_UNREGISTER = "&a已删除玩家 {PLAYER} 的账号";

    /** The default every earlier version shipped for {@code messages.admin.player-not-found}; the Java default, compared byte for byte. */
    static final String SHIPPED_ADMIN_PLAYER_NOT_FOUND = "&c找不到玩家 {PLAYER}";

    /** The default every earlier version shipped for {@code messages.admin.account-not-found}; the Java default, compared byte for byte. */
    static final String SHIPPED_ADMIN_ACCOUNT_NOT_FOUND = "&c玩家 {PLAYER} 尚未注册";

    public LoginConfig() {
        super(CONFIG_FILE);
    }

    /**
     * Get the effective password min length based on mode.
     * GUI mode uses guiPasswordLength, command mode uses minPasswordLength.
     */
    public int getEffectiveMinPasswordLength() {
        return guiModeEnabled ? guiPasswordLength : minPasswordLength;
    }
    
    /**
     * Get the effective password max length based on mode.
     * GUI mode uses guiPasswordLength, command mode uses maxPasswordLength.
     */
    public int getEffectiveMaxPasswordLength() {
        return guiModeEnabled ? guiPasswordLength : maxPasswordLength;
    }
}
