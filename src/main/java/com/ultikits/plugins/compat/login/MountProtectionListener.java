package com.ultikits.plugins.compat.login;

import com.ultikits.ultitools.annotations.EventListener;
import com.ultikits.plugins.login.listener.LoginProtectionListener;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityMountEvent;

/** Delegate to the core listener that tracks each connection’s join window. */
@EventListener
public class MountProtectionListener implements Listener {
    private final LoginProtectionListener protection;

    public MountProtectionListener(LoginProtectionListener protection) {
        this.protection = protection;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityMount(EntityMountEvent event) {
        protection.protectMount(event.getEntity(), event);
    }
}
