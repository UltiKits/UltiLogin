package com.ultikits.plugins.login.service;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.plugins.login.entity.AccountData;
import com.ultikits.plugins.login.gui.CredentialGuiPage;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.interfaces.DataOperator;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.time.TestTime;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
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

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static com.ultikits.plugins.login.service.PlayerLinkPort.CompletionResult;
import static com.ultikits.plugins.login.service.PlayerLinkPort.LinkProof;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

/** Registration waits while a server that has had accounts reads none. */
@DisplayName("registration while the storage holds no account")
@UltiToolsTest(value = UltiLogin.class, config = {
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "gui-mode.enabled", value = "false"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "gui-mode.password-length", value = "4"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "session-enabled", value = "false"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "max-register-per-ip", value = "0"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "ulticloud.enabled", value = "true")})
class RegistrationPauseTest {
    private static final String PASSWORD = "ExampleNew7";
    private static final String REGISTER = "register " + PASSWORD + " " + PASSWORD;
    private static final String PAUSED = "Registration is not available right now. Please contact an administrator.";
    private static final String SUCCESS = "Registration successful! Welcome to the server!";
    private static final String CONSOLE = "Registration is paused";
    private static final String NOT_WRITTEN = "Could not write";
    private static final String NOT_DELETED = "Could not delete";
    private static final int ONE = 10;
    private static final int EXIT = 42;
    private static int sequence;

    @Autowired private UltiLogin module;
    @Autowired private LoginService service;
    @Autowired private LoginConfig config;
    private final List<String> console = new ArrayList<>();
    private final AtomicLong now = new AtomicLong(1_000_000_000L);
    private final Handler capture = new Handler() {
        @Override
        public void publish(LogRecord entry) {
            console.add(entry.getMessage());
        }

        @Override
        public void flush() {
            // Nothing is buffered.
        }

        @Override
        public void close() {
            // Nothing to release.
        }
    };
    private DataOperator<AccountData> operator;
    private PlayerLinkPort gateway;
    private PlayerLinkPort.LinkEventHandler handler;
    private Path marker;
    private ServerMock server;

    @BeforeEach
    void freshInstall(ServerMock server) throws Exception {
        this.server = server;
        operator = module.getDataOperator(AccountData.class);
        marker = Path.of(module.getResourceFolderPath(), "accounts-exist.txt").toAbsolutePath().normalize();
        clear();
        gateway = mock(PlayerLinkPort.class);
        when(gateway.registerHandler(any())).thenAnswer(call -> {
            handler = call.getArgument(0);
            return true;
        });
        // A new gate has reported nothing yet, as after a start.
        Field gate = LoginService.class.getDeclaredField("registrationGate");
        gate.setAccessible(true);
        gate.set(service, new RegistrationGate(module, service::logText, now::get));
        service.setPlayerLinkPort(gateway);
        Logger.getLogger("").addHandler(capture);
    }

    @AfterEach
    void cleanUp() throws Exception {
        Logger.getLogger("").removeHandler(capture);
        useOperator(operator);
        config.setGuiModeEnabled(false);
        clear();
    }

    // ==================== normal servers ====================

    @Test
    @DisplayName("a new server registers its first player and notes that it has accounts")
    void newServer() throws IOException {
        restart();
        assertThat(marker).doesNotExist();
        PlayerMock player = join();
        server.dispatchCommand(player, REGISTER);

        assertThat(lines(player)).contains(SUCCESS);
        assertThat(marker).exists();
        assertThat(Files.readString(marker)).contains("UltiLogin", "删除", "delete");
        assertThat(console).noneMatch(line -> line.contains(CONSOLE));
    }

    @Test
    @DisplayName("a server that already has accounts notes it at start, and registers new players")
    void serverWithAccounts() {
        store("Earlier");
        restart();
        assertThat(marker).exists();
        PlayerMock player = join();
        server.dispatchCommand(player, REGISTER);
        assertThat(lines(player)).contains(SUCCESS);
        assertThat(console).noneMatch(line -> line.contains(CONSOLE));
    }

