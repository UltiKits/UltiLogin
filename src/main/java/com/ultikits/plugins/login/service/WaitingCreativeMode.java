package com.ultikits.plugins.login.service;

import com.ultikits.plugins.login.util.LoginText;
import com.ultikits.ultitools.abstracts.UltiToolsPlugin;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Creative mode that an administrator gets once they have logged in. Until then they are in survival mode.
 * Server-thread only.
 * <p>
 * The mark is kept in the player's own persistent data, which the server saves together with the game mode, so the two
 * always agree after a crash, a restart or a quit without a login.
 */
final class WaitingCreativeMode {
    /** A player with this permission counts as an administrator, like an operator. */
    private static final String ADMINISTRATOR_PERMISSION = "minecraft.commandblock";
    private static final NamespacedKey KEY = new NamespacedKey("ultilogin", "creative_after_login");
    private static final byte WALKING = 0;
    private static final byte FLYING = 1;

    private final UltiToolsPlugin plugin;
    /** Injected into the service after this object is made. */
    private final Supplier<Messages> messages;
    /** Players whose change to survival mode another plugin refused, already reported for this connection. */
    private final Set<UUID> reported = new HashSet<>();

    WaitingCreativeMode(UltiToolsPlugin plugin, Supplier<Messages> messages) {
        this.plugin = plugin;
        this.messages = messages;
    }

    /**
     * Forget the mark of an earlier connection when the server forces another game mode on everyone who joins: without
     * the mark, this player would be in that mode too.
     */
    void joined(Player player) {
        reported.remove(player.getUniqueId());
        if (mark(player) != null && Bukkit.forcesDefaultGameMode() && Bukkit.getDefaultGameMode() != GameMode.CREATIVE) {
            forget(player);
        }
    }

    /** Put an administrator in creative mode into survival mode, still hovering if they were flying. */
    void hold(Player player) {
        if (player.getGameMode() != GameMode.CREATIVE) {
            resume(player);
            return;
        }
        if (!isAdministrator(player)) {
            forget(player);
            return;
        }
        // The change to survival mode ends flight.
        boolean flying = player.isFlying();
        player.setGameMode(GameMode.SURVIVAL);
        if (player.getGameMode() == GameMode.CREATIVE) {
            if (reported.add(player.getUniqueId())) {
                plugin.getLogger().warn(LoginText.serverPlain(messages.get(), "login.log.creative_mode_kept",
                        Arg.string("player", player.getName())));
            }
            return;
        }
        // Written after the change, which removes any earlier mark (see changed).
        write(player, flying ? FLYING : WALKING);
        hover(player, flying);
    }

    /** Every second while the player waits: they may have become an administrator since they joined. */
    void recheck(Player player) {
        if (player != null && player.getGameMode() == GameMode.CREATIVE && isAdministrator(player)) {
            hold(player);
        }
    }

    /** A player marked earlier: loading their data ended the hovering, or something else changed the game mode. */
    private void resume(Player player) {
        Byte mark = mark(player);
        if (mark == null) {
            return;
        }
        if (player.getGameMode() == GameMode.SURVIVAL) {
            hover(player, mark == FLYING);
        } else {
            forget(player);
        }
    }

    /**
     * Something is about to put a player who has not logged in into creative mode.
     *
     * @return whether that has to wait for the login; it is then remembered
     */
    boolean postpone(Player player) {
        boolean marked = mark(player) != null;
        if (!marked && !isAdministrator(player)) {
            return false;
        }
        if (!marked) {
            write(player, WALKING);
        }
        return true;
    }

    /** Something put a player who has not logged in into another mode than creative: that one stays. */
    void changed(Player player) {
        forget(player);
    }

    /** The player has logged in. */
    void release(Player player) {
        Byte mark = mark(player);
        if (mark == null) {
            return;
        }
        forget(player);
        player.setGameMode(GameMode.CREATIVE);
        if (mark == FLYING) {
            // Another plugin may have refused creative mode; then the hovering ends here.
            boolean creative = player.getGameMode() == GameMode.CREATIVE;
            player.setAllowFlight(creative);
            player.setFlying(creative);
        }
    }

    private static void hover(Player player, boolean flying) {
        if (flying) {
            player.setAllowFlight(true);
            player.setFlying(true);
        }
    }

    private static boolean isAdministrator(Player player) {
        return player.isOp() || player.hasPermission(ADMINISTRATOR_PERMISSION);
    }

    private static Byte mark(Player player) {
        return player.getPersistentDataContainer().get(KEY, PersistentDataType.BYTE);
    }

    private static void write(Player player, byte mark) {
        player.getPersistentDataContainer().set(KEY, PersistentDataType.BYTE, mark);
    }

    private static void forget(Player player) {
        player.getPersistentDataContainer().remove(KEY);
    }
}
