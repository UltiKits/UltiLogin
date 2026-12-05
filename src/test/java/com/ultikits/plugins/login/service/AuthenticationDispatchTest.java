package com.ultikits.plugins.login.service;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(value = UltiLogin.class, config = {
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "gui-mode.enabled", value = "false"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "security.max-login-attempts", value = "2"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "security.lockout-type", value = "UUID"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "max-register-per-ip", value = "1"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "allowed-commands",
                value = "[login, l, register, reg, cpw, changepassword]")
})
class AuthenticationDispatchTest {
    @Autowired private LoginService service;
    @Autowired private LoginConfig config;
    @Autowired private Messages messages;

    @Test
    void onlyMatchingValidCredentialsRegisterAnAccountAndExistingAccountsAreUnchanged(ServerMock server) {
        PlayerMock player = addPlayer(server, "RegisterAttempt");
        player.setAddress(new InetSocketAddress("192.0.2.11", 25565));
        expect(server, player, "register bad bad", "login.auth.password_too_short", Arg.number("min", 6));
        assertThat(service.isRegistered(player.getUniqueId())).isFalse();
        expect(server, player, "register ExamplePass7 Mismatched7", "login.auth.password_mismatch");
        assertThat(service.isRegistered(player.getUniqueId())).isFalse();
        expect(server, player, "reg ExamplePass7 ExamplePass7", "login.auth.register_success");
        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
        String hash = service.getAccount(player.getUniqueId()).getPasswordHash();
        expect(server, player, "register OtherPass7 OtherPass7", "login.auth.already_logged");
        service.invalidateSession(player.getUniqueId());
        expect(server, player, "register OtherPass7 OtherPass7", "login.auth.already_registered");
        assertThat(service.getAccount(player.getUniqueId()).getPasswordHash()).isEqualTo(hash);

        PlayerMock sameAddress = addPlayer(server, "SharedAddress");
        sameAddress.setAddress(player.getAddress());
        assertThat(service.getPlayerIp(sameAddress)).isEqualTo(service.getPlayerIp(player));
        expect(server, sameAddress, "register ExamplePass7 ExamplePass7", "login.auth.ip_limit_reached");
        assertThat(service.isRegistered(sameAddress.getUniqueId())).isFalse();
        assertThat(sameAddress.nextComponentMessage()).isNull();
    }

    @Test
    void loginRequiresAnAccountAndLockoutBlocksEvenTheCorrectPassword(ServerMock server) {
        PlayerMock player = addPlayer(server, "LoginAttempt");
        player.setAddress(new InetSocketAddress("192.0.2.12", 25565));
        expect(server, player, "login ExamplePass7", "login.auth.not_registered");
        expect(server, player, "register ExamplePass7 ExamplePass7", "login.auth.register_success");
        expect(server, player, "login WrongPass7", "login.auth.already_logged");
        service.invalidateSession(player.getUniqueId());
        expect(server, player, "l ExamplePass7", "login.auth.login_success");
        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();

        var now = new AtomicLong(System.currentTimeMillis());
        service.setClock(now::get);
        try {
            service.invalidateSession(player.getUniqueId());
            expect(server, player, "l WrongPass7", "login.auth.attempts_remaining", Arg.number("count", 1));
            assertThat(service.isLoggedIn(player.getUniqueId())).isFalse();
            long lockout = config.getLockoutDuration();
            expect(server, player, "l WrongPass7", "login.auth.account_locked", Arg.number("time", lockout));
            assertThat(service.isLocked(player)).isTrue();
            now.addAndGet(1_000L);
            expect(server, player, "l ExamplePass7", "login.auth.account_locked", Arg.number("time", lockout - 1));
            assertThat(service.isLoggedIn(player.getUniqueId())).isFalse();
        } finally {
            service.setClock(System::currentTimeMillis);
        }
    }

    @Test
    void onlyAValidAuthenticatedChangeReplacesTheStoredCredential(ServerMock server) {
        PlayerMock player = addPlayer(server, "ChangeAttempt");
        player.setAddress(new InetSocketAddress("192.0.2.13", 25565));
        player.setOp(true);
        expect(server, player, "cpw ExamplePass7 NewPass7 NewPass7", "login.auth.please_login_first");
        expect(server, player, "register ExamplePass7 ExamplePass7", "login.auth.register_success");
        String hash = service.getAccount(player.getUniqueId()).getPasswordHash();
        expect(server, player, "cpw ExamplePass7 bad bad", "login.auth.password_too_short", Arg.number("min", 6));
        expect(server, player, "cpw ExamplePass7 NewPass7 OtherPass7", "login.change.password_mismatch");
        expect(server, player, "cpw WrongPass7 NewPass7 NewPass7", "login.change.password_wrong");
        assertThat(service.getAccount(player.getUniqueId()).getPasswordHash()).isEqualTo(hash);
        server.dispatchCommand(player, "cpw ExamplePass7 NewPass7 NewPass7");
        var assertions = new MessageAssertions(messages);
        assertions.assertMessage(player, messages.key("login.auth.login_prompt"));
        assertions.assertMessage(player, messages.key("login.change.password_success"));
        assertThat(service.isLoggedIn(player.getUniqueId())).isFalse();
        expect(server, player, "login NewPass7", "login.auth.login_success");
    }

    @Test
    void helpReflectsTextOrKeypadPasswordPolicy(ServerMock server) {
        PlayerMock player = addPlayer(server, "HelpClient");
        player.setOp(true);
        expect(server, player, "login", "login.help.login");
        help(server, player, "register", "login.help.register");
        help(server, player, "changepassword", "login.help.change_password");
        config.setGuiModeEnabled(true);
        try {
            help(server, player, "register", "login.help.register");
            help(server, player, "changepassword", "login.help.change_password");
        } finally {
            config.setGuiModeEnabled(false);
        }
    }

    private void help(ServerMock server, PlayerMock player, String command, String usageKey) {
        expect(server, player, command, usageKey);
        var assertions = new MessageAssertions(messages);
        if (config.isGuiModeEnabled()) {
            assertions.assertMessage(player, messages.key("login.help.password_digits"), Arg.number("length", 4));
        } else {
            assertions.assertMessage(player, messages.key("login.help.password_length"), Arg.number("min", 6), Arg.number("max", 32));
        }
    }

    private void expect(ServerMock server, PlayerMock player, String command, String key, Arg... args) {
        drain(player);
        server.dispatchCommand(player, command);
        new MessageAssertions(messages).assertMessage(player, messages.key(key), args);
    }

    private static PlayerMock addPlayer(ServerMock server, String name) {
        PlayerMock player = server.addPlayer(name);
        drain(player);
        return player;
    }

    private static void drain(PlayerMock player) {
        while (player.nextComponentMessage() != null) {
            continue;
        }
    }
}
