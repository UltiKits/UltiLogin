package com.ultikits.plugins.login.service;

import com.ultikits.plugins.login.UltiLoginTestHelper;
import com.ultikits.plugins.login.config.EmailConfig;
import com.ultikits.plugins.login.entity.AccountData;
import com.ultikits.ultitools.context.SimpleContainer;
import com.ultikits.ultitools.interfaces.DataOperator;
import com.ultikits.ultitools.interfaces.Query;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.scheduling.TaskContext;
import com.ultikits.ultitools.scheduling.TaskHandle;
import com.ultikits.ultitools.services.EmailService;
import com.ultikits.ultitools.text.Arg;

import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.*;
import org.mockito.MockedStatic;

import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@DisplayName("EmailVerificationService Tests")
class EmailVerificationServiceTest {

    private EmailVerificationService service;
    private EmailConfig emailConfig;
    private LoginService loginService;
    private EmailService emailService;
    private MockedStatic<Bukkit> bukkit;

    @SuppressWarnings("unchecked")
    private DataOperator<AccountData> dataOperator = mock(DataOperator.class);
    @SuppressWarnings("unchecked")
    private Query<AccountData> mockQuery = mock(Query.class);

    private Player player;
    private UUID playerUuid;
    private final TaskContext serverThread = mock(TaskContext.class);
    private final Queue<Runnable> serverTasks = new ArrayDeque<>();

    @BeforeEach
    void setUp() throws Exception {
        UltiLoginTestHelper.setUp();

        emailConfig = createDefaultEmailConfig();
        loginService = mock(LoginService.class);
        emailService = mock(EmailService.class);
        Server server = mock(Server.class);
        when(server.getName()).thenReturn("TestServer");
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(Bukkit::getServer).thenReturn(server);

        SimpleContainer context = new SimpleContainer();
        context.registerType(EmailService.class, emailService);
        when(UltiLoginTestHelper.getMockPlugin().getBeanRegistry()).thenReturn(context);

        // Set up DataOperator mock
        when(UltiLoginTestHelper.getMockPlugin().getDataOperator(AccountData.class)).thenReturn(dataOperator);

        // Set up Query DSL mock
        when(dataOperator.query()).thenReturn(mockQuery);
        // Account writes go through updateCounted (UltiKits/UltiLogin#47); one stored row written by default.
        when(dataOperator.updateCounted(any(AccountData.class))).thenReturn(1);
        when(mockQuery.where(anyString())).thenReturn(mockQuery);
        when(mockQuery.and(anyString())).thenReturn(mockQuery);
        when(mockQuery.eq(any())).thenReturn(mockQuery);
        when(mockQuery.ne(any())).thenReturn(mockQuery);
        when(mockQuery.list()).thenReturn(Collections.emptyList());
        when(mockQuery.first()).thenReturn(null);
        when(mockQuery.exists()).thenReturn(false);
        when(mockQuery.count()).thenReturn(0L);

        // Default EmailService behavior
        when(emailService.isEnabled()).thenReturn(true);
        when(emailService.generateVerificationCode(anyInt())).thenReturn("123456");
        when(emailService.sendVerificationCodeEmailAsync(anyString(), anyString(), anyString(), anyInt()))
                .thenReturn(CompletableFuture.completedFuture(true));

        // Default LoginService behavior
        when(loginService.getPlayerIp(any(Player.class))).thenReturn("127.0.0.1");

        when(loginService.logText("login.log.account_email_update_failed")).thenReturn("Email update fixture");
        when(loginService.logText("login.log.account_row_gone")).thenReturn("Stored row fixture");

        Scheduler scheduler = mock(Scheduler.class);
        when(scheduler.global()).thenReturn(serverThread);
        when(serverThread.run(any())).thenAnswer(call -> {
            serverTasks.add(call.getArgument(0));
            return mock(TaskHandle.class);
        });
        when(loginService.scheduler()).thenReturn(scheduler);

        service = new EmailVerificationService(
                UltiLoginTestHelper.getMockPlugin(), emailConfig, loginService);

        // Create player
        playerUuid = UUID.randomUUID();
        player = UltiLoginTestHelper.createMockPlayer("TestPlayer", playerUuid);
    }

    @AfterEach
    void tearDown() throws Exception {
        bukkit.close();
        UltiLoginTestHelper.tearDown();
    }

    // ==================== Email Bind Flow ====================

    @Nested
    @DisplayName("requestEmailBind")
    class RequestEmailBind {

