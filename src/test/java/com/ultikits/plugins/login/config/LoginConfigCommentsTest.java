package com.ultikits.plugins.login.config;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.i18n.CatalogueText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The comments above the keys of {@code config/login.yml} and {@code config/email.yml} come from the
 * module's language files, so a server set to English writes English comments (UltiKits/UltiLogin#46;
 * framework UltiTools-Reborn#542). The framework loads the module's real message catalogues;
 * the historical English and Chinese strings are independent expectations for the generated files.
 * <p>
 * 注释从语言文件取：英文服务器写入英文注释，中文服务器写入中文注释；升级时只改注释，不改值。
 */
@DisplayName("login.yml and email.yml write their comments in the server's language (#46)")
@UltiToolsTest(UltiLogin.class)
class LoginConfigCommentsTest {

    /** The keys of {@code config/login.yml}: path in the file, then the catalogue key of the comment above it. */
    private static final List<String[]> LOGIN_KEYS = Arrays.asList(
            new String[] {"login-timeout", "login_config_comment_login_timeout"},
            new String[] {"session-enabled", "login_config_comment_session_enabled"},
            new String[] {"session-timeout", "login_config_comment_session_timeout"},
            new String[] {"max-register-per-ip", "login_config_comment_max_register_per_ip"},
            new String[] {"gui-mode.enabled", "login_config_comment_gui_mode_enabled"},
            new String[] {"gui-mode.password-length", "login_config_comment_gui_mode_password_length"},
            new String[] {"gui-mode.title-login", "login_config_comment_gui_mode_title_login"},
            new String[] {"gui-mode.title-register", "login_config_comment_gui_mode_title_register"},
            new String[] {"gui-mode.title-confirm", "login_config_comment_gui_mode_title_confirm"},
            new String[] {"password.min-length", "login_config_comment_password_min_length"},
            new String[] {"password.max-length", "login_config_comment_password_max_length"},
            new String[] {"security.max-login-attempts", "login_config_comment_security_max_login_attempts"},
            new String[] {"security.lockout-duration", "login_config_comment_security_lockout_duration"},
            new String[] {"security.lockout-type", "login_config_comment_security_lockout_type"},
            new String[] {"spawn-location.enabled", "login_config_comment_spawn_location_enabled"},
            new String[] {"spawn-location.world", "login_config_comment_spawn_location_world"},
            new String[] {"spawn-location.x", "login_config_comment_spawn_location_x"},
            new String[] {"spawn-location.y", "login_config_comment_spawn_location_y"},
            new String[] {"spawn-location.z", "login_config_comment_spawn_location_z"},
            new String[] {"allowed-commands", "login_config_comment_allowed_commands"},
            new String[] {"blind-effect", "login_config_comment_blind_effect"},
            new String[] {"messages.register-prompt", "login_config_comment_messages_register_prompt"},
            new String[] {"messages.register-prompt-gui", "login_config_comment_messages_register_prompt_gui"},
            new String[] {"messages.login-prompt", "login_config_comment_messages_login_prompt"},
            new String[] {"messages.login-prompt-gui", "login_config_comment_messages_login_prompt_gui"},
            new String[] {"messages.register-success", "login_config_comment_messages_register_success"},
            new String[] {"messages.login-success", "login_config_comment_messages_login_success"},
            new String[] {"messages.already-logged", "login_config_comment_messages_already_logged"},
            new String[] {"messages.not-registered", "login_config_comment_messages_not_registered"},
            new String[] {"messages.already-registered", "login_config_comment_messages_already_registered"},
            new String[] {"messages.password-mismatch", "login_config_comment_messages_password_mismatch"},
            new String[] {"messages.password-too-short", "login_config_comment_messages_password_too_short"},
            new String[] {"messages.password-too-long", "login_config_comment_messages_password_too_long"},
            new String[] {"messages.timeout-kick", "login_config_comment_messages_timeout_kick"},
            new String[] {"messages.account-locked", "login_config_comment_messages_account_locked"},
            new String[] {"messages.attempts-remaining", "login_config_comment_messages_attempts_remaining"},
            new String[] {"messages.gui-password-invalid", "login_config_comment_messages_gui_password_invalid"},
            new String[] {"messages.admin.password-reset", "login_config_comment_messages_admin_password_reset"},
            new String[] {"messages.admin.force-login", "login_config_comment_messages_admin_force_login"},
            new String[] {"messages.admin.unregister", "login_config_comment_messages_admin_unregister"},
            new String[] {"messages.admin.player-not-found", "login_config_comment_messages_admin_player_not_found"},
            new String[] {"messages.admin.account-not-found", "login_config_comment_messages_admin_account_not_found"});

