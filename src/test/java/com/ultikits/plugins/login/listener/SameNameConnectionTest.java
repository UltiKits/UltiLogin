package com.ultikits.plugins.login.listener;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.UltiTools;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import io.papermc.paper.configuration.ServerConfiguration;
import io.papermc.paper.connection.PlayerConfigurationConnection;
import io.papermc.paper.connection.PlayerConnection;
import io.papermc.paper.connection.PlayerLoginConnection;
import io.papermc.paper.event.connection.PlayerConnectionValidateLoginEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.MockedStatic;

import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Handler;
import java.util.logging.LogRecord;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/** A second connection under the name of a player who is online and logged in. */
@DisplayName("a second connection under a name that is logged in")
@UltiToolsTest(value = UltiLogin.class, config = {
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "gui-mode.enabled", value = "false"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "session-enabled", value = "true")})
class SameNameConnectionTest {
    private static final String HOME = "192.0.2.10";
    private static final String ELSEWHERE = "198.51.100.7";
    private static final String REFUSAL = "This name is already logged in here on another connection. "
            + "If you just lost your connection, try again in about 30 seconds. "
            + "If it is not you, contact an administrator.";
    private static final Component OTHER_REFUSAL = Component.text("closed for maintenance");
    private static int sequence;

    @Autowired private UltiLogin module;
    @Autowired private LoginService service;
    @Autowired private LoginConfig config;
    private ServerMock server;
    private PlayerMock player;
    private boolean proxyOnlineMode;
    private RuntimeException configurationFailure;
    private final List<String> log = new ArrayList<>();
    private final Handler logHandler = new Handler() {
        @Override
        public void publish(LogRecord line) {
            log.add(String.valueOf(line.getMessage()));
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }
    };

    @BeforeEach
    void playerOnline(ServerMock server) {
        this.server = server;
        server.setOnlineMode(false);
        player = new PlayerMock(server, "SameName" + ++sequence, UUID.randomUUID());
        player.setAddress(address(HOME));
        server.addPlayer(player);
        assertThat(service.forceLogin(player) || service.register(player, "ExampleOld7")).isTrue();
        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
        UltiTools.getInstance().getLogger().addHandler(logHandler);
    }

    @AfterEach
    void restore() {
        UltiTools.getInstance().getLogger().removeHandler(logHandler);
        config.setSessionEnabled(true);
        player.disconnect();
    }

    // ==================== address and session ====================

    @ParameterizedTest(name = "session-enabled: {0}")
    @ValueSource(booleans = {true, false})
    @DisplayName("from another address it is refused with the reason, and the player online stays")
    void otherAddress(boolean sessions) {
        config.setSessionEnabled(sessions);

        assertRefused(connect(login(player.getName(), player.getUniqueId(), ELSEWHERE)));

        assertThat(player.isOnline()).isTrue();
        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
    }

    @Test
    @DisplayName("from the same address it is let in while sessions are on")
    void sameAddress() {
        assertAllowed(connect(login(player.getName(), player.getUniqueId(), HOME)));
        assertThat(log).isEmpty();
    }

    @Test
    @DisplayName("from the same address it is refused while sessions are off")
    void sameAddressWithoutSessions() {
        config.setSessionEnabled(false);
        assertRefused(connect(login(player.getName(), player.getUniqueId(), HOME)));
    }

    @Test
    @DisplayName("an address that is not known counts as another address")
    void unknownAddress() {
        assertRefused(connect(login(player.getName(), player.getUniqueId(), (InetSocketAddress) null)));
        assertRefused(connect(login(player.getName(), player.getUniqueId(),
                InetSocketAddress.createUnresolved("unresolved.example.test", 1))));
        player.setAddress(null);
        assertRefused(connect(login(player.getName(), player.getUniqueId(), HOME)));
        assertRefused(connect(login(player.getName(), player.getUniqueId(), (InetSocketAddress) null)));
    }

    // ==================== who is online ====================

    @Test
    @DisplayName("while the player online has not logged in, the connection is let in")
    void notLoggedIn() {
        service.invalidateSession(player.getUniqueId());
        assertThat(service.isLoggedIn(player.getUniqueId())).isFalse();
        assertAllowed(connect(login(player.getName(), player.getUniqueId(), ELSEWHERE)));
    }

    @Test
    @DisplayName("once the player has left, the name is free again")
    void nobodyOnline() {
        player.disconnect();
        assertAllowed(connect(login(player.getName(), player.getUniqueId(), ELSEWHERE)));
    }

    @Test
    @DisplayName("a connection under another name is let in")
    void otherName() {
        proxyOnlineMode = true;
        assertAllowed(connect(login("SomeoneElse", UUID.randomUUID(), ELSEWHERE)));
    }

    @Test
    @DisplayName("behind a proxy in online mode the name counts whatever its UUID and letter case")
    void sameNameBehindAProxy() {
        String upperCase = player.getName().toUpperCase(Locale.ROOT);
        assertThat(upperCase).isNotEqualTo(player.getName());
        assertAllowed(connect(login(upperCase, UUID.randomUUID(), ELSEWHERE)));

        proxyOnlineMode = true;

        assertRefused(connect(login(upperCase, UUID.randomUUID(), ELSEWHERE)));
        assertAllowed(connect(login(upperCase, UUID.randomUUID(), HOME)));
    }

    // ==================== when the module stays out ====================