        @Test
        @DisplayName("Should succeed with valid email")
        void happyPath() {
            when(loginService.getAccount(playerUuid)).thenReturn(null);

            EmailVerificationService.BindResult result =
                    bind("user@example.com");

            assertThat(result.isSuccess()).isTrue();
            assertThat(result.getMessageKey()).isEqualTo("login.email.bind_prompt");
            assertThat(result.getArguments()).containsExactly(Arg.string("email", "user@example.com"));

            verify(emailService).generateVerificationCode(6);
            verify(emailService).sendVerificationCodeEmailAsync(
                    eq("user@example.com"), eq("123456"), anyString(), eq(5));
        }

        @Test
        @DisplayName("Should fail when email service not enabled")
        void emailNotEnabled() {
            when(emailService.isEnabled()).thenReturn(false);

            EmailVerificationService.BindResult result =
                    bind("user@example.com");

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.email.not_enabled");
        }

        @Test
        @DisplayName("Should fail when player already has verified email")
        void alreadyBound() {
            AccountData account = UltiLoginTestHelper.createSampleAccount(
                    playerUuid, "TestPlayer", "hash", "salt");
            account.setEmail("old@example.com");
            account.setEmailVerified(true);
            when(loginService.getAccount(playerUuid)).thenReturn(account);

            EmailVerificationService.BindResult result =
                    bind("new@example.com");

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.email.already_bound");
            assertThat(result.getArguments()).containsExactly(Arg.string("email", "old@example.com"));
        }

        @Test
        @DisplayName("Should fail with invalid email format")
        void invalidFormat() {
            when(loginService.getAccount(playerUuid)).thenReturn(null);

            EmailVerificationService.BindResult result =
                    bind("not-an-email");

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.email.invalid_format");
        }

        @Test
        @DisplayName("Should fail with invalid email format - no domain")
        void invalidFormatNoDomain() {
            when(loginService.getAccount(playerUuid)).thenReturn(null);

            EmailVerificationService.BindResult result =
                    bind("user@");

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.email.invalid_format");
        }

        @Test
        @DisplayName("Should fail with blacklisted domain")
        void domainBlocked() {
            when(loginService.getAccount(playerUuid)).thenReturn(null);

            EmailVerificationService.BindResult result =
                    bind("user@mailinator.com");

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.email.domain_blocked");
        }

        @Test
        @DisplayName("Should fail with blacklisted domain case-insensitive")
        void domainBlockedCaseInsensitive() {
            when(loginService.getAccount(playerUuid)).thenReturn(null);

            EmailVerificationService.BindResult result =
                    bind("user@MAILINATOR.COM");

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.email.domain_blocked");
        }

        @Test
        @DisplayName("Should fail when max accounts per email reached")
        void maxAccountsReached() {
            when(loginService.getAccount(playerUuid)).thenReturn(null);

            AccountData existingAccount = UltiLoginTestHelper.createSampleAccount(
                    UUID.randomUUID(), "OtherPlayer", "hash", "salt");
            when(mockQuery.list()).thenReturn(Collections.singletonList(existingAccount));

            EmailVerificationService.BindResult result =
                    bind("user@example.com");

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.email.max_accounts");
        }

        @Test
        @DisplayName("Should fail during cooldown")
        void cooldown() throws Exception {
            when(loginService.getAccount(playerUuid)).thenReturn(null);

            // Set lastSendTime to recent
            Field lastSendField = EmailVerificationService.class.getDeclaredField("lastSendTime");
            lastSendField.setAccessible(true); // NOPMD
            @SuppressWarnings("unchecked")
            Map<UUID, Long> lastSend = (Map<UUID, Long>) lastSendField.get(service);
            lastSend.put(playerUuid, System.currentTimeMillis());

            EmailVerificationService.BindResult result =
                    bind("user@example.com");

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.email.cooldown");
        }

        @Test
        @DisplayName("Should fail when email send fails")
        void sendFailed() {
            when(loginService.getAccount(playerUuid)).thenReturn(null);
            when(emailService.sendVerificationCodeEmailAsync(anyString(), anyString(), anyString(), anyInt()))
                    .thenReturn(CompletableFuture.completedFuture(false));

            EmailVerificationService.BindResult result =
                    bind("user@example.com");

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.email.send_failed");
        }

        @Test
        @DisplayName("Should allow resend after cooldown expires")
        void resendAfterCooldown() throws Exception {
            when(loginService.getAccount(playerUuid)).thenReturn(null);

            // Set lastSendTime to beyond cooldown
            Field lastSendField = EmailVerificationService.class.getDeclaredField("lastSendTime");
            lastSendField.setAccessible(true); // NOPMD
            @SuppressWarnings("unchecked")
            Map<UUID, Long> lastSend = (Map<UUID, Long>) lastSendField.get(service);
            lastSend.put(playerUuid, System.currentTimeMillis() - 61_000);

            EmailVerificationService.BindResult result =
                    bind("user@example.com");

            assertThat(result.isSuccess()).isTrue();
        }

