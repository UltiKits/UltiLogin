package com.ultikits.plugins.login.gui;

import com.ultikits.ultitools.annotations.EventListener;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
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
        // The client sends a collection gesture after both left clicks have already fired.
        if (event.getClick() != ClickType.DOUBLE_CLICK && top.equals(event.getClickedInventory())) {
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
