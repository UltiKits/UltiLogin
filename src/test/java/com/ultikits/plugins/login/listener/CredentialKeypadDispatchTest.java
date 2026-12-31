package com.ultikits.plugins.login.listener;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.ConfigTextDefaults;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.plugins.login.gui.CredentialGuiPage;
import com.ultikits.plugins.login.gui.LoginGUIPage;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.time.TestTime;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType.SlotType;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(value = UltiLogin.class, config = {
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "gui-mode.enabled", value = "true"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "gui-mode.password-length", value = "4")})
class CredentialKeypadDispatchTest {
    private static final int DIGIT = 12;
    private static final int DISPLAY = 49;
    private static final int LOWER = 60;

    @Autowired private UltiLogin module;
    @Autowired private LoginService service;

    @Test
    void loginCountsOnlyPhysicalClicks(ServerMock server) {
        PlayerMock player = server.addPlayer("LoginClicks");
        assertThat(service.register(player, "0012")).isTrue();
        service.invalidateSession(player.getUniqueId());
        new TestTime(server).advanceTicks(20);
        assertThat(player.getOpenInventory().title()).isEqualTo(service.text(player, ConfigTextDefaults.GUI_LOGIN_TITLE).color(TextColor.color(0x243651)));
        checkDoubleClicks(server, player);
    }

    @Test
    void registrationCountsOnlyPhysicalClicks(ServerMock server) {
        PlayerMock player = server.addPlayer("RegisterClicks");
        new TestTime(server).advanceTicks(20);
        assertThat(player.getOpenInventory().title()).isEqualTo(service.text(player, ConfigTextDefaults.GUI_REGISTER_TITLE).color(TextColor.color(0x243651)));
        checkDoubleClicks(server, player);
    }

    private static void checkDoubleClicks(ServerMock server, PlayerMock player) {
        InventoryView view = player.getOpenInventory();
        var time = new TestTime(server);
        int clear = 47;
        var top = view.getTopInventory();
        assertThat(top.getItem(40).getType()).isEqualTo(Material.ENDER_PEARL);
        assertThat(top.getItem(45).getType()).isEqualTo(Material.BARRIER);
        assertThat(top.getItem(47).getType()).isEqualTo(Material.BUCKET);
        assertThat(top.getItem(49).getType()).isEqualTo(Material.PAPER);
        assertThat(top.getItem(53).getType()).isEqualTo(Material.EMERALD);
        left(server, view, DIGIT);
        for (int slot : new int[]{4, 24, 33, 42, 49}) {
            if (slot != 49) {
                assertThat(top.getItem(slot).getType()).isEqualTo(Material.GRAY_STAINED_GLASS_PANE);
            }
            left(server, view, slot);
            time.advanceTicks(2);
            assertThat(player.getOpenInventory().getTopInventory()).isSameAs(top);
            assertThat(mask(view)).isEqualTo("● ○ ○ ○");
        }
        left(server, view, clear);
        int digit = 0;
        for (int slot : new int[]{40, 12, 13, 14, 21, 22, 23, 30, 31, 32}) {
            if (digit > 0) {
                assertThat(top.getItem(slot).getType()).isEqualTo(Material.LAPIS_LAZULI);
                assertThat(top.getItem(slot).getAmount()).isEqualTo(digit);
            }
            digit++;
            left(server, view, slot);
            time.advanceTicks(2);
            left(server, view, slot);
            collect(server, view, slot);
            assertThat(mask(view)).as("digit slot %d", slot).isEqualTo("● ● ○ ○");
            left(server, view, clear);
            assertThat(mask(view)).isEqualTo("○ ○ ○ ○");
        }

        left(server, view, DIGIT);
        collect(server, view, clear);
        collect(server, view, 53); // Confirm
        collect(server, view, 45); // Exit
        time.advanceTicks(2);
        assertThat(player.getOpenInventory().getTopInventory()).isSameAs(view.getTopInventory());
        assertThat(mask(view)).isEqualTo("● ○ ○ ○");
    }

