package com.ultikits.plugins.login.listener;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.UltiLoginTestHelper;
import com.ultikits.plugins.login.config.ConfigTextDefaults;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.plugins.login.gui.LoginGUIPage;
import com.ultikits.plugins.login.gui.RegisterGUIPage;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.plugins.compat.login.MountProtectionListener;
import com.ultikits.plugins.compat.login.PickItemProtectionListener;
import com.ultikits.plugins.login.util.LoginText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.scheduling.TaskContext;
import com.ultikits.ultitools.scheduling.Ticks;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockbukkit.mockbukkit.ServerMock;

import java.util.Locale;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@DisplayName("LoginProtectionListener Tests")
@UltiToolsTest(UltiLogin.class)
class LoginProtectionListenerTest {

    private LoginProtectionListener listener;
    private LoginService loginService;
    private LoginConfig config;
    private Player player;
    private UUID playerUuid;
    @Autowired private Messages messages;
    private TaskContext entityTasks;
    private org.bukkit.plugin.Plugin mockBukkitPlugin;
    private Server mockServer;
    private ServerMock liveServer;

    @BeforeEach
    void setUp(ServerMock liveServer) throws Exception {
        this.liveServer = liveServer;
        UltiLoginTestHelper.setUp();
        loginService = mock(LoginService.class);

        // Mock config on loginService
        config = UltiLoginTestHelper.createDefaultConfig();
        lenient().when(loginService.getConfig()).thenReturn(config);

        mockServer = mock(Server.class);
        org.bukkit.plugin.PluginManager mockPm = mock(org.bukkit.plugin.PluginManager.class);
        Scheduler scheduler = mock(Scheduler.class);
        entityTasks = mock(TaskContext.class);
        when(loginService.scheduler()).thenReturn(scheduler);
        when(scheduler.entity(any())).thenReturn(entityTasks);
        when(loginService.text(any(Audience.class), anyString(), any(Arg[].class))).thenAnswer(call ->
                messages.render(messages.key(call.getArgument(1)), Locale.SIMPLIFIED_CHINESE, arguments(call.getRawArguments(), 2)));
        when(loginService.text(any(Audience.class), any(ConfigTextDefaults.class), any(Arg[].class))).thenAnswer(call ->
                call.<ConfigTextDefaults>getArgument(1).render(config, messages, call.getArgument(0), arguments(call.getRawArguments(), 2)));
        when(loginService.logText(anyString(), any(Arg[].class))).thenAnswer(call ->
                LoginText.serverPlain(messages, call.getArgument(0), arguments(call.getRawArguments(), 1)));
        mockBukkitPlugin = mock(org.bukkit.plugin.Plugin.class);
        lenient().when(mockBukkitPlugin.isEnabled()).thenReturn(true);
        lenient().when(mockServer.getPluginManager()).thenReturn(mockPm);
        lenient().when(mockPm.getPlugin("UltiTools")).thenReturn(mockBukkitPlugin);
        UltiLoginTestHelper.setFixtureField(Bukkit.class, null, "server", mockServer);

        playerUuid = UUID.randomUUID();
        player = UltiLoginTestHelper.createMockPlayer("TestPlayer", playerUuid);
        when(player.locale()).thenReturn(Locale.SIMPLIFIED_CHINESE);
        // This fixture represents an already joined connection, not a pre-join restore.
        lenient().doReturn(java.util.Collections.singletonList(player)).when(mockServer).getOnlinePlayers();
        lenient().when(mockServer.getPlayer(playerUuid))
                .thenAnswer(invocation -> player.isOnline() ? player : null);
        listener = new LoginProtectionListener(UltiLoginTestHelper.getMockPlugin(), loginService);

        // Mock player.getServer() for PlayerCommandPreprocessEvent
        Server playerServer = mock(Server.class);
        lenient().when(player.getServer()).thenReturn(playerServer);
        lenient().when(playerServer.getOnlinePlayers()).thenReturn(java.util.Collections.emptyList());
    }

    @AfterEach
    void tearDown() throws Exception {
        UltiLoginTestHelper.tearDown();
        UltiLoginTestHelper.setFixtureField(Bukkit.class, null, "server", liveServer);
    }

    private static Arg[] arguments(Object[] invocation, int index) {
        return invocation.length > index ? (Arg[]) invocation[index] : new Arg[0];
    }

    private Component backupPrompt() {
        return messages.render(messages.key("login.auth.login_no_game_password_backup"), Locale.SIMPLIFIED_CHINESE);
    }

    @Nested
    @DisplayName("onPlayerJoin")
    class OnPlayerJoin {

        @Test
        @DisplayName("Should call loginService.onPlayerJoin")
        void callsOnPlayerJoin() {
            PlayerJoinEvent event = new PlayerJoinEvent(player, "join message");

            listener.onPlayerJoin(event);

            verify(loginService).onPlayerJoin(player);
        }
    }

    /**
     * UltiKits/UltiLogin#42 (maintainer decision, AuthMe precedent {@code PlayerUtils#isNpc}): a
     * {@code Player} entity carrying the {@code NPC} metadata a plugin such as Citizens sets is not a
     * person who can log in, so the whole login protection leaves it alone. Each case is paired with
     * the same event for an unauthenticated real player, which is still refused.
     */
    @Nested
    @DisplayName("plugin NPCs are exempt from the login protection (UltiKits/UltiLogin#42)")
    class PluginNpcExemption {

        private Player npc;

        @BeforeEach
        void anUnauthenticatedNpc() {
            npc = UltiLoginTestHelper.createMockPlayer("CitizensNpc", UUID.randomUUID());
            lenient().when(npc.hasMetadata("NPC")).thenReturn(true);
            lenient().when(loginService.isLoggedIn(any(UUID.class))).thenReturn(false);
        }

        @Test
        @DisplayName("a joining NPC is not tracked, prompted or timed")
        void joinIsIgnored() {
            listener.onPlayerJoin(new PlayerJoinEvent(npc, "join"));

            verify(loginService, never()).onPlayerJoin(npc);
            verify(entityTasks, never()).runLater(any(), any());
        }

        @Test
        @DisplayName("an NPC takes damage; POSITIVE CONTROL: an unauthenticated player does not")
        void damageIsNotRefused() {
            EntityDamageEvent npcHit = mock(EntityDamageEvent.class);
            when(npcHit.getEntity()).thenReturn(npc);
            EntityDamageEvent playerHit = mock(EntityDamageEvent.class);
            when(playerHit.getEntity()).thenReturn(player);

            listener.onPlayerDamage(npcHit);
            listener.onPlayerDamage(playerHit);

            verify(npcHit, never()).setCancelled(true);
            verify(playerHit).setCancelled(true);
        }

        @Test
        @DisplayName("an NPC can mount; POSITIVE CONTROL: an unauthenticated player cannot")
        void mountIsNotRefused() {
            org.bukkit.event.entity.EntityMountEvent npcMount = mock(org.bukkit.event.entity.EntityMountEvent.class);
            when(npcMount.getEntity()).thenReturn(npc);
            org.bukkit.event.entity.EntityMountEvent playerMount = mock(org.bukkit.event.entity.EntityMountEvent.class);
            when(playerMount.getEntity()).thenReturn(player);

            new MountProtectionListener(listener).onEntityMount(npcMount);
            new MountProtectionListener(listener).onEntityMount(playerMount);

            verify(npcMount, never()).setCancelled(true);
            verify(playerMount).setCancelled(true);
        }

        @Test
        @DisplayName("a moving vehicle keeps an NPC passenger and drops an unauthenticated player")
        void vehicleKeepsTheNpc() {
            org.bukkit.entity.Vehicle vehicle = mock(org.bukkit.entity.Vehicle.class);
            when(vehicle.getPassengers()).thenReturn(java.util.Arrays.<org.bukkit.entity.Entity>asList(npc, player));
            org.bukkit.event.vehicle.VehicleMoveEvent move = mock(org.bukkit.event.vehicle.VehicleMoveEvent.class);
            when(move.getVehicle()).thenReturn(vehicle);

            listener.onVehicleMove(move);

            verify(vehicle, never()).removePassenger(npc);
            verify(vehicle).removePassenger(player);
        }

        @Test
        @DisplayName("an NPC can break blocks and walk; POSITIVE CONTROL: an unauthenticated player cannot")
        void blockBreakAndMoveAreNotRefused() {
            BlockBreakEvent npcBreak = mock(BlockBreakEvent.class);
            when(npcBreak.getPlayer()).thenReturn(npc);
            BlockBreakEvent playerBreak = mock(BlockBreakEvent.class);
            when(playerBreak.getPlayer()).thenReturn(player);
            PlayerMoveEvent npcMove = mock(PlayerMoveEvent.class);
            when(npcMove.getPlayer()).thenReturn(npc);
            org.bukkit.Location from = new org.bukkit.Location(null, 0, 64, 0);
            org.bukkit.Location to = new org.bukkit.Location(null, 3, 64, 0);
            lenient().when(npcMove.getFrom()).thenReturn(from);
            lenient().when(npcMove.getTo()).thenReturn(to);

            listener.onBlockBreak(npcBreak);
            listener.onBlockBreak(playerBreak);
            listener.onPlayerMove(npcMove);

            verify(npcBreak, never()).setCancelled(true);
            verify(playerBreak).setCancelled(true);
            verify(npcMove, never()).setTo(any());
        }

        @Test
        @DisplayName("an NPC's command is not refused; POSITIVE CONTROL: an unauthenticated player's is")
        void commandIsNotRefused() {
            when(loginService.isCommandAllowed(anyString())).thenReturn(false);
            PlayerCommandPreprocessEvent npcCommand = mock(PlayerCommandPreprocessEvent.class);
            when(npcCommand.getPlayer()).thenReturn(npc);
            lenient().when(npcCommand.getMessage()).thenReturn("/spawn");
            PlayerCommandPreprocessEvent playerCommand = mock(PlayerCommandPreprocessEvent.class);
            when(playerCommand.getPlayer()).thenReturn(player);
            when(playerCommand.getMessage()).thenReturn("/spawn");

            listener.onPlayerCommand(npcCommand);
            listener.onPlayerCommand(playerCommand);

            verify(npcCommand, never()).setCancelled(true);
            verify(playerCommand).setCancelled(true);
        }