        @Test
        @DisplayName("Should allow bind when account exists but has no verified email")
        void accountWithoutVerifiedEmail() {
            AccountData account = UltiLoginTestHelper.createSampleAccount(
                    playerUuid, "TestPlayer", "hash", "salt");
            account.setEmail(null);
            account.setEmailVerified(false);
            when(loginService.getAccount(playerUuid)).thenReturn(account);

            EmailVerificationService.BindResult result =
                    bind("user@example.com");

            assertThat(result.isSuccess()).isTrue();
        }
    }

    // ==================== Sending ====================

    @Nested
    @DisplayName("how a mail ends (UltiKits/UltiLogin#128)")
    class Sending {

        @Test
        @DisplayName("a mail that ends after the module was unloaded is not answered and leaves nothing behind")
        void unloadedMeanwhile() throws Exception {
            CompletableFuture<Boolean> mail = new CompletableFuture<>();
            when(emailService.sendVerificationCodeEmailAsync(anyString(), anyString(), anyString(), anyInt()))
                    .thenReturn(mail);
            CompletableFuture<EmailVerificationService.BindResult> answer =
                    service.requestEmailBind(player, "user@example.com");
            doThrow(new RejectedExecutionException("unloaded")).when(serverThread).run(any());

            assertThatCode(() -> mail.complete(true)).doesNotThrowAnyException();

            assertThat(answer).isCancelled();
            assertThat(state("pendingBinds")).isEmpty();
            assertThat(state("lastSendTime")).isEmpty();
        }

        @Test
        @DisplayName("an error thrown by the mail service is logged by its type, never by its text")
        void errorTextIsNotLogged() throws Exception {
            when(loginService.logText(eq("login.log.email_send_error"), any(Arg.class)))
                    .thenAnswer(call -> "send error fixture " + call.getArgument(1));
            CompletableFuture<Boolean> mail = CompletableFuture.supplyAsync(() -> {
                throw new IllegalStateException("could not mail user@example.com");
            });
            assertThatThrownBy(mail::join).hasRootCauseInstanceOf(IllegalStateException.class);
            when(emailService.sendVerificationCodeEmailAsync(anyString(), anyString(), anyString(), anyInt()))
                    .thenReturn(mail);

            assertThat(bind("user@example.com").getMessageKey()).isEqualTo("login.email.send_failed");

            verify(UltiLoginTestHelper.getMockLogger()).warn(argThat((String line) ->
                    line.contains("IllegalStateException") && !line.contains("example.com")));
            assertThat(state("pendingBinds")).isEmpty();
            assertThat(state("lastSendTime").containsKey(playerUuid)).isTrue();
        }

        private Map<?, ?> state(String name) throws Exception {
            Field field = EmailVerificationService.class.getDeclaredField(name);
            field.setAccessible(true); // NOPMD
            return (Map<?, ?>) field.get(service);
        }
    }

    // ==================== Verify Email Bind ====================

    @Nested
    @DisplayName("verifyEmailBind")
    class VerifyEmailBind {

        @Test
        @DisplayName("Should succeed with correct code")
        void happyPath() throws Exception {
            // Set up pending bind
            addPendingBind(playerUuid, "user@example.com", "123456", System.currentTimeMillis());

            AccountData account = UltiLoginTestHelper.createSampleAccount(
                    playerUuid, "TestPlayer", "hash", "salt");
            when(loginService.getAccount(playerUuid)).thenReturn(account);

            EmailVerificationService.VerifyResult result =
                    service.verifyEmailBind(player, "123456");

            assertThat(result.isSuccess()).isTrue();
            assertThat(result.getMessageKey()).isEqualTo("login.email.bind_success");
            assertThat(account.getEmail()).isEqualTo("user@example.com");
            assertThat(account.isEmailVerified()).isTrue();
        }

        @Test
        @DisplayName("Should succeed with case-insensitive code")
        void caseInsensitive() throws Exception {
            addPendingBind(playerUuid, "user@example.com", "ABC123", System.currentTimeMillis());

            AccountData account = UltiLoginTestHelper.createSampleAccount(
                    playerUuid, "TestPlayer", "hash", "salt");
            when(loginService.getAccount(playerUuid)).thenReturn(account);

            EmailVerificationService.VerifyResult result =
                    service.verifyEmailBind(player, "abc123");

            assertThat(result.isSuccess()).isTrue();
        }

