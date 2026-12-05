package com.ultikits.plugins.login.gui;

import com.ultikits.ultitools.annotations.EventListener;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;

@EventListener
public class CredentialGuiListener implements Listener {
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        Inventory top = event.getView().getTopInventory();
        if (!CredentialGuiPage.owns(player, top)) {
            return;
        }
        event.setCancelled(true);
        if (top.equals(event.getClickedInventory())) {
            // Grid in UltiTools-API 7.1.0 drops a second left click on the same slot within
            // 250 ms; a keypad must record each intended digit (UltiKits/UltiTools-Reborn#1213).
            CredentialGuiPage.click(player, top, event.getRawSlot());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        if (event.getPlayer() instanceof Player) {
            CredentialGuiPage.close((Player) event.getPlayer(), event.getInventory(), event);
        }
    }
}
