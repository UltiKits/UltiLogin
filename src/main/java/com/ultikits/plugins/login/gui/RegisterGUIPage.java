package com.ultikits.plugins.login.gui;

import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.abstracts.UltiToolsPlugin;

import com.ultikits.plugins.login.config.ConfigTextDefaults;
import com.ultikits.ultitools.text.Arg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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
 * GUI page for player registration with numeric keypad.
 * Two-phase registration:
 * 1. Enter password
 * 2. Confirm password
 *
 * @author wisdomme
 * @version 1.0.0
 */
public final class RegisterGUIPage extends CredentialGuiPage {

    private final UltiToolsPlugin plugin;
    private final StringBuilder passwordInput = new StringBuilder();
    private final int passwordLength;

    // Registration state
    private String firstPassword = null;
    private boolean confirmPhase = false;

    public RegisterGUIPage(Player player, UltiToolsPlugin plugin, LoginService loginService) {
        super(player, loginService, keypadTitle(player, loginService, ConfigTextDefaults.GUI_REGISTER_TITLE));
        this.plugin = plugin;
        this.passwordLength = loginService.getConfig().getGuiPasswordLength();
    }
    
    @Override
    protected void render() {
        ItemStack background = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = background.getItemMeta();
        meta.displayName(Component.space());
        background.setItemMeta(meta);
        fill(background);
        
        renderKeypad(this::onNumberClick);

        // Add control buttons
        setButton(CONFIRM_SLOT, createConfirmIcon(), () -> submitOnce(this::processInput, false));
        setButton(CLEAR_SLOT, createClearIcon(), () -> {
            inputChanged();
            passwordInput.setLength(0);
            updatePasswordDisplay();
        });
        setButton(EXIT_SLOT, createExitIcon(), () -> runOnNextTick(() -> {
            player.closeInventory();
            player.sendMessage(loginService.isRegistrationPaused()
                    ? loginService.text(player, "login.auth.registration_paused")
                    : loginService.text(player, ConfigTextDefaults.REGISTER_PROMPT));
        }));
        
        // Add password display
        updatePasswordDisplay();
    }
    