        @Test
        @DisplayName("the Paper-only handlers leave an NPC alone too")
        void paperHandlersLeaveTheNpcAlone() {
            PickItemProtectionListener paper = new PickItemProtectionListener(loginService);
            io.papermc.paper.event.player.PlayerPickItemEvent npcPick = mock(io.papermc.paper.event.player.PlayerPickItemEvent.class);
            when(npcPick.getPlayer()).thenReturn(npc);
            io.papermc.paper.event.player.PlayerPickItemEvent playerPick = mock(io.papermc.paper.event.player.PlayerPickItemEvent.class);
            when(playerPick.getPlayer()).thenReturn(player);

            paper.onPlayerPickItem(npcPick);
            paper.onPlayerPickItem(playerPick);

            verify(npcPick, never()).setCancelled(true);
            verify(playerPick).setCancelled(true);
        }
    }

    @Nested
    @DisplayName("presentCredentialPrompt dispatch")
    class PresentCredentialPromptDispatch {

        @Test
        @DisplayName("Should run the prompt inline, without touching the scheduler, when already on the main thread")
        void presentsInlineOnPrimaryThread() {
            when(mockServer.isPrimaryThread()).thenReturn(true);
            when(config.isGuiModeEnabled()).thenReturn(false);
            when(loginService.isRegistered(playerUuid)).thenReturn(true);

            LoginProtectionListener.presentCredentialPrompt(
                    player, UltiLoginTestHelper.getMockPlugin(), loginService, mockBukkitPlugin);

            verify(player).sendMessage(any(Component.class));
            verify(entityTasks, never()).run(any(Runnable.class));
        }

        @Test
        @DisplayName("text mode: an account created on the web is re-prompted with the backup-password line, not the login prompt")
        void textModeWebAccountGetsTheBackupPasswordLine() {
            when(mockServer.isPrimaryThread()).thenReturn(true);
            when(config.isGuiModeEnabled()).thenReturn(false);
            when(loginService.isRegistered(playerUuid)).thenReturn(true);
            when(loginService.hasNoGamePassword(playerUuid)).thenReturn(true);

            LoginProtectionListener.presentCredentialPrompt(
                    player, UltiLoginTestHelper.getMockPlugin(), loginService, mockBukkitPlugin);

            verify(player).sendMessage(backupPrompt());
            verify(player, times(1)).sendMessage(any(Component.class));
        }

        @Test
        @DisplayName("Should skip the prompt and log a warning, without throwing, when the plugin is disabling")
        void skipsWhenPluginDisabling() {
            when(mockServer.isPrimaryThread()).thenReturn(false);
            when(mockBukkitPlugin.isEnabled()).thenReturn(false);
            when(config.isGuiModeEnabled()).thenReturn(false);

            assertThatCode(() -> LoginProtectionListener.presentCredentialPrompt(
                    player, UltiLoginTestHelper.getMockPlugin(), loginService, mockBukkitPlugin))
                    .doesNotThrowAnyException();

            verify(entityTasks, never()).run(any(Runnable.class));
            verify(player, never()).sendMessage(any(Component.class));
            String expected = LoginText.serverPlain(messages, "login.log.prompt_skipped_disabling", Arg.string("player", "TestPlayer"));
            verify(UltiLoginTestHelper.getMockLogger()).warn(expected);
        }
    }

    @Nested
    @DisplayName("onPlayerQuit")
    class OnPlayerQuit {

        @Test
        @DisplayName("Should call loginService.onPlayerQuit")
        void callsOnPlayerQuit() {
            PlayerQuitEvent event = new PlayerQuitEvent(player, "quit message");

            listener.onPlayerQuit(event);

            verify(loginService).onPlayerQuit(player);
        }
    }

    @Nested
    @DisplayName("onPlayerMove")
    class OnPlayerMove {

        private org.bukkit.World mockWorld;
        private final java.util.Map<String, java.util.List<org.bukkit.util.BoundingBox>> shapes =
                new java.util.HashMap<>();

        @BeforeEach
        void setUpWorld() {
            mockWorld = mock(org.bukkit.World.class);
            lenient().when(mockWorld.getMinHeight()).thenReturn(-64);
            lenient().when(mockWorld.getMaxHeight()).thenReturn(320);
            geometry(new org.bukkit.Location(mockWorld, 0.2, 64.2, -0.2),
                    -0.3, 0, -0.3, 0.3, 1.8, 0.3);
            lenient().when(mockWorld.getBlockAt(anyInt(), anyInt(), anyInt())).thenAnswer(call -> {
                int x = call.getArgument(0);
                int y = call.getArgument(1);
                int z = call.getArgument(2);
                assertThat(y).isGreaterThanOrEqualTo(mockWorld.getMinHeight())
                        .isLessThan(mockWorld.getMaxHeight());
                org.bukkit.block.Block block = mock(org.bukkit.block.Block.class);
                lenient().when(block.getX()).thenReturn(x);
                lenient().when(block.getY()).thenReturn(y);
                lenient().when(block.getZ()).thenReturn(z);
                org.bukkit.util.VoxelShape shape = mock(org.bukkit.util.VoxelShape.class);
                when(shape.getBoundingBoxes()).thenAnswer(ignored -> shapes.getOrDefault(
                        x + ":" + y + ":" + z, java.util.Collections.emptyList()));
                when(block.getCollisionShape()).thenReturn(shape);
                return block;
            });
        }

        private void geometry(org.bukkit.Location current, double minX, double minY, double minZ,
                double maxX, double maxY, double maxZ) {
            lenient().when(player.getLocation()).thenAnswer(call -> current.clone());
            org.bukkit.util.BoundingBox box = new org.bukkit.util.BoundingBox(
                    current.getX() + minX, current.getY() + minY, current.getZ() + minZ,
                    current.getX() + maxX, current.getY() + maxY, current.getZ() + maxZ);
            lenient().when(player.getBoundingBox()).thenReturn(box);
        }

        private void shapeAt(int x, int y, int z, org.bukkit.util.BoundingBox... components) {
            shapes.put(x + ":" + y + ":" + z, java.util.Arrays.asList(components));
        }

        private PlayerMoveEvent sidewaysDescent(double fromY, double toY) {
            return new PlayerMoveEvent(player,
                    new org.bukkit.Location(mockWorld, 0.2, fromY, -0.2, 15, 25),
                    new org.bukkit.Location(mockWorld, 1.2, toY, -1.2, 45, 55));
        }

        private void assertSafeDestination(PlayerMoveEvent event, double expectedY) {
            org.bukkit.Location expectedFrom = event.getFrom().clone();
            org.bukkit.Location originalTo = event.getTo();
            org.bukkit.Location expectedTo = originalTo.clone();
            org.bukkit.util.BoundingBox originalBox = player.getBoundingBox();
            org.bukkit.util.BoundingBox expectedBox = originalBox.clone();

            listener.onPlayerMove(event);

            assertThat(event.isCancelled()).isFalse();
            org.bukkit.Location target = expectedFrom.clone();
            target.setX(expectedFrom.getBlockX() + 0.5);
            target.setY(expectedY);
            target.setZ(expectedFrom.getBlockZ() + 0.5);
            assertThat(event.getTo()).isEqualTo(target);
            assertThat(event.getFrom()).isEqualTo(expectedFrom);
            assertThat(originalTo).isEqualTo(expectedTo);
            assertThat(originalBox).isEqualTo(expectedBox);
            org.bukkit.Location current = player.getLocation();
            org.bukkit.util.BoundingBox moved = originalBox.clone().shift(
                    target.getX() - current.getX(), target.getY() - current.getY(),
                    target.getZ() - current.getZ());
            for (java.util.Map.Entry<String, java.util.List<org.bukkit.util.BoundingBox>> entry : shapes.entrySet()) {
                String[] coordinates = entry.getKey().split(":");
                for (org.bukkit.util.BoundingBox local : entry.getValue()) {
                    org.bukkit.util.BoundingBox worldShape = local.clone().shift(
                            Integer.parseInt(coordinates[0]), Integer.parseInt(coordinates[1]),
                            Integer.parseInt(coordinates[2]));
                    assertThat(moved.overlaps(worldShape)).as("destination does not overlap %s", worldShape).isFalse();
                }
            }
        }

        @Test
        void sidewaysDescentOntoFullBlockUsesLowestSafeY() {
            shapeAt(0, 64, -1, new org.bukkit.util.BoundingBox(0, 0, 0, 1, 1, 1));
            assertSafeDestination(sidewaysDescent(65.2, 64.7), 65.0);
        }

        @Test
        void sidewaysDescentOntoBottomSlabUsesFractionalSurfaceY() {
            shapeAt(0, 64, -1, new org.bukkit.util.BoundingBox(0, 0, 0, 1, 0.5, 1));
            assertSafeDestination(sidewaysDescent(65.2, 64.1), 64.5);
        }

        @Test
        void sidewaysDescentWithoutSafeYIsCancelled() {
            shapeAt(0, 65, -1, new org.bukkit.util.BoundingBox(0, 0, 0, 1, 1, 1));
            PlayerMoveEvent event = sidewaysDescent(65.2, 64.7);
            org.bukkit.Location originalFrom = event.getFrom().clone();
            org.bukkit.Location originalTo = event.getTo().clone();

            listener.onPlayerMove(event);

            assertThat(event.isCancelled()).isTrue();
            assertThat(event.getFrom()).isEqualTo(originalFrom);
            assertThat(event.getTo()).isEqualTo(originalTo);
        }