    private static void collect(ServerMock server, InventoryView view, int slot) {
        assertThat(dispatch(server, new InventoryClickEvent(view, SlotType.CONTAINER, slot,
                ClickType.DOUBLE_CLICK, InventoryAction.COLLECT_TO_CURSOR)).isCancelled()).isTrue();
    }

    @Test
    void twoClicksTwoTicksApartEnterTwoDigitsAndCancelledClickEntersNone(ServerMock server) {
        PlayerMock player = server.addPlayer("Keypad");
        new LoginGUIPage(player, module, service).open();
        InventoryView view = player.getOpenInventory();
        assertThat(CredentialGuiPage.owns(player, view.getTopInventory())).isTrue();

        assertThat(left(server, view, DIGIT).isCancelled()).isTrue();
        assertThat(mask(view)).isEqualTo("● ○ ○ ○");
        new TestTime(server).advanceTicks(2);
        assertThat(left(server, view, DIGIT).isCancelled()).isTrue();
        assertThat(mask(view)).isEqualTo("● ● ○ ○");
        assertThat(left(server, view, 13).isCancelled()).isTrue();
        assertThat(mask(view)).isEqualTo("● ● ● ○");

        Listener thirdParty = new Listener() {
            @EventHandler(priority = EventPriority.NORMAL)
            public void cancel(InventoryClickEvent event) {
                event.setCancelled(true);
            }
        };
        server.getPluginManager().registerEvents(thirdParty, MockBukkit.createMockPlugin());
        try {
            assertThat(left(server, view, DIGIT).isCancelled()).isTrue();
            assertThat(mask(view)).isEqualTo("● ● ● ○");
        } finally {
            HandlerList.unregisterAll(thirdParty);
        }
    }

    @Test
    void reopenAndCloseRetireOldIdentitiesAndContainerGesturesStayCancelled(ServerMock server) {
        PlayerMock player = server.addPlayer("Reopening");
        LoginGUIPage page = new LoginGUIPage(player, module, service);
        page.open();
        InventoryView retired = player.getOpenInventory();
        page.open();
        InventoryView current = player.getOpenInventory();
        assertThat(current.getTopInventory()).isNotSameAs(retired.getTopInventory());
        assertThat(dispatch(server, new InventoryOpenEvent(current)).isCancelled()).isFalse();
        assertThat(dispatch(server, new InventoryOpenEvent(retired)).isCancelled()).isTrue();
        assertThat(left(server, retired, DIGIT).isCancelled()).isTrue();
        assertThat(mask(current)).isEqualTo("○ ○ ○ ○");

        ItemStack stack = new ItemStack(Material.DIAMOND, 3);
        player.getInventory().setItem(0, stack);
        assertThat(left(server, current, LOWER).isCancelled()).isTrue();
        assertThat(dispatch(server, new InventoryDragEvent(current, null, stack, false,
                Map.of(LOWER, stack))).isCancelled()).isTrue();
        assertThat(dispatch(server, new InventoryClickEvent(current, SlotType.CONTAINER, DIGIT,
                ClickType.NUMBER_KEY, InventoryAction.HOTBAR_SWAP, 0)).isCancelled()).isTrue();
        collect(server, current, DIGIT);
        assertThat(mask(current)).isEqualTo("● ○ ○ ○");
        assertThat(player.getInventory().getItem(0)).isEqualTo(stack);
        assertThat(current.getTopInventory().getItem(DIGIT).getType()).isEqualTo(Material.LAPIS_LAZULI);

        player.closeInventory();
        assertThat(CredentialGuiPage.owns(player, current.getTopInventory())).isFalse();
        assertThat(dispatch(server, new InventoryOpenEvent(current)).isCancelled()).isTrue();
    }

