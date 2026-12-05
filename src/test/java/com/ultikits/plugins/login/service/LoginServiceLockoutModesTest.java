package com.ultikits.plugins.login.service;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.plugins.login.entity.AccountData;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(value = UltiLogin.class, config = {
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "session-enabled", value = "false"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "security.max-login-attempts", value = "3")
})
@DisplayName("Lockout targets and successful-login isolation")
class LoginServiceLockoutModesTest {
    private static final String FIXTURE_SALT = "lockout-salt";
    @Autowired private UltiLogin module;
    @Autowired private LoginService service;
    @Autowired private LoginConfig config;
    @Autowired private Messages messages;
    private ServerMock server;
    private final AtomicLong now = new AtomicLong(1_000_000L);
    private final List<PlayerMock> players = new ArrayList<>();
    private String passwordHash;

    @BeforeEach
    void setUp(ServerMock server) throws Exception {
        this.server = server;
        config.setLockoutType("BOTH");
        config.setMaxLoginAttempts(3);
        config.setLockoutDuration(10);
        service.setClock(now::get);
        byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(("password123" + FIXTURE_SALT).getBytes(StandardCharsets.UTF_8));
        passwordHash = Base64.getEncoder().encodeToString(digest);
    }

    @AfterEach
    void tearDown() {
        players.forEach(PlayerMock::disconnect);
        service.shutdown();
        service.setClock(System::currentTimeMillis);
        config.setLockoutType("BOTH");
        config.setMaxLoginAttempts(3);
        config.setLockoutDuration(900);
    }

    private PlayerMock player(String ip) {
        UUID uuid = UUID.randomUUID();
        PlayerMock player = new PlayerMock(server, "Lock" + uuid.toString().substring(0, 12), uuid);
        player.setAddress(new InetSocketAddress(ip, 25565));
        AccountData account = new AccountData();
        account.setPlayerUuid(uuid.toString());
        account.setPlayerName(player.getName());
        account.setPasswordHash(passwordHash);
        account.setSalt(FIXTURE_SALT);
        account.setRegisterIp(ip);
        account.setLastIp(ip);
        module.getDataOperator(AccountData.class).insert(account);
        server.addPlayer(player);
        players.add(player);
        assertThat(service.getPlayerIp(player)).isEqualTo(ip);
        while (player.nextComponentMessage() != null) {
            continue;
        }
        return player;
    }

    private void fail(Player player, int count) {
        for (int i = 0; i < count; i++) {
            assertThat(service.login(player, "wrong").isSuccess()).isFalse();
        }
    }

    // Retention is not observable through login replies: revisiting a pair already expires it.
    // Inspect the real maps without adding a production accessor or modifying their state.
    private Map<?, ?> protectionState(String fieldName) throws ReflectiveOperationException {
        Field field = LoginService.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        return (Map<?, ?>) field.get(service);
    }

    @Test
    @DisplayName("Positive control: a fresh account accepts its correct password")
    void freshAccountCanLogIn() throws Exception {
        assertThat(service.login(player("10.0.0.1"), "password123").isSuccess()).isTrue();
    }

    @Nested
    @DisplayName("BOTH pair isolation")
    class BothMode {
        @Test
        @DisplayName("A pair lock does not follow an account to another address")
        void bothPairLockDoesNotFollowTheAccountToAnotherAddress() throws Exception {
            PlayerMock first = player("10.0.0.1");
            fail(first, 3);
            assertThat(service.isLocked(first)).isTrue();
            assertThat(service.login(first, "password123").isSuccess()).isFalse();
            assertThat(first.disconnect()).isTrue();
            first.setAddress(new InetSocketAddress("10.0.0.2", 25565));
            assertThat(first.reconnect()).isTrue();
            assertThat(service.getPlayerIp(first)).isEqualTo("10.0.0.2");
            assertThat(service.getRemainingAttempts(first)).isEqualTo(3);
            assertThat(service.login(first, "password123").isSuccess()).isTrue();
        }

        @Test
        @DisplayName("A pair lock does not refuse another account at the same address")
        void bothPairLockDoesNotRefuseAnotherAccountAtThatAddress() throws Exception {
            Player first = player("10.0.0.1");
            Player other = player("10.0.0.1");
            fail(first, 3);
            assertThat(service.isLocked(first)).isTrue();
            assertThat(service.login(other, "password123").isSuccess()).isTrue();
        }

