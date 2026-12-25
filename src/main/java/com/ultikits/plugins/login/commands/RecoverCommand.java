package com.ultikits.plugins.login.commands;

import com.ultikits.plugins.login.service.EmailVerificationService;
import com.ultikits.plugins.login.service.EmailVerificationService.RecoverVerifyResult;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.abstracts.command.BaseCommandExecutor;
import com.ultikits.ultitools.annotations.command.*;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * Password recovery command executor.
 * /recover - request recovery code via email
 * /recover <code> <password> <confirm> - reset password
 *
 * @author wisdomme
 * @version 1.0.0
 */
@CmdExecutor(
    alias = {"recover"},
    permission = "ultilogin.recover",
    description = "login.command.recover.description"
)
public class RecoverCommand extends BaseCommandExecutor {

    private final EmailVerificationService emailVerificationService;
    private final LoginService loginService;

    public RecoverCommand(EmailVerificationService emailVerificationService, LoginService loginService) {
        this.emailVerificationService = emailVerificationService;
        this.loginService = loginService;
    }

    /**
     * /recover - request recovery code
     */
    @CmdMapping(format = "")
    @CmdTarget(CmdTarget.CmdTargetType.PLAYER)
    public void requestRecovery(@CmdSender Player player) {
        // Must NOT be logged in
        if (loginService.isLoggedIn(player.getUniqueId())) {
            player.sendMessage(loginService.text(player, "login.recover.already_logged"));
            return;
        }

        // The answer comes when the mail was sent; a player who left meanwhile gets none.
        emailVerificationService.requestPasswordRecovery(player).thenAccept(result -> {
            if (player.isOnline()) {
                player.sendMessage(loginService.text(player, result.getMessageKey(), result.getArguments()));
            }
        });
    }

    /**
     * /recover <code> <password> <confirm> - reset password
     */
    @CmdMapping(format = "<code> <password> <confirm>")
    @CmdTarget(CmdTarget.CmdTargetType.PLAYER)
    public void resetPassword(
        @CmdSender Player player,
        @CmdParam("code") String code,
        @CmdParam("password") String newPassword,
        @CmdParam("confirm") String confirm
    ) {
        // Must NOT be logged in
        if (loginService.isLoggedIn(player.getUniqueId())) {
            player.sendMessage(loginService.text(player, "login.recover.already_logged"));
            return;
        }

        // Check password match
        if (!newPassword.equals(confirm)) {
            // Red, like the register and change-password mismatch messages (UltiTools-API 6.3.0 Phase 19 sweep).
            player.sendMessage(loginService.text(player, "login.auth.password_mismatch"));
            return;
        }

        // Check password validity
        if (!loginService.isPasswordValid(newPassword)) {
            player.sendMessage(loginService.getPasswordValidationError(player, newPassword));
            return;
        }

        // Verify code first
        RecoverVerifyResult verifyResult = emailVerificationService.verifyRecoveryCode(player, code);
        if (!verifyResult.isSuccess()) {
            player.sendMessage(loginService.text(player, verifyResult.getMessageKey(), verifyResult.getArguments()));
            return;
        }

        // Reset password
        boolean success = emailVerificationService.resetPasswordAfterRecovery(player, newPassword);
        if (success) {
            loginService.completeLogin(player);
            player.sendMessage(loginService.text(player, "login.recover.success"));
        } else {
            player.sendMessage(loginService.text(player, "login.recover.failed"));
        }
    }

    @Override
    protected void handleHelp(CommandSender sender) {
        sender.sendMessage(loginService.text(sender, "login.help.recover"));
        sender.sendMessage(loginService.text(sender, "login.help.recover_reset"));
    }
}