        @Test
        void sidewaysDescentChecksNeighbouringColumnsAcrossWholeBoundingBox() {
            // A wide actual box still extends into X=-1 after recentering in X=0.
            geometry(new org.bukkit.Location(mockWorld, 0.2, 64.2, -0.2),
                    -0.6, 0, -0.3, 0.6, 1.8, 0.3);
            shapeAt(-1, 64, -1, new org.bukkit.util.BoundingBox(0, 0, 0, 1, 1, 1));
            assertSafeDestination(sidewaysDescent(65.2, 64.7), 65.0);
        }

        @Test
        void sidewaysDescentChecksCollisionAtColumnCentreRatherThanOriginalFraction() {
            // This upper component misses the old footprint but intersects the centred box.
            shapeAt(0, 64, -1, new org.bukkit.util.BoundingBox(0.5, 0, 0, 1, 1, 1));
            assertSafeDestination(sidewaysDescent(65.2, 64.7), 65.0);
        }

        @Test
        void sidewaysDescentIgnoresObstacleOutsideCentredBoundingBox() {
            // The normal-width box no longer overlaps X=-1 after recentering.
            shapeAt(-1, 64, -1, new org.bukkit.util.BoundingBox(0, 0, 0, 1, 1, 1));
            assertSafeDestination(sidewaysDescent(65.2, 64.7), 64.7);
        }

        @Test
        void sidewaysDescentUsesActualBoundingBoxOffsets() {
            // The live entity is not at event.from; its feet offset and size must be translated.
            geometry(new org.bukkit.Location(mockWorld, 42, 80, 42),
                    -0.125, 0.25, -0.125, 0.125, 1.25, 0.125);
            shapeAt(0, 64, -1, new org.bukkit.util.BoundingBox(0, 0, 0, 1, 0.5, 1));
            assertSafeDestination(sidewaysDescent(65.2, 64.1), 64.25);
        }

        @Test
        void sidewaysDescentConsidersEveryStairShapeComponent() {
            shapeAt(0, 64, -1,
                    new org.bukkit.util.BoundingBox(0, 0, 0, 1, 0.5, 1),
                    new org.bukkit.util.BoundingBox(0.8, 0.5, 0, 1, 1, 1));
            // The upper component only touches the body's X face; its lower tread is safe.
            assertSafeDestination(sidewaysDescent(65.2, 64.1), 64.5);
        }

        @Test
        void sidewaysDescentAllowsExactFloorAndCeilingContactInLowerGap() {
            geometry(new org.bukkit.Location(mockWorld, 0, 64, 0),
                    -0.3, 0, -0.3, 0.3, 1.5, 0.3);
            shapeAt(0, 64, -1, new org.bukkit.util.BoundingBox(0, 0, 0, 1, 0.5, 1));
            shapeAt(0, 66, -1, new org.bukkit.util.BoundingBox(0, 0, 0, 1, 1, 1));
            assertSafeDestination(sidewaysDescent(65.2, 64.1), 64.5);
        }

        @Test
        void sidewaysDescentIncludesSafeOriginalYEndpoint() {
            shapeAt(0, 64, -1, new org.bukkit.util.BoundingBox(0, 0, 0, 1, 1, 1));
            assertSafeDestination(sidewaysDescent(65.0, 64.7), 65.0);
        }

        @Test
        void sidewaysDescentChecksProtrudingShapeFromLowerBlock() {
            shapeAt(0, 63, -1, new org.bukkit.util.BoundingBox(0.25, 0, 0.25, 0.75, 1.5, 0.75));
            assertSafeDestination(sidewaysDescent(65.2, 64.1), 64.5);
        }

        @Test
        void sidewaysDescentRespectsWorldMinimum() {
            when(mockWorld.getMinHeight()).thenReturn(63);
            assertSafeDestination(sidewaysDescent(65.2, 62.7), 63.0);
        }

        @Test
        void sidewaysDescentAllowsBodyTopExactlyAtWorldMaximum() {
            geometry(new org.bukkit.Location(mockWorld, 0, 64, 0),
                    -0.3, 0, -0.3, 0.3, 1.5, 0.3);
            when(mockWorld.getMaxHeight()).thenReturn(66);
            assertSafeDestination(sidewaysDescent(65.2, 64.5), 64.5);
        }

