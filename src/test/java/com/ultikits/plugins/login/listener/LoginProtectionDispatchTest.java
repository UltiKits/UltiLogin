package com.ultikits.plugins.login.listener;

import com.ultikits.plugins.login.ConnectedPlayer;
import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.destroystokyo.paper.event.player.PlayerPickupExperienceEvent;
import com.destroystokyo.paper.event.player.PlayerRecipeBookClickEvent;
import com.destroystokyo.paper.event.player.PlayerStartSpectatingEntityEvent;
import io.papermc.paper.event.player.PlayerOpenSignEvent;
import io.papermc.paper.event.player.PlayerPickBlockEvent;
import io.papermc.paper.event.player.PlayerPickEntityEvent;
import io.papermc.paper.event.player.PlayerSwapWithEquipmentSlotEvent;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import io.papermc.paper.event.world.WorldGameRuleChangeEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Sign;
import org.bukkit.block.sign.Side;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Boat;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LeashHitch;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Painting;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerEditBookEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPickupArrowEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.util.Vector;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@UltiToolsTest(value = UltiLogin.class, config = @ConfigOverride(module = UltiLogin.class,
        entity = LoginConfig.class, key = "gui-mode.enabled", value = "false"))
class LoginProtectionDispatchTest {
    @Autowired private UltiLogin module;
    @Autowired private LoginService loginService;

    @Test
    void playerActionsAreBlockedUntilAuthenticationAndAgainAfterInvalidation(ServerMock server) {
        PlayerMock player = ConnectedPlayer.join(server, "Protected");
        PlayerMock peer = server.addPlayer("Control");
        assertThat(loginService.register(peer, "ControlExample7")).isTrue();

        assertActions(server, player, peer, true);
        assertThat(loginService.register(player, "ProtectedExample7")).isTrue();
        assertActions(server, player, peer, false);
        loginService.invalidateSession(player.getUniqueId());
        assertActions(server, player, peer, true);
    }

    @Test
    void commandAllowlistUsesReloadedValuesWithoutRejoining(ServerMock server) throws IOException {
        PlayerMock player = ConnectedPlayer.join(server, "Reloading");
        assertThat(dispatch(server, new PlayerCommandPreprocessEvent(player, "/help")).isCancelled()).isTrue();
        assertThat(dispatch(server, new PlayerCommandPreprocessEvent(player, "/login test")).isCancelled()).isFalse();

        var file = Path.of(module.getResourceFolderPath(), LoginConfig.CONFIG_FILE).toFile();
        var yaml = YamlConfiguration.loadConfiguration(file);
        List<String> original = yaml.getStringList("allowed-commands");
        yaml.set("allowed-commands", List.of("help"));
        yaml.save(file);
        try {
            module.reloadSelf();
            assertThat(dispatch(server, new PlayerCommandPreprocessEvent(player, "/help")).isCancelled()).isFalse();
            assertThat(dispatch(server, new PlayerCommandPreprocessEvent(player, "/login test")).isCancelled()).isTrue();
        } finally {
            yaml.set("allowed-commands", original);
            yaml.save(file);
            module.reloadSelf();
        }
    }

    @Test
    void specialisedEntryPointsStayBlockedEvenWhenTheyHaveTheirOwnHandlerLists(ServerMock server) {
        PlayerMock player = ConnectedPlayer.join(server, "Specialised");
        Location location = player.getLocation();
        var world = player.getWorld();
        var stand = (ArmorStand) world.spawnEntity(location, EntityType.ARMOR_STAND);
        ItemStack stack = new ItemStack(Material.STONE);
        Block block = location.getBlock();
        block.setType(Material.OAK_SIGN);
        Sign sign = (Sign) block.getState();
        var book = (BookMeta) new ItemStack(Material.WRITTEN_BOOK).getItemMeta();
        List<Component> lines = List.of(Component.text("Fixture"), Component.empty(), Component.empty(), Component.empty());

        assertThat(dispatch(server, new EntityMountEvent(player, stand)).isCancelled()).isFalse();
        new TestTime(server).advanceTicks(1);

        assertSpecialisedActions(server, player, stand, stack, block, sign, book, lines, true);
        assertThat(loginService.register(player, "SpecialisedExample7")).isTrue();
        assertSpecialisedActions(server, player, stand, stack, block, sign, book, lines, false);
    }

