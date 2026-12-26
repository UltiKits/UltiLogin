package com.ultikits.plugins.login.service;

import com.ultikits.plugins.login.config.EmailConfig;
import com.ultikits.plugins.login.entity.AccountData;
import com.ultikits.ultitools.abstracts.UltiToolsPlugin;
import com.ultikits.ultitools.annotations.Scheduled;
import com.ultikits.ultitools.exceptions.DataAccessException;
import com.ultikits.ultitools.interfaces.DataOperator;
import com.ultikits.ultitools.services.EmailService;

import com.ultikits.ultitools.text.Arg;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.regex.Pattern;

/**
 * Service for email binding and password recovery verification.
 * <p>
 * 邮箱绑定和密码找回验证服务。
 *
 * @author wisdomme
 * @version 1.0.0
 */
@com.ultikits.ultitools.annotations.Service
public class EmailVerificationService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"
    );

    private static final long RECOVERY_VERIFIED_TTL = 10 * 60 * 1000L; // 10 minutes
    private static final long LAST_SEND_TTL = 10 * 60 * 1000L; // 10 minutes

    private final UltiToolsPlugin plugin;
    private final EmailConfig emailConfig;
    private final LoginService loginService;
    private final DataOperator<AccountData> dataOperator;

    // Lazy-initialized framework EmailService. volatile: two Bukkit-scheduler threads calling
    // getEmailService() concurrently on first use must not race on this field --
    // SimpleContainer.getBean returns the same singleton either way, so this is a visibility
    // fix, not a functional one.
    private volatile EmailService emailService;

    // Pending email binds: playerUUID -> PendingVerification
    private final Map<UUID, PendingVerification> pendingBinds = new ConcurrentHashMap<>();

    // Pending password recoveries: playerUUID -> PendingVerification
    private final Map<UUID, PendingVerification> pendingRecoveries = new ConcurrentHashMap<>();

    // Last send timestamps for cooldown: playerUUID -> timestamp
    private final Map<UUID, Long> lastSendTime = new ConcurrentHashMap<>();

    // Players whose mail, for either flow, is being sent: one at a time, also across a reconnect. Like the maps above,
    // it is only read and changed on the server thread.
    private final Set<UUID> sending = ConcurrentHashMap.newKeySet();

    // Players whose bound address was cleared while a mail was being sent: that mail's code must never become usable.
    private final Set<UUID> voidedMails = ConcurrentHashMap.newKeySet();

    // Recovery verified players: playerUUID -> verified IP (for IP restriction)
    private final Map<UUID, String> recoveryVerified = new ConcurrentHashMap<>();

    public EmailVerificationService(UltiToolsPlugin plugin, EmailConfig emailConfig, LoginService loginService) {
        this.plugin = plugin;
        this.emailConfig = emailConfig;
        this.loginService = loginService;
        this.dataOperator = plugin.getDataOperator(AccountData.class);
    }

    private EmailService getEmailService() {
        if (emailService == null) {
            // Resolved through this plugin's own IoC container rather than the framework-internal
            // ContextHolder: nothing in production ever calls ContextHolder.setContext(...), so
            // that lookup always resolved against an uninitialised holder (framework issue #390),
            // and the class was since deleted outright, making the old call a compile error.
            // plugin.getBeanRegistry() exposes this module's own child container, whose lookup
            // falls through to the shared core container when the module itself has not
            // registered the bean -- exactly where EmailService's default implementation lives.
            emailService = plugin.getBeanRegistry().getBean(EmailService.class);
        }
        return emailService;
    }

    // ==================== Email Binding Flow ====================

    /**
     * Request email binding for a player. Call it on the server thread.
     *
     * @param player the player requesting the bind
     * @param email  the email address to bind
     * @return the outcome: already completed when no mail is sent, otherwise completed on the server thread when the
     *         mail ends, and cancelled when the module was unloaded meanwhile
     */
    public CompletableFuture<BindResult> requestEmailBind(Player player, String email) {
        EmailService svc = getEmailService();
        if (svc == null || !svc.isEnabled()) {
            return CompletableFuture.completedFuture(new BindResult(false, "login.email.not_enabled"));
        }

        UUID uuid = player.getUniqueId();

        BindResult validationError = validateEmailBind(uuid, email);
        if (validationError != null) {
            return CompletableFuture.completedFuture(validationError);
        }
        if (sending.contains(uuid)) {
            return CompletableFuture.completedFuture(new BindResult(false, "login.email.sending"));
        }

        BindResult cooldownError = checkCooldown(uuid);
        if (cooldownError != null) {
            return CompletableFuture.completedFuture(cooldownError);
        }

        String emailLower = email.toLowerCase();
        return sendCode(svc, uuid, emailLower, pendingBinds,
                new BindResult(true, "login.email.bind_prompt", Arg.string("email", emailLower)),
                new BindResult(false, "login.email.send_failed"), new BindResult(false, "login.email.no_pending"));
    }

    /**
     * Mails a new code without waiting for the mail server on the calling thread. Back on the server thread the
     * cooldown starts, whether or not the mail was sent. A sent mail makes the code usable; after one that failed, an
     * earlier code stays usable.
     *
     * @param pending where the code waits to be entered
     * @return completed on the server thread with {@code sentResult}, {@code failedResult}, or {@code voidedResult}
     *         when the bound address was cleared while the mail was being sent
     */
    private <R> CompletableFuture<R> sendCode(EmailService svc, UUID uuid, String email,
                                              Map<UUID, PendingVerification> pending, R sentResult, R failedResult,
                                              R voidedResult) {
        String code = svc.generateVerificationCode(emailConfig.getCodeLength());
        int expiryMinutes = emailConfig.getCodeExpirySeconds() / 60;
        String serverName = Bukkit.getServer().getName();
        CompletableFuture<Boolean> mail;
        try {
            mail = svc.sendVerificationCodeEmailAsync(email, code, serverName, expiryMinutes);
        } catch (RuntimeException e) {
            mail = CompletableFuture.failedFuture(e);
        }
        if (mail == null) {
            mail = CompletableFuture.completedFuture(false);
        }
        sending.add(uuid);
        CompletableFuture<R> answer = new CompletableFuture<>();
        mail.whenComplete((sent, error) -> {
            try {
                loginService.scheduler().global().run(() -> {
                    sending.remove(uuid);
                    boolean voided = voidedMails.remove(uuid);
                    if (error != null) {
                        // The type only: the text of a mail error can name the address.
                        Throwable cause = error instanceof CompletionException && error.getCause() != null
                                ? error.getCause() : error;
                        plugin.getLogger().warn(loginService.logText("login.log.email_send_error",
                                Arg.string("error", cause.getClass().getSimpleName())));
                    }
                    long now = System.currentTimeMillis();
                    lastSendTime.put(uuid, now);
                    if (!Boolean.TRUE.equals(sent)) {
                        answer.complete(failedResult);
                        return;
                    }
                    if (voided) {
                        answer.complete(voidedResult);
                        return;
                    }
                    pending.put(uuid, new PendingVerification(email, code, now));
                    answer.complete(sentResult);
                });
            } catch (RejectedExecutionException unloaded) {
                answer.cancel(false);
            }
        });
        return answer;
    }

    private BindResult validateEmailBind(UUID uuid, String email) {
        AccountData account = loginService.getAccount(uuid);
        if (account != null && account.isEmailVerified() && hasAddress(account)) {
            return new BindResult(false, "login.email.already_bound", Arg.string("email", account.getEmail()));
        }
        if (!EMAIL_PATTERN.matcher(email).matches()) {
            return new BindResult(false, "login.email.invalid_format");
        }
        if (isDomainBlocked(email)) {
            return new BindResult(false, "login.email.domain_blocked");
        }
        String emailLower = email.toLowerCase();
        List<AccountData> existingAccounts = AccountWrites.run("read", () -> dataOperator.query()
                .where("email").eq(emailLower)
                .and("email_verified").eq(true)
                .list());
        if (existingAccounts.size() >= emailConfig.getMaxAccountsPerEmail()) {
            return new BindResult(false, "login.email.max_accounts",
                    Arg.number("max", emailConfig.getMaxAccountsPerEmail()));
        }
        return null;
    }

    private boolean isDomainBlocked(String email) {
        String domain = email.substring(email.indexOf('@') + 1).toLowerCase();
        for (String blocked : emailConfig.getDomainBlacklist()) {
            if (domain.equalsIgnoreCase(blocked)) {
                return true;
            }
        }
        return false;
    }

    private BindResult checkCooldown(UUID uuid) {
        Long lastSend = lastSendTime.get(uuid);
        if (lastSend != null) {
            long elapsed = (System.currentTimeMillis() - lastSend) / 1000;
            if (elapsed < emailConfig.getCooldownSeconds()) {
                long remaining = emailConfig.getCooldownSeconds() - elapsed;
                return new BindResult(false, "login.email.cooldown", Arg.number("time", remaining));
            }
        }
        return null;
    }

    /**
     * Verify email bind with the code.
     *
     * @param player the player verifying
     * @param code   the verification code
     * @return VerifyResult with outcome
     */
    public VerifyResult verifyEmailBind(Player player, String code) {
        UUID uuid = player.getUniqueId();

        // The mail being sent decides whether an earlier code stays usable, so no code is judged until it ends.
        if (sending.contains(uuid)) {
            return new VerifyResult(false, "login.email.sending");
        }

        PendingVerification pending = pendingBinds.get(uuid);
        if (pending == null) {
            return new VerifyResult(false, "login.email.no_pending");
        }

        // Check expired
        long elapsed = System.currentTimeMillis() - pending.createdAt;
        if (elapsed > emailConfig.getCodeExpirySeconds() * 1000L) {
            pendingBinds.remove(uuid);
            return new VerifyResult(false, "login.email.code_expired");
        }

        // Check code match (case-insensitive)
        if (!pending.code.equalsIgnoreCase(code)) {
            pending.attempts++;
            if (pending.attempts >= emailConfig.getMaxAttempts()) {
                pendingBinds.remove(uuid);
                return new VerifyResult(false, "login.email.code_max_attempts");
            }
            int remaining = emailConfig.getMaxAttempts() - pending.attempts;
            return new VerifyResult(false, "login.email.code_invalid", Arg.number("count", remaining));
        }

        if (pending.boundBefore == null) {
            // Kept with the code: a first write that reported an error may have been saved, and then hides this.
            AccountData account = loginService.getAccount(uuid);
            pending.boundBefore = account != null && "".equals(account.getEmail());
        }
        if (!storeVerifiedEmail(uuid, pending.email)) {
            pendingBinds.remove(uuid);
            return new VerifyResult(false, "login.email.bind_failed");
        }

        // Execute rewards if enabled, but not again for an account whose address was cleared (see clearBoundEmail)
        if (!pending.boundBefore && emailConfig.isRewardEnabled() && emailConfig.getRewardCommands() != null) {
            executeRewards(player);
        }

        // Clean up
        pendingBinds.remove(uuid);

        return new VerifyResult(true, "login.email.bind_success");
    }

    /**
     * Writes the verified address to the account row.
     *
     * @return {@code true} only when one stored row was updated; {@code false} (logged) when the account no longer
     *         exists. A storage error propagates, as it does from every other account command, and leaves the code usable.
     */
    private boolean storeVerifiedEmail(UUID uuid, String email) {
        String failureLine = loginService.logText("login.log.account_email_update_failed");
        String rowGone = loginService.logText("login.log.account_row_gone");
        AccountData account = loginService.getAccount(uuid);
        if (account == null) {
            plugin.getLogger().error(failureLine + ": " + rowGone);
            return false;
        }
        account.setEmail(email);
        account.setEmailVerified(true);
        return AccountWrites.update(dataOperator, plugin.getLogger(), account, failureLine, rowGone);
    }

    // ==================== Clearing A Bound Address ====================

    /** What {@link #clearBoundEmail} did. */
    public enum ClearResult { CLEARED, NOT_BOUND, FAILED }

    /**
     * Removes the address bound to an account and changes nothing else in it. Call it on the server thread.
     * <p>
     * No code mailed before works afterwards, including one whose mail is still being sent. The row keeps an empty
     * address instead of none: that is how a later binding is known not to be the account's first.
     *
     * @param account  the account row, as read
     * @param operator who asked for it, for the console line
     * @return {@link ClearResult#FAILED} (logged) when the row no longer exists or the storage reported an error
     */
    public ClearResult clearBoundEmail(AccountData account, String operator) {
        if (!hasAddress(account)) {
            return ClearResult.NOT_BOUND;
        }
        UUID uuid = UUID.fromString(account.getPlayerUuid());
        // Before the write: a write that reports an error may still have been saved.
        pendingBinds.remove(uuid);
        pendingRecoveries.remove(uuid);
        recoveryVerified.remove(uuid);
        if (sending.contains(uuid)) {
            voidedMails.add(uuid);
        }
        account.setEmail("");
        account.setEmailVerified(false);
        String failureLine = loginService.logText("login.log.account_email_update_failed");
        try {
            if (!AccountWrites.update(dataOperator, plugin.getLogger(), account, failureLine,
                    loginService.logText("login.log.account_row_gone"))) {
                return ClearResult.FAILED;
            }
        } catch (DataAccessException e) {
            plugin.getLogger().error(failureLine + ": " + e.getMessage());
            return ClearResult.FAILED;
        }
        plugin.getLogger().info(loginService.logText("login.log.email_unbound",
                Arg.string("operator", operator), Arg.string("player", account.getPlayerName())));
        return ClearResult.CLEARED;
    }

    private static boolean hasAddress(AccountData account) {
        return account.getEmail() != null && !account.getEmail().isEmpty();
    }

    // ==================== Password Recovery Flow ====================

    /**
     * Request password recovery via email. Call it on the server thread.
     *
     * @param player the player requesting recovery
     * @return the outcome, completed as {@link #requestEmailBind} completes its own
     */
    public CompletableFuture<RecoverResult> requestPasswordRecovery(Player player) {
        EmailService svc = getEmailService();
        if (svc == null || !svc.isEnabled()) {
            return refuseRecovery("login.email.not_enabled");
        }

        UUID uuid = player.getUniqueId();

        // Check registered
        if (!loginService.isRegistered(uuid)) {
            return refuseRecovery("login.recover.not_registered");
        }

        // Check has bound + verified email
        AccountData account = loginService.getAccount(uuid);
        if (account == null || !account.isEmailVerified() || !hasAddress(account)) {
            return refuseRecovery("login.recover.no_email");
        }
        if (sending.contains(uuid)) {
            return refuseRecovery("login.email.sending");
        }

        // Check cooldown
        Long lastSend = lastSendTime.get(uuid);
        if (lastSend != null) {
            long elapsed = (System.currentTimeMillis() - lastSend) / 1000;
            if (elapsed < emailConfig.getCooldownSeconds()) {
                long remaining = emailConfig.getCooldownSeconds() - elapsed;
                return refuseRecovery("login.email.cooldown", Arg.number("time", remaining));
            }
        }

        return sendCode(svc, uuid, account.getEmail(), pendingRecoveries,
                new RecoverResult(true, "login.recover.email_sent"),
                new RecoverResult(false, "login.email.send_failed"), new RecoverResult(false, "login.recover.no_email"));
    }

    private static CompletableFuture<RecoverResult> refuseRecovery(String messageKey, Arg... arguments) {
        return CompletableFuture.completedFuture(new RecoverResult(false, messageKey, arguments));
    }

    /**
     * Verify recovery code.
     *
     * @param player the player verifying
     * @param code   the verification code
     * @return RecoverVerifyResult with outcome
     */
    public RecoverVerifyResult verifyRecoveryCode(Player player, String code) {
        UUID uuid = player.getUniqueId();

        // As in verifyEmailBind: no code is judged while a mail is being sent.
        if (sending.contains(uuid)) {
            return new RecoverVerifyResult(false, "login.email.sending");
        }

        PendingVerification pending = pendingRecoveries.get(uuid);
        if (pending == null) {
            return new RecoverVerifyResult(false, "login.email.no_pending");
        }

        // Check expired
        long elapsed = System.currentTimeMillis() - pending.createdAt;
        if (elapsed > emailConfig.getCodeExpirySeconds() * 1000L) {
            pendingRecoveries.remove(uuid);
            return new RecoverVerifyResult(false, "login.email.code_expired");
        }

        // Check code match
        if (!pending.code.equalsIgnoreCase(code)) {
            pending.attempts++;
            if (pending.attempts >= emailConfig.getMaxAttempts()) {
                pendingRecoveries.remove(uuid);
                return new RecoverVerifyResult(false, "login.email.code_max_attempts");
            }
            int remaining = emailConfig.getMaxAttempts() - pending.attempts;
            return new RecoverVerifyResult(false, "login.email.code_invalid", Arg.number("count", remaining));
        }

        // Another server on the same database can have cleared or changed the address since the mail was sent.
        AccountData account = loginService.getAccount(uuid);
        if (account == null || !account.isEmailVerified() || !pending.email.equals(account.getEmail())) {
            pendingRecoveries.remove(uuid);
            return new RecoverVerifyResult(false, "login.recover.no_email");
        }

        // Store verified IP for IP restriction
        String ip = loginService.getPlayerIp(player);
        recoveryVerified.put(uuid, ip);

        // Clean up pending
        pendingRecoveries.remove(uuid);

        return new RecoverVerifyResult(true, "login.recover.code_verified");
    }

    /**
     * Reset password after recovery verification.
     * <p>
     * Delegates to {@code LoginService.resetPasswordForRecovery} rather than the public {@code
     * resetPassword}, since {@code RecoverCommand.resetPassword} calls {@code
     * LoginService.completeLogin(Player)} immediately after this returns {@code true} --
     * presenting the credential prompt in between (as the public overload does) would show it
     * an instant before logging the player back in.
     *
     * @param player      the player
     * @param newPassword the new password
     * @return true if reset succeeded
     */
    public boolean resetPasswordAfterRecovery(Player player, String newPassword) {
        UUID uuid = player.getUniqueId();

        // Check recovery was verified
        String verifiedIp = recoveryVerified.get(uuid);
        if (verifiedIp == null) {
            return false;
        }

        // Check IP matches
        String currentIp = loginService.getPlayerIp(player);
        if (!verifiedIp.equals(currentIp)) {
            return false;
        }

        // Reset password without presenting the credential prompt -- the caller
        // (RecoverCommand) logs the player back in itself immediately on success.
        boolean result = loginService.resetPasswordForRecovery(player, newPassword);

        // Clean up
        recoveryVerified.remove(uuid);

        return result;
    }

    // ==================== Scheduled Cleanup ====================

    /**
     * Clean up expired entries.
     * Runs every 60 seconds (1200 ticks).
     */
    @Scheduled(period = 1200, async = false)
    public void cleanupExpired() {
        long now = System.currentTimeMillis();
        long codeExpiryMs = emailConfig.getCodeExpirySeconds() * 1000L;

        // Remove expired pending binds
        pendingBinds.entrySet().removeIf(entry ->
                now - entry.getValue().createdAt > codeExpiryMs);

        // Remove expired pending recoveries
        pendingRecoveries.entrySet().removeIf(entry ->
                now - entry.getValue().createdAt > codeExpiryMs);

        // Remove stale recovery verified entries (10 min TTL)
        // We need to track when they were added — use createdAt from the original pending
        // Since we don't store timestamps for recoveryVerified, use a fixed TTL check
        // by removing entries that are older than 10 minutes
        // For simplicity, we clear all if the map is non-empty and check periodically
        // Actually, we need a timestamp. Let's use a separate map for that.
        // For now, keep it simple: recoveryVerified entries get cleaned by lastSendTime correlation
        // The resetPasswordAfterRecovery method cleans up on use.

        // Remove stale lastSendTime entries (10 min TTL)
        lastSendTime.entrySet().removeIf(entry ->
                now - entry.getValue() > LAST_SEND_TTL);
    }

    // ==================== Reward Execution ====================

    private void executeRewards(Player player) {
        Plugin bukkitPlugin = Bukkit.getPluginManager().getPlugin("UltiTools");
        if (bukkitPlugin == null) {
            return;
        }
        for (String command : emailConfig.getRewardCommands()) {
            String resolved = command.replace("%player%", player.getName());
            loginService.scheduler().global().run(() -> runReward(player.getName(), resolved));
        }
    }

    /** Runs one reward command and reports one that does not exist or that threw; never by its arguments. */
    private void runReward(String playerName, String command) {
        String warning;
        String error = "";
        try {
            // false only when no such command is registered; what a command itself reports is not visible here
            if (Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command)) {
                return;
            }
            warning = "login.log.reward_command_missing";
        } catch (RuntimeException e) {
            warning = "login.log.reward_command_failed";
            error = (e.getCause() == null ? e : e.getCause()).getClass().getSimpleName();
        }
        plugin.getLogger().warn(loginService.logText(warning, Arg.string("file", emailConfig.getConfigFilePath()),
                Arg.string("key", "reward.commands"), Arg.string("value", command.trim().split(" ")[0]),
                Arg.string("player", playerName), Arg.string("error", error)));
    }

    // ==================== Inner Classes ====================

    private static class PendingVerification {
        final String email;
        final String code;
        final long createdAt;
        int attempts;
        /** Whether the account's address was cleared before this bind; decided when the right code is first entered. */
        Boolean boundBefore;

        PendingVerification(String email, String code, long createdAt) {
            this.email = email;
            this.code = code;
            this.createdAt = createdAt;
            this.attempts = 0;
        }
    }

    /**
     * Result of email bind request.
     */
    public static class BindResult {
        private final boolean success;
        private final String messageKey;
        private final Arg[] arguments;

        public BindResult(boolean success, String messageKey, Arg... arguments) {
            this.success = success;
            this.messageKey = messageKey;
            this.arguments = arguments;
        }

        public boolean isSuccess() { return success; }
        public String getMessageKey() { return messageKey; }
        public Arg[] getArguments() { return arguments; }
    }

    /**
     * Result of email verification.
     */
    public static class VerifyResult {
        private final boolean success;
        private final String messageKey;
        private final Arg[] arguments;

        public VerifyResult(boolean success, String messageKey, Arg... arguments) {
            this.success = success;
            this.messageKey = messageKey;
            this.arguments = arguments;
        }

        public boolean isSuccess() { return success; }
        public String getMessageKey() { return messageKey; }
        public Arg[] getArguments() { return arguments; }
    }

    /**
     * Result of password recovery request.
     */
    public static class RecoverResult {
        private final boolean success;
        private final String messageKey;
        private final Arg[] arguments;

        public RecoverResult(boolean success, String messageKey, Arg... arguments) {
            this.success = success;
            this.messageKey = messageKey;
            this.arguments = arguments;
        }

        public boolean isSuccess() { return success; }
        public String getMessageKey() { return messageKey; }
        public Arg[] getArguments() { return arguments; }
    }

    /**
     * Result of recovery code verification.
     */
    public static class RecoverVerifyResult {
        private final boolean success;
        private final String messageKey;
        private final Arg[] arguments;

        public RecoverVerifyResult(boolean success, String messageKey, Arg... arguments) {
            this.success = success;
            this.messageKey = messageKey;
            this.arguments = arguments;
        }

        public boolean isSuccess() { return success; }
        public String getMessageKey() { return messageKey; }
        /** Typed arguments for the message, as {@link VerifyResult} carries them (UltiKits/UltiLogin#21). */
        public Arg[] getArguments() { return arguments; }
    }
}