        @Test
        @DisplayName("Should fail when no pending request")
        void noPending() {
            EmailVerificationService.VerifyResult result =
                    service.verifyEmailBind(player, "123456");

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.email.no_pending");
        }

        @Test
        @DisplayName("Should fail when code expired")
        void expired() throws Exception {
            long pastTime = System.currentTimeMillis() - (301 * 1000L); // 301 seconds ago
            addPendingBind(playerUuid, "user@example.com", "123456", pastTime);

            EmailVerificationService.VerifyResult result =
                    service.verifyEmailBind(player, "123456");

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.email.code_expired");
        }

        @Test
        @DisplayName("Should fail with wrong code and show remaining attempts")
        void wrongCode() throws Exception {
            addPendingBind(playerUuid, "user@example.com", "123456", System.currentTimeMillis());

            EmailVerificationService.VerifyResult result =
                    service.verifyEmailBind(player, "000000");

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.email.code_invalid");
            assertThat(result.getArguments()).containsExactly(Arg.number("count", 2)); // 3 max - 1 attempt = 2 remaining
        }

        @Test
        @DisplayName("Should fail when max attempts reached")
        void maxAttempts() throws Exception {
            addPendingBind(playerUuid, "user@example.com", "123456", System.currentTimeMillis());

            // Use up all attempts
            service.verifyEmailBind(player, "000001");
            service.verifyEmailBind(player, "000002");
            EmailVerificationService.VerifyResult result =
                    service.verifyEmailBind(player, "000003");

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.email.code_max_attempts");

            // Pending should be removed
            EmailVerificationService.VerifyResult afterMax =
                    service.verifyEmailBind(player, "123456");
            assertThat(afterMax.getMessageKey()).isEqualTo("login.email.no_pending");
        }

        @Test
        @DisplayName("a write that stored nothing fails the bind: no reward, the failure is logged (UltiKits/UltiLogin#129)")
        void unwritableEntity() throws Exception {
            addPendingBind(playerUuid, "user@example.com", "123456", System.currentTimeMillis());
            storedAccount();
            enableReward();
            doThrow(new com.ultikits.ultitools.exceptions.DataAccessException(
                    com.ultikits.ultitools.exceptions.ErrorCode.DATA_ENTITY_INVALID,
                    "Failed to access entity fields", new IllegalAccessException("test")))
                    .when(dataOperator).updateCounted(any(AccountData.class));

            assertBindFailedWithoutReward();

            verify(UltiLoginTestHelper.getMockLogger()).error("Email update fixture: DataAccessException ULTI-3007 > IllegalAccessException");
        }

        @Test
        @DisplayName("the row disappears between the read and the write: the bind fails without a reward (UltiKits/UltiLogin#129)")
        void storedRowGone() throws Exception {
            addPendingBind(playerUuid, "user@example.com", "123456", System.currentTimeMillis());
            storedAccount();
            enableReward();
            when(dataOperator.updateCounted(any(AccountData.class))).thenReturn(0);

            assertBindFailedWithoutReward();

            verify(UltiLoginTestHelper.getMockLogger()).error("Email update fixture: Stored row fixture");
        }

        @Test
        @DisplayName("the row is gone before the code is entered: the bind fails without a write or a reward (UltiKits/UltiLogin#129)")
        void noAccount() throws Exception {
            addPendingBind(playerUuid, "user@example.com", "123456", System.currentTimeMillis());
            when(loginService.getAccount(playerUuid)).thenReturn(null);
            enableReward();

            assertBindFailedWithoutReward();

            verify(dataOperator, never()).updateCounted(any(AccountData.class));
            verify(UltiLoginTestHelper.getMockLogger()).error("Email update fixture: Stored row fixture");
        }

        @Test
        @DisplayName("a storage error is not reported as a missing row: it propagates without a reward, and the same code works afterwards (UltiKits/UltiLogin#129)")
        void storageErrorKeepsTheCode() throws Exception {
            addPendingBind(playerUuid, "user@example.com", "123456", System.currentTimeMillis());
            storedAccount();
            enableReward();
            when(dataOperator.updateCounted(any(AccountData.class)))
                    .thenThrow(new IllegalStateException("closed")).thenReturn(1);

            assertThatThrownBy(() -> service.verifyEmailBind(player, "123456"))
                    .isInstanceOf(com.ultikits.ultitools.exceptions.DataAccessException.class)
                    .hasMessageStartingWith("Account update reported a storage error");
            assertThat(serverTasks).as("rewards queued for the server thread").isEmpty();

            assertThat(service.verifyEmailBind(player, "123456").getMessageKey()).isEqualTo("login.email.bind_success");
            assertThat(serverTasks).as("the one reward").hasSize(1);
        }

