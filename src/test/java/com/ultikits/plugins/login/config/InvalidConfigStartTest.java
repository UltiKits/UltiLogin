package com.ultikits.plugins.login.config;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.UltiTools;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;

import static org.assertj.core.api.Assertions.assertThat;

/** UltiKits/UltiLogin#133: the whole module starts on files that already hold wrong values. */
@DisplayName("The module starts, and still asks for a login, when a configuration value is wrong")
@UltiToolsTest(value = UltiLogin.class, config = {
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "gui-mode.enabled", value = "false"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "login-timeout", value = "5"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "messages.login-success", value = "\"\""),
        @ConfigOverride(module = UltiLogin.class, entity = EmailConfig.class, key = "verification.code-length", value = "99")})
class InvalidConfigStartTest {
    private static final String PASSWORD = "SyntheticPass7";
    @Autowired private UltiLogin module;
    @Autowired private LoginService service;

    @Test
    void theModuleIsLoadedWithTheDefaultsAndTheFilesKeepWhatTheOperatorWrote() {
        assertThat(UltiTools.getInstance().getPluginManager().getPluginList()).contains(module);
        LoginConfig login = module.getConfig(LoginConfig.class);
        assertThat(login.getLoginTimeout()).isEqualTo(60);
        assertThat(login.getLoginSuccess()).isEqualTo(LoginConfig.SHIPPED_LOGIN_SUCCESS);
        assertThat(module.getConfig(EmailConfig.class).getCodeLength()).isEqualTo(6);
        var loginFile = onDisk(LoginConfig.CONFIG_FILE);
        assertThat(loginFile.getInt("login-timeout")).isEqualTo(5);
        assertThat(loginFile.getString("messages.login-success")).isEmpty();
        assertThat(onDisk(ConfigDiskFixture.EMAIL_CONFIG_FILE).getInt("verification.code-length")).isEqualTo(99);
    }

    private YamlConfiguration onDisk(String file) {
        return YamlConfiguration.loadConfiguration(new File(module.getResourceFolderPath(), file));
    }

    @Test
    void aPlayerIsHeldUntilTheRightPassword(ServerMock server) {
        var player = server.addPlayer("HeldPlayer");
        assertThat(service.register(player, PASSWORD)).isTrue();
        service.invalidateSession(player.getUniqueId());
        assertThat(commandIsBlocked(server, player)).isTrue();

        server.dispatchCommand(player, "login WrongPass7");
        assertThat(service.isLoggedIn(player.getUniqueId())).isFalse();
        assertThat(commandIsBlocked(server, player)).isTrue();

        server.dispatchCommand(player, "login " + PASSWORD);
        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
        assertThat(commandIsBlocked(server, player)).isFalse();
    }

    @Test
    void theStartNamesEachWrongValueOnceAndTheStopDoesNotCallThemUnsavedChanges() throws IOException {
        List<String> warnings = new ArrayList<>();
        Handler capture = new Handler() {
            @Override public void publish(LogRecord record) {
                if (record.getLevel().equals(Level.WARNING)) {
                    warnings.add(record.getMessage());
                }
            }
            @Override public void flush() { }
            @Override public void close() { }
        };
        var logger = UltiTools.getInstance().getLogger();
        logger.addHandler(capture);
        try {
            assertThat(module.registerSelf()).isTrue();
        } finally {
            logger.removeHandler(capture);
        }
        assertThat(warnings).hasSize(3)
                .anyMatch(text -> text.contains("'login-timeout'") && text.contains("5") && text.contains("60"))
                .anyMatch(text -> text.contains("'messages.login-success'") && text.contains("\"\""))
                .anyMatch(text -> text.contains("config/email.yml") && text.contains("'verification.code-length'")
                        && text.contains("99") && text.contains("6"));

        assertThat(module.getConfigs(DefaultingConfigEntity.class)).hasSize(2)
                .allMatch(DefaultingConfigEntity::isModifiedSinceSnapshot, "differs from the file while it runs")
                .allSatisfy(DefaultingConfigEntity::restoreValuesAsRead)
                .noneMatch(DefaultingConfigEntity::isModifiedSinceSnapshot);
        for (DefaultingConfigEntity config : module.getConfigs(DefaultingConfigEntity.class)) {
            config.save(); // back to the defaults for the other tests
        }
    }

    private static boolean commandIsBlocked(ServerMock server, org.bukkit.entity.Player player) {
        var event = new PlayerCommandPreprocessEvent(player, "/say text control");
        server.getPluginManager().callEvent(event);
        return event.isCancelled();
    }
}