    @Test
    void attacksGameModeGameRulesAndSpectatingWaitForTheLogin(ServerMock server) {
        PlayerMock player = ConnectedPlayer.join(server, "Waiting");
        assertWaiting(server, player, true);
        assertThat(loginService.register(player, "WaitingExample7")).isTrue();
        assertWaiting(server, player, false);
        loginService.invalidateSession(player.getUniqueId());
        assertWaiting(server, player, true);
        player.setMetadata("NPC", new FixedMetadataValue(server.getPluginManager().getPlugin("UltiTools"), true));
        assertWaiting(server, player, false);
    }

    @Test
    void otherSourcesStillChangeGameModeGameRulesAndPositionBeforeTheLogin(ServerMock server) {
        PlayerMock player = ConnectedPlayer.join(server, "Managed");
        for (var cause : PlayerGameModeChangeEvent.Cause.values()) {
            boolean own = cause == PlayerGameModeChangeEvent.Cause.GAMEMODE_SWITCHER;
            assertThat(dispatch(server, new PlayerGameModeChangeEvent(player, GameMode.ADVENTURE, cause, null))
                    .isCancelled()).as("game mode, %s", cause).isEqualTo(own);
        }
        for (var cause : TeleportCause.values()) {
            boolean own = cause == TeleportCause.SPECTATE;
            assertThat(dispatch(server, new PlayerTeleportEvent(player, player.getLocation(), player.getLocation(), cause))
                    .isCancelled()).as("teleport, %s", cause).isEqualTo(own);
        }
        for (CommandSender sender : java.util.Arrays.asList(server.getConsoleSender(), null)) {
            assertThat(dispatch(server, new WorldGameRuleChangeEvent(player.getWorld(), sender, mock(GameRule.class), "false"))
                    .isCancelled()).as("game rule, %s", sender).isFalse();
        }
        assertThat(dispatch(server, new HangingBreakByEntityEvent(mock(Painting.class), mock(Zombie.class),
                mock(DamageSource.class))).isCancelled()).as("a painting broken by a mob").isFalse();
    }

    private static void assertWaiting(ServerMock server, PlayerMock player, boolean blocked) {
        for (Class<? extends Entity> target : List.of(Painting.class, ItemFrame.class, Boat.class, Minecart.class,
                ArmorStand.class, EnderCrystal.class, Zombie.class, Player.class)) {
            assertThat(dispatch(server, new PrePlayerAttackEntityEvent(player, mock(target), true)).isCancelled())
                    .as("attack on %s", target.getSimpleName()).isEqualTo(blocked);
        }
        for (Class<? extends Hanging> target : List.of(Painting.class, ItemFrame.class, LeashHitch.class)) {
            assertThat(dispatch(server, new HangingBreakByEntityEvent(mock(target), player, mock(DamageSource.class)))
                    .isCancelled()).as("breaking %s", target.getSimpleName()).isEqualTo(blocked);
        }
        Location here = player.getLocation();
        for (Event event : List.of(
                new PlayerPickupArrowEvent(player, mock(Item.class), mock(Arrow.class)),
                new PlayerPickupExperienceEvent(player, mock(ExperienceOrb.class)),
                new PlayerItemDamageEvent(player, new ItemStack(Material.IRON_SWORD), 1, 1),
                new PlayerGameModeChangeEvent(player, GameMode.SPECTATOR,
                        PlayerGameModeChangeEvent.Cause.GAMEMODE_SWITCHER, null),
                new WorldGameRuleChangeEvent(player.getWorld(), player, mock(GameRule.class), "false"),
                new PlayerTeleportEvent(player, here, here, TeleportCause.SPECTATE),
                new PlayerStartSpectatingEntityEvent(player, player, mock(Zombie.class)))) {
            dispatch(server, event);
            assertThat(((Cancellable) event).isCancelled()).as(event.getEventName()).isEqualTo(blocked);
        }
    }

