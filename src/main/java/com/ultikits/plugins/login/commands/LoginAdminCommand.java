package com.ultikits.plugins.login.commands;

import com.ultikits.plugins.login.config.ConfigTextDefaults;
import com.ultikits.plugins.login.entity.AccountData;
import com.ultikits.plugins.login.service.EmailVerificationService;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.abstracts.command.BaseCommandExecutor;
import com.ultikits.ultitools.annotations.command.*;
import com.ultikits.ultitools.text.Arg;
import net.kyori.adventure.text.Component;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.UUID;

/**
 * Admin command executor for login management.
 * Commands:
 * - /logadmin reset <player> [password] - Reset player password
 * - /logadmin forcelogin <player> - Force login a player
 * - /logadmin unregister <player> - Delete player account
 * - /logadmin unbindemail <player> - Clear the email address bound to a player's account
 * - /logadmin info <player> - Show player account info
 *
 * @author wisdomme
 * @version 1.0.0
 */
@CmdTarget(CmdTarget.CmdTargetType.BOTH)
@CmdExecutor(
    alias = {"logadmin", "loginadmin"},
    permission = "ultilogin.admin",
    description = "login.command.logadmin.description"
)
public class LoginAdminCommand extends BaseCommandExecutor {

    private final LoginService loginService;
    private final EmailVerificationService verificationService;

    public LoginAdminCommand(LoginService loginService, EmailVerificationService verificationService) {
        this.loginService = loginService;
        this.verificationService = verificationService;
    }
    
    /**
     * Reset player password with random password.
     */
    @CmdMapping(format = "reset <player>")
    public void resetPassword(@CmdSender CommandSender sender, @CmdParam("player") String playerName) {
        // Find account
        AccountData account = loginService.getAccountByName(playerName);
        if (account == null) {
            accountNotFound(sender, playerName);
            return;
        }
        
        // Reset password
        UUID uuid = UUID.fromString(account.getPlayerUuid());
        String newPassword = loginService.resetPassword(uuid);
        
        if (newPassword != null) {
            sender.sendMessage(loginService.text(sender, ConfigTextDefaults.ADMIN_PASSWORD_RESET,
                    Arg.string("player", playerName), Arg.string("password", newPassword)));
        } else {
            sender.sendMessage(loginService.text(sender, "login.admin.reset_failed"));
        }
    }
    
    /**
     * Reset player password with specific password.
     */
    @CmdMapping(format = "reset <player> <password>")
    public void resetPasswordWithValue(
        @CmdSender CommandSender sender, 
        @CmdParam("player") String playerName,
        @CmdParam("password") String password
    ) {
        // Find account
        AccountData account = loginService.getAccountByName(playerName);
        if (account == null) {
            accountNotFound(sender, playerName);
            return;
        }
        
        // Validate password
        if (!loginService.isPasswordValid(password)) {
            sender.sendMessage(loginService.getPasswordValidationError(sender, password));
            return;
        }
        
        // Reset password
        UUID uuid = UUID.fromString(account.getPlayerUuid());
        if (loginService.resetPassword(uuid, password)) {
            sender.sendMessage(loginService.text(sender, ConfigTextDefaults.ADMIN_PASSWORD_RESET,
                    Arg.string("player", playerName), Arg.string("password", password)));
        } else {
            sender.sendMessage(loginService.text(sender, "login.admin.reset_failed"));
        }
    }
    
    /**
     * Force login a player.
     */
    @CmdMapping(format = "forcelogin <player>")
    public void forceLogin(@CmdSender CommandSender sender, @CmdParam("player") String playerName) {
        Player player = Bukkit.getPlayerExact(playerName);
        if (player == null || !player.isOnline()) {
            sender.sendMessage(loginService.text(sender, ConfigTextDefaults.ADMIN_PLAYER_NOT_FOUND, Arg.string("player", playerName)));
            return;
        }
        
        if (!loginService.isRegistered(player.getUniqueId())) {
            accountNotFound(sender, playerName);
            return;
        }
        
        if (loginService.isLoggedIn(player.getUniqueId())) {
            sender.sendMessage(loginService.text(sender, "login.admin.player_already_logged", Arg.string("player", playerName)));
            return;
        }
        
        if (loginService.forceLogin(player)) {
            sender.sendMessage(loginService.text(sender, ConfigTextDefaults.ADMIN_FORCE_LOGIN, Arg.string("player", player.getName())));
            player.sendMessage(loginService.text(player, "login.admin.force_login_notify"));
        } else {
            sender.sendMessage(loginService.text(sender, "login.admin.force_login_failed"));
        }
    }
    
