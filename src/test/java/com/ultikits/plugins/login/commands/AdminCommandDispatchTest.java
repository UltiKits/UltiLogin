package com.ultikits.plugins.login.commands;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.plugins.login.entity.AccountData;
import com.ultikits.plugins.login.service.EmailVerificationService;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

@UltiToolsTest(value = UltiLogin.class, config = @ConfigOverride(module = UltiLogin.class,
        entity = LoginConfig.class, key = "gui-mode.enabled", value = "false"))
class AdminCommandDispatchTest {
    private static final String OLD_PASSWORD = "SyntheticOld7";
    @Autowired private LoginService service;
    @Autowired private EmailVerificationService emailVerification;
    @Autowired private UltiLogin module;
    @Autowired private Messages messages;

    @Test
    void forceLoginRejectsOfflineNameWithOnlinePrefixMatch(ServerMock server) {
        PlayerMock admin = registerAdmin(server, "LoginAdmin");
        PlayerMock other = waitingPlayer(server, "Steve_2");

        expect(server, admin, "logadmin forcelogin Steve", "login.admin.player_not_found",
                Arg.string("player", "Steve"));
        assertThat(service.isLoggedIn(other.getUniqueId())).isFalse();
    }

    @Test
    void forceLoginRequiresFullNameAmongSimilarPlayers(ServerMock server) {
        PlayerMock admin = registerAdmin(server, "LoginAdmin");
        PlayerMock other = waitingPlayer(server, "Steve_2");
        PlayerMock target = waitingPlayer(server, "Steve");

        expect(server, admin, "logadmin forcelogin Ste", "login.admin.player_not_found",
                Arg.string("player", "Ste"));
        assertThat(service.isLoggedIn(target.getUniqueId())).isFalse();
        assertThat(service.isLoggedIn(other.getUniqueId())).isFalse();

        expect(server, admin, "logadmin forcelogin steve", "login.admin.force_login",
                Arg.string("player", "Steve"));
        assertThat(service.isLoggedIn(target.getUniqueId())).isTrue();
        assertThat(service.isLoggedIn(other.getUniqueId())).isFalse();
    }

    private PlayerMock waitingPlayer(ServerMock server, String name) {
        PlayerMock player = server.addPlayer(name);
        assertThat(service.register(player, OLD_PASSWORD)).isTrue();
        service.invalidateSession(player.getUniqueId());
        return player;
    }

    @Test
    void administratorCanRecoverAnAccountWithALiteralQuoteInTheOldPassword(ServerMock server) {
        PlayerMock account = server.addPlayer("QuotedAccount");
        PlayerMock admin = registerAdmin(server, "ResetAdmin");
        assertThat(service.register(account, "\"" + OLD_PASSWORD + "\"")).isTrue();

        server.dispatchCommand(admin, "loginadmin reset " + account.getName());
        Component reply = admin.nextComponentMessage();
        assertThat(reply).isNotNull();
        var match = Pattern.compile("[A-Za-z2-9]{8}$")
                .matcher(PlainTextComponentSerializer.plainText().serialize(reply));
        assertThat(match.find()).isTrue();
        String generated = match.group();
        assertThat(reply).isEqualTo(messages.render(messages.key("login.admin.password_reset"), admin,
                Arg.string("player", account.getName()), Arg.string("password", generated)));
        assertThat(service.isLoggedIn(account.getUniqueId())).isFalse();
        server.dispatchCommand(account, "login " + generated);
        assertThat(service.isLoggedIn(account.getUniqueId())).isTrue();
    }

    @Test
    void resetValidationAndForcedLoginAndRemovalPreserveSessionBoundaries(ServerMock server) {
        PlayerMock account = server.addPlayer("ManagedAccount");
        PlayerMock admin = registerAdmin(server, "ManagingAdmin");
        String name = account.getName();
        Arg player = Arg.string("player", name);
        expect(server, admin, "logadmin reset " + name, "login.admin.account_not_found", player);
        expect(server, admin, "logadmin reset " + name + " Replacement7", "login.admin.account_not_found", player);
        expect(server, admin, "logadmin unregister " + name, "login.admin.account_not_found", player);
        expect(server, admin, "logadmin info " + name, "login.admin.account_not_found", player);
        expect(server, admin, "logadmin forcelogin OfflineFixture", "login.admin.player_not_found",
                Arg.string("player", "OfflineFixture"));
        expect(server, admin, "logadmin forcelogin " + name, "login.admin.account_not_found", player);
        assertThat(service.register(account, OLD_PASSWORD)).isTrue();
        expect(server, admin, "logadmin forcelogin " + name, "login.admin.player_already_logged", player);
        String previousHash = service.getAccount(account.getUniqueId()).getPasswordHash();
        expect(server, admin, "logadmin reset " + name + " bad", "login.auth.password_too_short", Arg.number("min", 6));
        assertThat(service.getAccount(account.getUniqueId()).getPasswordHash()).isEqualTo(previousHash);
        expect(server, admin, "logadmin reset " + name + " Replacement7", "login.admin.password_reset",
                player, Arg.string("password", "Replacement7"));
        assertThat(service.isLoggedIn(account.getUniqueId())).isFalse();
        drain(account);
        expect(server, admin, "logadmin forcelogin " + name, "login.admin.force_login", player);
        new MessageAssertions(messages).assertMessage(account, messages.key("login.admin.force_login_notify"));
        assertThat(service.isLoggedIn(account.getUniqueId())).isTrue();
        expect(server, admin, "logadmin unregister " + name, "login.admin.unregister", player);
        assertThat(service.isRegistered(account.getUniqueId())).isFalse();
        assertThat(service.isLoggedIn(account.getUniqueId())).isFalse();
    }