        private void storedAccount() {
            AccountData account = UltiLoginTestHelper.createSampleAccount(playerUuid, "TestPlayer", "hash", "salt");
            when(loginService.getAccount(playerUuid)).thenReturn(account);
        }

        private void enableReward() {
            emailConfig.setRewardEnabled(true);
            emailConfig.setRewardCommands(java.util.List.of("give %player% diamond 1"));
            org.bukkit.plugin.PluginManager plugins = mock(org.bukkit.plugin.PluginManager.class);
            when(plugins.getPlugin("UltiTools")).thenReturn(mock(org.bukkit.plugin.Plugin.class));
            bukkit.when(Bukkit::getPluginManager).thenReturn(plugins);
        }

        /** The bind is reported as failed, no reward is dispatched and the code cannot be entered again. */
        private void assertBindFailedWithoutReward() {
            EmailVerificationService.VerifyResult result = service.verifyEmailBind(player, "123456");

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.email.bind_failed");
            assertThat(serverTasks).as("rewards queued for the server thread").isEmpty();
            assertThat(service.verifyEmailBind(player, "123456").getMessageKey()).isEqualTo("login.email.no_pending");
        }
    }

    // ==================== Password Recovery Flow ====================

    @Nested
    @DisplayName("requestPasswordRecovery")
    class RequestPasswordRecovery {

        @Test
        @DisplayName("Should succeed for registered player with verified email")
        void happyPath() {
            when(loginService.isRegistered(playerUuid)).thenReturn(true);

            AccountData account = UltiLoginTestHelper.createSampleAccount(
                    playerUuid, "TestPlayer", "hash", "salt");
            account.setEmail("user@example.com");
            account.setEmailVerified(true);
            when(loginService.getAccount(playerUuid)).thenReturn(account);

            EmailVerificationService.RecoverResult result =
                    recover();

            assertThat(result.isSuccess()).isTrue();
            assertThat(result.getMessageKey()).isEqualTo("login.recover.email_sent");
            verify(emailService).sendVerificationCodeEmailAsync(
                    eq("user@example.com"), eq("123456"), anyString(), eq(5));
        }

        @Test
        @DisplayName("Should fail when email service not enabled")
        void emailNotEnabled() {
            when(emailService.isEnabled()).thenReturn(false);

            EmailVerificationService.RecoverResult result =
                    recover();

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.email.not_enabled");
        }

        @Test
        @DisplayName("Should fail when player not registered")
        void notRegistered() {
            when(loginService.isRegistered(playerUuid)).thenReturn(false);

            EmailVerificationService.RecoverResult result =
                    recover();

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.recover.not_registered");
        }

        @Test
        @DisplayName("Should fail when player has no bound email")
        void noEmail() {
            when(loginService.isRegistered(playerUuid)).thenReturn(true);

            AccountData account = UltiLoginTestHelper.createSampleAccount(
                    playerUuid, "TestPlayer", "hash", "salt");
            account.setEmail(null);
            account.setEmailVerified(false);
            when(loginService.getAccount(playerUuid)).thenReturn(account);

            EmailVerificationService.RecoverResult result =
                    recover();

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.recover.no_email");
        }

        @Test
        @DisplayName("Should fail when email not verified")
        void emailNotVerified() {
            when(loginService.isRegistered(playerUuid)).thenReturn(true);

            AccountData account = UltiLoginTestHelper.createSampleAccount(
                    playerUuid, "TestPlayer", "hash", "salt");
            account.setEmail("user@example.com");
            account.setEmailVerified(false);
            when(loginService.getAccount(playerUuid)).thenReturn(account);

            EmailVerificationService.RecoverResult result =
                    recover();

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.recover.no_email");
        }

        @Test
        @DisplayName("Should fail during cooldown")
        void cooldown() throws Exception {
            when(loginService.isRegistered(playerUuid)).thenReturn(true);

            AccountData account = UltiLoginTestHelper.createSampleAccount(
                    playerUuid, "TestPlayer", "hash", "salt");
            account.setEmail("user@example.com");
            account.setEmailVerified(true);
            when(loginService.getAccount(playerUuid)).thenReturn(account);

            // Set lastSendTime to recent
            Field lastSendField = EmailVerificationService.class.getDeclaredField("lastSendTime");
            lastSendField.setAccessible(true); // NOPMD
            @SuppressWarnings("unchecked")
            Map<UUID, Long> lastSend = (Map<UUID, Long>) lastSendField.get(service);
            lastSend.put(playerUuid, System.currentTimeMillis());

            EmailVerificationService.RecoverResult result =
                    recover();

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.email.cooldown");
        }

