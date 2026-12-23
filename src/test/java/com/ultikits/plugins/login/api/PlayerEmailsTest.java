package com.ultikits.plugins.login.api;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.entity.AccountData;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The published lookup, found the way another module finds it: through Bukkit's services manager. */
@UltiToolsTest(UltiLogin.class)
class PlayerEmailsTest {
    private static final String PASSWORD = "ExampleFixture7";
    private static int sequence;
    @Autowired private UltiLogin module;
    @Autowired private LoginService loginService;
    private PlayerEmails emails;

    @BeforeEach
    void lookUp(ServerMock server) {
        module.getDataOperator(AccountData.class).getAll()
                .forEach(account -> module.getDataOperator(AccountData.class).delById(account.getId()));
        emails = server.getServicesManager().load(PlayerEmails.class);
        assertThat(emails).as("the service UltiLogin publishes when it is enabled").isNotNull();
    }

    @Test
    void theFrameworkPluginOwnsTheOnlyRegistration(ServerMock server) {
        assertThat(server.getServicesManager().getRegistrations(PlayerEmails.class)).singleElement()
                .satisfies(registration -> assertThat(registration.getPlugin().getName()).isEqualTo("UltiTools"));
    }

    @Test
    void onlyVerifiedAddressesAreReturned(ServerMock server) throws Exception {
        UUID verified = account(server, "verified@example.test", true);
        UUID unverified = account(server, "unverified@example.test", false);
        UUID unbound = account(server, null, false);
        UUID blank = account(server, "", true);

        assertThat(emails.emailOf(verified)).contains("verified@example.test");
        for (UUID other : new UUID[]{unverified, unbound, blank, UUID.randomUUID()}) {
            assertThat(emails.emailOf(other)).isEmpty();
        }
        assertThat(emails.registeredEmails()).isEqualTo(Map.of(verified, "verified@example.test"));
    }

    @Test
    void playersMayShareAnAddressAndTheSnapshotDoesNotChange(ServerMock server) throws Exception {
        UUID first = account(server, "shared@example.test", true);
        UUID second = account(server, "shared@example.test", true);
        Map<UUID, String> snapshot = emails.registeredEmails();
        assertThat(snapshot).containsOnlyKeys(first, second);

        assertThat(loginService.unregister(first)).isTrue();
        assertThat(snapshot).hasSize(2);
        assertThatThrownBy(snapshot::clear).isInstanceOf(UnsupportedOperationException.class);
        assertThat(emails.registeredEmails()).containsOnlyKeys(second);
        assertThat(emails.emailOf(first)).isEmpty();
    }

    @Test
    void bothMethodsUseTheSameRowWhenAPlayerHasTwo(ServerMock server) throws Exception {
        UUID player = account(server, "first@example.test", true);
        AccountData duplicate = new AccountData();
        duplicate.setPlayerUuid(player.toString());
        duplicate.setPlayerName("Duplicate");
        duplicate.setPasswordHash("hash");
        duplicate.setSalt("salt");
        module.getDataOperator(AccountData.class).insert(duplicate);
        assertThat(module.getDataOperator(AccountData.class).getAll()).hasSize(2);

        Map<UUID, String> all = emails.registeredEmails();
        assertThat(Optional.ofNullable(all.get(player))).isEqualTo(emails.emailOf(player));
    }

    /** A change here breaks modules compiled against a released UltiLogin: see the promise in {@link PlayerEmails}. */
    @Test
    void publishedSignaturesAreFixed() {
        assertThat(Arrays.stream(PlayerEmails.class.getMethods()).filter(method -> !method.isDefault())
                .map(Method::toGenericString)).containsExactlyInAnyOrder(
                "public abstract java.util.Optional<java.lang.String> "
                        + "com.ultikits.plugins.login.api.PlayerEmails.emailOf(java.util.UUID)",
                "public abstract java.util.Map<java.util.UUID, java.lang.String> "
                        + "com.ultikits.plugins.login.api.PlayerEmails.registeredEmails()");
    }

    private UUID account(ServerMock server, String email, boolean verified) throws Exception {
        var player = server.addPlayer("MailFixture" + ++sequence);
        assertThat(loginService.register(player, PASSWORD)).isTrue();
        AccountData account = loginService.getAccount(player.getUniqueId());
        account.setEmail(email);
        account.setEmailVerified(verified);
        module.getDataOperator(AccountData.class).update(account);
        return player.getUniqueId();
    }
}
