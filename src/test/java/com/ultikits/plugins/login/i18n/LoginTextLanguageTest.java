package com.ultikits.plugins.login.i18n;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.commands.ChangePasswordCommand;
import com.ultikits.plugins.login.commands.EmailBindCommand;
import com.ultikits.plugins.login.commands.LoginAdminCommand;
import com.ultikits.plugins.login.commands.LoginCommand;
import com.ultikits.plugins.login.commands.PanelCommand;
import com.ultikits.plugins.login.commands.RecoverCommand;
import com.ultikits.plugins.login.commands.RegisterCommand;
import com.ultikits.plugins.login.commands.SetPasswordCommand;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.plugins.login.config.RemovedConfigKeys;
import com.ultikits.ultitools.UltiTools;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.command.CmdExecutor;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.LogRecord;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(value = UltiLogin.class, config = {
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "gui-mode.enabled", value = "false"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "allowed-commands",
                value = "[login, l, register, reg, panel, changepassword]")})
class LoginTextLanguageTest {
    @Autowired private UltiLogin module;
    @Autowired private LoginConfig config;
    @Autowired private Messages messages;

    @Test
    void commandDescriptionsAreDefinedAndRenderExactEnglishText() {
        Map<Class<?>, String> descriptions = Map.of(
                LoginCommand.class, "Log in to your account",
                RegisterCommand.class, "Register an account",
                ChangePasswordCommand.class, "Change your password",
                LoginAdminCommand.class, "Login system administration",
                EmailBindCommand.class, "Bind an email address",
                RecoverCommand.class, "Recover your password",
                PanelCommand.class, "Open the UltiCloud web panel",
                SetPasswordCommand.class, "Set a game password for an account created on the web");
        descriptions.forEach((command, description) -> {
            var key = messages.key(command.getAnnotation(CmdExecutor.class).description());
            assertThat(messages.isDefined(key, Locale.ENGLISH)).as("%s has an English key", command.getSimpleName()).isTrue();
            assertThat(plain(messages.render(key, Locale.ENGLISH))).isEqualTo(description);
        });
    }

    @Test
    void playerHelpUsesActualEnglishRepliesInBothPasswordModes(ServerMock server) {
        PlayerMock player = server.addPlayer("EnglishHelp");
        player.setLocale(Locale.US);
        player.addAttachment(UltiTools.getInstance(), "ultilogin.changepassword", true);
        replies(player);

        server.dispatchCommand(player, "login");
        assertThat(replies(player)).containsExactly("Usage: /login <password>");
        server.dispatchCommand(player, "panel help");
        assertThat(replies(player)).containsExactly("Usage: /panel - Open the UltiCloud web panel");
        assertPolicyHelp(server, player, "Password length: 6-32 characters");

        config.setGuiModeEnabled(true);
        try {
            assertPolicyHelp(server, player, "The password must be 4 digits");
        } finally {
            config.setGuiModeEnabled(false);
        }
    }

    @Test
    void enableAndRemovedKeyWarningUseTheRealServerLocale(@TempDir Path directory) throws Exception {
        var core = UltiTools.getInstance();
        var settings = core.getDataFolder().toPath().resolve("config.yml");
        byte[] previous = Files.readAllBytes(settings);
        List<String> records = new ArrayList<>();
        Handler tap = new Handler() {
            @Override public void publish(LogRecord record) { records.add(record.getMessage()); }
            @Override public void flush() { }
            @Override public void close() { }
        };
        core.getLogger().addHandler(tap);
        try {
            setLanguage(core, settings, "en");
            assertThat(module.registerSelf()).isTrue();
            assertThat(records).contains("[UltiLogin] UltiLogin has been enabled!");

            setLanguage(core, settings, "zh");
            assertThat(module.registerSelf()).isTrue();
            assertThat(records).contains("[UltiLogin] UltiLogin 已启用！");
            var file = directory.resolve("login.yml");
            Files.writeString(file, "messages:\n  wrong-password: 'legacy'\n");
            List<String> warnings = new ArrayList<>();
            RemovedConfigKeys.warnAboutLeftovers(file.toFile(), warnings::add, messages);
            assertThat(warnings).containsExactly(file + " 仍包含 'messages.wrong-password'，此版本的 UltiLogin 已不再读取它。"
                    + "它的值从未显示给玩家。若要自定义密码错误提示，请在本模块的 messages/en.yml 或 messages/zh.yml 覆盖文件中"
                    + "设置 'login.auth.wrong_password'，再重载模块（UltiKits/UltiLogin#23）。 从文件中删除该键即可消除此警告。");
        } finally {
            core.getLogger().removeHandler(tap);
            Files.write(settings, previous);
            core.reloadPluginsAndReport();
        }
    }

    private static void setLanguage(UltiTools core, Path settings, String language) throws Exception {
        var yaml = YamlConfiguration.loadConfiguration(settings.toFile());
        yaml.set("language", language);
        yaml.set("fallback-language", language);
        yaml.save(settings.toFile());
        core.reloadPluginsAndReport();
    }

    private static void assertPolicyHelp(ServerMock server, PlayerMock player, String rule) {
        server.dispatchCommand(player, "register help");
        assertThat(replies(player)).containsExactly("Usage: /register <password> <confirm>", rule);
        server.dispatchCommand(player, "changepassword help");
        assertThat(replies(player)).containsExactly("Usage: /changepassword <old> <new> <confirm>", rule);
    }

    private static List<String> replies(PlayerMock player) {
        List<String> lines = new ArrayList<>();
        for (Component message; (message = player.nextComponentMessage()) != null;) {
            lines.add(plain(message));
        }
        return lines;
    }

    private static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }
}
