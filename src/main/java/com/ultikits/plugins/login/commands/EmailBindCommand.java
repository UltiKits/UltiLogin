package com.ultikits.plugins.login.commands;

import com.ultikits.plugins.login.service.EmailVerificationService;
import com.ultikits.plugins.login.service.EmailVerificationService.VerifyResult;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.abstracts.command.BaseCommandExecutor;
import com.ultikits.ultitools.annotations.command.*;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * Email binding command executor.
 * /regs <email> - bind email
 * /regs <code> - verify email binding
 *
 * @author wisdomme
 * @version 1.0.0
 */
@CmdExecutor(
    alias = {"regs"},
    permission = "ultilogin.email",
    description = "login.command.regs.description"
)
public class EmailBindCommand extends BaseCommandExecutor {

    private final EmailVerificationService emailVerificationService;
    private final LoginService loginService;

    public EmailBindCommand(EmailVerificationService emailVerificationService, LoginService loginService) {
        this.emailVerificationService = emailVerificationService;
        this.loginService = loginService;
    }

    @CmdMapping(format = "<arg>")
    @CmdTarget(CmdTarget.CmdTargetType.PLAYER)
    public void handleCommand(@CmdSender Player player, @CmdParam("arg") String arg) {
        // Must be logged in
        if (!loginService.isLoggedIn(player.getUniqueId())) {
            // Red, as /changepassword and /setpassword send the same key (UltiTools-API 6.3.0 Phase 19, D19-155).
            player.sendMessage(loginService.text(player, "login.auth.please_login_first"));
            return;
        }

        if (arg.contains("@")) {
            // Email binding: /regs user@example.com
            // The answer comes when the mail was sent; a player who left meanwhile gets none.
            emailVerificationService.requestEmailBind(player, arg).thenAccept(result -> {
                if (player.isOnline()) {
                    player.sendMessage(loginService.text(player, result.getMessageKey(), result.getArguments()));
                }
            });
        } else {
            // Code verification: /regs 123456
            VerifyResult result = emailVerificationService.verifyEmailBind(player, arg);
            player.sendMessage(loginService.text(player, result.getMessageKey(), result.getArguments()));
        }
    }

    @CmdMapping(format = "")
    @CmdTarget(CmdTarget.CmdTargetType.PLAYER)
    public void help(@CmdSender Player player) {
        handleHelp(player);
    }

    @Override
    protected void handleHelp(CommandSender sender) {
        sender.sendMessage(loginService.text(sender, "login.help.email_bind"));
        sender.sendMessage(loginService.text(sender, "login.help.email_verify"));
    }
}
