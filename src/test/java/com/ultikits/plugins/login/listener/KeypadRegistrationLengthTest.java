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
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType.SlotType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

/** A password chosen on the registration keypad has the configured number of digits. */
@DisplayName("registration takes a password of the configured length")
@UltiToolsTest(value = UltiLogin.class, config = {
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "gui-mode.enabled", value = "true"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "session-enabled", value = "false"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "gui-mode.password-length", value = "4")})
class KeypadRegistrationLengthTest {
    private static final int ONE = 12;
    private static final int TWO = 13;
    private static final int CLEAR = 47;
    private static final int CONFIRM = 53;
    private static final String WRONG_LENGTH = "Password must be 4 digits!";
    private static final String REPEAT = "Please enter the password again to confirm";
    private static int sequence;

    @Autowired private UltiLogin module;
    @Autowired private LoginService service;
    @Autowired private LoginConfig config;
    private ServerMock server;
    private PlayerMock player;

    @BeforeEach
    void join(ServerMock server) {
        this.server = server;
        player = server.addPlayer("KeypadLength" + ++sequence);
        player.setLocale(Locale.US);
        advance(20);
        lines();
    }

    @AfterEach
    void restore() {
        config.setGuiModeEnabled(true);
        config.setGuiPasswordLength(4);
    }

    // ==================== the first step ====================

    @ParameterizedTest(name = "{0} digits")
    @ValueSource(ints = {0, 1, 3})
    @DisplayName("too few digits are refused at once, and the player can go on typing")
    void tooFewDigits(int digits) {
        press(ONE, digits);
        press(CONFIRM, 1);
        advance(10);

        assertThat(lines()).containsExactly(WRONG_LENGTH);
        assertStep(ConfigTextDefaults.GUI_REGISTER_TITLE);
        press(CONFIRM, 2);
        advance(2);
        assertThat(lines()).containsExactly(WRONG_LENGTH);

        press(ONE, 4 - digits);
        advance(10);
        assertThat(lines()).containsExactly(REPEAT);
        assertStep(ConfigTextDefaults.GUI_CONFIRM_TITLE);
        press(ONE, 4);
        advance(10);
        assertRegisteredWith("1111");
    }

    @Test
    @DisplayName("the exact number of digits goes on to the second step with the Confirm button too")
    void exactDigits() {
        press(TWO, 4);
        press(CONFIRM, 1);
        advance(10);
        assertThat(lines()).containsExactly(REPEAT);
        assertStep(ConfigTextDefaults.GUI_CONFIRM_TITLE);
        press(TWO, 4);
        press(CONFIRM, 1);
        advance(10);
        assertRegisteredWith("2222");
    }

    // ==================== the second step ====================

    @ParameterizedTest(name = "{0} digits")
    @ValueSource(ints = {0, 3})
    @DisplayName("a repetition with too few digits creates no account")
    void shortRepetition(int digits) {
        press(ONE, 4);
        advance(10);
        lines();
        press(ONE, digits);
        press(CONFIRM, 1);
        advance(10);

        assertThat(lines()).containsExactly(digits == 0 ? REPEAT : "Passwords do not match!");
        assertStep(digits == 0 ? ConfigTextDefaults.GUI_CONFIRM_TITLE : ConfigTextDefaults.GUI_REGISTER_TITLE);
        assertThat(service.isRegistered(player.getUniqueId())).isFalse();
    }

    @Test
    @DisplayName("a length changed between the two steps applies to the second one")
    void lengthChangedInBetween() {
        press(ONE, 4);
        advance(10);
        lines();
        config.setGuiPasswordLength(6);
        press(ONE, 4);
        advance(10);

        assertThat(lines()).containsExactly("Password must be 6 digits!");
        assertStep(ConfigTextDefaults.GUI_REGISTER_TITLE);
        assertThat(service.isRegistered(player.getUniqueId())).isFalse();
    }

