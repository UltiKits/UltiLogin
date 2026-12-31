package com.ultikits.plugins.login.service;

import com.ultikits.plugins.login.ConnectedPlayer;
import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.ConfigTextDefaults;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.plugins.login.gui.CredentialGuiPage;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.time.TestTime;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Location;
import org.bukkit.event.Event;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType.SlotType;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.entity.Item;
import org.bukkit.potion.PotionEffectType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** Leaving the login keypad with its Exit button, to type a password the keypad cannot enter (UltiKits/UltiLogin#134). */
@DisplayName("the login keypad's Exit button leaves time to type /login (UltiKits/UltiLogin#134)")
@UltiToolsTest(value = UltiLogin.class, config = {
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "gui-mode.enabled", value = "true"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "session-enabled", value = "false"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "gui-mode.password-length", value = "4")})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class KeypadExitTest {
    private static final int EXIT = 45;
    private static final String PASSWORD = "ExampleOld7";
    private static final String HINT = "Password not 4 digits? Click Exit, then type /login <password>";
    private static final String LOGIN_PROMPT = "Please use /login <password> to login";

    @Autowired private LoginService service;
    @Autowired private LoginConfig config;
    private ServerMock server;
    private PlayerMock player;
    private int sequence;

    @BeforeEach
    void joinWithAnOldPassword(ServerMock server) {
        this.server = server;
        String name = "KeypadExit" + ++sequence;
        UUID uuid = UUID.randomUUID();
        player = new ConnectedPlayer(server, name, uuid);
        player.setLocale(Locale.US);
        server.addPlayer(player);
        config.setGuiModeEnabled(false);
        assertThat(service.register(player, PASSWORD)).as("an account made before the keypad was enabled").isTrue();
        config.setGuiModeEnabled(true);
        rejoin();
    }

    @AfterEach
    void restoreClock() {
        service.setClock(System::currentTimeMillis);
    }

    // ==================== the hint ====================

    @Test
    @DisplayName("everyone is told how to log in without the keypad: on join, on the Exit button and after a wrong try")
    void hint() {
        assertThat(lines()).containsExactly("Please enter your password in the popup. " + HINT);
        advance(20);
        assertThat(exitLore()).containsExactly(HINT, "Note: you still need to log in to play");

        for (int digit = 0; digit < 4; digit++) {
            click(12);
        }
        advance(5);

        assertThat(lines()).containsExactly("Wrong password! Remaining attempts: 4", HINT);
        assertThat(keypadOpen()).isTrue();
    }

    @Test
    @DisplayName("the hint is in Chinese for a Chinese player and names the configured length")
    void chineseHint() {
        player.setLocale(Locale.SIMPLIFIED_CHINESE);
        drain();
        player.disconnect();
        join(Locale.SIMPLIFIED_CHINESE);
        assertThat(lines()).containsExactly("请在弹出的界面中输入密码。密码不是 4 位数字的，请点退出，再输入 /login <密码>");
        advance(20);
        assertThat(player.getOpenInventory().title()).isEqualTo(Component.text("请输入密码", TextColor.color(0x243651)));
        assertThat(exitLore().getFirst()).isEqualTo("密码不是 4 位数字的，请点退出，再输入 /login <密码>");
    }

    @Test
    @DisplayName("a prompt the operator wrote stays as written; the Exit button still carries the hint")
    void operatorTextStays() {
        String shipped = config.getLoginPromptGui();
        try {
            config.setLoginPromptGui("&bOwn text");
            rejoin();
            assertThat(lines()).containsExactly("Own text");
            advance(20);
            assertThat(exitLore()).contains(HINT);
        } finally {
            config.setLoginPromptGui(shipped);
        }
    }

    @Test
    @DisplayName("the try that locks the account is answered with the lock alone")
    void noHintWhenLocked() {
        advance(20);
        drain();
        for (int attempt = 0; attempt < 5; attempt++) {
            drain();
            for (int digit = 0; digit < 4; digit++) {
                click(12);
            }
            advance(5);
        }
        assertThat(lines()).singleElement().asString().startsWith("Too many failed login attempts!");
    }

    // ==================== exit ====================

    @Test
    @DisplayName("after Exit the keypad stays closed and the old password logs in")
    void exitThenOldPassword() {
        openAndExit();
        assertThat(lines()).containsExactly(LOGIN_PROMPT);

        advance(200);

        assertThat(keypadOpen()).isFalse();
        assertThat(lines()).isEmpty();
        command("login " + PASSWORD);
        assertThat(lines()).containsExactly("Login successful! Welcome back!");
        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
        assertThat(player.hasPotionEffect(PotionEffectType.BLINDNESS)).isFalse();
    }

    @Test
    @DisplayName("closing the keypad any other way still brings it back after ten ticks")
    void escapeReopens() {
        advance(20);
        player.closeInventory();
        advance(9);
        assertThat(keypadOpen()).isFalse();
        advance(1);
        assertThat(keypadOpen()).isTrue();
    }

    @Test
    @DisplayName("wrong tries, the lock and bare /login after Exit are answered in chat and never open the keypad")
    void repliesAfterExit() {
        openAndExit();
        drain();
        command("login");
        assertThat(lines()).containsExactly("Usage: /login <password>");
        for (int left = 4; left > 0; left--) {
            command("login WrongProbe7");
            assertThat(lines()).containsExactly("Wrong password! Remaining attempts: " + left);
        }
        command("login WrongProbe7");
        assertThat(lines()).singleElement().asString().startsWith("Too many failed login attempts!");
        command("login " + PASSWORD);
        assertThat(lines()).singleElement().asString().startsWith("Too many failed login attempts!");
        advance(40);
        assertThat(keypadOpen()).isFalse();
        assertThat(service.isLoggedIn(player.getUniqueId())).isFalse();
    }

    @Test
    @DisplayName("after Exit every restriction of a player who has not logged in still holds")
    void restrictionsStay() {
        openAndExit();
        drain();
        assertThat(player.hasPotionEffect(PotionEffectType.BLINDNESS)).isTrue();

        Location from = player.getLocation();
        assertThat(call(new PlayerMoveEvent(player, from, from.clone().add(3, 0, 0))).getTo()).isEqualTo(from);
        assertThat(call(new PlayerDropItemEvent(player, mock(Item.class))).isCancelled()).isTrue();
        var chest = player.openInventory(server.createInventory(null, 27));
        assertThat(call(new InventoryOpenEvent(chest)).isCancelled()).isTrue();
        player.closeInventory();

        assertThat(call(new AsyncPlayerChatEvent(false, player, "hello", Set.of())).isCancelled()).isTrue();
        assertThat(lines()).containsExactly(LOGIN_PROMPT);
        assertThat(call(new PlayerCommandPreprocessEvent(player, "/list")).isCancelled()).isTrue();
        assertThat(lines()).containsExactly(LOGIN_PROMPT);
        for (String allowed : List.of("/login x", "/l x", "/panel", "/recover")) {
            assertThat(call(new PlayerCommandPreprocessEvent(player, allowed)).isCancelled()).as(allowed).isFalse();
        }
        advance(40);
        assertThat(keypadOpen()).isFalse();
        assertThat(service.isLoggedIn(player.getUniqueId())).isFalse();
    }

    @Test
    @DisplayName("Exit does not move the login timeout")
    void timeoutStays() {
        long joined = System.currentTimeMillis();
        service.setClock(() -> joined);
        rejoin();
        openAndExit();
        service.setClock(() -> joined + config.getLoginTimeout() * 1000L);
        service.checkTimeouts();
        assertThat(player.isOnline()).isTrue();
        service.setClock(() -> joined + config.getLoginTimeout() * 1000L + 1);
        service.checkTimeouts();
        assertThat(player.isOnline()).isFalse();
    }

    @Test
    @DisplayName("Exit before the join keypad is due also keeps that one away")
    void exitBeforeTheJoinKeypad() {
        call(new AsyncPlayerChatEvent(false, player, "hello", Set.of()));
        assertThat(keypadOpen()).isTrue();
        click(EXIT);
        advance(40);
        assertThat(keypadOpen()).isFalse();
    }

    // ==================== what brings the keypad back ====================

    @Test
    @DisplayName("joining again shows the keypad again")
    void rejoinShowsIt() {
        openAndExit();
        rejoin();
        advance(20);
        assertThat(keypadOpen()).isTrue();
    }

    @Test
    @DisplayName("a password reset by an administrator shows the keypad again, and closing it brings it back")
    void resetShowsIt() {
        openAndExit();
        String generated = service.resetPassword(player.getUniqueId());
        assertThat(generated).matches("\\d{4}");
        assertThat(keypadOpen()).isTrue();
        player.closeInventory();
        advance(10);
        assertThat(keypadOpen()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"panel", "l"})
    @DisplayName("while /login is not allowed before login, nothing on screen names it and Exit does not keep the keypad away")
    void loginCommandNotAllowed(String allowed) {
        List<String> shipped = config.getAllowedCommands();
        String prompt = config.getLoginPromptGui();
        try {
            config.setAllowedCommands(List.of(allowed));
            rejoin();
            assertThat(lines()).containsExactly("Please enter your password in the popup");
            advance(20);
            assertThat(exitLore()).containsExactly("Note: you still need to log in to play");
            for (int digit = 0; digit < 4; digit++) {
                click(12);
            }
            advance(5);
            assertThat(lines()).containsExactly("Wrong password! Remaining attempts: 4");

            click(EXIT);
            advance(1);
            assertThat(keypadOpen()).isFalse();
            advance(10);
            assertThat(keypadOpen()).isTrue();
            assertThat(lines()).isEmpty();

            config.setLoginPromptGui("&bOwn text");
            rejoin();
            assertThat(lines()).containsExactly("Own text");

            config.setAllowedCommands(List.of("LOGIN"));
            openAndExit();
            advance(20);
            assertThat(keypadOpen()).isFalse();
            assertThat(lines()).containsExactly(LOGIN_PROMPT);
        } finally {
            config.setLoginPromptGui(prompt);
            config.setAllowedCommands(shipped);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"panel", "l"})
    @DisplayName("when /login stops being allowed after Exit, the refused command brings the keypad back")
    void loginCommandRemovedAfterExit(String allowed) {
        List<String> shipped = config.getAllowedCommands();
        try {
            openAndExit();
            drain();
            config.setAllowedCommands(List.of(allowed));

            command("login " + PASSWORD);

            assertThat(service.isLoggedIn(player.getUniqueId())).isFalse();
            assertThat(lines()).isEmpty();
            assertThat(keypadOpen()).isTrue();
            player.closeInventory();
            advance(10);
            assertThat(keypadOpen()).isTrue();
        } finally {
            config.setAllowedCommands(shipped);
        }
    }

    // ==================== fixture helpers ====================

    private void rejoin() {
        player.disconnect();
        join(Locale.US);
    }

    private void join(Locale locale) {
        PlayerMock joined = new ConnectedPlayer(server, player.getName(), player.getUniqueId());
        joined.setLocale(locale);
        server.addPlayer(joined);
        player = joined;
    }

    private void openAndExit() {
        advance(20);
        assertThat(keypadOpen()).isTrue();
        drain();
        click(EXIT);
        advance(1);
        assertThat(keypadOpen()).isFalse();
    }

    private boolean keypadOpen() {
        return CredentialGuiPage.owns(player, player.getOpenInventory().getTopInventory())
                && player.getOpenInventory().title().equals(service.text(player, ConfigTextDefaults.GUI_LOGIN_TITLE).color(TextColor.color(0x243651)));
    }

    private void click(int slot) {
        call(new InventoryClickEvent(player.getOpenInventory(), SlotType.CONTAINER, slot, ClickType.LEFT,
                InventoryAction.PICKUP_ALL));
    }

    private void command(String line) {
        if (!call(new PlayerCommandPreprocessEvent(player, "/" + line)).isCancelled()) {
            server.dispatchCommand(player, line);
        }
    }

    private <E extends Event> E call(E event) {
        server.getPluginManager().callEvent(event);
        return event;
    }

    private void advance(int ticks) {
        new TestTime(server).advanceTicks(ticks);
    }

    private List<String> exitLore() {
        return player.getOpenInventory().getTopInventory().getItem(EXIT).getItemMeta().lore().stream()
                .map(PlainTextComponentSerializer.plainText()::serialize).toList();
    }

    private List<String> lines() {
        List<String> lines = new ArrayList<>();
        for (Component line = player.nextComponentMessage(); line != null; line = player.nextComponentMessage()) {
            lines.add(PlainTextComponentSerializer.plainText().serialize(line));
        }
        return lines;
    }

    private void drain() {
        lines();
    }
}