    private static void assertSpecialisedActions(ServerMock server, PlayerMock player, ArmorStand stand,
            ItemStack stack, Block block, Sign sign, BookMeta book, List<Component> lines, boolean blocked) {
        for (Event event : List.of(
                new EntityMountEvent(player, stand),
                new PlayerRecipeBookClickEvent(player, NamespacedKey.minecraft("stick"), false),
                new PlayerPickBlockEvent(player, block, stack, false, 0, 1),
                new PlayerPickEntityEvent(player, stand, stack, false, 0, 1),
                new PlayerOpenSignEvent(player, sign, Side.FRONT, PlayerOpenSignEvent.Cause.PLUGIN),
                new SignChangeEvent(block, player, lines, Side.FRONT),
                new PlayerInteractAtEntityEvent(player, stand, new Vector(), EquipmentSlot.HAND),
                new PlayerArmorStandManipulateEvent(player, stand, stack, ItemStack.empty(), EquipmentSlot.HAND,
                        EquipmentSlot.HAND),
                new PlayerEditBookEvent(player, 0, book, book, true),
                new PlayerSwapHandItemsEvent(player, stack, ItemStack.empty()),
                new PlayerSwapWithEquipmentSlotEvent(player, stack, EquipmentSlot.HEAD, ItemStack.empty()))) {
            dispatch(server, event);
            assertThat(((Cancellable) event).isCancelled()).as(event.getEventName()).isEqualTo(blocked);
        }
    }

    @SuppressWarnings("removal")
    private static void assertActions(ServerMock server, PlayerMock player, PlayerMock peer, boolean blocked) {
        Location from = player.getLocation();
        Location to = from.clone().add(1, 0, 0);
        PlayerMoveEvent move = dispatch(server, new PlayerMoveEvent(player, from, to));
        assertThat(move.getTo()).as("movement destination").isEqualTo(blocked ? from : to);

        Block block = from.getBlock();
        block.setType(Material.STONE);
        ItemStack stack = new ItemStack(Material.STONE);
        Item item = player.getWorld().dropItem(from, stack);
        for (Event event : List.of(
                new PlayerCommandPreprocessEvent(player, "/say protected probe"),
                new BlockBreakEvent(block, player),
                new BlockPlaceEvent(block, block.getState(), block, stack, player, true, EquipmentSlot.HAND),
                new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, stack, block, BlockFace.UP,
                        EquipmentSlot.HAND),
                new PlayerInteractEntityEvent(player, peer, EquipmentSlot.HAND),
                new PlayerDropItemEvent(player, item),
                new EntityPickupItemEvent(player, item, 0),
                new EntityDamageEvent(player, EntityDamageEvent.DamageCause.FALL, 1.0),
                new EntityDamageByEntityEvent(player, peer, EntityDamageEvent.DamageCause.ENTITY_ATTACK, 1.0),
                new InventoryOpenEvent(player.getOpenInventory()))) {
            dispatch(server, event);
            assertThat(((Cancellable) event).isCancelled()).as(event.getEventName()).isEqualTo(blocked);
        }
        assertThat(dispatch(server, new PlayerCommandPreprocessEvent(player, "/login example")).isCancelled())
                .as("login stays on the command allowlist").isFalse();
    }

    private static <E extends Event> E dispatch(ServerMock server, E event) {
        server.getPluginManager().callEvent(event);
        return event;
    }
}