    @Test
    void helpAndAccountInformationPreserveFieldsAndOrdering(ServerMock server) throws Exception {
        PlayerMock account = server.addPlayer("ReportedAccount");
        PlayerMock admin = registerAdmin(server, "ReportingAdmin");
        assertThat(service.register(account, OLD_PASSWORD)).isTrue();
        server.dispatchCommand(admin, "logadmin help");
        var assertions = new MessageAssertions(messages);
        for (String key : List.of("header", "reset", "forcelogin", "unregister", "unbindemail", "info")) {
            assertions.assertMessage(admin, messages.key("login.help.admin_" + key));
        }
        assertThat(admin.nextComponentMessage()).isNull();

        server.dispatchCommand(admin, "logadmin info " + account.getName());
        assertions.assertMessage(admin, messages.key("login.info.header"));
        var data = service.getAccount(account.getUniqueId());
        assertField(admin, "player_name", data.getPlayerName());
        assertField(admin, "uuid", data.getPlayerUuid());
        assertField(admin, "register_ip", data.getRegisterIp());
        assertField(admin, "last_ip", data.getLastIp());
        assertField(admin, "login_count", String.valueOf(data.getLoginCount()));
        for (String[] pair : List.of(new String[]{"email", "email_not_bound"},
                new String[]{"email_verified", "not_verified"})) {
            Component value = messages.render(messages.key("login.info." + pair[1]), admin);
            assertions.assertMessage(admin, messages.key("login.info." + pair[0]), Arg.component("value", value));
        }
        var date = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        assertField(admin, "register_time", date.format(new java.util.Date(data.getRegisterTime())));
        assertField(admin, "last_login", date.format(new java.util.Date(data.getLastLogin())));
        assertThat(admin.nextComponentMessage()).isNull();

        data.setEmail("reported@example.test");
        data.setEmailVerified(true);
        module.getDataOperator(AccountData.class).update(data);
        server.dispatchCommand(admin, "logadmin info " + account.getName());
        List<Component> fields = new java.util.ArrayList<>();
        for (Component field; (field = admin.nextComponentMessage()) != null;) {
            fields.add(field);
        }
        assertThat(fields).hasSize(10);
        assertThat(fields.get(6)).isEqualTo(messages.render(messages.key("login.info.email"), admin,
                Arg.component("value", Component.text("reported@example.test"))));
        assertThat(fields.get(7)).isEqualTo(messages.render(messages.key("login.info.email_verified"), admin,
                Arg.component("value", messages.render(messages.key("login.info.verified"), admin))));
    }

    @Test
    void failedPasswordWritesDoNotClaimSuccessOrRevokeAnExistingSession(ServerMock server) throws Exception {
        PlayerMock account = server.addPlayer("AdminResetWriteFail");
        PlayerMock admin = registerAdmin(server, "ResetFailureAdmin");
        assertThat(service.register(account, OLD_PASSWORD)).isTrue();
        String hash = service.getAccount(account.getUniqueId()).getPasswordHash();

        for (String suffix : List.of("", " Replacement7")) {
            try (AccountWriteFault lostWrite = new AccountWriteFault(service)) {
                expect(server, admin, "logadmin reset " + account.getName() + suffix, "login.admin.reset_failed");
                lostWrite.assertWriteAttempted();
                assertThat(admin.nextComponentMessage()).isNull();
                assertThat(service.isLoggedIn(account.getUniqueId())).isTrue();
                assertThat(service.getAccount(account.getUniqueId()).getPasswordHash()).isEqualTo(hash);
            }
        }
    }

    @Test
    void reportsIfTheServiceRefusesForceLoginOrUnregisterAfterLookup(ServerMock server) {
        PlayerMock account = server.addPlayer("AdminLookupRace");
        PlayerMock admin = registerAdmin(server, "RaceFixtureAdmin");
        assertThat(service.register(account, OLD_PASSWORD)).isTrue();
        service.invalidateSession(account.getUniqueId());
        drain(account);

        LoginService raced = spy(service);
        doReturn(false).when(raced).forceLogin(account);
        doReturn(false).when(raced).unregister(account.getUniqueId());
        var command = new LoginAdminCommand(raced, emailVerification);
        var assertions = new MessageAssertions(messages);
        command.forceLogin(admin, account.getName());
        assertions.assertMessage(admin, messages.key("login.admin.force_login_failed"));
        verify(raced).forceLogin(account);
        assertThat(account.nextComponentMessage()).isNull();
        assertThat(service.isLoggedIn(account.getUniqueId())).isFalse();

        command.unregister(admin, account.getName());
        assertions.assertMessage(admin, messages.key("login.admin.unregister_failed"));
        verify(raced).unregister(account.getUniqueId());
        assertThat(service.isRegistered(account.getUniqueId())).isTrue();
    }

    private void assertField(PlayerMock admin, String field, String value) {
        new MessageAssertions(messages).assertMessage(admin, messages.key("login.info." + field),
                Arg.string("value", value));
    }

    private PlayerMock registerAdmin(ServerMock server, String name) {
        PlayerMock admin = server.addPlayer(name);
        admin.setOp(true);
        assertThat(service.register(admin, OLD_PASSWORD)).isTrue();
        drain(admin);
        return admin;
    }

    private void expect(ServerMock server, PlayerMock admin, String command, String key, Arg... args) {
        drain(admin);
        server.dispatchCommand(admin, command);
        new MessageAssertions(messages).assertMessage(admin, messages.key(key), args);
    }

    private static void drain(PlayerMock player) {
        while (player.nextComponentMessage() != null) {
            continue;
        }
    }
}