    // ==================== manual and automatic submission (#159) ====================

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20})
    void firstEntryAdvancesOnce(int offset) {
        fillAndConfirm(ONE, offset);
        // From tick six the click is on the empty confirmation keypad.
        assertThat(lines()).isEqualTo(offset < 6 ? List.of(REPEAT) : List.of(REPEAT, REPEAT));
        assertCanFinishRegistration();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10})
    void twoConfirmsKeepTheSecondStep(int gap) {
        press(ONE, 4);
        press(CONFIRM, 1);
        advance(gap);
        press(CONFIRM, 1);
        advance(10);
        assertThat(lines()).isEqualTo(gap < 2 ? List.of(REPEAT) : List.of(REPEAT, REPEAT));
        assertCanFinishRegistration();
    }

    private void assertCanFinishRegistration() {
        assertStep(ConfigTextDefaults.GUI_CONFIRM_TITLE);
        assertThat(service.isRegistered(player.getUniqueId())).isFalse();
        press(ONE, 4);
        advance(10);
        assertRegisteredWith("1111");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3, 4, 5, 6})
    void matchingRepetitionRegistersOnce(int offset) {
        press(ONE, 4);
        advance(10);
        lines();
        fillAndConfirm(ONE, offset);
        assertThat(lines()).containsExactly("Registration successful! Welcome to the server!");
        assertRegisteredWith("1111");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3, 4, 5, 6})
    void mismatchResetsOnce(int offset) {
        press(ONE, 4);
        advance(10);
        lines();
        fillAndConfirm(TWO, offset);
        // Once the reset window opens, a new empty Confirm gets first-step validation.
        String mismatch = "Passwords do not match!";
        assertThat(lines()).isEqualTo(offset < 6 ? List.of(mismatch) : List.of(mismatch, WRONG_LENGTH));
        assertStep(ConfigTextDefaults.GUI_REGISTER_TITLE);
        assertThat(service.isRegistered(player.getUniqueId())).isFalse();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3, 4, 5, 6})
    void wrongEntryCostsOneAttempt(int offset) {
        openLogin();
        fillAndConfirm(ONE, offset);
        assertThat(service.getRemainingAttempts(player)).isEqualTo(4);
        assertThat(service.isLoggedIn(player.getUniqueId())).isFalse();
        press(ONE, 4);
        advance(5);
        assertThat(service.getRemainingAttempts(player)).isEqualTo(3);
    }

    @Test
    void loginCanRetryRetainedDigitsAfterAnException() {
        openLogin();
        var failing = spy(service);
        var failure = new IllegalStateException("simulated storage failure");
        doThrow(failure).doCallRealMethod().when(failing).login(player, "2222");
        LoginGUIPage.open(player, module, failing);
        press(TWO, 4);
        press(CONFIRM, 1);
        advance(6);
        verify(failing).login(player, "2222");
        assertThat(service.isLoggedIn(player.getUniqueId())).isFalse();
        press(CONFIRM, 1);
        advance(1);
        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
    }

    @Test
    void distinctWrongEntriesStillLockAtTheConfiguredLimit() {
        openLogin();
        for (int attempt = 1; attempt <= 5; attempt++) {
            assertThat(service.isLocked(player)).isFalse();
            fillAndConfirm(ONE, 3);
        }
        assertThat(service.isLocked(player)).isTrue();
        assertThat(service.login(player, "2222").isSuccess()).isFalse();
    }

    @Test
    void repeatedConfirmCannotConsumeTheNextTry() {
        openLogin();
        press(ONE, 4);
        press(CONFIRM, 2);
        advance(1);
        assertThat(service.getRemainingAttempts(player)).isEqualTo(4);
        press(ONE, 4);
        advance(4);
        assertThat(service.getRemainingAttempts(player)).isEqualTo(4);
        advance(1);
        assertThat(service.getRemainingAttempts(player)).isEqualTo(3);
    }

    @Test
    void clearingAndRetypingIdenticalDigitsRestartsTheDelay() {
        press(ONE, 4);
        advance(2);
        press(CONFIRM, 1);
        press(CLEAR, 1);
        press(ONE, 4);
        advance(4);
        assertThat(lines()).isEmpty();
        assertStep(ConfigTextDefaults.GUI_REGISTER_TITLE);
        advance(2);
        assertThat(lines()).containsExactly(REPEAT);
        assertStep(ConfigTextDefaults.GUI_CONFIRM_TITLE);
    }

    @Test
    void immediateRepetitionInTheNewWindowStillAutoSubmits() {
        press(ONE, 4);
        advance(6);
        assertStep(ConfigTextDefaults.GUI_CONFIRM_TITLE);
        press(ONE, 4);
        advance(5);
        assertRegisteredWith("1111");
    }

    @Test
    void clearCancelsBothLoginSubmissions() {
        openLogin();
        press(ONE, 4);
        press(CONFIRM, 1);
        press(CLEAR, 1);
        advance(6);
        assertThat(service.getRemainingAttempts(player)).isEqualTo(5);
        press(TWO, 4);
        advance(5);
        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
    }

    @Test
    void pendingShortLoginDoesNotSubmitEditedDigits() {
        openLogin();
        press(ONE, 1);
        press(CONFIRM, 1);
        press(TWO, 1);
        advance(5);
        assertThat(service.getRemainingAttempts(player)).isEqualTo(5);
        press(CONFIRM, 2);
        advance(1);
        assertThat(service.getRemainingAttempts(player)).isEqualTo(4);
    }

    @ParameterizedTest
    @ValueSource(strings = {"close", "disconnect", "replace"})
    void retiredLoginCannotSubmit(String action) {
        openLogin();
        press(ONE, 4);
        press(CONFIRM, 1);
        switch (action) {
            case "close" -> player.closeInventory();
            case "disconnect" -> player.disconnect();
            case "replace" -> {
                LoginGUIPage.open(player, module, service);
                press(TWO, 1);
            }
            default -> throw new AssertionError(action);
        }
        advance(6);
        assertThat(service.getRemainingAttempts(player)).isEqualTo(5);
        if (action.equals("replace")) {
            press(TWO, 3);
            advance(5);
            assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
        }
    }

    private void openLogin() {
        assertThat(service.register(player, "2222")).isTrue();
        player.disconnect();
        assertThat(player.reconnect()).isTrue();
        advance(20);
        assertStep(ConfigTextDefaults.GUI_LOGIN_TITLE);
        assertThat(service.getRemainingAttempts(player)).isEqualTo(5);
        lines();
    }

    private void fillAndConfirm(int digit, int offset) {
        var keypad = player.getOpenInventory();
        press(digit, 4);
        if (offset > 0) {
            advance(offset);
        }
        // After successful registration only a late click on the retired keypad is possible.
        var view = service.isLoggedIn(player.getUniqueId()) ? keypad : player.getOpenInventory();
        server.getPluginManager().callEvent(new InventoryClickEvent(view, SlotType.CONTAINER,
                CONFIRM, ClickType.LEFT, InventoryAction.PICKUP_ALL));
        advance(10);
    }

    // ==================== keypad mode turned off by a reload ====================

    @Test
    @DisplayName("when keypad mode is turned off, the closed registration keypad gives way to the chat prompt")
    void keypadModeTurnedOffWhileRegistering() {
        config.setGuiModeEnabled(false);
        player.closeInventory();
        advance(40);

        assertThat(CredentialGuiPage.owns(player, player.getOpenInventory().getTopInventory())).isFalse();
        assertThat(lines()).containsExactly("Please use /register <password> <confirm> to register");
        server.dispatchCommand(player, "register ExampleNew7 ExampleNew7");
        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
    }

    @Test
    @DisplayName("when keypad mode is turned off, the closed login keypad gives way to the chat prompt")
    void keypadModeTurnedOffWhileLoggingIn() {
        assertThat(service.register(player, "1234")).isTrue();
        player.disconnect();
        assertThat(player.reconnect()).isTrue();
        advance(20);
        assertStep(ConfigTextDefaults.GUI_LOGIN_TITLE);
        lines();
        config.setGuiModeEnabled(false);
        player.closeInventory();
        advance(40);

        assertThat(CredentialGuiPage.owns(player, player.getOpenInventory().getTopInventory())).isFalse();
        assertThat(lines()).containsExactly("Please use /login <password> to login");
        assertThat(service.login(player, "1234").isSuccess()).isTrue();
    }

    // ==================== registering without the keypad ====================

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(strings = {"", "123", "12345", "abcd"})
    @DisplayName("every way to register refuses a password the keypad would refuse")
    void refusedInKeypadMode(String password) {
        assertThat(service.register(player, password)).isFalse();
        assertThat(service.isRegistered(player.getUniqueId())).isFalse();
        assertThat(service.isLoggedIn(player.getUniqueId())).isFalse();
        assertThat(service.register(player, "1234")).isTrue();
    }

    @ParameterizedTest(name = "{0} characters")
    @ValueSource(ints = {0, 5, 33})
    @DisplayName("without the keypad the shortest and longest length apply")
    void refusedInCommandMode(int length) {
        config.setGuiModeEnabled(false);
        assertThat(service.register(player, "a".repeat(length))).isFalse();
        assertThat(service.isRegistered(player.getUniqueId())).isFalse();
        assertThat(service.register(player, "abcdef")).isTrue();
    }

    // ==================== accounts that exist already ====================

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(strings = {"1", "111"})
    @DisplayName("an account whose password is shorter than the configured length still logs in on the keypad")
    void existingShortPassword(String password) {
        assertThat(service.register(player, "1234")).isTrue();
        assertThat(service.changePassword(player.getUniqueId(), "1234", password)).isTrue();
        player.disconnect();
        assertThat(player.reconnect()).isTrue();
        advance(20);
        lines();
        assertThat(service.isLoggedIn(player.getUniqueId())).isFalse();
        assertStep(ConfigTextDefaults.GUI_LOGIN_TITLE);

        press(ONE, password.length());
        press(CONFIRM, 1);
        advance(10);

        assertThat(lines()).containsExactly("Login successful! Welcome back!");
        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
    }

    // ==================== fixture helpers ====================

    private void assertStep(ConfigTextDefaults title) {
        assertThat(player.getOpenInventory().title()).isEqualTo(service.text(player, title).color(TextColor.color(0x243651)));
    }

    private void assertRegisteredWith(String password) {
        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
        service.invalidateSession(player.getUniqueId());
        assertThat(service.login(player, password).isSuccess()).isTrue();
    }

    private void press(int slot, int times) {
        for (int press = 0; press < times; press++) {
            server.getPluginManager().callEvent(new InventoryClickEvent(player.getOpenInventory(), SlotType.CONTAINER,
                    slot, ClickType.LEFT, InventoryAction.PICKUP_ALL));
        }
    }

    private void advance(int ticks) {
        new TestTime(server).advanceTicks(ticks);
    }

    private List<String> lines() {
        List<String> lines = new ArrayList<>();
        for (Component line = player.nextComponentMessage(); line != null; line = player.nextComponentMessage()) {
            lines.add(PlainTextComponentSerializer.plainText().serialize(line));
        }
        return lines;
    }
}
