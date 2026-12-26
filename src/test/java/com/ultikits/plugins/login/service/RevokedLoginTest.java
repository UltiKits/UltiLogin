package com.ultikits.plugins.login.service;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.EntityType;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

/** What a player is doing when their login is revoked ends there. */
@DisplayName("a revoked login ends what the player is doing")
@UltiToolsTest(value = UltiLogin.class, config = @ConfigOverride(module = UltiLogin.class,
        entity = LoginConfig.class, key = "gui-mode.enabled", value = "false"))
class RevokedLoginTest {
    private static final String PASSWORD = "ExampleOld7";

    @Autowired private LoginService service;
    private final Listener recorder = new Listener() { };

    @AfterEach
    void unregister() {
        HandlerList.unregisterAll(recorder);
    }

    @Test
    @DisplayName("an open container closes while the player still counts as logged in")
    void openContainer(ServerMock server) {
        PlayerMock player = loggedIn(server, "RevokedChest");
        // Items on the cursor go back to the inventory or to the ground, which needs a logged-in player.
        List<Boolean> loggedInAtClose = new ArrayList<>();
        server.getPluginManager().registerEvent(InventoryCloseEvent.class, recorder, EventPriority.NORMAL,
                (listener, event) -> loggedInAtClose.add(service.isLoggedIn(player.getUniqueId())),
                server.getPluginManager().getPlugin("UltiTools"));
        player.openInventory(Bukkit.createInventory(null, InventoryType.ANVIL));
        loggedInAtClose.clear();
        assertThat(player.getOpenInventory().getType()).as("control").isEqualTo(InventoryType.ANVIL);

        assertThat(service.changePassword(player.getUniqueId(), PASSWORD, "ExampleNew7")).isTrue();

        assertThat(service.isLoggedIn(player.getUniqueId())).isFalse();
        assertThat(player.getOpenInventory().getType()).isNotEqualTo(InventoryType.ANVIL);
        assertThat(loggedInAtClose).containsExactly(true);
    }

    @Test
    @DisplayName("an item in use is put down")
    void itemInUse(ServerMock server) {
        // MockBukkit does not connect the item in use with a player's inventory.
        AtomicBoolean drawn = new AtomicBoolean(true);
        PlayerMock player = new PlayerMock(server, "RevokedBow", UUID.randomUUID()) {
            @Override
            public void clearActiveItem() {
                drawn.set(false);
            }
        };
        server.addPlayer(player);
        assertThat(service.register(player, PASSWORD)).isTrue();
        assertThat(drawn).as("control: registering does not put it down").isTrue();

        service.invalidateSession(player.getUniqueId());

        assertThat(drawn).isFalse();
    }

    @Test
    @DisplayName("a spectator is back in their own view")
    void spectatedView(ServerMock server) {
        PlayerMock player = loggedIn(server, "RevokedView");
        player.setGameMode(GameMode.SPECTATOR);
        player.setSpectatorTarget(player.getWorld().spawnEntity(player.getLocation(), EntityType.COW));
        assertThat(player.getSpectatorTarget()).as("control").isNotNull();

        service.invalidateSession(player.getUniqueId());

        assertThat(player.getSpectatorTarget()).isNull();
    }

    private PlayerMock loggedIn(ServerMock server, String name) {
        PlayerMock player = server.addPlayer(name);
        assertThat(service.register(player, PASSWORD)).isTrue();
        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
        return player;
    }
}
