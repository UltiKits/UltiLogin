package com.ultikits.plugins.login.service;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.ultitools.UltiTools;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.time.TestTime;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent.Cause;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

/** An administrator in creative mode is in survival mode until they have logged in. */
@DisplayName("an administrator's creative mode waits for the login")
@UltiToolsTest(value = UltiLogin.class, config = {
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "gui-mode.enabled", value = "false"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "session-enabled", value = "false")})
class CreativeModeBeforeLoginTest {
    private static final String PASSWORD = "ExampleOld7";
    private static final String ADMINISTRATOR_PERMISSION = "minecraft.commandblock";
    private static int sequence;

    @Autowired private LoginService service;
    @Autowired private LoginConfig config;
    private ServerMock server;
    private Plugin owner;
    private PaperPlayer player;
    private final Listener otherPlugin = new Listener() { };
    private final List<String> warnings = new ArrayList<>();
    private final Handler logHandler = new Handler() {
        @Override
        public void publish(LogRecord line) {
            if (line.getLevel().intValue() >= Level.WARNING.intValue()) {
                warnings.add(String.valueOf(line.getMessage()));
            }
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }
    };

    @BeforeEach
    void prepare(ServerMock server) {
        this.server = server;
        owner = server.getPluginManager().getPlugin("UltiTools");
        UltiTools.getInstance().getLogger().addHandler(logHandler);
    }

    @AfterEach
    void restore() {
        HandlerList.unregisterAll(otherPlugin);
        UltiTools.getInstance().getLogger().removeHandler(logHandler);
        config.setSessionEnabled(false);
        // MockBukkit cannot read an operator list with players of an earlier test.
        if (player.isOp()) {
            player.setOp(false);
        }
    }

    // ==================== join and login ====================

    @Test
    @DisplayName("an operator joins in survival mode and is back in creative mode after /login")
    void operator() {
        PaperPlayer player = registered(GameMode.CREATIVE, true);
        join(player);
        assertThat(player.getGameMode()).isEqualTo(GameMode.SURVIVAL);

        assertThat(service.login(player, PASSWORD).isSuccess()).isTrue();

        assertThat(player.getGameMode()).isEqualTo(GameMode.CREATIVE);
        assertThat(player.getPersistentDataContainer().isEmpty()).as("nothing is left behind").isTrue();
    }

    @Test
    @DisplayName("a player with the administrator permission is treated like an operator")
    void administratorPermission() {
        PaperPlayer player = registered(GameMode.CREATIVE, false);
        player.addAttachment(owner, ADMINISTRATOR_PERMISSION, true);
        join(player);
        assertThat(player.getGameMode()).isEqualTo(GameMode.SURVIVAL);
        assertThat(service.login(player, PASSWORD).isSuccess()).isTrue();
        assertThat(player.getGameMode()).isEqualTo(GameMode.CREATIVE);
    }

    @Test
    @DisplayName("a new operator gets creative mode back after /register")
    void register() {
        PaperPlayer player = known(true);
        player.disconnect();
        player.load(GameMode.CREATIVE);
        join(player);
        assertThat(player.getGameMode()).isEqualTo(GameMode.SURVIVAL);
        assertThat(service.register(player, PASSWORD)).isTrue();
        assertThat(player.getGameMode()).isEqualTo(GameMode.CREATIVE);
    }

    @Test
    @DisplayName("a creative player who is not an administrator stays in creative mode the whole time")
    void ordinaryPlayer() {
        PaperPlayer player = registered(GameMode.CREATIVE, false);
        player.setFlying(true);
        List<GameMode> changes = recordChanges();
        join(player);
        assertThat(player.getGameMode()).isEqualTo(GameMode.CREATIVE);
        assertThat(service.login(player, PASSWORD).isSuccess()).isTrue();
        assertThat(player.getGameMode()).isEqualTo(GameMode.CREATIVE);
        assertThat(player.isFlying()).isTrue();
        assertThat(changes).isEmpty();
        assertThat(player.getPersistentDataContainer().isEmpty()).isTrue();
    }

