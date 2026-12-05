package com.ultikits.plugins.login.commands;

import com.ultikits.plugins.login.config.ConfigTextDefaults;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.abstracts.command.BaseCommandExecutor;
import com.ultikits.ultitools.annotations.command.*;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * Register command executor.
 *
 * @author wisdomme
 * @version 1.1.0
 */
@CmdTarget(CmdTarget.CmdTargetType.PLAYER)
@CmdExecutor(
    alias = {"register", "reg"},
    description = "login.command.register.description"
)
public class RegisterCommand extends BaseCommandExecutor {

    private final LoginService loginService;

    public RegisterCommand(LoginService loginService) {
        this.loginService = loginService;
    }
    
    @CmdMapping(format = "<password> <confirm>")
    public void register(@CmdSender Player player, @CmdParam("password") String password, @CmdParam("confirm") String confirm) {
        // Check if already logged in
        if (loginService.isLoggedIn(player.getUniqueId())) {
            player.sendMessage(loginService.text(player, ConfigTextDefaults.ALREADY_LOGGED));
            return;
        }
        
        // Check if already registered
        if (loginService.isRegistered(player.getUniqueId())) {
            player.sendMessage(loginService.text(player, ConfigTextDefaults.ALREADY_REGISTERED));
            return;
        }
        
        // Validate password based on mode
        if (!loginService.isPasswordValid(password)) {
            player.sendMessage(loginService.getPasswordValidationError(player, password));
            return;
        }
        
        // Check password match
        if (!password.equals(confirm)) {
            player.sendMessage(loginService.text(player, ConfigTextDefaults.PASSWORD_MISMATCH));
            return;
        }
        
        // Register
        if (loginService.register(player, password)) {
            player.sendMessage(loginService.text(player, ConfigTextDefaults.REGISTER_SUCCESS));
        }
    }
    
    @CmdMapping(format = "")
    public void help(@CmdSender Player player) {
        handleHelp(player);
    }
    
    @Override
    protected void handleHelp(CommandSender sender) {
        sender.sendMessage(loginService.text(sender, "login.help.register"));
        HelpLines.passwordPolicy(sender, loginService);
    }
}
