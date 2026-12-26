package com.ultikits.plugins.login.commands;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.EmailConfig;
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
import org.bukkit.GameMode;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@UltiToolsTest(value = UltiLogin.class, config = @ConfigOverride(module = UltiLogin.class,
        entity = LoginConfig.class, key = "gui-mode.enabled", value = "false"))
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class EmailCommandDispatchTest {
    private static final String CODE = "345678";
    private static final String PASSWORD = "ExampleOld7";
    @Autowired private UltiLogin module;
    @Autowired private LoginService loginService;
    @Autowired private EmailVerificationService verificationService;
    @Autowired private EmailConfig config;
    @Autowired private Messages messages;
    private EmailService mail;
    private PlayerMock player;
    private int playerSequence;

    private String address() {
        return "fixture" + playerSequence + "@example.test";
    }

    @BeforeEach
    void connect(ServerMock server) {
        if (mail == null) {
            mail = mock(EmailService.class);
            module.getBeanRegistry().registerType(EmailService.class, mail);
        } else {
            reset(mail);
        }
        player = server.addPlayer("EmailFixture" + ++playerSequence);
        player.setLocale(Locale.US);
        player.addAttachment(server.getPluginManager().getPlugin("UltiTools"), "ultilogin.email", true);
        player.addAttachment(server.getPluginManager().getPlugin("UltiTools"), "ultilogin.recover", true);
        drain();
    }

    @Test
    void unauthenticatedPlayerCannotBindOrVerify(ServerMock server) {
        dispatch(server, "regs " + address(), "login.auth.please_login_first");
        dispatch(server, "regs " + CODE, "login.auth.please_login_first");
        verifyNoInteractions(mail);
    }

    @Test
    void addressAndCodeReachTheirRespectiveBranches(ServerMock server) {
        register();
        allowDelivery();
        dispatch(server, "regs " + CODE, "login.email.no_pending");
        dispatch(server, "regs Fixture" + playerSequence + "@Example.Test", "login.email.bind_prompt",
                Arg.string("email", address()));
        verify(mail).sendVerificationCodeEmailAsync(eq(address()), eq(CODE), anyString(), anyInt());
        dispatch(server, "regs 123456", "login.email.code_invalid", Arg.number("count", 2));
        dispatch(server, "regs 123456", "login.email.code_invalid", Arg.number("count", 1));
        dispatch(server, "regs 123456", "login.email.code_max_attempts");
        dispatch(server, "regs " + CODE, "login.email.no_pending");
        assertThat(loginService.getAccount(player.getUniqueId()).isEmailVerified()).isFalse();
    }

    @Test
    void aValidBindingIsSavedAndCannotBeReplacedThroughRegs(ServerMock server) {
        register();
        allowDelivery();
        dispatch(server, "regs " + address(), "login.email.bind_prompt", Arg.string("email", address()));
        dispatch(server, "regs " + CODE, "login.email.bind_success");
        AccountData account = loginService.getAccount(player.getUniqueId());
        assertThat(account.getEmail()).isEqualTo(address());
        assertThat(account.isEmailVerified()).isTrue();
        dispatch(server, "regs other@example.test", "login.email.already_bound", Arg.string("email", address()));
    }

    @Test
    void invalidAddressBlockedDomainAndTransportFailureHaveDistinctReplies(ServerMock server) {
        register();
        dispatch(server, "regs " + address(), "login.email.not_enabled");
        when(mail.isEnabled()).thenReturn(true);
        dispatch(server, "regs bad@", "login.email.invalid_format");
        dispatch(server, "regs fixture@mailinator.com", "login.email.domain_blocked");
        dispatch(server, "regs " + address(), "login.email.send_failed");
    }

    @Test
    void secondAccountCannotBindAnAddressAlreadyAtItsLimit(ServerMock server) throws Exception {
        PlayerMock owner = server.addPlayer("MailAddressOwner");
        assertThat(loginService.register(owner, PASSWORD)).isTrue();
        storeVerifiedAddress(owner);
        register();
        allowDelivery();

        dispatch(server, "regs " + address(), "login.email.max_accounts", Arg.number("max", 1));
        verify(mail, times(0)).sendVerificationCodeEmailAsync(anyString(), anyString(), anyString(), anyInt());
        assertThat(loginService.getAccount(player.getUniqueId()).isEmailVerified()).isFalse();
    }

    @Test
    void cooldownStopsSecondBindWithoutSendingAnotherCode(ServerMock server) throws Exception {
        register();
        allowDelivery();
        dispatch(server, "regs " + address(), "login.email.bind_prompt", Arg.string("email", address()));
        moveLastSendToSecondsAgo(10);
        assertCooldown(server, "regs " + address());
        verify(mail, times(1)).sendVerificationCodeEmailAsync(anyString(), anyString(), anyString(), anyInt());
    }

    @Test
    void expiredBindCodeIsRemovedAndCannotBind(ServerMock server) throws Exception {
        register();
        allowDelivery();
        dispatch(server, "regs " + address(), "login.email.bind_prompt", Arg.string("email", address()));
        expirePending("pendingBinds");
        dispatch(server, "regs " + CODE, "login.email.code_expired");
        dispatch(server, "regs " + CODE, "login.email.no_pending");
        assertThat(loginService.getAccount(player.getUniqueId()).isEmailVerified()).isFalse();
    }

    @Test
    void bindRewardUsesConsoleAndRunsOnceOnlyWhenEnabled(ServerMock server) {
        var calls = new ArrayList<List<String>>();
        server.getCommandMap().register("fixture", new Command("mailrewardprobe") {
            @Override
            public boolean execute(CommandSender sender, String label, String[] args) {
                assertThat(sender).isEqualTo(server.getConsoleSender());
                calls.add(List.of(args));
                return true;
            }
        });
        List<String> priorCommands = config.getRewardCommands();
        boolean priorEnabled = config.isRewardEnabled();
        try {
            config.setRewardCommands(List.of("mailrewardprobe %player%"));
            config.setRewardEnabled(true);
            register();
            allowDelivery();
            dispatch(server, "regs " + address(), "login.email.bind_prompt", Arg.string("email", address()));
            dispatch(server, "regs " + CODE, "login.email.bind_success");
            new TestTime(server).advanceTicks(1);
            assertThat(calls).containsExactly(List.of(player.getName()));
            dispatch(server, "regs " + CODE, "login.email.no_pending");
            new TestTime(server).advanceTicks(1);
            assertThat(calls).hasSize(1);

            config.setRewardEnabled(false);
            connect(server);
            register();
            allowDelivery();
            dispatch(server, "regs " + address(), "login.email.bind_prompt", Arg.string("email", address()));
            dispatch(server, "regs " + CODE, "login.email.bind_success");
            new TestTime(server).advanceTicks(1);
            assertThat(calls).hasSize(1);
        } finally {
            config.setRewardEnabled(priorEnabled);
            config.setRewardCommands(priorCommands);
        }
    }

    /** The account row is removed, as another server on the same database would, before the code is entered. */
    @Test
    void bindingAnAccountThatNoLongerExistsFailsWithoutReward(ServerMock server) {
        var calls = new ArrayList<String>();
        server.getCommandMap().register("fixture", new Command("mailgoneprobe") {
            @Override
            public boolean execute(CommandSender sender, String label, String[] args) {
                calls.add(label);
                return true;
            }
        });
        List<String> priorCommands = config.getRewardCommands();
        boolean priorEnabled = config.isRewardEnabled();
        try {
            config.setRewardCommands(List.of("mailgoneprobe"));
            config.setRewardEnabled(true);
            register();
            allowDelivery();
            dispatch(server, "regs " + address(), "login.email.bind_prompt", Arg.string("email", address()));
            var accounts = module.getDataOperator(AccountData.class);
            accounts.delById(loginService.getAccount(player.getUniqueId()).getId());

            dispatch(server, "regs " + CODE, "login.email.bind_failed");
            new TestTime(server).advanceTicks(1);

            assertThat(calls).isEmpty();
            assertThat(player.nextComponentMessage()).isNull();
            assertThat(loginService.getAccount(player.getUniqueId())).isNull();
        } finally {
            config.setRewardEnabled(priorEnabled);
            config.setRewardCommands(priorCommands);
        }
    }

    @Test
    void authenticatedPlayerCannotUseEitherRecoveryBranch(ServerMock server) {
        register();
        dispatch(server, "recover", "login.recover.already_logged");
        dispatch(server, "recover 123456 ExampleNew7 ExampleNew7", "login.recover.already_logged");
        verifyNoInteractions(mail);
    }

    @Test
    void recoveryValidatesBeforeConsumingCodeAndCompletesLogin(ServerMock server) throws Exception {
        allowDelivery();
        dispatch(server, "recover", "login.recover.not_registered");
        register();
        loginService.invalidateSession(player.getUniqueId());
        dispatch(server, "recover", "login.recover.no_email");
        AccountData account = loginService.getAccount(player.getUniqueId());
        account.setEmail(address());
        account.setEmailVerified(true);
        module.getDataOperator(AccountData.class).update(account);

        dispatch(server, "recover 123456 ExampleNew7 ExampleNew7", "login.email.no_pending");
        dispatch(server, "recover", "login.recover.email_sent");
        dispatch(server, "recover " + CODE + " ExampleNew7 ExampleAlt7", "login.auth.password_mismatch");
        dispatch(server, "recover " + CODE + " abc abc", "login.auth.password_too_short", Arg.number("min", 6));
        String longPassword = "a".repeat(33);
        dispatch(server, "recover " + CODE + " " + longPassword + " " + longPassword,
                "login.auth.password_too_long", Arg.number("max", 32));
        String invalidCode = "123456";
        server.dispatchCommand(player, "recover " + invalidCode + " ExampleNew7 ExampleNew7");
        var wrongCode = player.nextComponentMessage();
        assertThat(wrongCode).isEqualTo(messages.render(messages.key("login.email.code_invalid"), player,
                Arg.number("count", 2)));
        assertThat(PlainTextComponentSerializer.plainText().serialize(wrongCode))
                .isEqualTo("Invalid verification code! Remaining attempts: 2");
        assertThat(loginService.isLoggedIn(player.getUniqueId())).isFalse();
        assertThat(loginService.getAccount(player.getUniqueId()).getLoginCount())
                .as("no refused recovery counts as a login").isZero();
        AccountData before = loginService.getAccount(player.getUniqueId());
        before.setLastLogin(1);
        before.setLastIp("192.0.2.1");
        module.getDataOperator(AccountData.class).update(before);
        dispatch(server, "recover " + CODE + " ExampleNew7 ExampleNew7", "login.recover.success");
        assertThat(loginService.isLoggedIn(player.getUniqueId())).isTrue();
        AccountData recovered = loginService.getAccount(player.getUniqueId());
        assertThat(recovered.getLoginCount()).as("a successful recovery is one login").isEqualTo(1);
        assertThat(recovered.getLastLogin()).as("last login").isGreaterThan(1);
        assertThat(recovered.getLastIp()).as("last login address").isEqualTo(loginService.getPlayerIp(player));
        loginService.invalidateSession(player.getUniqueId());
        assertThat(loginService.login(player, PASSWORD).isSuccess()).isFalse();
        assertThat(loginService.login(player, "ExampleNew7").isSuccess()).isTrue();
    }

    @Test
    void creativeModeComesBackAfterARecovery(ServerMock server) throws Exception {
        allowDelivery();
        register();
        storeVerifiedAddress(player);
        player.setOp(true);
        player.setGameMode(GameMode.CREATIVE);
        loginService.invalidateSession(player.getUniqueId());
        assertThat(player.getGameMode()).isEqualTo(GameMode.SURVIVAL);
        dispatch(server, "recover", "login.recover.email_sent");
        assertThat(player.getGameMode()).isEqualTo(GameMode.SURVIVAL);

        dispatch(server, "recover " + CODE + " ExampleNew7 ExampleNew7", "login.recover.success");

        assertThat(player.getGameMode()).isEqualTo(GameMode.CREATIVE);
    }

    @Test
    void recoveryStopsAtAttemptLimitAndDiscardsExpiredCode(ServerMock server) throws Exception {
        register();
        storeVerifiedAddress(player);
        loginService.invalidateSession(player.getUniqueId());
        dispatch(server, "recover", "login.email.not_enabled");
        when(mail.isEnabled()).thenReturn(true);
        dispatch(server, "recover", "login.email.send_failed");
        moveLastSendToSecondsAgo(61);
        allowDelivery();
        dispatch(server, "recover", "login.recover.email_sent");
        moveLastSendToSecondsAgo(10);
        assertCooldown(server, "recover");
        String resetSuffix = " ExampleNew7 ExampleNew7";
        dispatch(server, "recover 123456" + resetSuffix, "login.email.code_invalid", Arg.number("count", 2));
        dispatch(server, "recover 123456" + resetSuffix, "login.email.code_invalid", Arg.number("count", 1));
        dispatch(server, "recover 123456" + resetSuffix, "login.email.code_max_attempts");
        dispatch(server, "recover " + CODE + resetSuffix, "login.email.no_pending");
        moveLastSendToSecondsAgo(61);
        dispatch(server, "recover", "login.recover.email_sent");
        expirePending("pendingRecoveries");
        dispatch(server, "recover " + CODE + resetSuffix, "login.email.code_expired");
        dispatch(server, "recover " + CODE + resetSuffix, "login.email.no_pending");
        assertThat(loginService.isLoggedIn(player.getUniqueId())).isFalse();
        assertThat(loginService.login(player, PASSWORD).isSuccess()).isTrue();
    }

    @Test
    void invalidKeypadPasswordDoesNotConsumeRecoveryCode(ServerMock server) throws Exception {
        register();
        storeVerifiedAddress(player);
        loginService.invalidateSession(player.getUniqueId());
        allowDelivery();
        dispatch(server, "recover", "login.recover.email_sent");

        LoginConfig login = loginService.getConfig();
        login.setGuiModeEnabled(true);
        try {
            dispatch(server, "recover " + CODE + " abcd abcd", "login.gui.password_invalid", Arg.number("length", 4));
            assertThat(loginService.isLoggedIn(player.getUniqueId())).isFalse();
            dispatch(server, "recover " + CODE + " 1234 1234", "login.recover.success");
            assertThat(loginService.isLoggedIn(player.getUniqueId())).isTrue();
        } finally {
            login.setGuiModeEnabled(false);
        }
    }

    @Test
    void refusedRecoveryWriteDoesNotAuthenticateOrClaimSuccess(ServerMock server) throws Exception {
        register();
        storeVerifiedAddress(player);
        loginService.invalidateSession(player.getUniqueId());
        allowDelivery();
        dispatch(server, "recover", "login.recover.email_sent");

        try (AccountWriteFault lostWrite = new AccountWriteFault(loginService)) {
            dispatch(server, "recover " + CODE + " ExampleNew7 ExampleNew7", "login.recover.failed");
            lostWrite.assertWriteAttempted();
            assertThat(player.nextComponentMessage()).isNull();
            assertThat(loginService.isLoggedIn(player.getUniqueId())).isFalse();
        }
        assertThat(loginService.login(player, PASSWORD).isSuccess()).isTrue();
    }

    @Test
    void regsHelpUsesCatalogueStylesInOrder(ServerMock server) {
        register();
        server.dispatchCommand(player, "regs");
        MessageAssertions assertion = new MessageAssertions(messages);
        assertion.assertMessage(player, messages.key("login.help.email_bind"));
        assertion.assertMessage(player, messages.key("login.help.email_verify"));
        assertThat(player.nextComponentMessage()).isNull();
        dispatch(server, "regs help", "login.help.email_bind");
        assertion.assertMessage(player, messages.key("login.help.email_verify"));
    }

    @Test
    void literalRecoveryHelpDoesNotStartRecovery(ServerMock server) {
        dispatch(server, "recover help", "login.help.recover");
        new MessageAssertions(messages).assertMessage(player, messages.key("login.help.recover_reset"));
        verifyNoInteractions(mail);
    }

    @Test
    void literalPanelHelpDoesNotCreateLink(ServerMock server) {
        dispatch(server, "panel help", "login.help.panel");
        assertThat(player.nextComponentMessage()).isNull();
    }

    private void allowDelivery() {
        when(mail.isEnabled()).thenReturn(true);
        when(mail.generateVerificationCode(6)).thenReturn(CODE);
        when(mail.sendVerificationCodeEmailAsync(anyString(), eq(CODE), anyString(), anyInt()))
                .thenReturn(CompletableFuture.completedFuture(true));
    }

    private void storeVerifiedAddress(PlayerMock owner) throws Exception {
        AccountData account = loginService.getAccount(owner.getUniqueId());
        account.setEmail(address());
        account.setEmailVerified(true);
        module.getDataOperator(AccountData.class).update(account);
    }

    private void assertCooldown(ServerMock server, String command) {
        drain();
        server.dispatchCommand(player, command);
        var reply = player.nextComponentMessage();
        String text = PlainTextComponentSerializer.plainText().serialize(reply);
        var remaining = java.util.regex.Pattern.compile("Please wait (\\d+) seconds before requesting another code\\.")
                .matcher(text);
        assertThat(remaining.matches()).isTrue();
        int seconds = Integer.parseInt(remaining.group(1));
        assertThat(seconds).isBetween(1, 50);
        assertThat(reply).isEqualTo(messages.render(messages.key("login.email.cooldown"), player, Arg.number("time", seconds)));
    }

    private void moveLastSendToSecondsAgo(long seconds) throws Exception {
        var field = EmailVerificationService.class.getDeclaredField("lastSendTime");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        var timestamps = (Map<UUID, Long>) field.get(verificationService);
        timestamps.put(player.getUniqueId(), System.currentTimeMillis() - seconds * 1000);
    }

    private void expirePending(String fieldName) throws Exception {
        var field = EmailVerificationService.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        Object pending = ((Map<?, ?>) field.get(verificationService)).get(player.getUniqueId());
        assertThat(pending).isNotNull();
        var createdAt = pending.getClass().getDeclaredField("createdAt");
        createdAt.setAccessible(true);
        createdAt.setLong(pending, System.currentTimeMillis() - (config.getCodeExpirySeconds() + 1) * 1000L);
    }

    private void register() {
        assertThat(loginService.register(player, PASSWORD)).isTrue();
        drain();
    }

    private void dispatch(ServerMock server, String command, String key, Arg... arguments) {
        drain();
        server.dispatchCommand(player, command);
        // A mail is answered on the server thread once it was sent; every other reply is already there.
        new TestTime(server).advanceTicks(1);
        new MessageAssertions(messages).assertMessage(player, messages.key(key), arguments);
    }

    private void drain() {
        while (player.nextComponentMessage() != null) {
            continue;
        }
    }
}
