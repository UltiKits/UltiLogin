package com.ultikits.plugins.login.gui;

import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.abstracts.UltiToolsPlugin;

import com.ultikits.plugins.login.config.ConfigTextDefaults;
import com.ultikits.ultitools.text.Arg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import com.ultikits.ultitools.scheduling.TaskHandle;
import com.ultikits.ultitools.scheduling.Ticks;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * GUI page for player login with numeric keypad.
 * 54-slot GUI with:
 * - Numbers 1-9 (wool blocks with quantity representing number)
 * - Confirm button (green)
 * - Clear button (red)
 * - Exit button (orange)
 *
 * @author wisdomme
 * @version 1.0.0
 */
public final class LoginGUIPage extends CredentialGuiPage {

    private final UltiToolsPlugin plugin;
    private final StringBuilder passwordInput = new StringBuilder();
    private final int passwordLength;

    // Number slots in 54-slot inventory (arranged as keypad)
    private static final int[] NUMBER_SLOTS = {
        10, 11, 12,  // 1, 2, 3
        19, 20, 21,  // 4, 5, 6
        28, 29, 30   // 7, 8, 9
    };

    // Control button slots
    private static final int CONFIRM_SLOT = 24;
    private static final int CLEAR_SLOT = 33;
    private static final int EXIT_SLOT = 42;
    private static final int DISPLAY_SLOT = 4;

    public LoginGUIPage(Player player, UltiToolsPlugin plugin, LoginService loginService) {
        super(player, loginService, loginService.text(player, ConfigTextDefaults.GUI_LOGIN_TITLE));
        this.plugin = plugin;
        this.passwordLength = loginService.getConfig().getGuiPasswordLength();
    }
    
    @Override
    protected void render() {
        ItemStack background = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta meta = background.getItemMeta();
        meta.displayName(Component.space());
        background.setItemMeta(meta);
        fill(background);
        
        // Add number buttons
        for (int i = 0; i < 9; i++) {
            int number = i + 1;
            setButton(NUMBER_SLOTS[i], createNumberIcon(number), () -> onNumberClick(number));
        }
        
        // Add control buttons
        setButton(CONFIRM_SLOT, createConfirmIcon(), () -> runOnNextTick(this::attemptLogin));
        setButton(CLEAR_SLOT, createClearIcon(), () -> {
            passwordInput.setLength(0);
            updatePasswordDisplay();
        });
        setButton(EXIT_SLOT, createExitIcon(), () -> runOnNextTick(() -> {
            player.closeInventory();
            player.sendMessage(loginService.text(player, ConfigTextDefaults.LOGIN_PROMPT));
        }));
        
        // Add password display
        updatePasswordDisplay();
    }
    
    @Override
    public void onClose(InventoryCloseEvent event) {
        UUID uuid = player.getUniqueId();

        // This GUI is genuinely closing regardless of why -- clear the "credential GUI open"
        // marker unconditionally, before the transition check below, so a queued reopen's own
        // guard (see below) and presentCredentialPrompt's state checks never see a GUI that no
        // longer exists.
        loginService.markCredentialGuiClosed(uuid);

        // Skip entirely while LoginProtectionListener.presentCredentialPrompt is mid-transition
        // to a different credential GUI for this player. That call is the one deliberately
        // closing this GUI -- it is already about to open the correct one itself -- so this hook
        // must not schedule a reopen of its own, regardless of what the state checks below would
        // otherwise say.
        if (loginService.isCredentialGuiTransitioning(uuid)) {
            return;
        }

        // If still registered and not yet logged in, reopen after a short delay. Checking
        // isRegistered too (not just isLoggedIn) closes the other half of the same defect: an
        // admin unregistering this player while this GUI was open used to leave isLoggedIn false
        // forever, so this hook kept reopening a login GUI for an account that no longer exists,
        // fighting the register GUI the revocation prompt opened over it every 10 ticks.
        if (loginService.isRegistered(uuid) && !loginService.isLoggedIn(uuid)
                && !loginService.hasNoGamePassword(uuid)) {
            // An admin password reset (or self-service change) landing during this delay leaves
            // isRegistered/isLoggedIn unchanged, so the state check above cannot by itself detect
            // that a credential change has already opened a fresh credential GUI in the meantime.
            // Two independent defenses close that:
            // (1) presentCredentialPrompt cancels this exact task via
            // loginService.cancelPendingCredentialGuiReopen before opening its own GUI, and (2)
            // this runnable re-checks isCredentialGuiTransitioning/isCredentialGuiOpen fresh, at
            // the moment it actually fires, rather than trusting the state read 10 ticks ago.
            TaskHandle task = loginService.scheduler().entity(player).runLater(
                Ticks.of(10),
                () -> {
                    loginService.clearCredentialGuiReopenTask(uuid);
                    if (player.isOnline()
                            && !loginService.isCredentialGuiTransitioning(uuid)
                            && !loginService.isCredentialGuiOpen(uuid)
                            && loginService.isRegistered(uuid)
                            && !loginService.isLoggedIn(uuid)
                            && !loginService.hasNoGamePassword(uuid)) {
                        new LoginGUIPage(player, plugin, loginService).open();
                    }
                }
            );
            loginService.registerCredentialGuiReopenTask(uuid, task);
        }
    }
    
