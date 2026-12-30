package com.ultikits.plugins.login.commands;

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
        player.sendMessage(loginService.registerConfirmed(player, password, confirm).getMessage());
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
