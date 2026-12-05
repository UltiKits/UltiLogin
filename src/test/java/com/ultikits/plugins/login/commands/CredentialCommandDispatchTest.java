package com.ultikits.plugins.login.commands;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Messages;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(value = UltiLogin.class, config = @ConfigOverride(module = UltiLogin.class,
        entity = LoginConfig.class, key = "gui-mode.enabled", value = "false"))
class CredentialCommandDispatchTest {
    @Autowired private LoginService loginService;
    @Autowired private Messages messages;

    @Test
    void surroundingDoubleQuotesInCommandAreNotPartOfTheStoredPassword(ServerMock server) {
        PlayerMock player = server.addPlayer("Registering");
        drainMessages(player);

        server.dispatchCommand(player, "reg \"ExamplePass7\" ExamplePass7");
        assertThat(loginService.isLoggedIn(player.getUniqueId())).isTrue();
        new MessageAssertions(messages).assertMessage(player, messages.key("login.auth.register_success"));

        loginService.invalidateSession(player.getUniqueId());
        server.dispatchCommand(player, "l ExamplePass7");
        assertThat(loginService.isLoggedIn(player.getUniqueId())).isTrue();
    }

    @Test
    void unclosedQuoteDoesNotRegisterAnAccount(ServerMock server) {
        PlayerMock player = server.addPlayer("Malformed");
        drainMessages(player);
        server.dispatchCommand(player, "register ExamplePass7 \"ExamplePass7");
        assertThat(loginService.isRegistered(player.getUniqueId())).isFalse();

        server.dispatchCommand(player, "register ExamplePass7 ExamplePass7");
        assertThat(loginService.isRegistered(player.getUniqueId())).isTrue();
    }

    @Test
    void oldPasswordContainingLiteralSurroundingQuotesDoesNotMatchTheSameCommandText(ServerMock server) {
        PlayerMock player = server.addPlayer("Migrating");
        String stored = "\"ExamplePass7\"";
        assertThat(loginService.register(player, stored)).isTrue();
        loginService.invalidateSession(player.getUniqueId());
        drainMessages(player);

        server.dispatchCommand(player, "login " + stored);
        assertThat(loginService.isLoggedIn(player.getUniqueId())).isFalse();
        assertThat(loginService.login(player, stored).isSuccess()).isTrue();
    }

    @Test
    void changedPasswordUsesBrigadierQuotingForAllThreeParameters(ServerMock server) {
        PlayerMock player = server.addPlayer("Changing");
        player.setOp(true);
        assertThat(loginService.register(player, "OldExample7")).isTrue();
        drainMessages(player);

        server.dispatchCommand(player, "cpw \"OldExample7\" \"NewExample7\" NewExample7");
        assertThat(loginService.isLoggedIn(player.getUniqueId())).isFalse();
        assertThat(loginService.login(player, "NewExample7").isSuccess()).isTrue();
    }

    private static void drainMessages(PlayerMock player) {
        while (player.nextComponentMessage() != null) {
            continue;
        }
    }
}