        @Test
        @DisplayName("Three distinct failing accounts lock the address, including a fourth correct-password account")
        void distinctAccountsLockTheWholeAddress() throws Exception {
            for (int i = 0; i < 3; i++) { fail(player("10.0.0.1"), 1); }
            PlayerMock fourth = player("10.0.0.1");
            assertThat(service.isLocked(fourth)).isTrue();
            assertThat(service.getRemainingLockoutTime(fourth)).isEqualTo(10);
            server.dispatchCommand(fourth, "login password123");
            new MessageAssertions(messages).assertMessage(fourth, messages.key("login.auth.account_locked"),
                    Arg.number("time", 10));
            assertThat(service.isLoggedIn(fourth.getUniqueId())).isFalse();
        }

        @Test
        @DisplayName("An intervening success does not erase distinct-account failures")
        void successDoesNotClearAddressMemberships() throws Exception {
            fail(player("10.0.0.1"), 1);
            fail(player("10.0.0.1"), 1);
            assertThat(service.login(player("10.0.0.1"), "password123").isSuccess()).isTrue();
            fail(player("10.0.0.1"), 1);
            assertThat(service.isLocked(player("10.0.0.1"))).isTrue();
        }

        @Test
        @DisplayName("Success clears only its pair and keeps its distinct-account membership")
        void successClearsOwnPairButKeepsAddressMembership() throws Exception {
            Player first = player("10.0.0.1");
            Player second = player("10.0.0.1");
            fail(first, 2);
            fail(second, 1);
            assertThat(service.login(first, "password123").isSuccess()).isTrue();
            assertThat(service.getRemainingAttempts(first)).isEqualTo(3);
            assertThat(service.getRemainingAttempts(second)).isEqualTo(2);
            fail(player("10.0.0.1"), 1);
            assertThat(service.isLocked(first)).isTrue();
        }
    }

    @Nested
    @DisplayName("IP success never erases the shared count")
    class IpMode {
        @Test
        @DisplayName("Another account's success cannot bypass address lockout")
        void anotherAccountsSuccessCannotClearAddressFailures() throws Exception {
            config.setLockoutType("IP");
            Player first = player("10.0.0.1");
            fail(first, 2);
            assertThat(service.login(player("10.0.0.1"), "password123").isSuccess()).isTrue();
            fail(first, 1);
            assertThat(service.isLocked(first)).isTrue();
        }
    }