    @Test
    @DisplayName("the note is written once and then left as it is")
    void noteIsKept() throws IOException {
        Files.writeString(marker, "edited");
        store("Earlier");
        restart();
        assertThat(service.register(join(), PASSWORD)).isTrue();
        assertThat(marker).hasContent("edited");
    }

    @Test
    @DisplayName("the first account made on the web writes the note too")
    void firstAccountFromTheWeb() throws Exception {
        PlayerMock player = join();
        assertThat(complete(player, "late")).isEqualTo(CompletionResult.CREATED);
        assertThat(marker).exists();
    }

    // ==================== paused ====================

    @Test
    @DisplayName("/register is refused with one line and stores nothing")
    void commandIsPaused() {
        lostAccounts();
        PlayerMock player = join();
        assertThat(lines(player)).contains(PAUSED).noneMatch(line -> line.contains("/register"));
        server.dispatchCommand(player, REGISTER);

        assertThat(lines(player)).containsExactly(PAUSED);
        assertPausedFor(player);
    }

    @Test
    @DisplayName("the keypad does not open, and a blocked chat message is answered with the same line")
    void keypadStaysClosed() {
        config.setGuiModeEnabled(true);
        lostAccounts();
        PlayerMock player = join();
        advance(40);
        assertThat(keypadOpen(player)).isFalse();
        assertThat(lines(player)).contains(PAUSED);
        for (boolean gui : new boolean[]{true, false}) {
            config.setGuiModeEnabled(gui);
            service.presentCredentialPrompt(player);
            advance(20);
            assertThat(keypadOpen(player)).isFalse();
            assertThat(lines(player)).containsExactly(PAUSED);
        }
    }

