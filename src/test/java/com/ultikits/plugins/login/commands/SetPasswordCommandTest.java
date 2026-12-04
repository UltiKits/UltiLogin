package com.ultikits.plugins.login.commands;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.plugins.login.entity.AccountData;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(value = UltiLogin.class, config = @ConfigOverride(module = UltiLogin.class,
        entity = LoginConfig.class, key = "gui-mode.enabled", value = "false"))
class SetPasswordCommandTest {
    private static final String PASSWORD = "SyntheticBackup7";
    @Autowired private UltiLogin module;
    @Autowired private LoginService service;
    @Autowired private Messages messages;

    @Test
    void setsAndAuthenticatesWithFirstGamePassword(ServerMock server) {
        PlayerMock player = webAccount(server, "WebFirstPassword", true);
        expect(server, player, "setpw " + PASSWORD + " " + PASSWORD, "login.setpassword.success");
        assertThat(service.hasNoGamePassword(player.getUniqueId())).isFalse();
        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
        service.invalidateSession(player.getUniqueId());
        assertThat(service.login(player, PASSWORD).isSuccess()).isTrue();
    }

    @Test
    void refusesToReplaceAnExistingPassword(ServerMock server) {
        PlayerMock player = server.addPlayer("ExistingPassword");
        player.setLocale(Locale.US);
        assertThat(service.register(player, PASSWORD)).isTrue();
        String before = service.getAccount(player.getUniqueId()).getPasswordHash();
        drain(player);

        server.dispatchCommand(player, "setpassword Replacement7 Replacement7");
        var reply = player.nextComponentMessage();
        assertThat(reply).isEqualTo(messages.render(messages.key("login.setpassword.already_set"), player));
        assertThat(PlainTextComponentSerializer.plainText().serialize(reply)).contains("/changepassword");
        assertThat(player.nextComponentMessage()).isNull();
        assertThat(service.getAccount(player.getUniqueId()).getPasswordHash()).isEqualTo(before);
    }

    @Test
    void refusesUnauthenticatedPlayer(ServerMock server) {
        PlayerMock player = webAccount(server, "WebNotLoggedIn", false);
        expect(server, player, "setpassword " + PASSWORD + " " + PASSWORD, "login.auth.login_no_game_password_backup");
        new SetPasswordCommand(service).setPassword(player, PASSWORD, PASSWORD);
        new MessageAssertions(messages).assertMessage(player, messages.key("login.auth.please_login_first"));
        assertThat(service.hasNoGamePassword(player.getUniqueId())).isTrue();
        assertThat(service.isLoggedIn(player.getUniqueId())).isFalse();
    }

    @Test
    void refusesMismatchAndEnforcesRegistrationPolicy(ServerMock server) {
        PlayerMock player = webAccount(server, "WebValidation", true);
        expect(server, player, "setpassword " + PASSWORD + " AnotherBackup7", "login.change.password_mismatch");
        assertThat(service.hasNoGamePassword(player.getUniqueId())).isTrue();
        expect(server, player, "setpassword 123 123", "login.auth.password_too_short", Arg.number("min", 6));
        assertThat(service.hasNoGamePassword(player.getUniqueId())).isTrue();
    }

    @Test
    void reportsAWriteThatDidNotReachStorageWithoutClaimingSuccess(ServerMock server) throws Exception {
        PlayerMock player = webAccount(server, "WebWriteFailure", true);
        try (AccountWriteFault lostWrite = new AccountWriteFault(service)) {
            expect(server, player, "setpassword " + PASSWORD + " " + PASSWORD, "login.setpassword.failed");
            lostWrite.assertWriteAttempted();
            assertThat(service.hasNoGamePassword(player.getUniqueId())).isTrue();
        }
    }

    @Test
    void helpShowsBackupUsageAndConfiguredPasswordLength(ServerMock server) {
        PlayerMock player = webAccount(server, "BackupHelp", true);
        server.dispatchCommand(player, "setpassword");
        var assertion = new MessageAssertions(messages);
        assertion.assertMessage(player, messages.key("login.help.setpassword_backup"));
        assertion.assertMessage(player, messages.key("login.help.password_length"), Arg.number("min", 6), Arg.number("max", 32));
        assertThat(player.nextComponentMessage()).isNull();
    }

    @Test
    void setPasswordIsNotAnAllowedCommandBeforeLogin() {
        assertThat(new LoginConfig().getAllowedCommands()).contains("login", "panel")
                .doesNotContain("setpassword", "setpw");
    }

    private PlayerMock webAccount(ServerMock server, String name, boolean loggedIn) {
        PlayerMock player = server.addPlayer(name);
        AccountData account = new AccountData();
        account.setPlayerUuid(player.getUniqueId().toString());
        account.setPlayerName(player.getName());
        account.setPasswordHash("");
        module.getDataOperator(AccountData.class).insert(account);
        assertThat(service.hasNoGamePassword(player.getUniqueId())).isTrue();
        if (loggedIn) {
            assertThat(service.forceLogin(player)).isTrue();
        }
        drain(player);
        return player;
    }

    private void expect(ServerMock server, PlayerMock player, String command, String key, Arg... args) {
        server.dispatchCommand(player, command);
        new MessageAssertions(messages).assertMessage(player, messages.key(key), args);
        assertThat(player.nextComponentMessage()).isNull();
    }

    private static void drain(PlayerMock player) {
        while (player.nextComponentMessage() != null) {
            continue;
        }
    }
}
