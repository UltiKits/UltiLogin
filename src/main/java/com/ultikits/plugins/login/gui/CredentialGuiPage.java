package com.ultikits.plugins.login.gui;

import com.ultikits.plugins.login.config.ConfigTextDefaults;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.scheduling.Ticks;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;

import java.util.function.IntConsumer;

public abstract class CredentialGuiPage {
    private static final String DIGITS = "1234567890";
    private static final int[] DIGIT_SLOTS = {12, 13, 14, 21, 22, 23, 30, 31, 32, 40};
    protected static final int EXIT_SLOT = 45;
    protected static final int CLEAR_SLOT = 47;
    protected static final int DISPLAY_SLOT = 49;
    protected static final int CONFIRM_SLOT = 53;
    protected final Player player;
    protected final LoginService loginService;
    private Component title;
    private Window active;
    // Identity changes even when Clear is followed by the very same digits.
    private Object entry = new Object();

    protected CredentialGuiPage(Player player, LoginService loginService, Component title) {
        this.player = player;
        this.loginService = loginService;
        setTitle(title);
    }

    public final void open() {
        Window previous = active;
        Window next = new Window(this, title);
        active = next;
        render();
        player.openInventory(next.inventory);
        if (isViewing(next)) {
            loginService.markCredentialGuiOpen(player.getUniqueId());
        } else if (active == next) {
            active = isViewing(previous) ? previous : null;
            if (active == null) {
                loginService.markCredentialGuiClosed(player.getUniqueId());
            }
        }
    }

    public final Inventory getInventory() {
        return active == null ? null : active.inventory;
    }

    protected static Component keypadTitle(Player player, LoginService service, ConfigTextDefaults setting) {
        Component rendered = service.text(player, setting);
        return setting.matchesShippedText(service.getConfig(), rendered) ? rendered.color(TextColor.color(0x243651)) : rendered;
    }

    protected final void setTitle(Component title) {
        this.title = title;
    }

    protected final void setItem(int slot, ItemStack item) {
        if (active != null) {
            active.inventory.setItem(slot, item);
        }
    }

    protected final void setButton(int slot, ItemStack item, Runnable action) {
        setItem(slot, item);
        active.actions[slot] = action;
    }

    protected final void fill(ItemStack item) {
        for (int slot = 0; slot < active.inventory.getSize(); slot++) {
            setItem(slot, item);
        }
    }

    public static boolean containsOnlyDigits(String input) {
        return !input.isEmpty() && input.chars().allMatch(c -> DIGITS.indexOf(c) >= 0);
    }

    protected final void renderKeypad(IntConsumer onDigit) {
        for (int i = 0; i < DIGITS.length(); i++) {
            int digit = DIGITS.charAt(i) - '0';
            ItemStack icon = digit == 0
                    ? new ItemStack(Material.ENDER_PEARL, 1)
                    : new ItemStack(Material.LAPIS_LAZULI, digit);
            var meta = icon.getItemMeta();
            meta.displayName(Component.text(digit, NamedTextColor.WHITE, TextDecoration.BOLD));
            icon.setItemMeta(meta);
            setButton(DIGIT_SLOTS[i], icon, () -> onDigit.accept(digit));
        }
    }

    protected abstract void render();

    public abstract void onClose(InventoryCloseEvent event);

    protected final void inputChanged() {
        entry = new Object();
    }

    protected final void submitOnce(Runnable action, boolean automatic) {
        Object pending = entry;
        if (pending == null) {
            return;
        }
        Runnable submit = whileViewing(() -> {
            if (entry == pending) {
                // Consume before callbacks can clear the display or change the registration stage.
                entry = null;
                action.run();
            }
        });
        var scheduler = loginService.scheduler().entity(player);
        if (automatic) {
            scheduler.runLater(Ticks.of(5), submit);
        } else {
            scheduler.run(submit);
        }
    }

    protected final void openNextStage() {
        open();
        // Ignore a trailing Confirm on the tick the window changes. Keep normal empty-input
        // validation once the new stage is visible, without invalidating a digit already typed.
        loginService.scheduler().entity(player).run(whileViewing(() -> {
            if (entry == null) {
                inputChanged();
            }
        }));
    }

    protected final Runnable whileViewing(Runnable action) {
        Window window = active;
        return () -> {
            if (active == window && player.isOnline() && isViewing(window)) {
                action.run();
            }
        };
    }

    private boolean isViewing(Window window) {
        InventoryView view = player.getOpenInventory();
        return window != null && view != null && window.inventory.equals(view.getTopInventory());
    }

    public static boolean owns(Player player, Inventory inventory) {
        return windowFor(player, inventory) != null;
    }

    static void click(Player player, Inventory inventory, int slot) {
        Window window = windowFor(player, inventory);
        if (window != null && window.page.isViewing(window) && slot >= 0 && slot < window.actions.length) {
            Runnable action = window.actions[slot];
            if (action != null) {
                action.run();
            }
        }
    }

    static void close(Player player, Inventory inventory, InventoryCloseEvent event) {
        Window window = windowFor(player, inventory);
        if (window != null) {
            window.page.active = null;
            window.page.onClose(event);
        }
    }

    private static Window windowFor(Player player, Inventory inventory) {
        InventoryHolder holder = inventory == null ? null : inventory.getHolder();
        if (holder instanceof Window) {
            Window window = (Window) holder;
            if (window.page.player == player && window.page.active == window && window.inventory.equals(inventory)) {
                return window;
            }
        }
        return null;
    }

    private static final class Window implements InventoryHolder {
        private final CredentialGuiPage page;
        private final Inventory inventory;
        private final Runnable[] actions = new Runnable[54];

        private Window(CredentialGuiPage page, Component title) {
            this.page = page;
            inventory = Bukkit.createInventory(this, actions.length, title);
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
