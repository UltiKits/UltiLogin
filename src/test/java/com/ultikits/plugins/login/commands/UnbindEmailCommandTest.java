package com.ultikits.plugins.login.commands;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.EmailConfig;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.plugins.login.entity.AccountData;
import com.ultikits.plugins.login.service.EmailVerificationService;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.UltiTools;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.interfaces.DataOperator;
import com.ultikits.ultitools.services.EmailService;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Handler;
import java.util.logging.LogRecord;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

/** {@code /logadmin unbindemail <player>} clears a bound address and nothing else (UltiKits/UltiLogin#131). */
@DisplayName("an administrator clears a player's bound email address (UltiKits/UltiLogin#131)")
@UltiToolsTest(value = UltiLogin.class, config = @ConfigOverride(module = UltiLogin.class,
        entity = LoginConfig.class, key = "gui-mode.enabled", value = "false"))
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class UnbindEmailCommandTest {
    private static final String FIRST = "345678";
    private static final String SECOND = "456789";
    private static final String PASSWORD = "ExampleOld7";
    private static final String RESET = " ExampleNew7 ExampleNew7";

    @Autowired private UltiLogin module;
    @Autowired private LoginService loginService;
    @Autowired private EmailVerificationService verificationService;
    @Autowired private EmailConfig config;
    @Autowired private Messages messages;
    private final Deque<CompletableFuture<Boolean>> mails = new ArrayDeque<>();
    private final List<String> logged = new ArrayList<>();
    private final Handler logHandler = new Handler() {
        @Override
        public void publish(LogRecord line) {
            logged.add(String.valueOf(line.getMessage()));
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }
    };
    private DataOperator<AccountData> stored;
    private EmailService mail;
    private ServerMock server;
    private PlayerMock player;
    private PlayerMock admin;
    private int sequence;

    @BeforeEach
    void prepare(ServerMock server) throws Exception {
        this.server = server;
        if (mail == null) {
            mail = mock(EmailService.class);
            module.getBeanRegistry().registerType(EmailService.class, mail);
        } else {
            reset(mail);
        }
        mails.clear();
        logged.clear();
        when(mail.isEnabled()).thenReturn(true);
        when(mail.generateVerificationCode(anyInt())).thenReturn(FIRST, SECOND);
        when(mail.sendVerificationCodeEmailAsync(anyString(), anyString(), anyString(), anyInt())).thenAnswer(call -> {
            mails.add(new CompletableFuture<>());
            return mails.getLast();
        });
        stored = module.getDataOperator(AccountData.class);
        player = join("UnbindFixture" + ++sequence);
        admin = join("UnbindAdmin" + sequence);
        admin.setOp(true);
        drain(player);
        drain(admin);
        UltiTools.getInstance().getLogger().addHandler(logHandler);
    }

    @AfterEach
    void restore() throws Exception {
        UltiTools.getInstance().getLogger().removeHandler(logHandler);
        useOperator(stored);
    }

    @Test
    @DisplayName("an online player: the address goes, password, registration and login state stay, one console line")
    void onlinePlayer() {
        bind(address());
        AccountData before = account();

        unbind(admin);

        assertReply(admin, "login.admin.email_unbound", name());
        assertThat(admin.nextComponentMessage()).isNull();
        assertThat(player.nextComponentMessage()).isNull();
        AccountData after = account();
        assertThat(after.isEmailVerified()).isFalse();
        assertThat(after).usingRecursiveComparison().ignoringFields("email", "emailVerified").isEqualTo(before);
        assertThat(after.getEmail()).isNullOrEmpty();
        assertThat(loginService.isLoggedIn(player.getUniqueId())).isTrue();
        assertThat(logged).filteredOn(line -> line.contains(player.getName()))
                .containsExactly("[UltiLogin] UnbindAdmin" + sequence + " cleared the email address bound to " + player.getName() + ".");
        assertThat(String.join("\n", logged)).doesNotContain("@");
    }

    @Test
    @DisplayName("an offline player, from the console, in any letter case; the stored password still logs in")
    void offlinePlayerFromConsole() {
        bind(address());
        String name = player.getName();
        player.disconnect();

        server.dispatchCommand(server.getConsoleSender(), "loginadmin unbindemail " + name);

        assertThat(account().isEmailVerified()).isFalse();
        assertThat(logged).anyMatch(line -> line.endsWith(" cleared the email address bound to " + name + "."));
        PlayerMock back = new PlayerMock(server, name, player.getUniqueId());
        server.addPlayer(back);
        assertThat(loginService.login(back, PASSWORD).isSuccess()).isTrue();
    }

    @Test
    @DisplayName("never bound, not registered and already cleared each get their own answer and write nothing")
    void nothingToClear() {
        unbind(admin);
        assertReply(admin, "login.admin.email_not_bound", name());
        server.dispatchCommand(admin, "logadmin unbindemail NobodyFixture");
        assertReply(admin, "login.admin.account_not_found", Arg.string("player", "NobodyFixture"));

        bind(address());
        unbind(admin);
        drain(admin);
        unbind(admin);
        assertReply(admin, "login.admin.email_not_bound", name());
        assertThat(logged).filteredOn(line -> line.contains("cleared the email")).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"row gone", "storage error"})
    @DisplayName("a write that failed is reported as failed, never as cleared")
    void failedWrite(String failure) throws Exception {
        bind(address());
        DataOperator<AccountData> fault = spy(stored);
        if ("row gone".equals(failure)) {
            doReturn(0).when(fault).updateCounted(any(AccountData.class));
        } else {
            doThrow(new IllegalStateException("lost " + address())).when(fault).updateCounted(any(AccountData.class));
        }
        useOperator(fault);

        unbind(admin);

        assertReply(admin, "login.admin.email_unbind_failed", name());
        assertThat(admin.nextComponentMessage()).isNull();
        assertThat(account().getEmail()).isEqualTo(address());
        assertThat(String.join("\n", logged)).contains("Failed to update account email").doesNotContain("@", "cleared the");
    }

    @Test
    @DisplayName("a player without the permission cannot clear an address")
    void needsThePermission() {
        bind(address());
        server.dispatchCommand(player, "logadmin unbindemail " + player.getName());
        assertThat(account().getEmail()).isEqualTo(address());
    }

    @Test
    @DisplayName("/logadmin help lists the command and /logadmin info shows a cleared address as not bound")
    void helpAndInfo() {
        bind(address());
        unbind(admin);
        drain(admin);
        server.dispatchCommand(admin, "logadmin help");
        assertThat(lines(admin)).contains("/logadmin unbindemail <player> - Clear player's bound email");
        server.dispatchCommand(admin, "logadmin info " + player.getName());
        assertThat(lines(admin)).contains("Email: Not bound", "Email Verified: Not verified");
    }

    // ==================== codes mailed to the old address ====================

    @Test
    @DisplayName("a recovery code mailed before the address was cleared no longer resets the password")
    void recoveryCodeIsVoid() {
        bind(address());
        logOut();
        run("recover");
        endMail(true);
        unbind(admin);
        drain(player);

        run("recover " + FIRST + RESET);

        assertReply(player, "login.email.no_pending");
        assertOldPasswordStillWorks();
    }

    @Test
    @DisplayName("a recovery mail still being sent when the address was cleared brings no usable code")
    void recoveryMailInFlightIsVoid() {
        bind(address());
        logOut();
        run("recover");
        drain(player);
        unbind(admin);

        endMail(true);

        assertReply(player, "login.recover.no_email");
        run("recover " + FIRST + RESET);
        assertReply(player, "login.email.no_pending");
        assertOldPasswordStillWorks();
    }

    /** Servers can share one account database; the other server's memory of a sent code is not reachable from here. */
    @Test
    @DisplayName("a recovery code is refused when another server on the same database cleared the address")
    void clearedByAnotherServer() {
        bind(address());
        logOut();
        run("recover");
        endMail(true);
        drain(player);
        AccountData cleared = account();
        cleared.setEmail("");
        cleared.setEmailVerified(false);
        stored.updateCounted(cleared);

        run("recover " + FIRST + RESET);

        assertReply(player, "login.recover.no_email");
        assertOldPasswordStillWorks();
    }

    @Test
    @DisplayName("a bind code from before the address was cleared does not bind the old address again")
    void bindCodeIsVoid() {
        run("regs " + address());
        endMail(true);
        bind(address());
        unbind(admin);
        drain(player);

        run("regs " + FIRST);

        assertReply(player, "login.email.no_pending");
        assertThat(account().isEmailVerified()).isFalse();
    }

    @Test
    @DisplayName("the next mail after a voided one works")
    void voidingEndsWithItsMail() throws Exception {
        bind(address());
        logOut();
        run("recover");
        unbind(admin);
        endMail(true);
        assertThat(loginService.forceLogin(player)).isTrue();
        endCooldown();
        drain(player);

        run("regs new" + address());
        endMail(true);
        assertReply(player, "login.email.bind_prompt", Arg.string("email", "new" + address()));
        run("regs " + SECOND);

        assertReply(player, "login.email.bind_success");
        assertThat(account().getEmail()).isEqualTo("new" + address());
    }

    // ==================== binding again ====================

    @Test
    @DisplayName("the player binds a new address afterwards, and the binding reward is not paid a second time")
    void rebindWithoutASecondReward() throws Exception {
        var paid = new ArrayList<String>();
        server.getCommandMap().register("fixture", new Command("unbindrewardprobe") {
            @Override
            public boolean execute(CommandSender sender, String label, String[] args) {
                paid.add(args[0]);
                return true;
            }
        });
        List<String> commands = config.getRewardCommands();
        boolean enabled = config.isRewardEnabled();
        try {
            config.setRewardCommands(List.of("unbindrewardprobe %player%"));
            config.setRewardEnabled(true);
            bindByMail(address(), FIRST);
            assertThat(paid).containsExactly(player.getName());

            unbind(admin);
            endCooldown();
            bindByMail("new" + address(), SECOND);

            assertThat(account().getEmail()).isEqualTo("new" + address());
            assertThat(account().isEmailVerified()).isTrue();
            assertThat(paid).as("reward paid once per account").containsExactly(player.getName());
        } finally {
            config.setRewardEnabled(enabled);
            config.setRewardCommands(commands);
        }
    }

    // ==================== fixture helpers ====================

    private String address() {
        return "unbind" + sequence + "@example.test";
    }

    private Arg name() {
        return Arg.string("player", player.getName());
    }

    private AccountData account() {
        return loginService.getAccount(player.getUniqueId());
    }

    private PlayerMock join(String name) {
        PlayerMock joined = new PlayerMock(server, name, UUID.randomUUID());
        joined.setLocale(Locale.US);
        server.addPlayer(joined);
        for (String permission : new String[] {"ultilogin.email", "ultilogin.recover"}) {
            joined.addAttachment(server.getPluginManager().getPlugin("UltiTools"), permission, true);
        }
        assertThat(loginService.register(joined, PASSWORD)).isTrue();
        return joined;
    }

    /** Stores a verified address directly. */
    private void bind(String email) {
        AccountData account = account();
        account.setEmail(email);
        account.setEmailVerified(true);
        assertThat(stored.updateCounted(account)).isEqualTo(1);
    }

    private void bindByMail(String email, String code) {
        run("regs " + email);
        endMail(true);
        drain(player);
        run("regs " + code);
        assertReply(player, "login.email.bind_success");
        tick();
    }

    private void logOut() {
        loginService.invalidateSession(player.getUniqueId());
        drain(player);
    }

    private void unbind(PlayerMock sender) {
        server.dispatchCommand(sender, "logadmin unbindemail " + player.getName());
    }

    private void run(String command) {
        server.dispatchCommand(player, command);
    }

    private void tick() {
        new TestTime(server).advanceTicks(1);
    }

    private void endMail(boolean sent) {
        mails.getLast().complete(sent);
        tick();
    }

    private void endCooldown() throws Exception {
        var field = EmailVerificationService.class.getDeclaredField("lastSendTime");
        field.setAccessible(true);
        ((Map<?, ?>) field.get(verificationService)).clear();
    }

    private void useOperator(DataOperator<AccountData> operator) throws Exception {
        Field field = EmailVerificationService.class.getDeclaredField("dataOperator");
        field.setAccessible(true);
        field.set(verificationService, operator);
    }

    private void assertOldPasswordStillWorks() {
        assertThat(loginService.isLoggedIn(player.getUniqueId())).isFalse();
        assertThat(loginService.login(player, PASSWORD).isSuccess()).isTrue();
    }

    private void assertReply(PlayerMock receiver, String key, Arg... arguments) {
        new MessageAssertions(messages).assertMessage(receiver, messages.key(key), arguments);
    }

    private static List<String> lines(PlayerMock receiver) {
        List<String> lines = new ArrayList<>();
        for (var line = receiver.nextComponentMessage(); line != null; line = receiver.nextComponentMessage()) {
            lines.add(PlainTextComponentSerializer.plainText().serialize(line));
        }
        return lines;
    }

    private static void drain(PlayerMock receiver) {
        lines(receiver);
    }
}
