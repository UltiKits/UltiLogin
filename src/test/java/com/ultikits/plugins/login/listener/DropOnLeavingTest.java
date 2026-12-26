package com.ultikits.plugins.login.listener;

import com.ultikits.plugins.login.ConnectedPlayer;
import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import org.bukkit.Material;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;

import static org.assertj.core.api.Assertions.assertThat;

/** Items the server drops for a player who has left land on the ground. */
@DisplayName("items dropped while a player leaves")
@UltiToolsTest(value = UltiLogin.class, config = {
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "gui-mode.enabled", value = "false"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "session-enabled", value = "false")})
class DropOnLeavingTest {
    @Autowired private LoginService service;

    @Test
    @DisplayName("the drop of a logged-in player whose connection has ended goes ahead")
    void afterLeaving(ServerMock server) {
        ConnectedPlayer player = ConnectedPlayer.join(server, "Leaving");
        assertThat(service.register(player, "ExampleNew7")).isTrue();
        assertThat(dropCancelled(server, player)).isFalse();

        player.connectionEnded();
        player.disconnect();
        assertThat(service.isLoggedIn(player.getUniqueId())).isFalse();
        assertThat(dropCancelled(server, player)).isFalse();
    }

    @Test
    @DisplayName("a connected player who has not logged in still cannot drop items")
    void whileWaiting(ServerMock server) {
        assertThat(dropCancelled(server, ConnectedPlayer.join(server, "Waiting"))).isTrue();
    }

    private static boolean dropCancelled(ServerMock server, ConnectedPlayer player) {
        var item = player.getWorld().dropItem(player.getLocation(), new ItemStack(Material.STONE));
        var event = new PlayerDropItemEvent(player, item);
        server.getPluginManager().callEvent(event);
        return event.isCancelled();
    }
}