        @Test
        @DisplayName("Should fail when send fails")
        void sendFailed() {
            when(loginService.isRegistered(playerUuid)).thenReturn(true);

            AccountData account = UltiLoginTestHelper.createSampleAccount(
                    playerUuid, "TestPlayer", "hash", "salt");
            account.setEmail("user@example.com");
            account.setEmailVerified(true);
            when(loginService.getAccount(playerUuid)).thenReturn(account);

            when(emailService.sendVerificationCodeEmailAsync(anyString(), anyString(), anyString(), anyInt()))
                    .thenReturn(CompletableFuture.completedFuture(false));

            EmailVerificationService.RecoverResult result =
                    recover();

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.email.send_failed");
        }
    }

    // ==================== Verify Recovery Code ====================

    @Nested
    @DisplayName("verifyRecoveryCode")
    class VerifyRecoveryCode {

        @Test
        @DisplayName("Should succeed with correct code")
        void happyPath() throws Exception {
            addPendingRecovery(playerUuid, "user@example.com", "123456", System.currentTimeMillis());
            storedVerifiedAddress();

            EmailVerificationService.RecoverVerifyResult result =
                    service.verifyRecoveryCode(player, "123456");

            assertThat(result.isSuccess()).isTrue();
        }

        @Test
        @DisplayName("Should fail when no pending recovery")
        void noPending() {
            EmailVerificationService.RecoverVerifyResult result =
                    service.verifyRecoveryCode(player, "123456");

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.email.no_pending");
        }

        @Test
        @DisplayName("Should fail when code expired")
        void expired() throws Exception {
            long pastTime = System.currentTimeMillis() - (301 * 1000L);
            addPendingRecovery(playerUuid, "user@example.com", "123456", pastTime);

            EmailVerificationService.RecoverVerifyResult result =
                    service.verifyRecoveryCode(player, "123456");

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.email.code_expired");
        }

        @Test
        @DisplayName("Should fail with wrong code")
        void wrongCode() throws Exception {
            addPendingRecovery(playerUuid, "user@example.com", "123456", System.currentTimeMillis());

            EmailVerificationService.RecoverVerifyResult result =
                    service.verifyRecoveryCode(player, "000000");

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.email.code_invalid");
        }

        @Test
        @DisplayName("Should fail when max attempts reached")
        void maxAttempts() throws Exception {
            addPendingRecovery(playerUuid, "user@example.com", "123456", System.currentTimeMillis());

            service.verifyRecoveryCode(player, "000001");
            service.verifyRecoveryCode(player, "000002");
            EmailVerificationService.RecoverVerifyResult result =
                    service.verifyRecoveryCode(player, "000003");

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("login.email.code_max_attempts");
        }

        @Test
        @DisplayName("Should store verified IP")
        void storesVerifiedIp() throws Exception {
            addPendingRecovery(playerUuid, "user@example.com", "123456", System.currentTimeMillis());
            when(loginService.getPlayerIp(player)).thenReturn("192.168.1.1");
            storedVerifiedAddress();

            service.verifyRecoveryCode(player, "123456");

            Field verifiedField = EmailVerificationService.class.getDeclaredField("recoveryVerified");
            verifiedField.setAccessible(true); // NOPMD
            @SuppressWarnings("unchecked")
            Map<UUID, String> verified = (Map<UUID, String>) verifiedField.get(service);
            assertThat(verified.get(playerUuid)).isEqualTo("192.168.1.1");
        }

        private void storedVerifiedAddress() {
            AccountData account = UltiLoginTestHelper.createSampleAccount(playerUuid, "TestPlayer", "hash", "salt");
            account.setEmail("user@example.com");
            account.setEmailVerified(true);
            when(loginService.getAccount(playerUuid)).thenReturn(account);
        }
    }

    // ==================== Reset Password After Recovery ====================

    @Nested
    @DisplayName("resetPasswordAfterRecovery")
    class ResetPasswordAfterRecovery {