    @Test
    @DisplayName("a server in online mode decides on its own")
    void onlineMode() {
        proxyOnlineMode = true;
        server.setOnlineMode(true);
        assertAllowed(connect(login(player.getName(), player.getUniqueId(), ELSEWHERE)));
    }

    @Test
    @DisplayName("a connection that was refused already keeps its message")
    void refusedAlready() {
        PlayerConnectionValidateLoginEvent event = new PlayerConnectionValidateLoginEvent(
                login(player.getName(), player.getUniqueId(), ELSEWHERE), OTHER_REFUSAL);
        call(event);
        assertThat(event.isAllowed()).isFalse();
        assertThat(event.getKickMessage()).isEqualTo(OTHER_REFUSAL);
        assertThat(log).isEmpty();
    }

    @Test
    @DisplayName("a connection past its login is not looked at again")
    void laterStage() {
        PlayerProfile profile = profile(player.getName(), player.getUniqueId());
        PlayerConfigurationConnection connection = mock(PlayerConfigurationConnection.class);
        when(connection.getProfile()).thenReturn(profile);
        when(connection.getClientAddress()).thenReturn(address(ELSEWHERE));
        assertAllowed(connect(connection));
    }

    @Test
    @DisplayName("a check that fails leaves the connection to the server and is logged once")
    void failedCheck() {
        configurationFailure = new IllegalStateException("not ready");
        SameNameConnectionListener listener = new SameNameConnectionListener(module, service);
        for (int attempt = 0; attempt < 2; attempt++) {
            PlayerConnectionValidateLoginEvent event = new PlayerConnectionValidateLoginEvent(
                    login(player.getName(), player.getUniqueId(), ELSEWHERE), null);
            onServer(() -> listener.onConnectionValidated(event));
            assertAllowed(event);
        }
        assertThat(log).singleElement().asString().contains("Could not check");
    }

    // ==================== console ====================

    @Test
    @DisplayName("the console gets one line per name and minute, with the name and the refused address")
    void console() {
        AtomicLong now = new AtomicLong(1_000_000);
        SameNameConnectionListener listener = new SameNameConnectionListener(module, service);
        listener.setClock(now::get);
        String expected = "[UltiLogin] Refused a connection from " + ELSEWHERE + ": " + player.getName()
                + " is already online and logged in.";

        refuse(listener);
        refuse(listener);
        assertThat(log).containsExactly(expected);
        now.addAndGet(59_999);
        refuse(listener);
        assertThat(log).containsExactly(expected);
        now.addAndGet(1);
        refuse(listener);
        assertThat(log).containsExactly(expected, expected);
        assertThat(String.join("", log)).doesNotContain(HOME);
    }

    // ==================== fixture helpers ====================

    private void refuse(SameNameConnectionListener listener) {
        PlayerConnectionValidateLoginEvent event = new PlayerConnectionValidateLoginEvent(
                login(player.getName(), player.getUniqueId(), ELSEWHERE), null);
        onServer(() -> listener.onConnectionValidated(event));
        assertRefused(event);
    }

    private PlayerConnectionValidateLoginEvent connect(PlayerConnection connection) {
        PlayerConnectionValidateLoginEvent event = new PlayerConnectionValidateLoginEvent(connection, null);
        call(event);
        return event;
    }

    private void call(PlayerConnectionValidateLoginEvent event) {
        onServer(() -> server.getPluginManager().callEvent(event));
    }

    /** Run with the server's proxy setting, which MockBukkit does not implement. */
    private void onServer(Runnable action) {
        ServerConfiguration settings = mock(ServerConfiguration.class);
        when(settings.isProxyOnlineMode()).thenReturn(proxyOnlineMode || server.getOnlineMode());
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class, CALLS_REAL_METHODS)) {
            var proxySetting = bukkit.when(Bukkit::getServerConfig);
            if (configurationFailure == null) {
                proxySetting.thenReturn(settings);
            } else {
                proxySetting.thenThrow(configurationFailure);
            }
            action.run();
        }
    }

    private PlayerLoginConnection login(String name, UUID uuid, String from) {
        return login(name, uuid, address(from));
    }

    private PlayerLoginConnection login(String name, UUID uuid, InetSocketAddress from) {
        PlayerProfile profile = profile(name, uuid);
        PlayerLoginConnection connection = mock(PlayerLoginConnection.class);
        when(connection.getAuthenticatedProfile()).thenReturn(profile);
        when(connection.getClientAddress()).thenReturn(from);
        return connection;
    }

    private static PlayerProfile profile(String name, UUID uuid) {
        PlayerProfile profile = mock(PlayerProfile.class);
        when(profile.getName()).thenReturn(name);
        when(profile.getId()).thenReturn(uuid);
        return profile;
    }

    private static InetSocketAddress address(String host) {
        return new InetSocketAddress(host, 40_000 + ++sequence % 1000);
    }

    private static void assertAllowed(PlayerConnectionValidateLoginEvent event) {
        assertThat(event.isAllowed()).isTrue();
        assertThat(event.getKickMessage()).isNull();
    }

    private static void assertRefused(PlayerConnectionValidateLoginEvent event) {
        assertThat(event.isAllowed()).isFalse();
        assertThat(PlainTextComponentSerializer.plainText().serialize(event.getKickMessage())).isEqualTo(REFUSAL);
    }
}
