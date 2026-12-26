package com.ultikits.plugins.login;

import com.destroystokyo.paper.event.player.PlayerRecipeBookClickEvent;
import com.destroystokyo.paper.event.player.PlayerStartSpectatingEntityEvent;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.plugins.login.listener.LoginProtectionListener;
import com.ultikits.plugins.login.listener.LoginProtectionPaperListener;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.plugins.login.listener.EquipmentSwapProtectionListener;
import com.ultikits.plugins.login.listener.MountProtectionListener;
import com.ultikits.plugins.login.listener.OpenSignProtectionListener;
import com.ultikits.plugins.login.listener.PickItemProtectionListener;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.time.TestTime;
import io.papermc.paper.event.player.PlayerOpenSignEvent;
import io.papermc.paper.event.player.PlayerPickItemEvent;
import io.papermc.paper.event.player.PlayerSwapWithEquipmentSlotEvent;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import io.papermc.paper.event.world.WorldGameRuleChangeEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredListener;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.scheduler.paper.FoliaEntityScheduler;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@UltiToolsTest(UltiLogin.class)
class PaperProtectionCompatibilityTest {
    @Autowired private LoginService liveService;
    private ServerMock server;
    private final Map<HandlerList, RegisteredListener[]> liveHandlers = new LinkedHashMap<>();
    private LoginService service;
    private LoginProtectionListener core;
    private Player player;
    private Plugin owner;