    @Test
    @DisplayName("a keypad that is already open closes after the refusal and stays closed")
    void openKeypadIsClosed() {
        config.setGuiModeEnabled(true);
        PlayerMock player = join();
        advance(20);
        assertThat(keypadOpen(player)).isTrue();
        lostAccounts();
        press(player, 4);
        advance(10);
        lines(player);
        press(player, 4);
        advance(40);

        assertThat(lines(player)).containsExactly(PAUSED);
        assertThat(keypadOpen(player)).isFalse();
        assertPausedFor(player);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"login ExampleNew7", "keypad exit", "web sign-in"})
    @DisplayName("a player who is not registered is not told to register")
    void otherReplies(String action) throws Exception {
        config.setGuiModeEnabled("keypad exit".equals(action));
        PlayerMock player = join();
        advance(20);
        if ("web sign-in".equals(action)) {
            requestLink(player, "sign-in");
        }
        lostAccounts();
        lines(player);
        switch (action) {
            case "keypad exit" -> server.getPluginManager().callEvent(new InventoryClickEvent(player.getOpenInventory(),
                    SlotType.CONTAINER, EXIT, ClickType.LEFT, InventoryAction.PICKUP_ALL));
            case "web sign-in" -> assertThat(complete(player, "sign-in", false)).isEqualTo(CompletionResult.NOT_REQUESTED);
            default -> server.dispatchCommand(player, action);
        }
        advance(40);

        assertThat(lines(player)).contains(PAUSED).noneMatch(line -> line.toLowerCase(Locale.ROOT).contains("/register")
                || line.contains("register first"));
        assertThat(keypadOpen(player)).isFalse();
    }

    @Test
    @DisplayName("/login names the reason when it is asked directly, too")
    void loginResult() {
        lostAccounts();
        PlayerMock player = join();
        assertThat(PlainTextComponentSerializer.plainText().serialize(service.login(player, PASSWORD).getMessage()))
                .isEqualTo(PAUSED);
    }

    @Test
    @DisplayName("a web registration for the connection that asked is refused")
    void currentWebRegistrationIsPaused() throws Exception {
        PlayerMock player = join();
        requestLink(player, "current");
        lostAccounts();
        lines(player);

        assertThat(complete(player, "current")).isEqualTo(CompletionResult.REGISTRATION_REJECTED);
        assertThat(lines(player)).contains(PAUSED);
        assertPausedFor(player);
    }

    @Test
    @DisplayName("a web registration that arrives late is refused")
    void lateWebRegistrationIsPaused() throws Exception {
        PlayerMock player = join();
        lostAccounts();
        lines(player);

        assertThat(complete(player, "late")).isEqualTo(CompletionResult.REGISTRATION_REJECTED);
        assertThat(lines(player)).containsExactly(PAUSED);
        assertPausedFor(player);
    }

    @Test
    @DisplayName("deleting the file lets players register again without a restart")
    void fileDeleted() throws IOException {
        lostAccounts();
        PlayerMock player = join();
        assertThat(service.register(player, PASSWORD)).isFalse();
        Files.delete(marker);
        assertThat(service.register(player, PASSWORD)).isTrue();
        assertThat(marker).exists();
    }

    @Test
    @DisplayName("players can register again without a restart once the accounts are back")
    void accountsAreBack() {
        lostAccounts();
        PlayerMock player = join();
        assertThat(service.register(player, PASSWORD)).isFalse();
        store("Restored");
        assertThat(service.register(player, PASSWORD)).isTrue();
    }

    // ==================== the console ====================

    @Test
    @DisplayName("the console says at start which file it is and what to do in each case")
    void consoleAtStart() {
        lostAccounts();
        restart();
        assertThat(console).filteredOn(line -> line.contains(CONSOLE)).singleElement().asString()
                .contains(marker.toString());
        assertThat(String.join("\n", console)).contains("do not delete the file", "restart the server",
                "cleared on purpose", "new server");
    }

    @Test
    @DisplayName("refused registrations are reported at most once a minute")
    void consoleOnceAMinute() {
        lostAccounts();
        PlayerMock player = join();
        console.clear();
        now.addAndGet(60_000);
        assertThat(service.register(player, PASSWORD)).isFalse();
        now.addAndGet(59_999);
        assertThat(service.register(player, PASSWORD)).isFalse();
        assertThat(console).filteredOn(line -> line.contains(CONSOLE)).hasSize(1);
        now.addAndGet(1);
        assertThat(service.register(player, PASSWORD)).isFalse();
        assertThat(console).filteredOn(line -> line.contains(CONSOLE)).hasSize(2);
    }

    // ==================== a storage that cannot be read ====================

    @Test
    @DisplayName("a failed read at start changes nothing and does not stop the module")
    void failedReadAtStart() throws Exception {
        DataOperator<AccountData> failing = spy(operator);
        doThrow(new IllegalStateException("unreachable")).when(failing).page(anyInt(), anyInt(), any());
        useOperator(failing);
        restart();
        assertThat(marker).doesNotExist();
        Files.writeString(marker, "note");
        restart();
        assertThat(marker).hasContent("note");
        assertThat(console).noneMatch(line -> line.contains(CONSOLE))
                .anyMatch(line -> line.contains("Account read reported a storage error"));
    }

    @Test
    @DisplayName("a failed read during a registration is a storage error, not a pause")
    void failedReadAtRegistration() throws Exception {
        PlayerMock player = join();
        lines(player);
        Files.writeString(marker, "note");
        DataOperator<AccountData> failing = spy(operator);
        doThrow(new IllegalStateException("unreachable")).when(failing).page(anyInt(), anyInt(), any());
        useOperator(failing);

        assertThat(catchThrowable(() -> service.register(player, PASSWORD)))
                .hasMessageContaining("Account read reported a storage error");
        assertThat(lines(player)).isEmpty();
        assertThat(console).noneMatch(line -> line.contains(CONSOLE));
        assertThat(marker).hasContent("note");
    }

    // ==================== a file that cannot be written or deleted ====================

    @Test
    @DisplayName("registration works when the file cannot be written, and the console says so once")
    void fileCannotBeWritten() throws Exception {
        Path folder = marker.getParent();
        Path away = folder.resolveSibling("away-" + UUID.randomUUID());
        Files.move(folder, away);
        Files.writeString(folder, "not a folder");
        try {
            assertThat(service.register(join(), PASSWORD)).isTrue();
            assertThat(service.register(join(), PASSWORD)).isTrue();
        } finally {
            Files.delete(folder);
            Files.move(away, folder);
        }
        assertThat(console).filteredOn(line -> line.contains(NOT_WRITTEN)).singleElement().asString()
                .contains(marker.toString());
    }

    @Test
    @DisplayName("an administrator who deletes the last account deletes the file too")
    void lastAccountDeleted() {
        PlayerMock first = join();
        PlayerMock second = join();
        assertThat(service.register(first, PASSWORD)).isTrue();
        assertThat(service.register(second, PASSWORD)).isTrue();

        server.dispatchCommand(server.getConsoleSender(), "logadmin unregister " + first.getName());
        assertThat(marker).exists();
        server.dispatchCommand(server.getConsoleSender(), "logadmin unregister " + second.getName());
        assertThat(marker).doesNotExist();
        lines(second);
        server.dispatchCommand(second, REGISTER);
        assertThat(lines(second)).contains(SUCCESS);
        assertThat(console).noneMatch(line -> line.contains(CONSOLE));
    }

    @Test
    @DisplayName("a file that cannot be deleted is named in the console, and the account is still removed")
    void fileCannotBeDeleted() throws Exception {
        PlayerMock player = join();
        // A folder that is not empty stands for a file that cannot be deleted.
        Files.createDirectories(marker.resolve("held"));
        store("Earlier");
        assertThat(service.register(player, PASSWORD)).isTrue();
        operator.delById(service.getAccountByName("Earlier").getId());
        assertThat(service.unregister(player.getUniqueId())).isTrue();

        assertThat(service.isLoggedIn(player.getUniqueId())).isFalse();
        assertThat(console).filteredOn(line -> line.contains(NOT_DELETED)).singleElement().asString()
                .contains(marker.toString());
    }

    @Test
    @DisplayName("a failed read after a deletion keeps the file and still ends the login")
    void failedReadAfterDeletion() throws Exception {
        PlayerMock player = join();
        assertThat(service.register(player, PASSWORD)).isTrue();
        DataOperator<AccountData> failing = spy(operator);
        org.mockito.Mockito.doAnswer(call -> {
            operator.delById((String) call.getArgument(0));
            doThrow(new IllegalStateException("unreachable")).when(failing).page(anyInt(), anyInt(), any());
            return null;
        }).when(failing).delById(any());
        useOperator(failing);
        catchThrowable(() -> service.unregister(player.getUniqueId()));
        useOperator(operator);

        assertThat(service.isLoggedIn(player.getUniqueId())).isFalse();
        assertThat(marker).exists();
    }

    // ==================== texts and callers ====================

    @ParameterizedTest
    @ValueSource(strings = {"en", "zh"})
    @DisplayName("the line for players says nothing about a password")
    void playerLine(String language) throws IOException {
        String line = Files.readAllLines(Path.of("src/main/resources/messages/" + language + ".yml")).stream()
                .filter(text -> text.startsWith("login.auth.registration_paused:")).findFirst().orElseThrow();
        assertThat(line.toLowerCase(Locale.ROOT)).doesNotContain("密码", "password");
    }

    @Test
    @DisplayName("every account is stored through the one place that makes the check")
    void oneWayToStoreAnAccount() throws IOException {
        Pattern insert = Pattern.compile("(\\w+)\\s*(?:\\.|::)\\s*insert\\w*\\b");
        List<String> callers = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                insert.matcher(Files.readString(file)).results()
                        .forEach(call -> callers.add(file.getFileName() + ": " + call.group(1)));
            }
        }
        assertThat(callers).containsExactlyInAnyOrder("AccountWrites.java: operator", "RegistrationGate.java: AccountWrites",
                "LoginService.java: registrationGate", "LoginService.java: registrationGate");
    }

    // ==================== helpers ====================

    /** The state after the storage was replaced by an empty one. */
    private void lostAccounts() {
        try {
            Files.writeString(marker, "note");
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        operator.getAll().forEach(account -> operator.delById(account.getId()));
    }

    private void clear() throws IOException {
        operator.getAll().forEach(account -> operator.delById(account.getId()));
        if (Files.isDirectory(marker)) {
            Files.deleteIfExists(marker.resolve("held"));
        }
        Files.deleteIfExists(marker);
    }

    private void store(String name) {
        AccountData account = new AccountData();
        account.setPlayerUuid(UUID.randomUUID().toString());
        account.setPlayerName(name);
        account.setPasswordHash("hash");
        account.setSalt("salt");
        account.setRegisterIp("192.0.2.1");
        account.setLastIp("192.0.2.1");
        operator.insert(account);
    }

    private void restart() {
        assertThat(module.registerSelf()).isTrue();
    }

    private PlayerMock join() {
        PlayerMock player = server.addPlayer("Pause" + ++sequence);
        player.setLocale(Locale.US);
        return player;
    }

    private void assertPausedFor(PlayerMock player) {
        assertThat(service.isRegistered(player.getUniqueId())).isFalse();
        assertThat(service.isLoggedIn(player.getUniqueId())).isFalse();
        assertThat(console).anyMatch(line -> line.contains(CONSOLE) && line.contains(marker.toString()));
    }

    private void requestLink(PlayerMock player, String linkId) throws Exception {
        service.registerPlayerLinkHandler();
        Set<LinkProof> proofs = Set.of(LinkProof.LINKED_WEB_ACCOUNT, LinkProof.WEB_REGISTRATION);
        when(gateway.create(any(), any(), anyBoolean(), anyBoolean(), anySet()))
                .thenReturn(java.util.concurrent.CompletableFuture.completedFuture(PlayerLinkPort.LinkCreation.created(
                        linkId, "https://example.test/link", Instant.now().plusSeconds(60), proofs)));
        var publication = java.util.concurrent.CompletableFuture.supplyAsync(() -> service.requestPanelLink(player));
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (!publication.isDone() && System.nanoTime() < deadline) {
            advance(1);
            Thread.sleep(1);
        }
        assertThat(publication.get().isSuccess()).isTrue();
    }

    private CompletionResult complete(PlayerMock player, String linkId) {
        return complete(player, linkId, true);
    }

    private CompletionResult complete(PlayerMock player, String linkId, boolean provision) {
        service.registerPlayerLinkHandler();
        var answer = handler.onCompleted(new PlayerLinkPort.LinkCompletion("completion-" + player.getName(), linkId,
                provision ? LinkProof.WEB_REGISTRATION : LinkProof.LINKED_WEB_ACCOUNT, player.getUniqueId(),
                player.getName(), provision, provision ? "WebFixture" : null));
        advance(1);
        assertThat(answer).isCompleted();
        return answer.join();
    }

    private void useOperator(DataOperator<AccountData> used) throws Exception {
        Field field = LoginService.class.getDeclaredField("dataOperator");
        field.setAccessible(true);
        field.set(service, used);
    }

    private static boolean keypadOpen(PlayerMock player) {
        return CredentialGuiPage.owns(player, player.getOpenInventory().getTopInventory());
    }

    private void press(PlayerMock player, int times) {
        for (int press = 0; press < times; press++) {
            server.getPluginManager().callEvent(new InventoryClickEvent(player.getOpenInventory(), SlotType.CONTAINER,
                    ONE, ClickType.LEFT, InventoryAction.PICKUP_ALL));
        }
    }

    private void advance(int ticks) {
        new TestTime(server).advanceTicks(ticks);
    }

    private static List<String> lines(PlayerMock player) {
        List<String> lines = new ArrayList<>();
        for (Component line = player.nextComponentMessage(); line != null; line = player.nextComponentMessage()) {
            lines.add(PlainTextComponentSerializer.plainText().serialize(line));
        }
        return lines;
    }
}