    @Nested
    @DisplayName("UUID success clears only its account")
    class UuidMode {
        @Test
        @DisplayName("Success clears its own UUID count, not a neighbour's count")
        void successClearsOnlyOwnUuid() throws Exception {
            config.setLockoutType("UUID");
            Player first = player("10.0.0.1");
            Player second = player("10.0.0.1");
            fail(first, 2);
            fail(second, 1);
            assertThat(service.login(first, "password123").isSuccess()).isTrue();
            assertThat(service.getRemainingAttempts(first)).isEqualTo(3);
            assertThat(service.getRemainingAttempts(second)).isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("Clock-driven count and lock expiry")
    class Expiry {
        @Test
        @DisplayName("IP failures expire from the latest failure, including read-only access")
        void ipCountExpiresFromLatestFailure() throws Exception {
            config.setLockoutType("IP");
            Player first = player("10.0.0.1");
            fail(first, 1);
            now.addAndGet(9_000);
            fail(first, 1);
            now.addAndGet(1_000);
            assertThat(service.getRemainingAttempts(first)).isEqualTo(1);
            now.addAndGet(9_000);
            assertThat(service.getRemainingAttempts(first)).isEqualTo(3);
            fail(first, 1);
            assertThat(service.getRemainingAttempts(first)).isEqualTo(2);
        }

        @Test
        @DisplayName("Each distinct-account entry expires from its own latest failure")
        void distinctMembershipsExpireIndividually() throws Exception {
            Player first = player("10.0.0.1");
            fail(first, 1);
            now.addAndGet(5_000);
            Player second = player("10.0.0.1");
            fail(second, 1);
            now.addAndGet(4_000);
            fail(first, 1);
            now.addAndGet(6_000);
            fail(player("10.0.0.1"), 1);
            assertThat(service.isLocked(first)).isFalse();
            fail(player("10.0.0.1"), 1);
            assertThat(service.isLocked(first)).isTrue();
        }

        @ParameterizedTest
        @ValueSource(strings = {"UUID", "BOTH"})
        @DisplayName("Unlocked pair and UUID counters do not expire with time")
        void unlockedAccountCountersDoNotExpire(String mode) throws Exception {
            config.setLockoutType(mode);
            Player first = player("10.0.0.1");
            fail(first, 2);
            now.addAndGet(100_000);
            assertThat(service.getRemainingAttempts(first)).isEqualTo(1);
            fail(first, 1);
            assertThat(service.isLocked(first)).isTrue();
        }

        @ParameterizedTest
        @ValueSource(strings = {"IP", "UUID", "BOTH"})
        @DisplayName("Lock expiry resets its count even when remaining attempts is read first")
        void expiredLockResetsItsCount(String mode) throws Exception {
            config.setLockoutType(mode);
            Player first = player("10.0.0.1");
            fail(first, 3);
            now.addAndGet(10_000);
            assertThat(service.getRemainingAttempts(first)).isEqualTo(3);
            assertThat(service.isLocked(first)).isFalse();
            fail(first, 1);
            assertThat(service.getRemainingAttempts(first)).isEqualTo(2);
        }

        @ParameterizedTest
        @ValueSource(strings = {"BOTH", "IP", "UUID"})
        @DisplayName("An unrelated check reclaims a dormant pair at its recorded expiry, even after a mode change")
        void unrelatedCheckReclaimsExpiredDormantPair(String mode) throws Exception {
            Player dormant = player("10.0.0.1");
            fail(dormant, 3);
            Map<?, ?> locks = protectionState("lockedPairs");
            Map<?, ?> counts = protectionState("failedAttemptsByPair");
            assertThat(locks).hasSize(1);
            assertThat(counts).hasSize(1);

            config.setLockoutType(mode);
            Player unrelated = player("10.0.0.2");
            now.addAndGet(9_999);
            assertThat(service.isLocked(unrelated)).isFalse();
            assertThat(locks).hasSize(1);
            assertThat(counts).hasSize(1);

            now.incrementAndGet();
            assertThat(service.isLocked(unrelated)).isFalse();
            // Do not revisit dormant before these assertions: that would mask the retention bug.
            assertThat(locks).isEmpty();
            assertThat(counts).isEmpty();

            config.setLockoutType("BOTH");
            assertThat(service.getRemainingAttempts(dormant)).isEqualTo(3);
            fail(dormant, 1);
            assertThat(service.getRemainingAttempts(dormant)).isEqualTo(2);
        }

        @ParameterizedTest
        @CsvSource({"IP, lockedIps, failedAttempts", "UUID, lockedUuids, failedAttemptsByUuid"})
        @DisplayName("An unrelated check reclaims a dormant address or account lock at its recorded expiry")
        void unrelatedCheckReclaimsExpiredDormantAddressAndAccountLocks(String mode, String lockField,
                String countField) throws Exception {
            // UltiKits/UltiLogin#88: the same retention class #79 closed for pair locks.
            config.setLockoutType(mode);
            Player dormant = player("10.0.0.1");
            fail(dormant, 3);
            Map<?, ?> locks = protectionState(lockField);
            Map<?, ?> counts = protectionState(countField);
            assertThat(locks).hasSize(1);
            assertThat(counts).hasSize(1);

            Player unrelated = player("10.0.0.2");
            now.addAndGet(9_999);
            assertThat(service.isLocked(unrelated)).isFalse();
            assertThat(locks).hasSize(1);

            now.incrementAndGet();
            // A check in another mode must reclaim it too.
            config.setLockoutType("BOTH");
            assertThat(service.isLocked(unrelated)).isFalse();
            // Do not revisit dormant before these assertions: that would mask the retention bug.
            assertThat(locks).isEmpty();
            assertThat(counts).isEmpty();

            config.setLockoutType(mode);
            assertThat(service.getRemainingAttempts(dormant)).isEqualTo(3);
            fail(dormant, 1);
            assertThat(service.getRemainingAttempts(dormant)).isEqualTo(2);
        }

        @Test
        @DisplayName("Global pair expiry preserves younger locks and unlocked pair/UUID counts")
        void pairSweepPreservesActiveLocksAndUnlockedCounters() throws Exception {
            Player expired = player("10.0.0.1");
            Player unlockedPair = player("10.0.0.2");
            Player unlockedUuid = player("10.0.0.3");
            fail(expired, 3);
            fail(unlockedPair, 2);
            config.setLockoutType("UUID");
            fail(unlockedUuid, 2);
            config.setLockoutType("BOTH");
            now.addAndGet(5_000);
            Player younger = player("10.0.0.4");
            fail(younger, 3);
            assertThat(protectionState("lockedPairs")).hasSize(2);
            assertThat(protectionState("failedAttemptsByPair")).hasSize(3);

            // A reload must not replace either lock's recorded deadline with the new duration.
            config.setLockoutDuration(1);
            now.addAndGet(5_000);
            Player unrelated = player("10.0.0.5");
            assertThat(service.isLocked(unrelated)).isFalse();
            assertThat(protectionState("lockedPairs")).hasSize(1);
            assertThat(protectionState("failedAttemptsByPair")).hasSize(2);
            assertThat(service.getRemainingLockoutTime(younger)).isEqualTo(5);
            assertThat(service.getRemainingAttempts(unlockedPair)).isEqualTo(1);
            config.setLockoutType("UUID");
            assertThat(service.getRemainingAttempts(unlockedUuid)).isEqualTo(1);

            now.addAndGet(5_000);
            assertThat(service.isLocked(unrelated)).isFalse();
            assertThat(protectionState("lockedPairs")).isEmpty();
            assertThat(protectionState("failedAttemptsByPair")).hasSize(1);
            assertThat(service.getRemainingAttempts(unlockedUuid)).isEqualTo(1);
            config.setLockoutType("BOTH");
            assertThat(service.getRemainingAttempts(unlockedPair)).isEqualTo(1);
            assertThat(service.getRemainingAttempts(expired)).isEqualTo(3);
            assertThat(service.getRemainingAttempts(younger)).isEqualTo(3);
        }

        @Test
        @DisplayName("Expired address locks reset their distinct-account collection")
        void expiredAddressLockResetsDistinctAccounts() throws Exception {
            for (int i = 0; i < 3; i++) { fail(player("10.0.0.1"), 1); }
            assertThat(service.isLocked(player("10.0.0.1"))).isTrue();
            now.addAndGet(10_000);
            fail(player("10.0.0.1"), 1);
            assertThat(service.isLocked(player("10.0.0.1"))).isFalse();
        }
    }

    @Test
    @DisplayName("Panel and other completed logins use the same mode-specific success reset")
    void completedLoginClearsOnlyOwnPair() throws Exception {
        Player first = player("10.0.0.1");
        fail(first, 2);
        service.completeLogin(first);
        assertThat(service.getRemainingAttempts(first)).isEqualTo(3);
        fail(player("10.0.0.1"), 1);
        fail(player("10.0.0.1"), 1);
        assertThat(service.isLocked(first)).isTrue();
    }

    @Nested
    @DisplayName("Mode-independent invariants")
    class Invariants {
        @ParameterizedTest
        @ValueSource(strings = {"IP", "UUID", "BOTH"})
        @DisplayName("Another account's success never lifts or shortens an existing lock")
        void anotherSuccessDoesNotShortenLock(String mode) throws Exception {
            config.setLockoutType(mode);
            Player first = player("10.0.0.1");
            fail(first, 3);
            now.addAndGet(2_000);
            Player other = player("IP".equals(mode) ? "10.0.0.2" : "10.0.0.1");
            assertThat(service.login(other, "password123").isSuccess()).isTrue();
            assertThat(service.isLocked(first)).isTrue();
            assertThat(service.getRemainingLockoutTime(first)).isEqualTo(8);
            now.addAndGet(8_000);
            assertThat(service.isLocked(first)).isFalse();
        }

        @ParameterizedTest
        @ValueSource(strings = {"IP", "UUID", "BOTH"})
        @DisplayName("Unlimited attempts never count, lock, or emit a locked reply")
        void zeroMeansUnlimited(String mode) throws Exception {
            config.setLockoutType(mode);
            config.setMaxLoginAttempts(0);
            PlayerMock first = player("10.0.0.1");
            for (int attempt = 0; attempt < 25; attempt++) {
                server.dispatchCommand(first, "login wrong");
                new MessageAssertions(messages).assertMessage(first, messages.key("login.auth.wrong_password"));
                assertThat(service.isLoggedIn(first.getUniqueId())).isFalse();
            }
            assertThat(service.getRemainingAttempts(first)).isEqualTo(-1);
            assertThat(service.isLocked(first)).isFalse();
            config.setMaxLoginAttempts(3);
            assertThat(service.getRemainingAttempts(first)).isEqualTo(3);
            assertThat(service.login(first, "password123").isSuccess()).isTrue();
        }
    }
}