    @Override
    public void onClose(InventoryCloseEvent event) {
        UUID uuid = player.getUniqueId();

        // This GUI is genuinely closing regardless of why -- clear the "credential GUI open"
        // marker unconditionally, before the transition check below -- see LoginGUIPage#onClose
        // for the full explanation (symmetric other half).
        loginService.markCredentialGuiClosed(uuid);

        // Skip entirely while LoginProtectionListener.presentCredentialPrompt is mid-transition
        // to a different credential GUI for this player -- see LoginGUIPage#onClose for the full
        // explanation of why (this is the symmetric other half of that same fix).
        if (loginService.isCredentialGuiTransitioning(uuid)) {
            return;
        }

        // If not registered, reopen GUI after a short delay, unless registration is paused
        if (!loginService.isRegistered(uuid) && !loginService.isRegistrationPaused()) {
            // See LoginGUIPage#onClose for why this task is tracked and re-checked fresh at fire
            // time (symmetric other half of that fix).
            TaskHandle task = loginService.scheduler().entity(player).runLater(
                Ticks.of(10),
                () -> {
                    loginService.clearCredentialGuiReopenTask(uuid);
                    if (player.isOnline()
                            && !loginService.isCredentialGuiTransitioning(uuid)
                            && !loginService.isCredentialGuiOpen(uuid)
                            && !loginService.isRegistered(uuid)) {
                        if (loginService.getConfig().isGuiModeEnabled()) {
                            new RegisterGUIPage(player, plugin, loginService).open();
                        } else {
                            // Keypad mode was turned off by a reload: the chat prompt takes over.
                            loginService.presentCredentialPrompt(player);
                        }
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
            inputChanged();
            updatePasswordDisplay();
            
            // Auto-proceed if password is complete
            if (passwordInput.length() == passwordLength) {
                submitOnce(this::processInput, true);
            }
        }
    }
    
    /**
     * Process the current input.
     */
    private void processInput() {
        String password = passwordInput.toString();
        
        if (!confirmPhase) {
            if (!loginService.isPasswordValid(password)) {
                player.sendMessage(loginService.getPasswordValidationError(player, password));
                return;
            }
            // First phase: set password
            firstPassword = password;
            confirmPhase = true;
            passwordInput.setLength(0);
            
            showStageTitle(keypadTitle(player, loginService, ConfigTextDefaults.GUI_CONFIRM_TITLE));

            updatePasswordDisplay();
            player.sendMessage(loginService.text(player, "login.gui.register_confirm_prompt"));
        } else if (password.isEmpty()) {
            player.sendMessage(loginService.text(player, "login.gui.register_confirm_prompt"));
        } else {
            // Second phase: confirm password
            if (password.equals(firstPassword)) {
                // Passwords match, register
                if (!loginService.isPasswordValid(password)) {
                    // The configured length changed since the first phase
                    player.sendMessage(loginService.getPasswordValidationError(player, password));
                    resetToFirstPhase();
                } else if (loginService.register(player, password)) {
                    player.closeInventory();
                    player.sendMessage(loginService.text(player, ConfigTextDefaults.REGISTER_SUCCESS));
                } else if (loginService.isRegistrationPaused()) {
                    // The refusal named the reason; onClose leaves the keypad closed.
                    player.closeInventory();
                } else {
                    player.sendMessage(loginService.text(player, "login.auth.register_failed"));
                    resetToFirstPhase();
                }
            } else {
                // Passwords don't match
                player.sendMessage(loginService.text(player, ConfigTextDefaults.PASSWORD_MISMATCH));
                resetToFirstPhase();
            }
        }
    }
    
    /**
     * Reset to first password input phase.
     */
    private void resetToFirstPhase() {
        firstPassword = null;
        confirmPhase = false;
        passwordInput.setLength(0);
        showStageTitle(keypadTitle(player, loginService, ConfigTextDefaults.GUI_REGISTER_TITLE));
        updatePasswordDisplay();
    }

    private void showStageTitle(Component title) {
        setTitle(title);
        runOnNextTick(this::open);
    }
    
    /**
     * Update password display.
     */
    private void updatePasswordDisplay() {
        ItemStack display = new ItemStack(Material.PAPER);
        ItemMeta meta = display.getItemMeta();
        if (meta != null) {
            if (confirmPhase) {
                meta.displayName(loginService.text(player, "login.gui.display_confirm"));
            } else {
                meta.displayName(loginService.text(player, "login.gui.display_set"));
            }
            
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
            
            if (confirmPhase) {
                lore.add(Component.empty());
                lore.add(loginService.text(player, "login.gui.register_repeat_hint"));
            } else {
                lore.add(Component.empty());
                lore.add(loginService.text(player, "login.gui.register_digits_hint", Arg.number("length", passwordLength)));
            }
            
            meta.lore(lore);
            display.setItemMeta(meta);
        }
        
        setItem(DISPLAY_SLOT, display);
    }
    
    /**
     * Create confirm button.
     */
    private ItemStack createConfirmIcon() {
        ItemStack icon = new ItemStack(Material.EMERALD);
        ItemMeta meta = icon.getItemMeta();
        if (meta != null) {
            meta.displayName(loginService.text(player, "login.gui.confirm_button"));
            List<Component> lore = new ArrayList<>();
            lore.add(loginService.text(player, "login.gui.register_confirm_lore"));
            meta.lore(lore);
            icon.setItemMeta(meta);
        }
        
        return icon;
    }
    
    /**
     * Create clear button.
     */
    private ItemStack createClearIcon() {
        ItemStack icon = new ItemStack(Material.BUCKET);
        ItemMeta meta = icon.getItemMeta();
        if (meta != null) {
            meta.displayName(loginService.text(player, "login.gui.clear_button"));
            List<Component> lore = new ArrayList<>();
            lore.add(loginService.text(player, "login.gui.clear_lore"));
            meta.lore(lore);
            icon.setItemMeta(meta);
        }
        
        return icon;
    }
    
    /**
     * Create exit button.
     */
    private ItemStack createExitIcon() {
        ItemStack icon = new ItemStack(Material.BARRIER);
        ItemMeta meta = icon.getItemMeta();
        if (meta != null) {
            meta.displayName(loginService.text(player, "login.gui.exit_button"));
            List<Component> lore = new ArrayList<>();
            lore.add(loginService.text(player, "login.gui.register_exit_lore"));
            lore.add(loginService.text(player, "login.gui.register_exit_warning"));
            meta.lore(lore);
            icon.setItemMeta(meta);
        }
        
        return icon;
    }
    
    private void runOnNextTick(Runnable action) {
        loginService.scheduler().entity(player).run(whileViewing(action));
    }

    /**
     * Open the register GUI for a player.
     */
    public static void open(Player player, UltiToolsPlugin plugin, LoginService loginService) {
        new RegisterGUIPage(player, plugin, loginService).open();
    }
}