    @Test
    @DisplayName("the server can change an ordinary player to creative mode before the login")
    void ordinaryPlayerChangedToCreative() {
        PaperPlayer player = registered(GameMode.SURVIVAL, false);
        join(player);
        player.setGameMode(GameMode.CREATIVE);
        assertThat(player.getGameMode()).isEqualTo(GameMode.CREATIVE);
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(value = GameMode.class, names = {"SURVIVAL", "ADVENTURE", "SPECTATOR"})
    @DisplayName("an operator in another game mode keeps it")
    void otherModes(GameMode mode) {
        PaperPlayer player = registered(mode, true);
        List<GameMode> changes = recordChanges();
        join(player);
        assertThat(service.login(player, PASSWORD).isSuccess()).isTrue();
        assertThat(player.getGameMode()).isEqualTo(mode);
        assertThat(changes).isEmpty();
    }

    @Test
    @DisplayName("a remembered session keeps creative mode without any change")
    void session() {
        config.setSessionEnabled(true);
        PaperPlayer player = registered(GameMode.CREATIVE, true);
        join(player);
        assertThat(service.login(player, PASSWORD).isSuccess()).isTrue();
        player.disconnect();
        List<GameMode> changes = recordChanges();

        join(player);

        assertThat(service.isLoggedIn(player.getUniqueId())).as("control: the session logs in").isTrue();
        assertThat(player.getGameMode()).isEqualTo(GameMode.CREATIVE);
        assertThat(changes).isEmpty();
    }

    @Test
    @DisplayName("leaving without logging in keeps survival mode in the player data and creative mode for the next login")
    void quitWithoutLogin() {
        PaperPlayer player = registered(GameMode.CREATIVE, true);
        join(player);
        leaveAndLoad(player);
        assertThat(player.getGameMode()).as("saved game mode").isEqualTo(GameMode.SURVIVAL);
        rejoin(player, false, GameMode.SURVIVAL);
        assertThat(player.getGameMode()).isEqualTo(GameMode.SURVIVAL);
        assertThat(service.login(player, PASSWORD).isSuccess()).isTrue();
        assertThat(player.getGameMode()).isEqualTo(GameMode.CREATIVE);
        assertThat(player.getPersistentDataContainer().isEmpty()).isTrue();
    }

    @Test
    @DisplayName("/logadmin forcelogin brings creative mode back")
    void forceLogin() {
        PaperPlayer player = registered(GameMode.CREATIVE, true);
        join(player);
        server.dispatchCommand(server.getConsoleSender(), "logadmin forcelogin " + player.getName());
        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
        assertThat(player.getGameMode()).isEqualTo(GameMode.CREATIVE);
    }

    @Test
    @DisplayName("a password change leaves survival mode until the new login")
    void changedPassword() {
        PaperPlayer player = registered(GameMode.CREATIVE, true);
        join(player);
        assertThat(service.login(player, PASSWORD).isSuccess()).isTrue();
        player.setFlying(true);

        assertThat(service.changePassword(player.getUniqueId(), PASSWORD, "ExampleNew7")).isTrue();

        assertThat(player.getGameMode()).isEqualTo(GameMode.SURVIVAL);
        assertThat(player.isFlying()).isTrue();
        assertThat(service.login(player, "ExampleNew7").isSuccess()).isTrue();
        assertThat(player.getGameMode()).isEqualTo(GameMode.CREATIVE);
        assertThat(player.isFlying()).isTrue();
    }

    // ==================== flying ====================

    @Test
    @DisplayName("a flying operator keeps hovering, also after joining again, and flies after the login")
    void flying() {
        PaperPlayer player = registered(GameMode.CREATIVE, true);
        player.setFlying(true);
        join(player);
        assertThat(player.getGameMode()).isEqualTo(GameMode.SURVIVAL);
        assertThat(player.isFlying()).as("hovering while waiting").isTrue();

        leaveAndLoad(player);
        assertThat(player.isFlying()).as("control: loading a survival player ends flight").isFalse();
        rejoin(player, false, GameMode.SURVIVAL);
        assertThat(player.isFlying()).as("hovering after joining again").isTrue();

        // Landing, for example at the login spawn, ends the hovering but not what the login restores.
        player.setFlying(false);
        assertThat(service.login(player, PASSWORD).isSuccess()).isTrue();
        assertThat(player.getGameMode()).isEqualTo(GameMode.CREATIVE);
        assertThat(player.isFlying()).isTrue();
    }

    @Test
    @DisplayName("an operator who was not flying cannot fly while waiting and does not fly afterwards")
    void notFlying() {
        PaperPlayer player = registered(GameMode.CREATIVE, true);
        join(player);
        assertThat(player.getAllowFlight()).isFalse();
        assertThat(service.login(player, PASSWORD).isSuccess()).isTrue();
        assertThat(player.getAllowFlight()).isTrue();
        assertThat(player.isFlying()).isFalse();
    }

    // ==================== changes made meanwhile ====================

    @Test
    @DisplayName("a change to creative mode waits for the login and keeps the hovering")
    void changedToCreativeWhileWaiting() {
        PaperPlayer player = registered(GameMode.CREATIVE, true);
        player.setFlying(true);
        join(player);
        player.setGameMode(GameMode.CREATIVE);
        assertThat(player.getGameMode()).isEqualTo(GameMode.SURVIVAL);
        assertThat(service.login(player, PASSWORD).isSuccess()).isTrue();
        assertThat(player.getGameMode()).isEqualTo(GameMode.CREATIVE);
        assertThat(player.isFlying()).isTrue();
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(value = GameMode.class, names = {"ADVENTURE", "SPECTATOR"})
    @DisplayName("a change to another game mode takes effect and stays after the login")
    void changedToAnotherModeWhileWaiting(GameMode mode) {
        PaperPlayer player = registered(GameMode.CREATIVE, true);
        join(player);
        player.setGameMode(mode);
        assertThat(player.getGameMode()).isEqualTo(mode);
        assertThat(service.login(player, PASSWORD).isSuccess()).isTrue();
        assertThat(player.getGameMode()).isEqualTo(mode);
        assertThat(player.getPersistentDataContainer().isEmpty()).isTrue();
    }

    @Test
    @DisplayName("an operator in survival mode who is changed to creative mode gets it after the login")
    void survivalChangedToCreative() {
        PaperPlayer player = registered(GameMode.SURVIVAL, true);
        join(player);
        player.setGameMode(GameMode.CREATIVE);
        assertThat(player.getGameMode()).isEqualTo(GameMode.SURVIVAL);
        assertThat(service.login(player, PASSWORD).isSuccess()).isTrue();
        assertThat(player.getGameMode()).isEqualTo(GameMode.CREATIVE);
        assertThat(player.isFlying()).isFalse();
    }

    @Test
    @DisplayName("a change that another plugin refuses is not remembered")
    void refusedChangeIsNotRemembered() {
        PaperPlayer player = registered(GameMode.SURVIVAL, true);
        join(player);
        onChange(event -> event.setCancelled(true));
        player.setGameMode(GameMode.CREATIVE);
        HandlerList.unregisterAll(otherPlugin);
        assertThat(service.login(player, PASSWORD).isSuccess()).isTrue();
        assertThat(player.getGameMode()).isEqualTo(GameMode.SURVIVAL);
    }

    @Test
    @DisplayName("after the login the operator's game mode changes as usual")
    void changesAfterLogin() {
        PaperPlayer player = registered(GameMode.CREATIVE, true);
        join(player);
        assertThat(service.login(player, PASSWORD).isSuccess()).isTrue();
        player.setGameMode(GameMode.SURVIVAL);
        assertThat(player.getGameMode()).isEqualTo(GameMode.SURVIVAL);
        player.setGameMode(GameMode.CREATIVE);
        assertThat(player.getGameMode()).isEqualTo(GameMode.CREATIVE);
    }

    // ==================== made an administrator meanwhile ====================

    @ParameterizedTest(name = "waiting for a web sign-in: {0}")
    @ValueSource(booleans = {false, true})
    @DisplayName("a creative player who becomes an administrator while waiting is in survival mode within a second")
    void becomesAdministrator(boolean webSignIn) {
        PaperPlayer player = registered(GameMode.CREATIVE, false);
        player.setFlying(true);
        join(player);
        if (webSignIn) {
            // The login countdown is held while a web sign-in is open.
            assertThat(service.requestPanelLink(player)).isNotNull();
        }
        player.setOp(true);
        assertThat(player.getGameMode()).as("control").isEqualTo(GameMode.CREATIVE);

        new TestTime(server).advanceTicks(20);

        assertThat(player.getGameMode()).isEqualTo(GameMode.SURVIVAL);
        assertThat(player.isFlying()).isTrue();
        assertThat(service.login(player, PASSWORD).isSuccess()).isTrue();
        assertThat(player.getGameMode()).isEqualTo(GameMode.CREATIVE);
        new TestTime(server).advanceTicks(40);
        assertThat(player.getGameMode()).as("after the login").isEqualTo(GameMode.CREATIVE);
    }

    // ==================== the server's forced game mode ====================

    @ParameterizedTest(name = "{0}")
    @EnumSource(value = GameMode.class, names = {"CREATIVE", "ADVENTURE"})
    @DisplayName("the forced game mode set while a player's data is loaded is neither refused nor remembered")
    void changeWhileLoading(GameMode forced) {
        PaperPlayer player = registered(GameMode.CREATIVE, true);
        join(player);
        leaveAndLoad(player);
        // Paper calls this event before the player has joined.
        var event = new PlayerGameModeChangeEvent(player, forced, Cause.DEFAULT_GAMEMODE, null);
        server.getPluginManager().callEvent(event);
        assertThat(event.isCancelled()).isFalse();
        assertThat(player.getPersistentDataContainer().isEmpty()).as("still remembered").isFalse();
    }

    @Test
    @DisplayName("a forced creative mode still waits for the login")
    void forcedCreative() {
        PaperPlayer player = registered(GameMode.CREATIVE, true);
        join(player);
        leaveAndLoad(player);
        player.load(GameMode.CREATIVE);
        rejoin(player, true, GameMode.CREATIVE);
        assertThat(player.getGameMode()).isEqualTo(GameMode.SURVIVAL);
        assertThat(service.login(player, PASSWORD).isSuccess()).isTrue();
        assertThat(player.getGameMode()).isEqualTo(GameMode.CREATIVE);
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(value = GameMode.class, names = {"SURVIVAL", "ADVENTURE"})
    @DisplayName("another forced game mode stays after the login")
    void forcedOtherMode(GameMode forced) {
        PaperPlayer player = registered(GameMode.CREATIVE, true);
        join(player);
        leaveAndLoad(player);
        player.load(forced);
        rejoin(player, true, forced);
        assertThat(service.login(player, PASSWORD).isSuccess()).isTrue();
        assertThat(player.getGameMode()).isEqualTo(forced);
        assertThat(player.getPersistentDataContainer().isEmpty()).isTrue();
    }

    // ==================== another plugin refuses survival mode ====================

    @Test
    @DisplayName("when another plugin refuses survival mode, the console says so once and the player stays online")
    void refusedSurvival() {
        PaperPlayer player = registered(GameMode.CREATIVE, true);
        onChange(event -> event.setCancelled(true));
        warnings.clear();
        join(player);
        assertThat(player.getGameMode()).isEqualTo(GameMode.CREATIVE);
        assertThat(player.isOnline()).isTrue();
        new TestTime(server).advanceTicks(100);
        assertThat(warnings).filteredOn(line -> line.contains(player.getName())).singleElement().asString()
                .contains(player.getName() + " has not logged in and is still in creative mode");
        join(leave(player));
        assertThat(warnings).as("once for each join").filteredOn(line -> line.contains(player.getName())).hasSize(2);
        assertThat(service.login(player, PASSWORD).isSuccess()).isTrue();
        assertThat(player.getGameMode()).isEqualTo(GameMode.CREATIVE);
    }

    @Test
    @DisplayName("when another plugin refuses creative mode after the login, the player does not keep flying")
    void refusedCreative() {
        PaperPlayer player = registered(GameMode.CREATIVE, true);
        player.setFlying(true);
        join(player);
        onChange(event -> event.setCancelled(true));
        assertThat(service.login(player, PASSWORD).isSuccess()).isTrue();
        assertThat(player.getGameMode()).isEqualTo(GameMode.SURVIVAL);
        assertThat(player.getAllowFlight()).isFalse();
        assertThat(player.getPersistentDataContainer().isEmpty()).isTrue();
    }

    // ==================== helpers ====================

    /** A player with an account who is offline, with this game mode in the player data. */
    private PaperPlayer registered(GameMode mode, boolean operator) {
        PaperPlayer player = known(operator);
        assertThat(service.register(player, PASSWORD)).isTrue();
        player.disconnect();
        player.load(mode);
        return player;
    }

    private PaperPlayer known(boolean operator) {
        player = new PaperPlayer(server, "CreativeWait" + ++sequence);
        server.addPlayer(player);
        if (operator) {
            player.setOp(true);
        }
        return player;
    }

    private void join(PaperPlayer player) {
        assertThat(player.reconnect()).isTrue();
    }

    private static PaperPlayer leave(PaperPlayer player) {
        player.disconnect();
        return player;
    }

    private void leaveAndLoad(PaperPlayer player) {
        player.disconnect();
        player.load(player.getGameMode());
    }

    /** Join again on a server whose default game mode is {@code mode}, forced or not. */
    private void rejoin(PaperPlayer player, boolean forced, GameMode mode) {
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class, CALLS_REAL_METHODS)) {
            // MockBukkit does not implement forcesDefaultGameMode.
            bukkit.when(Bukkit::forcesDefaultGameMode).thenReturn(forced);
            bukkit.when(Bukkit::getDefaultGameMode).thenReturn(mode);
            join(player);
        }
    }

    private List<GameMode> recordChanges() {
        List<GameMode> changes = new ArrayList<>();
        onChange(event -> changes.add(event.getNewGameMode()));
        return changes;
    }

    private void onChange(Consumer<PlayerGameModeChangeEvent> action) {
        server.getPluginManager().registerEvent(PlayerGameModeChangeEvent.class, otherPlugin, EventPriority.NORMAL,
                (listener, event) -> action.accept((PlayerGameModeChangeEvent) event), owner);
    }

    /** Flight follows the game mode as on Paper, which MockBukkit leaves out. */
    private static final class PaperPlayer extends PlayerMock {
        private PaperPlayer(ServerMock server, String name) {
            super(server, name, UUID.randomUUID());
        }

        /** What Paper does while it loads a player's data: no event, and flight as the game mode allows. */
        private void load(GameMode mode) {
            boolean flying = isFlying();
            HandlerList handlers = PlayerGameModeChangeEvent.getHandlerList();
            var registered = handlers.getRegisteredListeners();
            for (var listener : registered) {
                handlers.unregister(listener);
            }
            super.setGameMode(mode);
            for (var listener : registered) {
                handlers.register(listener);
            }
            applyFlight(mode, flying);
        }

        @Override
        public void setGameMode(GameMode mode) {
            GameMode before = getGameMode();
            boolean flying = isFlying();
            super.setGameMode(mode);
            if (getGameMode() != before) {
                applyFlight(mode, flying);
            }
        }

        private void applyFlight(GameMode mode, boolean flying) {
            boolean allowed = mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR;
            setAllowFlight(allowed);
            setFlying(allowed && (flying || mode == GameMode.SPECTATOR));
        }
    }
}