        @Test
        void sidewaysDescentCancelsWhenWholeBodyCannotFitWithinWorldBounds() {
            when(mockWorld.getMinHeight()).thenReturn(64);
            when(mockWorld.getMaxHeight()).thenReturn(65);
            PlayerMoveEvent event = sidewaysDescent(64.8, 64.1);
            org.bukkit.Location expectedFrom = event.getFrom().clone();
            org.bukkit.Location expectedTo = event.getTo().clone();

            listener.onPlayerMove(event);

            assertThat(event.isCancelled()).isTrue();
            assertThat(event.getFrom()).isEqualTo(expectedFrom);
            assertThat(event.getTo()).isEqualTo(expectedTo);
            verify(mockWorld, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        }

        private org.bukkit.Location createMockLocation(int x, int y, int z) {
            org.bukkit.Location loc = mock(org.bukkit.Location.class);
            when(loc.getBlockX()).thenReturn(x);
            when(loc.getBlockY()).thenReturn(y);
            when(loc.getBlockZ()).thenReturn(z);
            when(loc.getWorld()).thenReturn(mockWorld);
            // Paper 1.21's PlayerMoveEvent#setTo/#setFrom now call Location#clone() on the
            // argument before storing it (spigot-api 1.20 stored the reference directly). An
            // unstubbed mock's clone() returns null by default, which made every assertion that
            // reads the location back after the listener resets it see null instead of the mock.
            when(loc.clone()).thenReturn(loc);
            return loc;
        }

        /**
         * Paper 1.21.11 {@code ServerGamePacketListenerImpl#handleMovePlayer} (read with
         * {@code javap -c}): the event fires only when the squared distance from the last evented
         * position exceeds {@code 1/256} (facing is constant here); its {@code from} is that last
         * position; a changed {@code to} or a cancellation becomes a teleport that resets it. A
         * smaller step is accepted without any event (UltiKits/UltiLogin#74).
         */
        private final class PaperMoves {
            private org.bukkit.Location lastEvented;
            private org.bukkit.Location server;

            PaperMoves(org.bukkit.Location start) {
                lastEvented = start.clone();
                server = start.clone();
            }

            org.bukkit.Location step(double x, double y, double z) {
                org.bukkit.Location client = server.clone();
                client.setX(x);
                client.setY(y);
                client.setZ(z);
                if (client.distanceSquared(lastEvented) <= 1.0 / 256) {
                    server = client;
                    return server.clone();
                }
                PlayerMoveEvent event = new PlayerMoveEvent(player, lastEvented.clone(), client.clone());
                listener.onPlayerMove(event);
                org.bukkit.Location result = event.isCancelled() ? event.getFrom() : event.getTo();
                lastEvented = result.clone();
                server = result.clone();
                return server.clone();
            }
        }

        @Test
        @DisplayName("The measured landing and sub-threshold creep stay in block column 100 (UltiLogin#74)")
        void observedLandingCreepStaysInColumn() {
            shapeAt(100, 63, 100, new org.bukkit.util.BoundingBox(0, 0, 0, 1, 1, 1));
            PaperMoves paper = new PaperMoves(new org.bukkit.Location(
                    mockWorld, 100.61070276164378, 65.19265607226204, 100.5, -90, 0));

            org.bukkit.Location landed = paper.step(100.96036416253371, 64.0, 100.5);
            org.bukkit.Location crept = paper.step(101.01740016288296, 64.0, 100.5);

            assertThat(landed.getBlockX()).isEqualTo(100);
            assertThat(landed.getY()).isEqualTo(64.0);
            assertThat(crept.getBlockX()).as("server X after the event-free step").isEqualTo(100);
            assertThat(crept.getBlockZ()).isEqualTo(100);
        }

        @ParameterizedTest
        @CsvSource({"1, 0.25", "2, 0.12", "3, 0.06", "4, 0.3"})
        @DisplayName("Event-free steps below Paper's threshold never leave the origin column (UltiLogin#74)")
        void subThresholdStepsNeverLeaveTheColumn(long seed, double maxStep) {
            java.util.Random random = new java.util.Random(seed);
            PaperMoves paper = new PaperMoves(new org.bukkit.Location(mockWorld, 100.5, 200, 100.5, -90, 0));
            org.bukkit.Location position = paper.server.clone();
            for (int i = 0; i < 5000; i++) {
                double dx = (random.nextDouble() * 2 - 1) * maxStep;
                double dz = (random.nextDouble() * 2 - 1) * maxStep;
                double dy = random.nextInt(3) == 0 ? 0 : -random.nextDouble() * 0.4;
                position = paper.step(position.getX() + dx,
                        Math.max(0, position.getY() + dy), position.getZ() + dz);
                assertThat(position.getBlockX()).as("step %d X=%s", i, position.getX()).isEqualTo(100);
                assertThat(position.getBlockZ()).as("step %d Z=%s", i, position.getZ()).isEqualTo(100);
            }
        }

        @ParameterizedTest
        @CsvSource({"0.96, 0.5", "0.04, 0.5", "0.5, 0.95", "0.5, 0.05"})
        @DisplayName("A same-column fall ending at the column edge goes to the column centre (UltiLogin#74)")
        void sameColumnFallIntoEdgeMarginGoesToCentre(double toX, double toZ) {
            org.bukkit.Location from = new org.bukkit.Location(mockWorld, 0.5, 65.2, 0.5, 15, 25);
            PlayerMoveEvent event = new PlayerMoveEvent(player, from,
                    new org.bukkit.Location(mockWorld, toX, 64.7, toZ, 45, 55));

            listener.onPlayerMove(event);

            assertThat(event.isCancelled()).isFalse();
            assertThat(event.getTo()).isEqualTo(new org.bukkit.Location(mockWorld, 0.5, 64.7, 0.5, 15, 25));
        }

        @Test
        @DisplayName("An equal-height step ending at the column edge is reverted (UltiLogin#74)")
        void equalHeightStepIntoEdgeMarginIsReverted() {
            org.bukkit.Location from = new org.bukkit.Location(mockWorld, 0.9, 64.0, 0.5, 15, 25);
            PlayerMoveEvent event = new PlayerMoveEvent(player, from,
                    new org.bukkit.Location(mockWorld, 0.97, 64.0, 0.5, 45, 55));

            listener.onPlayerMove(event);

            assertThat(event.getTo()).isEqualTo(from);
        }

        @Test
        @DisplayName("Looking around at a column edge keeps the destination (UltiLogin#74)")
        void lookOnlyAtColumnEdgeKeepsDestination() {
            org.bukkit.Location from = new org.bukkit.Location(mockWorld, 0.98, 64.0, 0.01, 15, 25);
            PlayerMoveEvent event = new PlayerMoveEvent(player, from,
                    new org.bukkit.Location(mockWorld, 0.98, 64.0, 0.01, 45, 55));
            org.bukkit.Location originalTo = event.getTo();

            listener.onPlayerMove(event);

            assertThat(event.getTo()).isSameAs(originalTo);
        }

        @ParameterizedTest
        @CsvSource({"64.2, 62.8", "64.8, 64.2", "0.2, -1.2"})
        @DisplayName("An unauthenticated straight fall keeps the original destination (UltiLogin#73)")
        void straightFallKeepsDestination(double fromY, double toY) {
            org.bukkit.Location from = new org.bukkit.Location(mockWorld, 0.2, fromY, -0.2, 15, 25);
            org.bukkit.Location to = new org.bukkit.Location(mockWorld, 0.8, toY, -0.8, 45, 55);
            PlayerMoveEvent event = new PlayerMoveEvent(player, from, to);
            org.bukkit.Location originalTo = event.getTo();
            org.bukkit.Location expectedFrom = from.clone();
            org.bukkit.Location expectedTo = originalTo.clone();

            listener.onPlayerMove(event);

            assertThat(event.getTo()).isSameAs(originalTo).isEqualTo(expectedTo);
            assertThat(from).isEqualTo(expectedFrom);
            assertThat(to).isEqualTo(expectedTo);
            verify(player, never()).getBoundingBox();
            verify(mockWorld, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        }

        @ParameterizedTest
        @CsvSource({"1.2, 62.8, -0.2", "0.2, 62.8, -1.2", "1.2, 62.8, -1.2",
                "1.2, 64.1, -1.2"})
        @DisplayName("A sideways fall keeps the lower Y at the column centre with the previous facing (UltiLogin#73, #74)")
        void sidewaysFallKeepsLowerY(double toX, double toY, double toZ) {
            org.bukkit.Location from = new org.bukkit.Location(mockWorld, 0.2, 64.2, -0.2, 15, 25);
            org.bukkit.Location to = new org.bukkit.Location(mockWorld, toX, toY, toZ, 45, 55);
            PlayerMoveEvent event = new PlayerMoveEvent(player, from, to);
            org.bukkit.Location expectedFrom = from.clone();
            org.bukkit.Location expectedTo = to.clone();

            listener.onPlayerMove(event);

            assertThat(event.getTo()).isEqualTo(new org.bukkit.Location(mockWorld,
                    expectedFrom.getBlockX() + 0.5, toY, expectedFrom.getBlockZ() + 0.5, 15, 25));
            assertThat(event.getTo().getX()).isNotEqualTo(from.getX());
            assertThat(event.getTo().getZ()).isNotEqualTo(from.getZ());
            assertThat(from).isEqualTo(expectedFrom);
            assertThat(to).isEqualTo(expectedTo);
            assertThat(from.getY()).isEqualTo(64.2);
            assertThat(to.getX()).isEqualTo(toX);
            assertThat(to.getZ()).isEqualTo(toZ);
            assertThat(to).isEqualTo(new org.bukkit.Location(mockWorld, toX, toY, toZ, 45, 55));
        }

        @Test
        @DisplayName("An upward block change is still reverted (UltiLogin#73)")
        void upwardBlockChangeIsReverted() {
            org.bukkit.Location from = new org.bukkit.Location(mockWorld, 0.2, 64.8, -0.2, 15, 25);
            PlayerMoveEvent event = new PlayerMoveEvent(player, from,
                    new org.bukkit.Location(mockWorld, 0.2, 65.1, -0.2, 45, 55));

            listener.onPlayerMove(event);

            assertThat(event.getTo()).isEqualTo(from);
        }

        @Test
        @DisplayName("An upward move that also changes column is still reverted (UltiLogin#73)")
        void upwardAndColumnChangeIsReverted() {
            org.bukkit.Location from = new org.bukkit.Location(mockWorld, 0.2, 64.8, -0.2, 15, 25);
            PlayerMoveEvent event = new PlayerMoveEvent(player, from,
                    new org.bukkit.Location(mockWorld, 1.2, 65.1, -1.2, 45, 55));

            listener.onPlayerMove(event);

            assertThat(event.getTo()).isEqualTo(from);
        }

        @ParameterizedTest
        @CsvSource({"1.2, -0.2", "0.2, -1.2", "1.2, -1.2"})
        @DisplayName("An unauthenticated equal-height column change is reverted on real locations")
        void equalHeightColumnChangeIsReverted(double toX, double toZ) {
            org.bukkit.Location from = new org.bukkit.Location(mockWorld, 0.2, 64.8, -0.2, 15, 25);
            org.bukkit.Location to = new org.bukkit.Location(mockWorld, toX, 64.8, toZ, 45, 55);
            org.bukkit.Location expectedFrom = from.clone();
            org.bukkit.Location expectedTo = to.clone();
            PlayerMoveEvent event = new PlayerMoveEvent(player, from, to);

            listener.onPlayerMove(event);

            assertThat(event.getTo()).isEqualTo(expectedFrom);
            assertThat(from).isEqualTo(expectedFrom);
            assertThat(to).isEqualTo(expectedTo);
        }

        @Test
        @DisplayName("A look-only move keeps its destination and new facing (UltiLogin#73)")
        void lookOnlyKeepsDestination() {
            org.bukkit.Location from = new org.bukkit.Location(mockWorld, 0.2, 64.8, -0.2, 15, 25);
            org.bukkit.Location to = new org.bukkit.Location(mockWorld, 0.2, 64.8, -0.2, 45, 55);
            PlayerMoveEvent event = new PlayerMoveEvent(player, from, to);
            org.bukkit.Location originalTo = event.getTo();
            org.bukkit.Location expectedFrom = from.clone();
            org.bukkit.Location expectedTo = originalTo.clone();

            listener.onPlayerMove(event);

            assertThat(event.getTo()).isSameAs(originalTo).isEqualTo(expectedTo);
            assertThat(from).isEqualTo(expectedFrom);
            assertThat(to).isEqualTo(expectedTo);
            verify(player, never()).getBoundingBox();
            verify(mockWorld, never()).getBlockAt(anyInt(), anyInt(), anyInt());
        }

        @Test
        @DisplayName("An authenticated sideways fall keeps its destination (UltiLogin#73)")
        void authenticatedFallKeepsDestination() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(true);
            PlayerMoveEvent event = new PlayerMoveEvent(player,
                    new org.bukkit.Location(mockWorld, 0.2, 64.8, -0.2, 15, 25),
                    new org.bukkit.Location(mockWorld, 2.2, 62.8, -2.2, 45, 55));
            org.bukkit.Location originalTo = event.getTo();

            listener.onPlayerMove(event);

            assertThat(event.getTo()).isSameAs(originalTo);
        }

        @Test
        @DisplayName("Should allow movement when logged in")
        void allowWhenLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(true);

            org.bukkit.Location from = createMockLocation(0, 64, 0);
            org.bukkit.Location to = createMockLocation(1, 64, 0);

            PlayerMoveEvent event = new PlayerMoveEvent(player, from, to);

            listener.onPlayerMove(event);

            // Event should not cancel location change
            assertThat(event.getTo()).isEqualTo(to);
        }

        @Test
        @DisplayName("Should block movement when not logged in")
        void blockWhenNotLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);

            org.bukkit.Location from = createMockLocation(0, 64, 0);
            org.bukkit.Location to = createMockLocation(1, 64, 0);

            PlayerMoveEvent event = new PlayerMoveEvent(player, from, to);

            listener.onPlayerMove(event);

