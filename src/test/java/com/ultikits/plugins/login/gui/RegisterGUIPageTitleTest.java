package com.ultikits.plugins.login.gui;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.time.TestTime;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.InventoryView;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("RegisterGUIPage title follows the stage (UltiKits/UltiLogin#25)")
@UltiToolsTest(value = UltiLogin.class, config = {
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "gui-mode.enabled", value = "true"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "gui-mode.password-length", value = "4"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "gui-mode.title-register",
                value = "'&6Set Password'"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "gui-mode.title-confirm",
                value = "'&6Confirm Password'")
})
class RegisterGUIPageTitleTest {
    private static final int[] DIGITS_1234 = {12, 13, 14, 21};
    private static final int[] DIGITS_1235 = {12, 13, 14, 22};
    private static final int[] DIGITS_1111 = {12, 12, 12, 12};
    private static final Component REGISTER_TITLE = Component.text("Set Password", TextColor.color(0x243651));
    private static final Component CONFIRM_TITLE = Component.text("Confirm Password", TextColor.color(0x243651));

    @Autowired private LoginService service;

    @Test
    void registersWithZero(ServerMock server) {
        PlayerMock player = openPage(server, "ZeroDigit");
        int[] digits = {40, 12, 40, 13};
        type(server, player, digits);
        assertThat(player.getOpenInventory().title()).isEqualTo(CONFIRM_TITLE);
        type(server, player, digits);
        assertRegisteredWithPassword(player, "0102");
    }

    @Test
    void opensWithTheRegistrationTitle(ServerMock server) {
        PlayerMock player = openPage(server, "RegisterTitle");
        assertThat(player.getOpenInventory().title()).isEqualTo(REGISTER_TITLE);
    }

    @Test
    void confirmationStageShowsTheConfirmationTitle(ServerMock server) {
        PlayerMock player = openPage(server, "ConfirmTitle");
        InventoryView first = player.getOpenInventory();

        type(server, player, DIGITS_1234);

        InventoryView confirmation = player.getOpenInventory();
        assertThat(confirmation.title()).isEqualTo(CONFIRM_TITLE);
        assertThat(CredentialGuiPage.owns(player, first.getTopInventory())).isFalse();
        assertThat(CredentialGuiPage.owns(player, confirmation.getTopInventory())).isTrue();
        new TestTime(server).advanceTicks(10);
        assertThat(player.getOpenInventory().getTopInventory()).isSameAs(confirmation.getTopInventory());
    }

    @Test
    void reopeningKeepsTheEnteredPassword(ServerMock server) {
        PlayerMock player = openPage(server, "MatchingTitle");
        type(server, player, DIGITS_1234);
        type(server, player, DIGITS_1234);

        assertRegisteredWithPassword(player, "1234");
    }

    @Test
    void recordsRepeatedDigitsDuringBothRegistrationStages(ServerMock server) {
        PlayerMock player = openPage(server, "RepeatedTitle");
        InventoryView first = player.getOpenInventory();
        type(server, player, DIGITS_1111);

        assertThat(player.getOpenInventory().title()).isEqualTo(CONFIRM_TITLE);
        assertThat(player.getOpenInventory().getTopInventory()).isNotSameAs(first.getTopInventory());
        type(server, player, DIGITS_1111);

        assertRegisteredWithPassword(player, "1111");
    }

    @Test
    void mismatchReturnsToTheRegistrationTitle(ServerMock server) {
        PlayerMock player = openPage(server, "MismatchTitle");
        type(server, player, DIGITS_1234);
        type(server, player, DIGITS_1235);

        assertThat(player.getOpenInventory().title()).isEqualTo(REGISTER_TITLE);
        assertThat(service.isRegistered(player.getUniqueId())).isFalse();
    }

    private static PlayerMock openPage(ServerMock server, String name) {
        PlayerMock player = server.addPlayer(name);
        new TestTime(server).advanceTicks(20);
        return player;
    }

    private static void type(ServerMock server, PlayerMock player, int... rawSlots) {
        var time = new TestTime(server);
        for (int rawSlot : rawSlots) {
            InventoryView view = player.getOpenInventory();
            var event = new InventoryClickEvent(view, InventoryType.SlotType.CONTAINER,
                    rawSlot, ClickType.LEFT, InventoryAction.PICKUP_ALL);
            server.getPluginManager().callEvent(event);
            assertThat(event.isCancelled()).isTrue();
            time.advanceTicks(2);
        }
        time.advanceTicks(4);
    }

    private void assertRegisteredWithPassword(PlayerMock player, String password) {
        assertThat(service.isRegistered(player.getUniqueId())).isTrue();
        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
        service.invalidateSession(player.getUniqueId());
        assertThat(service.login(player, password).isSuccess()).isTrue();
    }
}
