package com.ultikits.plugins.login.commands;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.plugins.login.entity.AccountData;
import com.ultikits.plugins.login.service.EmailVerificationService;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.services.EmailService;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@code /regs <address>} and {@code /recover} hand the mail to the framework's asynchronous send and answer on the
 * server thread when it ends (UltiKits/UltiLogin#128). Every mail here ends only when the test ends it.
 */
@DisplayName("verification mails are sent off the server thread (UltiKits/UltiLogin#128)")
@UltiToolsTest(value = UltiLogin.class, config = @ConfigOverride(module = UltiLogin.class,
        entity = LoginConfig.class, key = "gui-mode.enabled", value = "false"))
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class EmailSendingTest {
    private static final String FIRST = "345678";
    private static final String SECOND = "456789";
    private static final String PASSWORD = "ExampleOld7";
    private static final String RESET = " ExampleNew7 ExampleNew7";

    @Autowired private UltiLogin module;
    @Autowired private LoginService loginService;
    @Autowired private EmailVerificationService verificationService;
    @Autowired private Messages messages;
    private final Deque<CompletableFuture<Boolean>> mails = new ArrayDeque<>();
    private EmailService mail;
    private ServerMock server;
    private PlayerMock player;
    private int sequence;

    @BeforeEach
    void connect(ServerMock server) {
        this.server = server;
        if (mail == null) {
            mail = mock(EmailService.class);
            module.getBeanRegistry().registerType(EmailService.class, mail);
        } else {
            reset(mail);
        }
        mails.clear();
        when(mail.isEnabled()).thenReturn(true);
        when(mail.generateVerificationCode(anyInt())).thenReturn(FIRST, SECOND);
        when(mail.sendVerificationCodeEmail(anyString(), anyString(), anyString(), anyInt())).thenReturn(true);
        when(mail.sendVerificationCodeEmailAsync(anyString(), anyString(), anyString(), anyInt())).thenAnswer(call -> {
            mails.add(new CompletableFuture<>());
            return mails.getLast();
        });
        player = join("SendFixture" + ++sequence, UUID.randomUUID());
        assertThat(loginService.register(player, PASSWORD)).isTrue();
        drain();
    }

    @Test
    @DisplayName("/regs answers on the server thread after the mail was sent, and its code then binds the address")
    void bindAnswersWhenTheMailEnds() {
        run("regs " + address());

        assertSilent();
        verify(mail, never()).sendVerificationCodeEmail(anyString(), anyString(), anyString(), anyInt());
        verify(mail).sendVerificationCodeEmailAsync(eq(address()), eq(FIRST), anyString(), eq(5));

        CompletableFuture.runAsync(() -> mails.getFirst().complete(true)).join();
        assertSilent();
        tick();

        assertReply("login.email.bind_prompt", Arg.string("email", address()));
        run("regs " + FIRST);
        assertReply("login.email.bind_success");
        assertThat(loginService.getAccount(player.getUniqueId()).getEmail()).isEqualTo(address());
    }

    @Test
    @DisplayName("/recover answers after the mail was sent, and its code then resets the password")
    void recoveryAnswersWhenTheMailEnds() throws Exception {
        bindDirectlyAndLogOut();
        run("recover");

        assertSilent();
        verify(mail, never()).sendVerificationCodeEmail(anyString(), anyString(), anyString(), anyInt());
        endMail(true);

        assertReply("login.recover.email_sent");
        run("recover " + FIRST + RESET);
        assertReply("login.recover.success");
        assertThat(loginService.isLoggedIn(player.getUniqueId())).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"refused", "failed", "threw", "no future"})
    @DisplayName("a mail that could not be sent gets the same reply as before, leaves no code and starts the cooldown")
    void failedMail(String failure) throws Exception {
        if ("threw".equals(failure)) {
            when(mail.sendVerificationCodeEmailAsync(anyString(), anyString(), anyString(), anyInt()))
                    .thenThrow(new IllegalStateException("closed"));
        } else if ("no future".equals(failure)) {
            when(mail.sendVerificationCodeEmailAsync(anyString(), anyString(), anyString(), anyInt())).thenReturn(null);
        }
        for (String command : new String[] {"regs " + address(), "recover"}) {
            boolean recovery = "recover".equals(command);
            if (recovery) {
                bindDirectlyAndLogOut();
            }
            for (int attempt = 0; attempt < 2; attempt++) {
                run(command);
                if ("refused".equals(failure)) {
                    mails.removeLast().complete(false);
                } else if ("failed".equals(failure)) {
                    mails.removeLast().completeExceptionally(new IllegalStateException("closed"));
                }
                tick();
                assertReply("login.email.send_failed");
                run(command);
                assertCooldown();
                endCooldown();
            }
            run(recovery ? "recover " + FIRST + RESET : "regs " + FIRST);
            assertReply("login.email.no_pending");
        }
        verify(mail, times(4)).sendVerificationCodeEmailAsync(anyString(), anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("while a mail is being sent the player cannot start another one, for the same or another address")
    void oneMailAtATime() {
        run("regs " + address());
        run("regs " + address());
        assertReply("login.email.sending");
        run("regs other@example.test");
        assertReply("login.email.sending");

        endMail(true);

        assertReply("login.email.bind_prompt", Arg.string("email", address()));
        verify(mail, times(1)).sendVerificationCodeEmailAsync(anyString(), anyString(), anyString(), anyInt());
        run("regs other@example.test");
        assertCooldown();
        run("regs " + FIRST);
        assertReply("login.email.bind_success");
        assertThat(loginService.getAccount(player.getUniqueId()).getEmail()).isEqualTo(address());
    }

    @Test
    @DisplayName("binding and recovery share the limit of one mail at a time")
    void flowsShareTheLimit() throws Exception {
        bindDirectlyAndLogOut();
        run("recover");
        run("recover");
        assertReply("login.email.sending");
        AccountData account = loginService.getAccount(player.getUniqueId());
        account.setEmailVerified(false);
        module.getDataOperator(AccountData.class).update(account);
        assertThat(loginService.forceLogin(player)).isTrue();
        run("regs " + address());
        assertReply("login.email.sending");
        verify(mail, times(1)).sendVerificationCodeEmailAsync(anyString(), anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("a code from an earlier mail waits while a newer one is being sent: replaced when that succeeds")
    void newerMailReplacesTheEarlierCode() throws Exception {
        run("regs " + address());
        endMail(true);
        endCooldown();
        run("regs other@example.test");
        drain();

        run("regs " + FIRST);
        assertReply("login.email.sending");
        assertThat(loginService.getAccount(player.getUniqueId()).isEmailVerified()).isFalse();
        endMail(true);
        assertReply("login.email.bind_prompt", Arg.string("email", "other@example.test"));

        run("regs " + FIRST);
        assertReply("login.email.code_invalid", Arg.number("count", 2));
        run("regs " + SECOND);
        assertReply("login.email.bind_success");
        assertThat(loginService.getAccount(player.getUniqueId()).getEmail()).isEqualTo("other@example.test");
    }

    @Test
    @DisplayName("a code from an earlier mail works again when the newer mail could not be sent")
    void failedNewerMailKeepsTheEarlierCode() throws Exception {
        bindDirectlyAndLogOut();
        run("recover");
        endMail(true);
        endCooldown();
        run("recover");
        drain();

        run("recover " + FIRST + RESET);
        assertReply("login.email.sending");
        endMail(false);
        assertReply("login.email.send_failed");
        run("recover");
        assertCooldown();

        run("recover " + FIRST + RESET);
        assertReply("login.recover.success");
    }

    @Test
    @DisplayName("leaving does not free the player for a second mail, and nobody else gets the reply")
    void quitWhileSending() {
        run("regs " + address());
        PlayerMock left = player;
        left.disconnect();
        player = join(left.getName(), left.getUniqueId());
        loginService.forceLogin(player);
        drain();

        run("regs " + address());
        assertReply("login.email.sending");
        endMail(true);
        assertSilent();

        run("regs " + address());
        assertCooldown();
        verify(mail, times(1)).sendVerificationCodeEmailAsync(anyString(), anyString(), anyString(), anyInt());
        run("regs " + FIRST);
        assertReply("login.email.bind_success");
    }

    @Test
    @DisplayName("a mail that ends while its player is offline is answered to nobody and still counts as sent")
    void endsWhileOffline() {
        run("regs " + address());
        player.disconnect();
        drain();
        endMail(true);
        assertSilent();

        player = join(player.getName(), player.getUniqueId());
        loginService.forceLogin(player);
        drain();
        run("regs " + address());
        assertCooldown();
    }

    @Test
    @DisplayName("a configuration reload while a mail is being sent changes neither its answer nor its code")
    void reloadWhileSending() {
        run("regs " + address());
        module.reloadSelf();
        run("regs " + address());
        assertReply("login.email.sending");

        endMail(true);

        assertReply("login.email.bind_prompt", Arg.string("email", address()));
        run("regs " + FIRST);
        assertReply("login.email.bind_success");
    }

    // ==================== fixture helpers ====================

    private String address() {
        return "sending" + sequence + "@example.test";
    }

    private PlayerMock join(String name, UUID uuid) {
        PlayerMock joined = new PlayerMock(server, name, uuid);
        joined.setLocale(Locale.US);
        server.addPlayer(joined);
        for (String permission : new String[] {"ultilogin.email", "ultilogin.recover"}) {
            joined.addAttachment(server.getPluginManager().getPlugin("UltiTools"), permission, true);
        }
        return joined;
    }

    private void bindDirectlyAndLogOut() throws Exception {
        AccountData account = loginService.getAccount(player.getUniqueId());
        account.setEmail(address());
        account.setEmailVerified(true);
        module.getDataOperator(AccountData.class).update(account);
        loginService.invalidateSession(player.getUniqueId());
        drain();
    }

    private void run(String command) {
        server.dispatchCommand(player, command);
    }

    private void tick() {
        new TestTime(server).advanceTicks(1);
    }

    /** End the newest mail and let the server thread answer it. */
    private void endMail(boolean sent) {
        mails.getLast().complete(sent);
        tick();
    }

    private void endCooldown() throws Exception {
        drain();
        var field = EmailVerificationService.class.getDeclaredField("lastSendTime");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        var timestamps = (Map<UUID, Long>) field.get(verificationService);
        assertThat(timestamps).containsKey(player.getUniqueId());
        timestamps.put(player.getUniqueId(), System.currentTimeMillis() - 61_000);
    }

    private void assertReply(String key, Arg... arguments) {
        new MessageAssertions(messages).assertMessage(player, messages.key(key), arguments);
    }

    private void assertCooldown() {
        assertThat(PlainTextComponentSerializer.plainText().serialize(player.nextComponentMessage()))
                .matches("Please wait \\d+ seconds before requesting another code\\.");
    }

    private void assertSilent() {
        assertThat(player.nextComponentMessage()).isNull();
    }

    private void drain() {
        while (player.nextComponentMessage() != null) {
            continue;
        }
    }
}
