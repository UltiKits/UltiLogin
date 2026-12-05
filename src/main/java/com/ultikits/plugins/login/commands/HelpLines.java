package com.ultikits.plugins.login.commands;

import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.text.Arg;
import org.bukkit.command.CommandSender;

final class HelpLines {
    private HelpLines() {
    }

    static void passwordPolicy(CommandSender sender, LoginService loginService) {
        LoginConfig config = loginService.getConfig();
        if (config.isGuiModeEnabled()) {
            sender.sendMessage(loginService.text(sender, "login.help.password_digits",
                    Arg.number("length", config.getGuiPasswordLength())));
        } else {
            sender.sendMessage(loginService.text(sender, "login.help.password_length",
                    Arg.number("min", config.getMinPasswordLength()), Arg.number("max", config.getMaxPasswordLength())));
        }
    }
}