    /**
     * Unregister a player.
     */
    @CmdMapping(format = "unregister <player>")
    public void unregister(@CmdSender CommandSender sender, @CmdParam("player") String playerName) {
        // Find account
        AccountData account = loginService.getAccountByName(playerName);
        if (account == null) {
            accountNotFound(sender, playerName);
            return;
        }
        
        UUID uuid = UUID.fromString(account.getPlayerUuid());
        if (loginService.unregister(uuid)) {
            sender.sendMessage(loginService.text(sender, ConfigTextDefaults.ADMIN_UNREGISTER, Arg.string("player", playerName)));
        } else {
            sender.sendMessage(loginService.text(sender, "login.admin.unregister_failed"));
        }
    }
    
    /**
     * Clear the email address bound to a player's account, which stays as it is otherwise.
     */
    @CmdMapping(format = "unbindemail <player>")
    public void unbindEmail(@CmdSender CommandSender sender, @CmdParam("player") String playerName) {
        // Find account
        AccountData account = loginService.getAccountByName(playerName);
        if (account == null) {
            accountNotFound(sender, playerName);
            return;
        }

        String reply = switch (verificationService.clearBoundEmail(account, sender.getName())) {
            case CLEARED -> "login.admin.email_unbound";
            case NOT_BOUND -> "login.admin.email_not_bound";
            case FAILED -> "login.admin.email_unbind_failed";
        };
        sender.sendMessage(loginService.text(sender, reply, Arg.string("player", playerName)));
    }

    /**
     * Show player account info.
     */
    @CmdMapping(format = "info <player>")
    public void showInfo(@CmdSender CommandSender sender, @CmdParam("player") String playerName) {
        // Find account
        AccountData account = loginService.getAccountByName(playerName);
        if (account == null) {
            accountNotFound(sender, playerName);
            return;
        }
        
        sender.sendMessage(loginService.text(sender, "login.info.header"));
        field(sender, "login.info.player_name", account.getPlayerName());
        field(sender, "login.info.uuid", account.getPlayerUuid());
        field(sender, "login.info.register_ip", account.getRegisterIp());
        field(sender, "login.info.last_ip", account.getLastIp());
        field(sender, "login.info.login_count", account.getLoginCount());
        Component email = account.getEmail() == null || account.getEmail().isEmpty()
                ? loginService.text(sender, "login.info.email_not_bound") : Component.text(account.getEmail());
        sender.sendMessage(loginService.text(sender, "login.info.email", Arg.component("value", email)));
        Component verification = loginService.text(sender, account.isEmailVerified()
                ? "login.info.verified" : "login.info.not_verified");
        sender.sendMessage(loginService.text(sender, "login.info.email_verified", Arg.component("value", verification)));
        
        // Format timestamps
        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        field(sender, "login.info.register_time", sdf.format(new java.util.Date(account.getRegisterTime())));
        field(sender, "login.info.last_login", sdf.format(new java.util.Date(account.getLastLogin())));
    }
    
    @CmdMapping(format = "")
    public void help(@CmdSender CommandSender sender) {
        handleHelp(sender);
    }
    
    @Override
    protected void handleHelp(CommandSender sender) {
        sender.sendMessage(loginService.text(sender, "login.help.admin_header"));
        sender.sendMessage(loginService.text(sender, "login.help.admin_reset"));
        sender.sendMessage(loginService.text(sender, "login.help.admin_forcelogin"));
        sender.sendMessage(loginService.text(sender, "login.help.admin_unregister"));
        sender.sendMessage(loginService.text(sender, "login.help.admin_unbindemail"));
        sender.sendMessage(loginService.text(sender, "login.help.admin_info"));
    }

    private void field(CommandSender sender, String key, Object value) {
        sender.sendMessage(loginService.text(sender, key, Arg.string("value", String.valueOf(value))));
    }

    private void accountNotFound(CommandSender sender, String playerName) {
        sender.sendMessage(loginService.text(sender, ConfigTextDefaults.ADMIN_ACCOUNT_NOT_FOUND, Arg.string("player", playerName)));
    }
}