    /** The keys of {@code config/email.yml}: path in the file, then the catalogue key of the comment above it. */
    private static final List<String[]> EMAIL_KEYS = Arrays.asList(
            new String[] {"verification.code-length", "login_config_comment_email_verification_code_length"},
            new String[] {"verification.code-expiry-seconds", "login_config_comment_email_verification_code_expiry_seconds"},
            new String[] {"verification.max-attempts", "login_config_comment_email_verification_max_attempts"},
            new String[] {"verification.cooldown-seconds", "login_config_comment_email_verification_cooldown_seconds"},
            new String[] {"domain-blacklist", "login_config_comment_email_domain_blacklist"},
            new String[] {"max-accounts-per-email", "login_config_comment_email_max_accounts_per_email"},
            new String[] {"reward.enabled", "login_config_comment_email_reward_enabled"},
            new String[] {"reward.commands", "login_config_comment_email_reward_commands"});

    /** What earlier versions wrote above {@code security.lockout-type}: the catalogue's text before #45 extended it. */
    private static final String OLD_LOCKOUT_TYPE_ZH = "\u5c01\u7981\u7c7b\u578b\uff1aIP / UUID / BOTH";

    @Autowired private UltiLogin module;
    @Autowired private Messages messages;
    private ConfigDiskFixture files;

    @BeforeEach
    void setUp() throws IOException {
        files = new ConfigDiskFixture(module);
    }

    @AfterEach
    void tearDown() throws IOException {
        if (files != null) {
            files.close();
        }
    }

    private File file(String relative) {
        return files.file(relative).toFile();
    }

    private String read(String relative) throws IOException {
        return new String(Files.readAllBytes(file(relative).toPath()), StandardCharsets.UTF_8);
    }

    private void generateFreshFiles(String language) throws IOException {
        files.useLanguage(language);
        Files.delete(file(LoginConfig.CONFIG_FILE).toPath());
        Files.delete(file(ConfigDiskFixture.EMAIL_CONFIG_FILE).toPath());
        files.load(new LoginConfig());
        files.load(new EmailConfig());
    }

    /** The comment above {@code path}, read through YAML so that nested keys sharing a name are told apart. */
    private static String commentAbove(String text, String path) {
        org.bukkit.configuration.file.YamlConfiguration yaml = new org.bukkit.configuration.file.YamlConfiguration();
        try {
            yaml.loadFromString(text);
        } catch (org.bukkit.configuration.InvalidConfigurationException e) {
            throw new AssertionError("unreadable YAML:\n" + text, e);
        }
        List<String> comments = yaml.getComments(path);
        if (comments.size() != 1) {
            throw new AssertionError("expected one comment line above " + path + " but found " + comments + " in:\n" + text);
        }
        return comments.get(0).trim();
    }

    private static void assertComments(String text, List<String[]> keys, String language) {
        for (String[] key : keys) {
            assertThat(commentAbove(text, key[0])).as("comment above " + key[0] + " (" + language + ")")
                    .isEqualTo(CatalogueText.text(language, key[1]));
        }
    }

    @Test
    @DisplayName("a fresh install under language: en writes the English comment above every key of both files, and no Chinese one")
    void freshInstallWritesEnglishComments() throws IOException {
        generateFreshFiles("en");

        assertComments(read("config/login.yml"), LOGIN_KEYS, "en");
        assertThat(commentAbove(read("config/login.yml"), "dialog-enabled")).contains("Passwords are visible");
        assertComments(read("config/email.yml"), EMAIL_KEYS, "en");
        assertThat(read("config/login.yml")).as("no Chinese comment in login.yml")
                .doesNotContainPattern("#[^\\n]*[\\u4e00-\\u9fff]");
        assertThat(read("config/email.yml")).as("no Chinese comment in email.yml")
                .doesNotContainPattern("#[^\\n]*[\\u4e00-\\u9fff]");
    }

    @Test
    @DisplayName("a fresh install under language: zh writes the Chinese comment above every key of both files")
    void freshInstallWritesChineseComments() throws IOException {
        generateFreshFiles("zh");

        assertComments(read("config/login.yml"), LOGIN_KEYS, "zh");
        assertThat(commentAbove(read("config/login.yml"), "dialog-enabled")).contains("明文显示");
        assertComments(read("config/email.yml"), EMAIL_KEYS, "zh");
    }

