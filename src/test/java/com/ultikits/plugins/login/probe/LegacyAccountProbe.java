package com.ultikits.plugins.login.probe;

import com.ultikits.ultitools.abstracts.UltiToolsPlugin;
import com.ultikits.ultitools.abstracts.data.BaseDataEntity;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Objects;

public final class LegacyAccountProbe extends JavaPlugin implements Listener {
    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (sender != getServer().getConsoleSender()) {
            return false;
        }
        var module = UltiToolsPlugin.getPluginManager().getPluginList().stream()
                .filter(plugin -> plugin.getPluginName().equals("UltiLogin"))
                .findFirst().orElseThrow();
        try {
            var accountType = module.getClass().getClassLoader()
                    .loadClass("com.ultikits.plugins.login.entity.AccountData");
            printAccounts(module, accountType);
            return true;
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not read legacy login_accounts through the loaded module", exception);
        }
    }

    @SuppressWarnings("unchecked")
    private void printAccounts(UltiToolsPlugin module, Class<?> accountType) throws ReflectiveOperationException {
        var accounts = module.getDataOperator((Class<? extends BaseDataEntity<String>>) accountType).getAll();
        getLogger().info("ACCOUNT_ROWS=" + accounts.size());
        for (var account : accounts) {
            for (String field : List.of("Id", "PlayerUuid", "PlayerName", "PasswordHash", "Salt", "LastIp",
                    "LastLogin", "RegisterTime", "RegisterIp", "Email", "EmailVerified", "LoginCount",
                    "FailedAttempts", "LastFailedTime")) {
                String getter = (field.equals("EmailVerified") ? "is" : "get") + field;
                Object value = accountType.getMethod(getter).invoke(account);
                getLogger().info("ACCOUNT " + field + "=" + Objects.toString(value, "<SQL NULL>"));
            }
        }
        getLogger().info("ACCOUNT_READ_COMPLETE");
    }

    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void observeLegacy(AsyncPlayerChatEvent event) {
        observe("legacy", event.getMessage(), event.isCancelled());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void observeModern(AsyncChatEvent event) {
        observe("modern", PlainTextComponentSerializer.plainText().serialize(event.message()), event.isCancelled());
    }

    private void observe(String consumer, String message, boolean cancelled) {
        if (message.startsWith("migration-chat-")) {
            getLogger().info("CHAT " + consumer + " " + message + " cancelled=" + cancelled);
        }
    }
}