    @Test
    void filledPadAutoSubmitsAfterFiveTicksButNotBefore(ServerMock server) {
        PlayerMock player = server.addPlayer("Autosubmitting");
        assertThat(service.register(player, "1111")).isTrue();
        service.invalidateSession(player.getUniqueId());
        new LoginGUIPage(player, module, service).open();
        InventoryView view = player.getOpenInventory();
        for (int digit = 0; digit < 4; digit++) {
            assertThat(left(server, view, DIGIT).isCancelled()).isTrue();
        }
        assertThat(mask(view)).isEqualTo("● ● ● ●");
        var time = new TestTime(server);
        time.advanceTicks(4);
        assertThat(service.isLoggedIn(player.getUniqueId())).isFalse();
        assertThat(CredentialGuiPage.owns(player, view.getTopInventory())).isTrue();
        time.advanceTicks(1);
        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
        assertThat(CredentialGuiPage.owns(player, view.getTopInventory())).isFalse();
    }

    @Test
    void confirmingRegistrationReopensTheRightTitleAndKeepsRepeatedDigits(ServerMock server) {
        PlayerMock player = server.addPlayer("NewKeypadAccount");
        new TestTime(server).advanceTicks(20);
        InventoryView first = player.getOpenInventory();
        assertThat(first.title()).isEqualTo(service.text(player, ConfigTextDefaults.GUI_REGISTER_TITLE).color(TextColor.color(0x243651)));
        type(server, player, DIGIT, DIGIT, DIGIT, DIGIT);

        InventoryView second = player.getOpenInventory();
        assertThat(second.title()).isEqualTo(service.text(player, ConfigTextDefaults.GUI_CONFIRM_TITLE).color(TextColor.color(0x243651)));
        assertThat(second.getTopInventory()).isNotSameAs(first.getTopInventory());
        assertThat(CredentialGuiPage.owns(player, first.getTopInventory())).isFalse();
        assertThat(CredentialGuiPage.owns(player, second.getTopInventory())).isTrue();
        assertThat(dispatch(server, new InventoryOpenEvent(second)).isCancelled()).isFalse();

        type(server, player, DIGIT, DIGIT, DIGIT, DIGIT);
        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
        service.invalidateSession(player.getUniqueId());
        assertThat(service.login(player, "1111").isSuccess()).isTrue();
    }

    @Test
    void mismatchedConfirmationReturnsToTheRegistrationTitleWithoutAnAccount(ServerMock server) {
        PlayerMock player = server.addPlayer("WrongConfirmation");
        new TestTime(server).advanceTicks(20);
        type(server, player, 12, 13, 14, 21);
        type(server, player, 12, 13, 14, 22);

        InventoryView current = player.getOpenInventory();
        assertThat(current.title()).isEqualTo(service.text(player, ConfigTextDefaults.GUI_REGISTER_TITLE).color(TextColor.color(0x243651)));
        assertThat(service.isRegistered(player.getUniqueId())).isFalse();
        assertThat(CredentialGuiPage.owns(player, current.getTopInventory())).isTrue();
    }

    private static void type(ServerMock server, PlayerMock player, int... slots) {
        var time = new TestTime(server);
        InventoryView view = player.getOpenInventory();
        for (int rawSlot : slots) {
            assertThat(left(server, view, rawSlot).isCancelled()).isTrue();
            time.advanceTicks(2);
        }
        time.advanceTicks(4);
    }

    private static InventoryClickEvent left(ServerMock server, InventoryView view, int slot) {
        return dispatch(server, new InventoryClickEvent(view, SlotType.CONTAINER, slot,
                ClickType.LEFT, InventoryAction.PICKUP_ALL));
    }

    private static String mask(InventoryView view) {
        return PlainTextComponentSerializer.plainText().serialize(
                view.getTopInventory().getItem(DISPLAY).getItemMeta().lore().get(1));
    }

    private static <E extends org.bukkit.event.Event> E dispatch(ServerMock server, E event) {
        server.getPluginManager().callEvent(event);
        return event;
    }
}