    @Test
    @DisplayName("The lockout comment explains address, account, pair, distinct accounts and the BOTH default")
    void lockoutTypeCommentStatesThePairAndAddressRules() {
        var key = messages.key("login.config.comment.security.lockout.type");
        var plain = PlainTextComponentSerializer.plainText();
        String en = plain.serialize(messages.render(key, Locale.ENGLISH));
        assertThat(en).contains("IP / UUID / BOTH").contains("default: BOTH")
                .contains("IP counts and locks per address").contains("success does not clear")
                .contains("UUID counts and locks per account").contains("account at one address")
                .contains("different accounts").contains("whole address")
                .contains("success clears only its own pair").contains("lockout-duration")
                .doesNotContain("BOTH keeps both counts");
        String zh = plain.serialize(messages.render(key, Locale.SIMPLIFIED_CHINESE));
        assertThat(zh).contains("IP / UUID / BOTH").contains("默认 BOTH")
                .contains("IP 按地址计数并封禁").contains("成功不会清除")
                .contains("UUID 按账号计数并封禁").contains("同一地址的同一账号")
                .contains("不同账号").contains("整个地址").contains("成功只清除自身组合")
                .contains("lockout-duration");
    }

    @Test
    @DisplayName("an upgrade: a login.yml written with the Chinese comments gets the English ones, its values stay, and a second start leaves it byte for byte")
    void upgradeSwitchesTheCommentsAndKeepsTheValues() throws IOException {
        files.useLanguage("en");
        org.bukkit.configuration.file.YamlConfiguration old = new org.bukkit.configuration.file.YamlConfiguration();
        for (String[] key : LOGIN_KEYS) {
            String oldZh = "login_config_comment_security_lockout_type".equals(key[1])
                    ? OLD_LOCKOUT_TYPE_ZH : CatalogueText.text("zh", key[1]);
            // a value of the right type for every key is written by the framework below; only the comment and
            // the values the operator changed are written here
            old.set(key[0], defaultOf(key[0]));
            old.setComments(key[0], Arrays.asList(oldZh));
        }
        old.set("login-timeout", 120);
        old.set("security.lockout-type", "UUID");
        old.set("password.min-length", 8);
        old.save(file("config/login.yml"));
        assertThat(commentAbove(read("config/login.yml"), "security.lockout-type")).isEqualTo(OLD_LOCKOUT_TYPE_ZH);

        LoginConfig first = files.load(new LoginConfig());

        String afterFirst = read("config/login.yml");
        assertComments(afterFirst, LOGIN_KEYS, "en");
        assertThat(first.getLoginTimeout()).isEqualTo(120);
        assertThat(first.useDialog()).isFalse();
        assertThat(first.getLockoutType()).isEqualTo("UUID");
        assertThat(first.getMinPasswordLength()).isEqualTo(8);

        files.load(new LoginConfig());

        assertThat(read("config/login.yml")).as("the second start").isEqualTo(afterFirst);
    }

    @Test
    @DisplayName("an upgrade: the reward comment of either language is replaced, the operator's reward commands stay (#132)")
    void upgradeRefreshesTheRewardCommentAndKeepsTheCommands() throws IOException {
        for (String oldComment : List.of("绑定奖励命令（%player% 替换为玩家名）",
                "Commands run as the binding reward (%player% is replaced with the player name)")) {
            generateFreshFiles("en");
            var old = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file("config/email.yml"));
            old.set("reward.commands", Arrays.asList("givemoney %player% 500"));
            old.setComments("reward.commands", Arrays.asList(oldComment));
            old.save(file("config/email.yml"));

            EmailConfig loaded = files.load(new EmailConfig());

            assertComments(read("config/email.yml"), EMAIL_KEYS, "en");
            assertThat(loaded.getRewardCommands()).containsExactly("givemoney %player% 500");
            assertThat(read("config/email.yml")).contains("givemoney %player% 500").doesNotContain("eco give %player%");
        }
    }

    /** A value of the type the key holds, the module's own default. */
    private static Object defaultOf(String path) {
        LoginConfig defaults = new LoginConfig();
        for (java.lang.reflect.Field field : LoginConfig.class.getDeclaredFields()) {
            com.ultikits.ultitools.annotations.ConfigEntry entry =
                    field.getAnnotation(com.ultikits.ultitools.annotations.ConfigEntry.class);
            if (entry != null && entry.path().equals(path)) {
                field.setAccessible(true);
                try {
                    return field.get(defaults);
                } catch (IllegalAccessException e) {
                    throw new AssertionError(e);
                }
            }
        }
        throw new AssertionError("no field for " + path);
    }
}
