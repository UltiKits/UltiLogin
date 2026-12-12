package com.ultikits.plugins.compat.login;

import com.ultikits.ultitools.annotations.EventListener;
import com.ultikits.plugins.login.listener.LoginProtectionListener;
import com.ultikits.plugins.login.service.LoginService;
import io.papermc.paper.event.player.PlayerPickItemEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/** Block and entity picks share the same handler list. */
@EventListener
public class PickItemProtectionListener implements Listener {
    private final LoginService loginService;

    public PickItemProtectionListener(LoginService loginService) {
        this.loginService = loginService;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerPickItem(PlayerPickItemEvent event) {
        Player player = event.getPlayer();
        if (player == null
                || (!LoginProtectionListener.isPluginNpc(player) && !loginService.isLoggedIn(player.getUniqueId()))) {
            event.setCancelled(true);
        }
    }
}