            // Event should reset location to from
            assertThat(event.getTo()).isEqualTo(from);
        }

        /**
         * UltiKits/UltiLogin#33: a player steering a vehicle is moved through the same
         * {@link PlayerMoveEvent} (Paper 1.21.11 fires it from
         * {@code ServerGamePacketListenerImpl#handleMoveVehicle} for the controlling rider, measured
         * with {@code javap -c}), and the handler's {@code setTo(from)} makes the server teleport the
         * rider back, which dismounts them. This pins that the handler reverts a move whatever the
         * player is riding: a vehicle exemption added to it would make this fail.
         */
        @Test
        @DisplayName("Should block movement of a player riding a vehicle when not logged in (UltiKits/UltiLogin#33)")
        void blockWhenRidingAVehicle() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);
            org.bukkit.entity.Boat boat = mock(org.bukkit.entity.Boat.class);
            lenient().when(player.isInsideVehicle()).thenReturn(true);
            lenient().when(player.getVehicle()).thenReturn(boat);
            lenient().when(boat.getPassengers()).thenReturn(java.util.Collections.singletonList(player));

            org.bukkit.Location from = createMockLocation(0, 62, 0);
            org.bukkit.Location to = createMockLocation(3, 62, 1);

            PlayerMoveEvent event = new PlayerMoveEvent(player, from, to);

            listener.onPlayerMove(event);

            assertThat(event.getTo()).isEqualTo(from);
        }

        @Test
        @DisplayName("Should allow looking around (no block change)")
        void allowLooking() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);

            org.bukkit.Location from = createMockLocation(0, 64, 0);
            org.bukkit.Location to = createMockLocation(0, 64, 0);

            PlayerMoveEvent event = new PlayerMoveEvent(player, from, to);

            listener.onPlayerMove(event);

            // Should not reset location
            assertThat(event.getTo()).isEqualTo(to);
        }
    }

    @Nested
    @DisplayName("onPlayerChat")
    class OnPlayerChat {

        @Test
        @DisplayName("Should allow chat when logged in")
        void allowWhenLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(true);

            AsyncPlayerChatEvent event = new AsyncPlayerChatEvent(false, player, "message", java.util.Collections.emptySet());

            listener.onPlayerChat(event);

            assertThat(event.isCancelled()).isFalse();
        }

        @Test
        @DisplayName("Should block chat when not logged in")
        void blockWhenNotLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);

            AsyncPlayerChatEvent event = new AsyncPlayerChatEvent(false, player, "message", java.util.Collections.emptySet());

            listener.onPlayerChat(event);

            assertThat(event.isCancelled()).isTrue();
        }
    }

    @Nested
    @DisplayName("onPlayerCommand")
    class OnPlayerCommand {

        @Test
        @DisplayName("Should allow all commands when logged in")
        void allowWhenLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(true);

            PlayerCommandPreprocessEvent event = new PlayerCommandPreprocessEvent(player, "/help");

            listener.onPlayerCommand(event);

            assertThat(event.isCancelled()).isFalse();
        }

        @Test
        @DisplayName("Should allow login commands when not logged in")
        void allowLoginCommands() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);
            when(loginService.isCommandAllowed("/login password")).thenReturn(true);

            PlayerCommandPreprocessEvent event = new PlayerCommandPreprocessEvent(player, "/login password");

            listener.onPlayerCommand(event);

            assertThat(event.isCancelled()).isFalse();
        }

        @Test
        @DisplayName("Should block other commands when not logged in")
        void blockOtherCommands() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);
            when(loginService.isCommandAllowed("/help")).thenReturn(false);

            PlayerCommandPreprocessEvent event = new PlayerCommandPreprocessEvent(player, "/help");

            listener.onPlayerCommand(event);

            assertThat(event.isCancelled()).isTrue();
        }
    }

    @Nested
    @DisplayName("onBlockBreak")
    class OnBlockBreak {

        @Test
        @DisplayName("Should allow when logged in")
        void allowWhenLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(true);

            BlockBreakEvent event = mock(BlockBreakEvent.class);
            when(event.getPlayer()).thenReturn(player);

            listener.onBlockBreak(event);

            verify(event, never()).setCancelled(true);
        }

        @Test
        @DisplayName("Should block when not logged in")
        void blockWhenNotLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);

            BlockBreakEvent event = mock(BlockBreakEvent.class);
            when(event.getPlayer()).thenReturn(player);

            listener.onBlockBreak(event);

            verify(event).setCancelled(true);
        }
    }

    @Nested
    @DisplayName("onBlockPlace")
    class OnBlockPlace {

        @Test
        @DisplayName("Should allow when logged in")
        void allowWhenLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(true);

            BlockPlaceEvent event = mock(BlockPlaceEvent.class);
            when(event.getPlayer()).thenReturn(player);

            listener.onBlockPlace(event);

            verify(event, never()).setCancelled(true);
        }

        @Test
        @DisplayName("Should block when not logged in")
        void blockWhenNotLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);

            BlockPlaceEvent event = mock(BlockPlaceEvent.class);
            when(event.getPlayer()).thenReturn(player);

            listener.onBlockPlace(event);

            verify(event).setCancelled(true);
        }
    }

    @Nested
    @DisplayName("onPlayerInteract")
    class OnPlayerInteract {

        @Test
        @DisplayName("Should block when not logged in")
        void blockWhenNotLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);

            PlayerInteractEvent event = mock(PlayerInteractEvent.class);
            when(event.getPlayer()).thenReturn(player);

            listener.onPlayerInteract(event);

            verify(event).setCancelled(true);
        }
    }

    @Nested
    @DisplayName("onPlayerDropItem")
    class OnPlayerDropItem {

        @Test
        @DisplayName("Should block when not logged in")
        void blockWhenNotLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);

            PlayerDropItemEvent event = mock(PlayerDropItemEvent.class);
            when(event.getPlayer()).thenReturn(player);

            listener.onPlayerDropItem(event);

            verify(event).setCancelled(true);
        }
    }

    @Nested
    @DisplayName("onPlayerDamage")
    class OnPlayerDamage {

        @Test
        @DisplayName("Should block damage when not logged in")
        void blockWhenNotLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);

            EntityDamageEvent event = mock(EntityDamageEvent.class);
            when(event.getEntity()).thenReturn(player);

            listener.onPlayerDamage(event);

            verify(event).setCancelled(true);
        }

        @Test
        @DisplayName("Should allow damage when logged in")
        void allowWhenLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(true);

            EntityDamageEvent event = mock(EntityDamageEvent.class);
            when(event.getEntity()).thenReturn(player);

            listener.onPlayerDamage(event);

            verify(event, never()).setCancelled(true);
        }
    }

    @Nested
    @DisplayName("onInventoryClick")
    class OnInventoryClick {

        @Test
        @DisplayName("Should block other inventory interaction")
        void blockOtherInventory() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);

            org.bukkit.event.inventory.InventoryClickEvent event = mock(org.bukkit.event.inventory.InventoryClickEvent.class);
            org.bukkit.inventory.InventoryView view = mock(org.bukkit.inventory.InventoryView.class);
            when(event.getWhoClicked()).thenReturn(player);
            when(event.getView()).thenReturn(view);
            when(view.getTitle()).thenReturn("Chest");

            listener.onInventoryClick(event);

            verify(event).setCancelled(true);
        }
    }

    /**
     * A title alone never opens anything to an unauthenticated player. The allowance used to be
     * "the title contains 密码, 登录 or 注册", then (UltiKits/UltiLogin#20) "the title equals one of the
     * three configured titles"; since UltiKits/UltiLogin#35 it is decided by identity, and the
     * allowed cases are pinned against the real GUI library in {@code CredentialGuiIdentityTest}.
     */
    @Nested
    @DisplayName("a title alone is not the credential GUI (UltiKits/UltiLogin#20, #35)")
    class CredentialGuiTitles {

        private org.bukkit.event.inventory.InventoryClickEvent clickIn(String title) {
            org.bukkit.event.inventory.InventoryClickEvent event = mock(org.bukkit.event.inventory.InventoryClickEvent.class);
            org.bukkit.inventory.InventoryView view = mock(org.bukkit.inventory.InventoryView.class);
            when(event.getWhoClicked()).thenReturn(player);
            when(event.getView()).thenReturn(view);
            when(view.getTitle()).thenReturn(title);
            return event;
        }

        private org.bukkit.event.inventory.InventoryOpenEvent openOf(String title) {
            org.bukkit.event.inventory.InventoryOpenEvent event = mock(org.bukkit.event.inventory.InventoryOpenEvent.class);
            org.bukkit.inventory.InventoryView view = mock(org.bukkit.inventory.InventoryView.class);
            when(event.getPlayer()).thenReturn(player);
            when(event.getView()).thenReturn(view);
            when(view.getTitle()).thenReturn(title);
            return event;
        }

        @BeforeEach
        void englishTitles() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);
            lenient().when(config.getGuiLoginTitle()).thenReturn("&6Enter Password");
            lenient().when(config.getGuiRegisterTitle()).thenReturn("&6Set Password");
            lenient().when(config.getGuiConfirmTitle()).thenReturn("&6Confirm Password");
        }

        @Test
        @DisplayName("another inventory whose title merely contains 登录 is refused")
        void foreignTitleRefused() {
            org.bukkit.event.inventory.InventoryClickEvent click = clickIn("\u00a76登录奖励");
            org.bukkit.event.inventory.InventoryOpenEvent open = openOf("\u00a76每日注册礼包");

            listener.onInventoryClick(click);
            listener.onInventoryOpen(open);

            verify(click).setCancelled(true);
            verify(open).setCancelled(true);
        }
    }

    @Nested
    @DisplayName("onInventoryOpen")
    class OnInventoryOpen {

        @Test
        @DisplayName("Should block other inventory opening")
        void blockOtherInventory() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);

            org.bukkit.event.inventory.InventoryOpenEvent event = mock(org.bukkit.event.inventory.InventoryOpenEvent.class);
            org.bukkit.inventory.InventoryView view = mock(org.bukkit.inventory.InventoryView.class);
            when(event.getPlayer()).thenReturn(player);
            when(event.getView()).thenReturn(view);
            when(view.getTitle()).thenReturn("Chest");

            listener.onInventoryOpen(event);

            verify(event).setCancelled(true);
        }

        @Test
        @DisplayName("Should allow inventory when logged in")
        void allowWhenLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(true);

            org.bukkit.event.inventory.InventoryOpenEvent event = mock(org.bukkit.event.inventory.InventoryOpenEvent.class);
            org.bukkit.inventory.InventoryView view = mock(org.bukkit.inventory.InventoryView.class);
            when(event.getPlayer()).thenReturn(player);
            when(event.getView()).thenReturn(view);
            when(view.getTitle()).thenReturn("Chest");

            listener.onInventoryOpen(event);

            verify(event, never()).setCancelled(true);
        }

        @Test
        @DisplayName("Should not cancel for non-Player entity")
        void nonPlayerEntity() {
            org.bukkit.event.inventory.InventoryOpenEvent event = mock(org.bukkit.event.inventory.InventoryOpenEvent.class);
            org.bukkit.entity.Entity nonPlayer = mock(org.bukkit.entity.Entity.class);
            when(event.getPlayer()).thenReturn(mock(org.bukkit.entity.HumanEntity.class));

            // HumanEntity that is not a Player
            org.bukkit.entity.HumanEntity humanEntity = mock(org.bukkit.entity.HumanEntity.class);
            when(event.getPlayer()).thenReturn(humanEntity);

            listener.onInventoryOpen(event);

            // Should not interact since the cast (Player) won't apply
            verify(event, never()).setCancelled(true);
        }
    }

    @Nested
    @DisplayName("onPlayerInteractEntity")
    class OnPlayerInteractEntity {

        @Test
        @DisplayName("Should block interact entity when not logged in")
        void blockWhenNotLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);

            org.bukkit.event.player.PlayerInteractEntityEvent event = mock(org.bukkit.event.player.PlayerInteractEntityEvent.class);
            when(event.getPlayer()).thenReturn(player);

            listener.onPlayerInteractEntity(event);

            verify(event).setCancelled(true);
        }

        @Test
        @DisplayName("Should allow interact entity when logged in")
        void allowWhenLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(true);

            org.bukkit.event.player.PlayerInteractEntityEvent event = mock(org.bukkit.event.player.PlayerInteractEntityEvent.class);
            when(event.getPlayer()).thenReturn(player);

            listener.onPlayerInteractEntity(event);

            verify(event, never()).setCancelled(true);
        }
    }

    @Nested
    @DisplayName("onPlayerPickupItem")
    class OnPlayerPickupItem {

        @Test
        @DisplayName("Should block pickup when player not logged in")
        void blockWhenNotLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);

            org.bukkit.event.entity.EntityPickupItemEvent event = mock(org.bukkit.event.entity.EntityPickupItemEvent.class);
            when(event.getEntity()).thenReturn(player);

            listener.onPlayerPickupItem(event);

            verify(event).setCancelled(true);
        }

        @Test
        @DisplayName("Should allow pickup when player logged in")
        void allowWhenLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(true);

            org.bukkit.event.entity.EntityPickupItemEvent event = mock(org.bukkit.event.entity.EntityPickupItemEvent.class);
            when(event.getEntity()).thenReturn(player);

            listener.onPlayerPickupItem(event);

            verify(event, never()).setCancelled(true);
        }

        @Test
        @DisplayName("Should ignore non-player entity pickup")
        void nonPlayerPickup() {
            org.bukkit.event.entity.EntityPickupItemEvent event = mock(org.bukkit.event.entity.EntityPickupItemEvent.class);
            org.bukkit.entity.LivingEntity nonPlayer = mock(org.bukkit.entity.LivingEntity.class);
            when(event.getEntity()).thenReturn(nonPlayer);

            listener.onPlayerPickupItem(event);

            verify(event, never()).setCancelled(true);
        }
    }

    @Nested
    @DisplayName("onPlayerDamageEntity")
    class OnPlayerDamageEntity {

        @Test
        @DisplayName("Should block damage by player when not logged in")
        void blockWhenNotLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);

            org.bukkit.event.entity.EntityDamageByEntityEvent event = mock(org.bukkit.event.entity.EntityDamageByEntityEvent.class);
            when(event.getDamager()).thenReturn(player);

            listener.onPlayerDamageEntity(event);

            verify(event).setCancelled(true);
        }

        @Test
        @DisplayName("Should allow damage by player when logged in")
        void allowWhenLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(true);

            org.bukkit.event.entity.EntityDamageByEntityEvent event = mock(org.bukkit.event.entity.EntityDamageByEntityEvent.class);
            when(event.getDamager()).thenReturn(player);

            listener.onPlayerDamageEntity(event);

            verify(event, never()).setCancelled(true);
        }

        @Test
        @DisplayName("Should ignore damage by non-player entity")
        void nonPlayerDamager() {
            org.bukkit.event.entity.EntityDamageByEntityEvent event = mock(org.bukkit.event.entity.EntityDamageByEntityEvent.class);
            org.bukkit.entity.Entity nonPlayer = mock(org.bukkit.entity.Entity.class);
            when(event.getDamager()).thenReturn(nonPlayer);

            listener.onPlayerDamageEntity(event);

            verify(event, never()).setCancelled(true);
        }
    }

    @Nested
    @DisplayName("onPlayerDamage (extended)")
    class OnPlayerDamageExtended {

        @Test
        @DisplayName("Should ignore damage to non-player entity")
        void nonPlayerEntity() {
            org.bukkit.event.entity.EntityDamageEvent event = mock(org.bukkit.event.entity.EntityDamageEvent.class);
            org.bukkit.entity.Entity nonPlayer = mock(org.bukkit.entity.Entity.class);
            when(event.getEntity()).thenReturn(nonPlayer);

            listener.onPlayerDamage(event);

            verify(event, never()).setCancelled(true);
        }
    }

    @Nested
    @DisplayName("onInventoryClick (extended)")
    class OnInventoryClickExtended {

        @Test
        @DisplayName("Should allow inventory click when logged in")
        void allowWhenLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(true);

            org.bukkit.event.inventory.InventoryClickEvent event = mock(org.bukkit.event.inventory.InventoryClickEvent.class);
            org.bukkit.inventory.InventoryView view = mock(org.bukkit.inventory.InventoryView.class);
            when(event.getWhoClicked()).thenReturn(player);
            when(event.getView()).thenReturn(view);
            when(view.getTitle()).thenReturn("Chest");

            listener.onInventoryClick(event);

            verify(event, never()).setCancelled(true);
        }

        @Test
        @DisplayName("Should ignore inventory click by non-player")
        void nonPlayerClick() {
            org.bukkit.event.inventory.InventoryClickEvent event = mock(org.bukkit.event.inventory.InventoryClickEvent.class);
            org.bukkit.entity.HumanEntity humanEntity = mock(org.bukkit.entity.HumanEntity.class);
            when(event.getWhoClicked()).thenReturn(humanEntity);

            listener.onInventoryClick(event);

            verify(event, never()).setCancelled(true);
        }
    }

    @Nested
    @DisplayName("onPlayerChat (extended)")
    class OnPlayerChatExtended {

        @Test
        @DisplayName("Should send prompt when chat blocked (non-GUI mode, registered)")
        void sendPromptRegistered() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);
            when(config.isGuiModeEnabled()).thenReturn(false);
            when(loginService.isRegistered(playerUuid)).thenReturn(true);

            AsyncPlayerChatEvent event = new AsyncPlayerChatEvent(false, player, "message", java.util.Collections.emptySet());

            listener.onPlayerChat(event);

            assertThat(event.isCancelled()).isTrue();
            // The text-prompt branch is now dispatched via Bukkit.getScheduler().runTask(...),
            // the same as the GUI branch already was, so this must capture and run that task
            // rather than expect player.sendMessage(...) synchronously.
            ArgumentCaptor<Runnable> captor = ArgumentCaptor.forClass(Runnable.class);
            verify(entityTasks).run(captor.capture());
            captor.getValue().run();
            verify(player).sendMessage(any(Component.class));
        }

        @Test
        @DisplayName("Should send register prompt when chat blocked (non-GUI mode, not registered)")
        void sendPromptNotRegistered() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);
            when(config.isGuiModeEnabled()).thenReturn(false);
            when(loginService.isRegistered(playerUuid)).thenReturn(false);

            AsyncPlayerChatEvent event = new AsyncPlayerChatEvent(false, player, "message", java.util.Collections.emptySet());

            listener.onPlayerChat(event);

            assertThat(event.isCancelled()).isTrue();
            // See sendPromptRegistered() above -- the text-prompt branch now schedules onto the
            // main thread the same way the GUI branch already did.
            ArgumentCaptor<Runnable> captor = ArgumentCaptor.forClass(Runnable.class);
            verify(entityTasks).run(captor.capture());
            captor.getValue().run();
            verify(player).sendMessage(any(Component.class));
        }
    }

    @Nested
    @DisplayName("onPlayerInteract (extended)")
    class OnPlayerInteractExtended {

        @Test
        @DisplayName("Should allow interact when logged in")
        void allowWhenLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(true);

            PlayerInteractEvent event = mock(PlayerInteractEvent.class);
            when(event.getPlayer()).thenReturn(player);

            listener.onPlayerInteract(event);

            verify(event, never()).setCancelled(true);
        }
    }

    @Nested
    @DisplayName("onPlayerDropItem (extended)")
    class OnPlayerDropItemExtended {

        @Test
        @DisplayName("Should allow drop when logged in")
        void allowWhenLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(true);

            PlayerDropItemEvent event = mock(PlayerDropItemEvent.class);
            when(event.getPlayer()).thenReturn(player);

            listener.onPlayerDropItem(event);

            verify(event, never()).setCancelled(true);
        }
    }

    @Nested
    @DisplayName("onPlayerMove (extended)")
    class OnPlayerMoveExtended {

        private org.bukkit.World mockWorld;

        @BeforeEach
        void setUpWorld() {
            mockWorld = mock(org.bukkit.World.class);
        }

        private org.bukkit.Location createMockLocation(int x, int y, int z) {
            org.bukkit.Location loc = mock(org.bukkit.Location.class);
            when(loc.getBlockX()).thenReturn(x);
            when(loc.getBlockY()).thenReturn(y);
            when(loc.getBlockZ()).thenReturn(z);
            when(loc.getWorld()).thenReturn(mockWorld);
            // Paper 1.21's PlayerMoveEvent#setTo/#setFrom now call Location#clone() on the
            // argument before storing it (spigot-api 1.20 stored the reference directly). An
            // unstubbed mock's clone() returns null by default, which made every assertion that
            // reads the location back after the listener resets it see null instead of the mock.
            when(loc.clone()).thenReturn(loc);
            return loc;
        }

        @Test
        @DisplayName("Should block Y movement when not logged in")
        void blockYMovement() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);

            org.bukkit.Location from = createMockLocation(0, 64, 0);
            org.bukkit.Location to = createMockLocation(0, 65, 0);

            PlayerMoveEvent event = new PlayerMoveEvent(player, from, to);

            listener.onPlayerMove(event);

            assertThat(event.getTo()).isEqualTo(from);
        }

        @Test
        @DisplayName("Should block Z movement when not logged in")
        void blockZMovement() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);

            org.bukkit.Location from = createMockLocation(0, 64, 0);
            org.bukkit.Location to = createMockLocation(0, 64, 1);

            PlayerMoveEvent event = new PlayerMoveEvent(player, from, to);

            listener.onPlayerMove(event);

            assertThat(event.getTo()).isEqualTo(from);
        }
    }

    @Nested
    @DisplayName("onPlayerCommand (extended)")
    class OnPlayerCommandExtended {

        @Test
        @DisplayName("Should send login prompt when command blocked (non-GUI mode, registered)")
        void sendLoginPromptRegistered() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);
            when(loginService.isCommandAllowed("/help")).thenReturn(false);
            when(config.isGuiModeEnabled()).thenReturn(false);
            when(loginService.isRegistered(playerUuid)).thenReturn(true);

            PlayerCommandPreprocessEvent event = new PlayerCommandPreprocessEvent(player, "/help");

            listener.onPlayerCommand(event);

            assertThat(event.isCancelled()).isTrue();
            // See OnPlayerChatExtended#sendPromptRegistered() above -- the text-prompt branch
            // now schedules onto the main thread the same way the GUI branch already did.
            ArgumentCaptor<Runnable> captor = ArgumentCaptor.forClass(Runnable.class);
            verify(entityTasks).run(captor.capture());
            captor.getValue().run();
            verify(player).sendMessage(any(Component.class));
        }
    }

    @Nested
    @DisplayName("sendLoginPrompt text-mode dispatch race")
    class SendLoginPromptTextModeCallback {

        /**
         * Blocks a chat message while GUI mode is disabled (routing through the text-prompt
         * branch of {@link LoginProtectionListener#presentCredentialPrompt}) and captures the
         * scheduled Runnable without invoking it, so each test below can choose what state
         * (online/offline, logged-in/not) the queued callback observes when it finally runs on
         * the main thread -- mirroring {@link SendLoginPromptGuiModeCallback#captureReopenTask}
         * for the GUI branch.
         */
        private Runnable captureTextPromptTask() {
            when(config.isGuiModeEnabled()).thenReturn(false);
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);
            when(loginService.isRegistered(playerUuid)).thenReturn(true);

            AsyncPlayerChatEvent event = new AsyncPlayerChatEvent(false, player, "message", java.util.Collections.emptySet());
            listener.onPlayerChat(event);

            ArgumentCaptor<Runnable> captor = ArgumentCaptor.forClass(Runnable.class);
            verify(entityTasks).run(captor.capture());
            return captor.getValue();
        }

        @Test
        void skipsReplacedConnection() {
            Runnable task = captureTextPromptTask();
            Player replacement = UltiLoginTestHelper.createMockPlayer("TestPlayer", playerUuid);
            when(mockServer.getPlayer(playerUuid)).thenReturn(replacement);
            assertThat(player.isOnline()).isTrue();

            task.run();

            verify(player, never()).sendMessage(any(Component.class));
            verify(replacement, never()).sendMessage(any(Component.class));
        }

        @Test
        @DisplayName("Should not send the prompt if the player went offline before the queued task ran")
        void skipsWhenOffline() {
            Runnable task = captureTextPromptTask();
            when(player.isOnline()).thenReturn(false);

            task.run();

            verify(player, never()).sendMessage(any(Component.class));
        }

        @Test
        @DisplayName("Should not send the prompt if the player became logged in (e.g. force-logged-in) before the queued task ran")
        void skipsWhenAlreadyLoggedIn() {
            Runnable task = captureTextPromptTask();
            when(loginService.isLoggedIn(playerUuid)).thenReturn(true);

            task.run();

            verify(player, never()).sendMessage(any(Component.class));
        }

        @Test
        @DisplayName("Should still send the prompt in the normal case where nothing changed before the queued task ran")
        void sendsNormally() {
            Runnable task = captureTextPromptTask();

            task.run();

            verify(player).sendMessage(any(Component.class));
        }
    }

    /**
     * UltiKits/UltiLogin#41: an unauthenticated player who rides without steering is carried by the
     * vehicle, and {@link PlayerMoveEvent} is not fired for that motion (Paper fires it only for the
     * controlling rider), measured on a real server. An unauthenticated player therefore rides
     * nothing: a mount is refused, a vehicle restored after the join is left one tick later, and a
     * moving vehicle drops an unauthenticated passenger.
     */
    @Nested
    @DisplayName("an unauthenticated player rides nothing (UltiKits/UltiLogin#41)")
    class UnauthenticatedPassenger {

        private org.bukkit.entity.Minecart cart;

        @BeforeEach
        void setUpCart() {
            cart = mock(org.bukkit.entity.Minecart.class);
        }

        @Test
        @DisplayName("mounting a vehicle is refused while not logged in")
        void mountRefused() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);
            org.bukkit.event.entity.EntityMountEvent event = new org.bukkit.event.entity.EntityMountEvent(player, cart);

            new MountProtectionListener(listener).onEntityMount(event);

            assertThat(event.isCancelled()).isTrue();
        }

        @Test
        @DisplayName("mounting is allowed once logged in")
        void mountAllowedWhenLoggedIn() {
            when(loginService.isLoggedIn(playerUuid)).thenReturn(true);
            org.bukkit.event.entity.EntityMountEvent event = new org.bukkit.event.entity.EntityMountEvent(player, cart);

            new MountProtectionListener(listener).onEntityMount(event);

            assertThat(event.isCancelled()).isFalse();
        }

        @Test
        @DisplayName("a mob mounting is none of this module's business")
        void nonPlayerMountIgnored() {
            org.bukkit.entity.Zombie zombie = mock(org.bukkit.entity.Zombie.class);
            org.bukkit.event.entity.EntityMountEvent event = new org.bukkit.event.entity.EntityMountEvent(zombie, cart);

            new MountProtectionListener(listener).onEntityMount(event);

            assertThat(event.isCancelled()).isFalse();
        }

        @Test
        @DisplayName("a moving vehicle drops its unauthenticated passenger and keeps a logged-in one")
        void movingVehicleDropsUnauthenticatedPassenger() {
            Player loggedIn = UltiLoginTestHelper.createMockPlayer("Driver", UUID.randomUUID());
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);
            when(loginService.isLoggedIn(loggedIn.getUniqueId())).thenReturn(true);
            when(cart.getPassengers()).thenReturn(java.util.Arrays.<org.bukkit.entity.Entity>asList(loggedIn, player));
            org.bukkit.Location from = mock(org.bukkit.Location.class);
            org.bukkit.Location to = mock(org.bukkit.Location.class);

            listener.onVehicleMove(new org.bukkit.event.vehicle.VehicleMoveEvent(cart, from, to));

            verify(cart).removePassenger(player);
            verify(cart, never()).removePassenger(loggedIn);
        }

        @Test
        @DisplayName("one tick after joining, a player still riding and not logged in is dismounted")
        void joinDismountsTheRestoredVehicle() {
            when(config.isGuiModeEnabled()).thenReturn(false);
            listener.onPlayerJoin(new PlayerJoinEvent(player, "join message"));
            ArgumentCaptor<Runnable> captor = ArgumentCaptor.forClass(Runnable.class);
            verify(entityTasks).runLater(eq(Ticks.of(1)), captor.capture());
            when(player.isOnline()).thenReturn(true);
            when(player.isInsideVehicle()).thenReturn(true);
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);

            captor.getValue().run();

            verify(player).leaveVehicle();
        }

        @Test
        @DisplayName("one tick after joining, a player logged in by their session keeps their seat")
        void joinKeepsTheSeatOfALoggedInPlayer() {
            when(config.isGuiModeEnabled()).thenReturn(false);
            listener.onPlayerJoin(new PlayerJoinEvent(player, "join message"));
            ArgumentCaptor<Runnable> captor = ArgumentCaptor.forClass(Runnable.class);
            verify(entityTasks).runLater(eq(Ticks.of(1)), captor.capture());
            when(player.isOnline()).thenReturn(true);
            when(player.isInsideVehicle()).thenReturn(true);
            when(loginService.isLoggedIn(playerUuid)).thenReturn(true);

            captor.getValue().run();

            verify(player, never()).leaveVehicle();

            // Logging out on the same connection must now block a new mount.
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);
            var mount = new org.bukkit.event.entity.EntityMountEvent(player, cart);
            listener.protectMount(player, mount);
            assertThat(mount.isCancelled()).isTrue();
        }
    }

    @Nested
    @DisplayName("onPlayerJoin GUI-mode delayed callback (refusal path: unauthenticated join popup)")
    class OnPlayerJoinGuiModeCallback {

        /**
         * Triggers onPlayerJoin with GUI mode enabled, captures the Runnable scheduled via
         * runTaskLater without invoking it, so each test below can choose which tick's state
         * (online/offline, logged-in/not, session valid/not) the delayed task observes when it
         * finally runs -- the ArgumentCaptor<Runnable> capture-and-invoke idiom used for this
         * ecosystem's anonymous BukkitRunnable scheduler callbacks.
         */
        private Runnable captureDelayedTask() {
            when(config.isGuiModeEnabled()).thenReturn(true);

            listener.onPlayerJoin(new PlayerJoinEvent(player, "join message"));

            ArgumentCaptor<Runnable> captor = ArgumentCaptor.forClass(Runnable.class);
            verify(entityTasks).runLater(eq(Ticks.of(20)), captor.capture());
            return captor.getValue();
        }

        @Test
        void skipsReplacedConnection() {
            Runnable task = captureDelayedTask();
            Player replacement = UltiLoginTestHelper.createMockPlayer("TestPlayer", playerUuid);
            when(mockServer.getPlayer(playerUuid)).thenReturn(replacement);
            assertThat(player.isOnline()).isTrue();

            try (MockedStatic<LoginGUIPage> loginGui = mockStatic(LoginGUIPage.class);
                 MockedStatic<RegisterGUIPage> registerGui = mockStatic(RegisterGUIPage.class)) {
                task.run();

                loginGui.verifyNoInteractions();
                registerGui.verifyNoInteractions();
            }
        }

        @Test
        @DisplayName("Should schedule the GUI-open task with a 1-second (20-tick) delay when GUI mode is enabled")
        void schedulesDelayedTaskWithOneSecondDelay() {
            Runnable task = captureDelayedTask();

            assertThat(task).isNotNull();
        }

        @Test
        @DisplayName("Should not open a GUI when the player went offline before the delayed task ran")
        void skipsWhenOffline() {
            Runnable task = captureDelayedTask();
            when(player.isOnline()).thenReturn(false);

            try (MockedStatic<LoginGUIPage> loginGui = mockStatic(LoginGUIPage.class);
                 MockedStatic<RegisterGUIPage> registerGui = mockStatic(RegisterGUIPage.class)) {
                task.run();

                loginGui.verifyNoInteractions();
                registerGui.verifyNoInteractions();
            }
        }

        @Test
        @DisplayName("Should not reopen a GUI when the player already logged in before the delayed task ran")
        void skipsWhenAlreadyLoggedIn() {
            Runnable task = captureDelayedTask();
            when(loginService.isLoggedIn(playerUuid)).thenReturn(true);

            try (MockedStatic<LoginGUIPage> loginGui = mockStatic(LoginGUIPage.class);
                 MockedStatic<RegisterGUIPage> registerGui = mockStatic(RegisterGUIPage.class)) {
                task.run();

                loginGui.verifyNoInteractions();
                registerGui.verifyNoInteractions();
            }
        }

        @Test
        @DisplayName("Should not open a GUI when the player already gained a valid session before the delayed task ran")
        void skipsWhenSessionValid() {
            Runnable task = captureDelayedTask();
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);
            when(loginService.hasValidSession(player)).thenReturn(true);

            try (MockedStatic<LoginGUIPage> loginGui = mockStatic(LoginGUIPage.class);
                 MockedStatic<RegisterGUIPage> registerGui = mockStatic(RegisterGUIPage.class)) {
                task.run();

                loginGui.verifyNoInteractions();
                registerGui.verifyNoInteractions();
            }
        }

        @Test
        @DisplayName("Should open the login GUI for a registered player once the delayed task runs")
        void opensLoginGuiForRegistered() {
            Runnable task = captureDelayedTask();
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);
            when(loginService.hasValidSession(player)).thenReturn(false);
            when(loginService.isRegistered(playerUuid)).thenReturn(true);

            try (MockedStatic<LoginGUIPage> loginGui = mockStatic(LoginGUIPage.class);
                 MockedStatic<RegisterGUIPage> registerGui = mockStatic(RegisterGUIPage.class)) {
                task.run();

                loginGui.verify(() -> LoginGUIPage.open(player, UltiLoginTestHelper.getMockPlugin(), loginService));
                registerGui.verifyNoInteractions();
            }
        }

        @Test
        @DisplayName("F3: should not open the number pad for an account created on the web (no game password)")
        void skipsNumberPadForWebAccount() {
            Runnable task = captureDelayedTask();
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);
            when(loginService.hasValidSession(player)).thenReturn(false);
            when(loginService.isRegistered(playerUuid)).thenReturn(true);
            when(loginService.hasNoGamePassword(playerUuid)).thenReturn(true);

            try (MockedStatic<LoginGUIPage> loginGui = mockStatic(LoginGUIPage.class);
                 MockedStatic<RegisterGUIPage> registerGui = mockStatic(RegisterGUIPage.class)) {
                task.run();

                loginGui.verifyNoInteractions();
                registerGui.verifyNoInteractions();
            }
        }

        @Test
        @DisplayName("Should open the register GUI for an unregistered player once the delayed task runs")
        void opensRegisterGuiForUnregistered() {
            Runnable task = captureDelayedTask();
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);
            when(loginService.hasValidSession(player)).thenReturn(false);
            when(loginService.isRegistered(playerUuid)).thenReturn(false);

            try (MockedStatic<LoginGUIPage> loginGui = mockStatic(LoginGUIPage.class);
                 MockedStatic<RegisterGUIPage> registerGui = mockStatic(RegisterGUIPage.class)) {
                task.run();

                registerGui.verify(() -> RegisterGUIPage.open(player, UltiLoginTestHelper.getMockPlugin(), loginService));
                loginGui.verifyNoInteractions();
            }
        }
    }

    @Nested
    @DisplayName("sendLoginPrompt GUI-mode reopen callback (refusal path: reprompt after a blocked action)")
    class SendLoginPromptGuiModeCallback {

        /**
         * Blocks a chat message while GUI mode is enabled (which routes through the private
         * sendLoginPrompt -> Bukkit.getScheduler().runTask(...) reopen path) and captures the
         * scheduled Runnable without invoking it.
         */
        private Runnable captureReopenTask() {
            when(config.isGuiModeEnabled()).thenReturn(true);
            when(loginService.isLoggedIn(playerUuid)).thenReturn(false);

            AsyncPlayerChatEvent event = new AsyncPlayerChatEvent(false, player, "message", java.util.Collections.emptySet());
            listener.onPlayerChat(event);

            ArgumentCaptor<Runnable> captor = ArgumentCaptor.forClass(Runnable.class);
            verify(entityTasks).run(captor.capture());
            return captor.getValue();
        }

        @Test
        void skipsReplacedConnection() {
            Runnable task = captureReopenTask();
            Player replacement = UltiLoginTestHelper.createMockPlayer("TestPlayer", playerUuid);
            when(mockServer.getPlayer(playerUuid)).thenReturn(replacement);
            assertThat(player.isOnline()).isTrue();

            try (MockedStatic<LoginGUIPage> loginGui = mockStatic(LoginGUIPage.class);
                 MockedStatic<RegisterGUIPage> registerGui = mockStatic(RegisterGUIPage.class)) {
                task.run();

                loginGui.verifyNoInteractions();
                registerGui.verifyNoInteractions();
            }
        }

        @Test
        @DisplayName("Should schedule an immediate GUI reopen task when chat is blocked in GUI mode")
        void schedulesReopenTask() {
            Runnable task = captureReopenTask();

            assertThat(task).isNotNull();
        }

        @Test
        @DisplayName("Should not reopen the GUI if the player went offline before the reopen task ran")
        void skipsWhenOffline() {
            Runnable task = captureReopenTask();
            when(player.isOnline()).thenReturn(false);

            try (MockedStatic<LoginGUIPage> loginGui = mockStatic(LoginGUIPage.class);
                 MockedStatic<RegisterGUIPage> registerGui = mockStatic(RegisterGUIPage.class)) {
                task.run();

                loginGui.verifyNoInteractions();
                registerGui.verifyNoInteractions();
            }
        }

        @Test
        @DisplayName("Should not reopen the GUI if the player became logged in before the reopen task ran")
        void skipsWhenLoggedInByRunTime() {
            Runnable task = captureReopenTask();
            when(loginService.isLoggedIn(playerUuid)).thenReturn(true);

            try (MockedStatic<LoginGUIPage> loginGui = mockStatic(LoginGUIPage.class);
                 MockedStatic<RegisterGUIPage> registerGui = mockStatic(RegisterGUIPage.class)) {
                task.run();

                loginGui.verifyNoInteractions();
                registerGui.verifyNoInteractions();
            }
        }

        @Test
        @DisplayName("Should reopen the login GUI for a registered player when the reopen task runs")
        void reopensLoginGuiForRegistered() {
            Runnable task = captureReopenTask();
            when(loginService.isRegistered(playerUuid)).thenReturn(true);

            try (MockedStatic<LoginGUIPage> loginGui = mockStatic(LoginGUIPage.class);
                 MockedStatic<RegisterGUIPage> registerGui = mockStatic(RegisterGUIPage.class)) {
                task.run();

                loginGui.verify(() -> LoginGUIPage.open(player, UltiLoginTestHelper.getMockPlugin(), loginService));
                registerGui.verifyNoInteractions();
            }
        }

        @Test
        @DisplayName("F3: an account created on the web gets the /panel hint instead of the number pad")
        void webAccountGetsPanelHintInsteadOfNumberPad() {
            Runnable task = captureReopenTask();
            when(loginService.isRegistered(playerUuid)).thenReturn(true);
            when(loginService.hasNoGamePassword(playerUuid)).thenReturn(true);

            try (MockedStatic<LoginGUIPage> loginGui = mockStatic(LoginGUIPage.class);
                 MockedStatic<RegisterGUIPage> registerGui = mockStatic(RegisterGUIPage.class)) {
                task.run();

                loginGui.verifyNoInteractions();
                registerGui.verifyNoInteractions();
            }
            verify(player).sendMessage(backupPrompt());
        }

        @Test
        @DisplayName("Should reopen the register GUI for an unregistered player when the reopen task runs")
        void reopensRegisterGuiForUnregistered() {
            Runnable task = captureReopenTask();
            when(loginService.isRegistered(playerUuid)).thenReturn(false);

            try (MockedStatic<LoginGUIPage> loginGui = mockStatic(LoginGUIPage.class);
                 MockedStatic<RegisterGUIPage> registerGui = mockStatic(RegisterGUIPage.class)) {
                task.run();

                registerGui.verify(() -> RegisterGUIPage.open(player, UltiLoginTestHelper.getMockPlugin(), loginService));
                loginGui.verifyNoInteractions();
            }
        }
    }
}