    @BeforeEach
    void setUp(ServerMock server) throws Exception {
        this.server = server;
        UltiLogin module = mock(UltiLogin.class);
        service = mock(LoginService.class);
        when(service.getConfig()).thenReturn(new LoginConfig());
        when(service.scheduler()).thenReturn(liveService.scheduler());
        owner = Bukkit.getPluginManager().getPlugin("UltiTools");
        assertThat(owner).isNotNull();
        liveHandlers.clear();
        for (HandlerList handlers : HandlerList.getHandlerLists()) {
            RegisteredListener[] listeners = Arrays.stream(handlers.getRegisteredListeners())
                    .filter(registered -> registered.getPlugin() == owner).toArray(RegisteredListener[]::new);
            if (listeners.length != 0) {
                liveHandlers.put(handlers, listeners);
            }
            for (RegisteredListener registered : listeners) {
                if (registered.getListener().getClass().getName().startsWith("com.ultikits.plugins.")) {
                    handlers.unregister(registered);
                }
            }
        }
        player = connection(UUID.randomUUID());
        // Normal mount probes use a connection that was online before this listener was enabled.
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class, CALLS_REAL_METHODS)) {
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(java.util.Collections.singletonList(player));
            core = spy(new LoginProtectionListener(module, service));
        }
        Bukkit.getPluginManager().registerEvents(new MountProtectionListener(core), owner);
    }

    @AfterEach
    void tearDown() {
        HandlerList.unregisterAll(owner);
        liveHandlers.forEach((handlers, listeners) -> Arrays.stream(listeners).forEach(handlers::register));
    }

    @Test
    void frameworkRegisteredEachProtectionOnceAtLowestPriority() {
        for (Class<?> type : Arrays.asList(MountProtectionListener.class, PickItemProtectionListener.class,
                OpenSignProtectionListener.class, EquipmentSwapProtectionListener.class)) {
            assertThat(liveHandlers.values().stream().flatMap(Arrays::stream)
                    .filter(handler -> type.isInstance(handler.getListener())))
                    .as(type.getSimpleName()).singleElement().satisfies(handler -> {
                        assertThat(handler.getPriority()).isEqualTo(EventPriority.LOWEST);
                        assertThat(handler.isIgnoringCancelled()).isFalse();
                    });
        }
    }

    @ParameterizedTest
    @ValueSource(classes = {PrePlayerAttackEntityEvent.class, PlayerStartSpectatingEntityEvent.class,
            WorldGameRuleChangeEvent.class, PlayerTeleportEvent.class, PlayerGameModeChangeEvent.class})
    void attackSpectatorGameRuleAndGameModeEventsReachTheCoreListenerAtLowestPriority(Class<? extends Event> type)
            throws Exception {
        assertThat(liveHandlers.getOrDefault(handlers(type), new RegisteredListener[0]))
                .as(type.getSimpleName())
                .filteredOn(handler -> handler.getListener() instanceof LoginProtectionListener
                        && handler.getPriority() == EventPriority.LOWEST)
                .singleElement().satisfies(handler -> assertThat(handler.isIgnoringCancelled()).isFalse());
    }

    @Test
    void selectedMountSharesJoinTickQuitAndAuthenticationStateWithTheExistingBean() {
        when(player.isOnline()).thenReturn(true);
        when(player.isInsideVehicle()).thenReturn(true);
        core.onPlayerJoin(new PlayerJoinEvent(player, "join"));
        Event restored = mountEvent(player);
        Bukkit.getPluginManager().callEvent(restored);
        assertThat(((Cancellable) restored).isCancelled()).as("join-tick restore must not delete the vehicle").isFalse();
        tickWithOnlineConnection(player);
        verify(player).leaveVehicle();
        Event later = mountEvent(player);
        Bukkit.getPluginManager().callEvent(later);
        assertThat(((Cancellable) later).isCancelled()).isTrue();
        when(service.isLoggedIn(player.getUniqueId())).thenReturn(true);
        Event loggedIn = mountEvent(player);
        Bukkit.getPluginManager().callEvent(loggedIn);
        assertThat(((Cancellable) loggedIn).isCancelled()).isFalse();
        when(service.isLoggedIn(player.getUniqueId())).thenReturn(false);
        when(player.hasMetadata("NPC")).thenReturn(true);
        Event npc = mountEvent(player);
        Bukkit.getPluginManager().callEvent(npc);
        assertThat(((Cancellable) npc).isCancelled()).isFalse();
        Event mob = mountEvent(mock(Entity.class));
        Bukkit.getPluginManager().callEvent(mob);
        assertThat(((Cancellable) mob).isCancelled()).isFalse();
        when(player.hasMetadata("NPC")).thenReturn(false);
        core.onPlayerJoin(new PlayerJoinEvent(player, "join again"));
        core.onPlayerQuit(new PlayerQuitEvent(player, "quit"));
        Player reconnecting = reconnectingPlayer();
        Event afterQuit = mountEvent(reconnecting);
        Bukkit.getPluginManager().callEvent(afterQuit);
        assertThat(((Cancellable) afterQuit).isCancelled())
                .as("a new connection restores its vehicle before join, even under the same UUID").isFalse();
    }

    @Test
    void restoreBeforeJoinIsAllowedWhileOnlineAndDismountedOneTickLater() {
        Player reconnecting = reconnectingPlayer();
        // Both older Paper builds insert this very player in the UUID table BEFORE restoring.
        assertThat(reconnecting.isOnline()).isTrue();
        Event restored = mountEvent(reconnecting);
        Bukkit.getPluginManager().callEvent(restored);
        assertThat(((Cancellable) restored).isCancelled())
                .as("pre-join restore must not delete the vehicle even when isOnline is true").isFalse();
        verify(reconnecting, never()).leaveVehicle();

        core.onPlayerJoin(new PlayerJoinEvent(reconnecting, "join"));
        Event sameTick = mountEvent(reconnecting);
        Bukkit.getPluginManager().callEvent(sameTick);
        assertThat(((Cancellable) sameTick).isCancelled()).isFalse();
        tickWithOnlineConnection(reconnecting);
        verify(reconnecting).leaveVehicle();
        Event later = mountEvent(reconnecting);
        Bukkit.getPluginManager().callEvent(later);
        assertThat(((Cancellable) later).isCancelled()).isTrue();
    }

    @Test
    void listenerEnabledWithAnOnlinePlayerStillRefusesOrdinaryUnauthenticatedMount() {
        assertThat(player.isOnline()).isTrue();
        Event ordinary = mountEvent(player);
        Bukkit.getPluginManager().callEvent(ordinary);
        assertThat(((Cancellable) ordinary).isCancelled()).isTrue();
    }

    @Test
    void staleJoinTaskAndQuitCannotChangeTheSameUuidNewConnectionWindow() {
        Player reconnecting = reconnectingPlayer();
        when(player.isInsideVehicle()).thenReturn(true);
        // CraftPlayer.isOnline() can still be true on the OLD object when the new one owns its UUID.
        assertThat(player.isOnline()).isTrue();
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class, CALLS_REAL_METHODS)) {
            bukkit.when(() -> Bukkit.getPlayer(player.getUniqueId())).thenReturn(reconnecting);
            core.onPlayerJoin(new PlayerJoinEvent(player, "old join"));
            core.onPlayerQuit(new PlayerQuitEvent(player, "old quit"));
            core.onPlayerJoin(new PlayerJoinEvent(reconnecting, "new join"));
            verify(player, never()).leaveVehicle();
            verify(reconnecting, never()).leaveVehicle();
            Event restored = mountEvent(reconnecting);
            Bukkit.getPluginManager().callEvent(restored);
            assertThat(((Cancellable) restored).isCancelled()).as("the new connection still has its join window").isFalse();
            new TestTime(server).advanceTicks(1);
            verify(player, never()).leaveVehicle();
            verify(reconnecting).leaveVehicle();
            // A late quit for the old connection cannot remove the new connection's protection.
            core.onPlayerQuit(new PlayerQuitEvent(player, "late old quit"));
            Event ordinary = mountEvent(reconnecting);
            Bukkit.getPluginManager().callEvent(ordinary);
            assertThat(((Cancellable) ordinary).isCancelled()).isTrue();
        }
    }

    @Test
    void joinServiceFailureStillEndsTheRestoreWindow() {
        Player reconnecting = reconnectingPlayer();
        doThrow(new IllegalStateException("join lookup failed")).when(service).onPlayerJoin(reconnecting);
        assertThatThrownBy(() -> core.onPlayerJoin(new PlayerJoinEvent(reconnecting, "join")))
                .isInstanceOf(IllegalStateException.class).hasMessage("join lookup failed");
        tickWithOnlineConnection(reconnecting);
        Event ordinary = mountEvent(reconnecting);
        Bukkit.getPluginManager().callEvent(ordinary);
        assertThat(((Cancellable) ordinary).isCancelled()).isTrue();
        verify(reconnecting).leaveVehicle();
    }

    @Test
    void disconnectedBeforeFirstJoinTickIsNotDismounted() {
        Player reconnecting = reconnectingPlayer();
        core.onPlayerJoin(new PlayerJoinEvent(reconnecting, "join"));
        core.onPlayerQuit(new PlayerQuitEvent(reconnecting, "quit before first tick"));
        when(reconnecting.isOnline()).thenReturn(false);
        // UUID lookup is authoritative; a lost connection must not be promoted by its queued task.
        tickWithOnlineConnection(null);
        verify(reconnecting, never()).leaveVehicle();

        Cancellable mount = (Cancellable) mountEvent(reconnecting);
        core.protectMount(reconnecting, mount);
        assertThat(mount.isCancelled()).isFalse();
    }

    private Player reconnectingPlayer() {
        Player reconnecting = connection(player.getUniqueId());
        when(reconnecting.isInsideVehicle()).thenReturn(true);
        return reconnecting;
    }

    private Player connection(UUID uuid) {
        Player connection = mock(Player.class);
        when(connection.getUniqueId()).thenReturn(uuid);
        when(connection.isOnline()).thenReturn(true);
        when(connection.isValid()).thenReturn(true);
        when(connection.getScheduler()).thenReturn(new FoliaEntityScheduler(server.getScheduler(), connection));
        return connection;
    }

    private void tickWithOnlineConnection(Player current) {
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class, CALLS_REAL_METHODS)) {
            bukkit.when(() -> Bukkit.getPlayer(player.getUniqueId())).thenReturn(current);
            new TestTime(server).advanceTicks(1);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void allPaperHooksPreserveAuthenticationNpcNullAndAlreadyCancelledBehavior(boolean loggedIn) throws Exception {
        Bukkit.getPluginManager().registerEvents(new LoginProtectionPaperListener(service), owner);
        Bukkit.getPluginManager().registerEvents(new PickItemProtectionListener(service), owner);
        Bukkit.getPluginManager().registerEvents(new OpenSignProtectionListener(service), owner);
        Bukkit.getPluginManager().registerEvents(new EquipmentSwapProtectionListener(service), owner);
        when(service.isLoggedIn(player.getUniqueId())).thenReturn(loggedIn);
        for (Class<? extends Event> type : Arrays.<Class<? extends Event>>asList(
                PlayerRecipeBookClickEvent.class, PlayerPickItemEvent.class,
                PlayerOpenSignEvent.class, PlayerSwapWithEquipmentSlotEvent.class)) {
            Event event = paperEvent(type, player);
            when(((Cancellable) event).isCancelled()).thenReturn(true);
            Bukkit.getPluginManager().callEvent(event);
            verify((Cancellable) event, times(loggedIn ? 0 : 1)).setCancelled(true);
            when(player.hasMetadata("NPC")).thenReturn(true);
            Event npc = paperEvent(type, player);
            Bukkit.getPluginManager().callEvent(npc);
            verify((Cancellable) npc, never()).setCancelled(anyBoolean());
            when(player.hasMetadata("NPC")).thenReturn(false);
            Event noPlayer = paperEvent(type, null);
            Bukkit.getPluginManager().callEvent(noPlayer);
            verify((Cancellable) noPlayer).setCancelled(true);
        }
    }

    private static Event mountEvent(Entity passenger) {
        return new EntityMountEvent(passenger, mock(Entity.class));
    }

    private static Event paperEvent(Class<? extends Event> type, Player player) throws Exception {
        Event event = mock(type);
        when(((PlayerEvent) event).getPlayer()).thenReturn(player);
        when(event.getHandlers()).thenReturn(handlers(type));
        return event;
    }

    private static HandlerList handlers(Class<? extends Event> type) throws Exception {
        return (HandlerList) type.getMethod("getHandlerList").invoke(null);
    }
}
