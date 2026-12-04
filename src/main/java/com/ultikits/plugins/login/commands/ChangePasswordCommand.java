package com.ultikits.plugins.login.commands;

import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.abstracts.command.BaseCommandExecutor;
import com.ultikits.ultitools.annotations.command.*;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * Change password command executor.
 *
 * @author wisdomme
 * @version 1.1.0
 */
@CmdTarget(CmdTarget.CmdTargetType.PLAYER)
@CmdExecutor(
    alias = {"changepassword", "changepw", "cpw"},
    permission = "ultilogin.changepassword",
    description = "login.command.changepassword.description"
)
public class ChangePasswordCommand extends BaseCommandExecutor {

    private final LoginService loginService;

    public ChangePasswordCommand(LoginService loginService) {
        this.loginService = loginService;
    }
    
    @CmdMapping(format = "<oldPassword> <newPassword> <confirm>")
    public void changePassword(
        @CmdSender Player player, 
        @CmdParam("oldPassword") String oldPassword,
        @CmdParam("newPassword") String newPassword,
        @CmdParam("confirm") String confirm
    ) {
        // Check if logged in
        if (!loginService.isLoggedIn(player.getUniqueId())) {
            player.sendMessage(loginService.text(player, "login.auth.please_login_first"));
            return;
        }
        
        // Validate new password based on mode
        if (!loginService.isPasswordValid(newPassword)) {
            player.sendMessage(loginService.getPasswordValidationError(player, newPassword));
            return;
        }
        
        // Check confirm
        if (!newPassword.equals(confirm)) {
            player.sendMessage(loginService.text(player, "login.change.password_mismatch"));
            return;
        }
        
        // Change password
        if (loginService.changePassword(player.getUniqueId(), oldPassword, newPassword)) {
            player.sendMessage(loginService.text(player, "login.change.password_success"));
        } else {
            player.sendMessage(loginService.text(player, "login.change.password_wrong"));
        }
    }
    
    @CmdMapping(format = "")
    public void help(@CmdSender Player player) {
        handleHelp(player);
    }
    
    @Override
    protected void handleHelp(CommandSender sender) {
        sender.sendMessage(loginService.text(sender, "login.help.change_password"));
        HelpLines.passwordPolicy(sender, loginService);
    }
}
