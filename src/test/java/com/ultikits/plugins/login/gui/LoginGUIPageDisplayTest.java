package com.ultikits.plugins.login.gui;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.time.TestTime;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType.SlotType;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(value = UltiLogin.class, config = {
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "gui-mode.enabled", value = "true"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "gui-mode.password-length", value = "4")})
class LoginGUIPageDisplayTest {
    private static final int DISPLAY_SLOT = 4;

    @Autowired private UltiLogin module;
    @Autowired private LoginService loginService;

    @Test
    void fillsOneGlyphPerDigit(ServerMock server) {
        InventoryView view = openReturningPlayer(server).getOpenInventory();
        click(server, view, 10);
        assertThat(maskedLine(view)).isEqualTo("● ○ ○ ○");
        click(server, view, 11, 12);
        assertThat(maskedLine(view)).isEqualTo("● ● ● ○");
    }

    @Test
    void showsAllFilledBeforeTheAutomaticSubmit(ServerMock server) {
        PlayerMock player = openReturningPlayer(server);
        InventoryView view = player.getOpenInventory();
        click(server, view, 10, 11, 12, 19);
        assertThat(maskedLine(view)).isEqualTo("● ● ● ●");

        TestTime time = new TestTime(server);
        time.advanceTicks(4);
        assertThat(loginService.isLoggedIn(player.getUniqueId())).isFalse();
        time.advanceTicks(1);
        assertThat(loginService.isLoggedIn(player.getUniqueId())).isTrue();
    }

    private PlayerMock openReturningPlayer(ServerMock server) {
        PlayerMock player = server.addPlayer("Returning");
        assertThat(loginService.register(player, "1234")).isTrue();
        loginService.invalidateSession(player.getUniqueId());
        new LoginGUIPage(player, module, loginService).open();
        assertThat(CredentialGuiPage.owns(player, player.getOpenInventory().getTopInventory())).isTrue();
        return player;
    }

    private static void click(ServerMock server, InventoryView view, int... rawSlots) {
        for (int rawSlot : rawSlots) {
            InventoryClickEvent event = new InventoryClickEvent(view, SlotType.CONTAINER, rawSlot,
                    ClickType.LEFT, InventoryAction.PICKUP_ALL);
            server.getPluginManager().callEvent(event);
            assertThat(event.isCancelled()).isTrue();
        }
    }

    private static String maskedLine(InventoryView view) {
        ItemStack display = view.getTopInventory().getItem(DISPLAY_SLOT);
        assertThat(display).as("display item in slot %d", DISPLAY_SLOT).isNotNull();
        return PlainTextComponentSerializer.plainText().serialize(display.getItemMeta().lore().get(1));
    }
}