        @Test
        @DisplayName("Should succeed with matching IP")
        void happyPath() throws Exception {
            // Set up recovery verified state
            Field verifiedField = EmailVerificationService.class.getDeclaredField("recoveryVerified");
            verifiedField.setAccessible(true); // NOPMD
            @SuppressWarnings("unchecked")
            Map<UUID, String> verified = (Map<UUID, String>) verifiedField.get(service);
            verified.put(playerUuid, "127.0.0.1");

            when(loginService.getPlayerIp(player)).thenReturn("127.0.0.1");
            when(loginService.resetPasswordForRecovery(player, "newpass123")).thenReturn(true);

            boolean result = service.resetPasswordAfterRecovery(player, "newpass123");

            assertThat(result).isTrue();
            verify(loginService).resetPasswordForRecovery(player, "newpass123");
            assertThat(verified).doesNotContainKey(playerUuid);
        }

        @Test
        @DisplayName("Should fail when not verified")
        void notVerified() {
            boolean result = service.resetPasswordAfterRecovery(player, "newpass123");

            assertThat(result).isFalse();
            verify(loginService, never()).resetPasswordForRecovery(any(Player.class), anyString());
        }

        @Test
        @DisplayName("Should fail when IP does not match")
        void ipMismatch() throws Exception {
            Field verifiedField = EmailVerificationService.class.getDeclaredField("recoveryVerified");
            verifiedField.setAccessible(true); // NOPMD
            @SuppressWarnings("unchecked")
            Map<UUID, String> verified = (Map<UUID, String>) verifiedField.get(service);
            verified.put(playerUuid, "192.168.1.1");

            when(loginService.getPlayerIp(player)).thenReturn("10.0.0.1");

            boolean result = service.resetPasswordAfterRecovery(player, "newpass123");

            assertThat(result).isFalse();
            verify(loginService, never()).resetPasswordForRecovery(any(Player.class), anyString());
        }

        @Test
        @DisplayName("Should return false when loginService.resetPasswordForRecovery fails")
        void resetFails() throws Exception {
            Field verifiedField = EmailVerificationService.class.getDeclaredField("recoveryVerified");
            verifiedField.setAccessible(true); // NOPMD
            @SuppressWarnings("unchecked")
            Map<UUID, String> verified = (Map<UUID, String>) verifiedField.get(service);
            verified.put(playerUuid, "127.0.0.1");

            when(loginService.getPlayerIp(player)).thenReturn("127.0.0.1");
            when(loginService.resetPasswordForRecovery(player, "newpass123")).thenReturn(false);

            boolean result = service.resetPasswordAfterRecovery(player, "newpass123");

            assertThat(result).isFalse();
        }
    }

    // ==================== Cleanup ====================

    @Nested
    @DisplayName("cleanupExpired")
    class Cleanup {

        @Test
        @DisplayName("Should remove expired pending binds")
        void removesExpiredBinds() throws Exception {
            long pastTime = System.currentTimeMillis() - (301 * 1000L);
            addPendingBind(playerUuid, "user@example.com", "123456", pastTime);

            service.cleanupExpired();

            // Verify bind was removed
            EmailVerificationService.VerifyResult result =
                    service.verifyEmailBind(player, "123456");
            assertThat(result.getMessageKey()).isEqualTo("login.email.no_pending");
        }

        @Test
        @DisplayName("Should remove expired pending recoveries")
        void removesExpiredRecoveries() throws Exception {
            long pastTime = System.currentTimeMillis() - (301 * 1000L);
            addPendingRecovery(playerUuid, "user@example.com", "123456", pastTime);

            service.cleanupExpired();

            EmailVerificationService.RecoverVerifyResult result =
                    service.verifyRecoveryCode(player, "123456");
            assertThat(result.getMessageKey()).isEqualTo("login.email.no_pending");
        }

        @Test
        @DisplayName("Should keep non-expired pending binds")
        void keepsValidBinds() throws Exception {
            addPendingBind(playerUuid, "user@example.com", "123456", System.currentTimeMillis());

            service.cleanupExpired();

            // Should still be there
            EmailVerificationService.VerifyResult result =
                    service.verifyEmailBind(player, "123456");
            assertThat(result.getMessageKey()).isNotEqualTo("login.email.no_pending");
        }

        @Test
        @DisplayName("Should remove stale lastSendTime entries")
        void removesStaleLastSendTime() throws Exception {
            Field lastSendField = EmailVerificationService.class.getDeclaredField("lastSendTime");
            lastSendField.setAccessible(true); // NOPMD
            @SuppressWarnings("unchecked")
            Map<UUID, Long> lastSend = (Map<UUID, Long>) lastSendField.get(service);

            UUID staleUuid = UUID.randomUUID();
            lastSend.put(staleUuid, System.currentTimeMillis() - (11 * 60 * 1000L)); // 11 min ago
            lastSend.put(playerUuid, System.currentTimeMillis()); // fresh

            service.cleanupExpired();

            assertThat(lastSend).doesNotContainKey(staleUuid);
            assertThat(lastSend).containsKey(playerUuid);
        }
    }