    /**
     * Handle number button click.
     */
    private void onNumberClick(int number) {
        if (passwordInput.length() < passwordLength) {
            passwordInput.append(number);
            updatePasswordDisplay();
            
            // Auto-submit if password is complete
            if (passwordInput.length() == passwordLength) {
                // Small delay before auto-submit
                loginService.scheduler().entity(player).runLater(Ticks.of(5), whileViewing(this::attemptLogin));
            }
        }
    }
    
    /**
     * Attempt login with current password.
     */
    private void attemptLogin() {
        String password = passwordInput.toString();
        LoginService.LoginResult result = loginService.login(player, password);
        
        if (result.isSuccess()) {
            player.closeInventory();
            player.sendMessage(result.getMessage());
        } else {
            // Clear password and show error
            passwordInput.setLength(0);
            updatePasswordDisplay();
            player.sendMessage(result.getMessage());
        }
    }
    
    /**
     * Update password display.
     */
    private void updatePasswordDisplay() {
        ItemStack display = new ItemStack(Material.PAPER);
        ItemMeta meta = display.getItemMeta();
        if (meta != null) {
            meta.displayName(loginService.text(player, "login.gui.password_display"));
            
            List<Component> lore = new ArrayList<>();
            lore.add(Component.empty());
            
            // Show masked password
            StringBuilder masked = new StringBuilder();
            for (int i = 0; i < passwordLength; i++) {
                if (i < passwordInput.length()) {
                    masked.append("●");
                } else {
                    masked.append("○");
                }
                if (i < passwordLength - 1) {
                    masked.append(" ");
                }
            }
            lore.add(Component.text(masked.toString(), NamedTextColor.WHITE));
            lore.add(Component.empty());
            lore.add(loginService.text(player, "login.gui.entered",
                    Arg.number("current", passwordInput.length()), Arg.number("total", passwordLength)));
            
            meta.lore(lore);
            display.setItemMeta(meta);
        }
        
        setItem(DISPLAY_SLOT, display);
    }
    
    /**
     * Create number icon with wool.
     */
    private ItemStack createNumberIcon(int number) {
        ItemStack wool = new ItemStack(DIGIT_MATERIALS[number - 1], number);
        
        ItemMeta meta = wool.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text(number, NamedTextColor.WHITE, TextDecoration.BOLD));
            wool.setItemMeta(meta);
        }
        
        return wool;
    }
    
    /**
     * Create confirm button.
     */
    private ItemStack createConfirmIcon() {
        ItemStack glass = new ItemStack(Material.GREEN_STAINED_GLASS_PANE);
        ItemMeta meta = glass.getItemMeta();
        if (meta != null) {
            meta.displayName(loginService.text(player, "login.gui.login_confirm_button"));
            List<Component> lore = new ArrayList<>();
            lore.add(loginService.text(player, "login.gui.login_confirm_lore"));
            meta.lore(lore);
            glass.setItemMeta(meta);
        }
        
        return glass;
    }
    
    /**
     * Create clear button.
     */
    private ItemStack createClearIcon() {
        ItemStack glass = new ItemStack(Material.RED_STAINED_GLASS_PANE);
        ItemMeta meta = glass.getItemMeta();
        if (meta != null) {
            meta.displayName(loginService.text(player, "login.gui.clear_button"));
            List<Component> lore = new ArrayList<>();
            lore.add(loginService.text(player, "login.gui.clear_lore"));
            meta.lore(lore);
            glass.setItemMeta(meta);
        }
        
        return glass;
    }
    
    /**
     * Create exit button.
     */
    private ItemStack createExitIcon() {
        ItemStack glass = new ItemStack(Material.ORANGE_STAINED_GLASS_PANE);
        ItemMeta meta = glass.getItemMeta();
        if (meta != null) {
            meta.displayName(loginService.text(player, "login.gui.exit_button"));
            List<Component> lore = new ArrayList<>();
            lore.add(loginService.text(player, "login.gui.login_exit_lore"));
            lore.add(loginService.text(player, "login.gui.login_exit_warning"));
            meta.lore(lore);
            glass.setItemMeta(meta);
        }
        
        return glass;
    }
    
    private void runOnNextTick(Runnable action) {
        loginService.scheduler().entity(player).run(whileViewing(action));
    }

    /**
     * Open the login GUI for a player.
     */
    public static void open(Player player, UltiToolsPlugin plugin, LoginService loginService) {
        new LoginGUIPage(player, plugin, loginService).open();
    }
}