    // ==================== Result Classes ====================

    @Nested
    @DisplayName("Result Classes")
    class ResultClasses {

        @Test
        @DisplayName("BindResult should store fields correctly")
        void bindResult() {
            EmailVerificationService.BindResult result =
                    new EmailVerificationService.BindResult(true, "key", Arg.string("arg1", "value"), Arg.number("arg2", 2));
            assertThat(result.isSuccess()).isTrue();
            assertThat(result.getMessageKey()).isEqualTo("key");
            assertThat(result.getArguments()).containsExactly(Arg.string("arg1", "value"), Arg.number("arg2", 2));
        }

        @Test
        @DisplayName("BindResult with no replacements")
        void bindResultNoReplacements() {
            EmailVerificationService.BindResult result =
                    new EmailVerificationService.BindResult(false, "error_key");
            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getArguments()).isEmpty();
        }

        @Test
        @DisplayName("VerifyResult should store fields correctly")
        void verifyResult() {
            EmailVerificationService.VerifyResult result =
                    new EmailVerificationService.VerifyResult(true, "key", Arg.string("value", "val"));
            assertThat(result.isSuccess()).isTrue();
            assertThat(result.getMessageKey()).isEqualTo("key");
            assertThat(result.getArguments()).containsExactly(Arg.string("value", "val"));
        }

        @Test
        @DisplayName("RecoverResult should store fields correctly")
        void recoverResult() {
            EmailVerificationService.RecoverResult result =
                    new EmailVerificationService.RecoverResult(false, "err", Arg.string("detail", "fixture"));
            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessageKey()).isEqualTo("err");
            assertThat(result.getArguments()).containsExactly(Arg.string("detail", "fixture"));
        }

        @Test
        @DisplayName("RecoverVerifyResult should store fields correctly")
        void recoverVerifyResult() {
            EmailVerificationService.RecoverVerifyResult result =
                    new EmailVerificationService.RecoverVerifyResult(true, "ok");
            assertThat(result.isSuccess()).isTrue();
            assertThat(result.getMessageKey()).isEqualTo("ok");
        }
    }

    // ==================== Helpers ====================

    /** Request a bind and run the server-thread task that ends a mail. */
    private EmailVerificationService.BindResult bind(String email) {
        return answerOf(service.requestEmailBind(player, email));
    }

    private EmailVerificationService.RecoverResult recover() {
        return answerOf(service.requestPasswordRecovery(player));
    }

    private <R> R answerOf(CompletableFuture<R> answer) {
        while (!serverTasks.isEmpty()) {
            serverTasks.remove().run();
        }
        assertThat(answer).isCompleted();
        return answer.join();
    }

    private EmailConfig createDefaultEmailConfig() {
        EmailConfig config = new EmailConfig();
        // Use defaults — they are already set in the constructor
        return config;
    }

    @SuppressWarnings("unchecked")
    private void addPendingBind(UUID uuid, String email, String code, long createdAt) throws Exception {
        Field pendingField = EmailVerificationService.class.getDeclaredField("pendingBinds");
        pendingField.setAccessible(true); // NOPMD
        Map<UUID, Object> pendingMap = (Map<UUID, Object>) pendingField.get(service);

        // Create PendingVerification via reflection (private inner class)
        Class<?> pvClass = Class.forName(
                "com.ultikits.plugins.login.service.EmailVerificationService$PendingVerification");
        java.lang.reflect.Constructor<?> ctor = pvClass.getDeclaredConstructor(
                String.class, String.class, long.class);
        ctor.setAccessible(true); // NOPMD
        Object pv = ctor.newInstance(email, code, createdAt);

        pendingMap.put(uuid, pv);
    }

    @SuppressWarnings("unchecked")
    private void addPendingRecovery(UUID uuid, String email, String code, long createdAt) throws Exception {
        Field pendingField = EmailVerificationService.class.getDeclaredField("pendingRecoveries");
        pendingField.setAccessible(true); // NOPMD
        Map<UUID, Object> pendingMap = (Map<UUID, Object>) pendingField.get(service);

        Class<?> pvClass = Class.forName(
                "com.ultikits.plugins.login.service.EmailVerificationService$PendingVerification");
        java.lang.reflect.Constructor<?> ctor = pvClass.getDeclaredConstructor(
                String.class, String.class, long.class);
        ctor.setAccessible(true); // NOPMD
        Object pv = ctor.newInstance(email, code, createdAt);

        pendingMap.put(uuid, pv);
    }
}
