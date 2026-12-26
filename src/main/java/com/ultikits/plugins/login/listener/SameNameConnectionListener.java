package com.ultikits.plugins.login.listener;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.abstracts.UltiToolsPlugin;
import com.ultikits.ultitools.annotations.EventListener;
import com.ultikits.ultitools.text.Arg;
import io.papermc.paper.connection.PlayerLoginConnection;
import io.papermc.paper.event.connection.PlayerConnectionValidateLoginEvent;
import net.kyori.adventure.audience.Audience;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;

/**
 * Keeps a logged-in player online when another connection arrives under the same name.
 *
 * <p>From the same address the new connection replaces the old one while sessions are enabled, so a
 * player whose connection dropped can come straight back. Every other one is refused. A player who
 * is online but not logged in does not hold the name.
 *
 * <p>Runs at HIGHEST so that it sees what other plugins decided, and leaves a refusal of theirs as it
 * is. It may run off the server thread: it reads only the list of online players, their addresses
 * and the login state, and keeps its own state in concurrent collections.
 */
@EventListener
public class SameNameConnectionListener implements Listener {
    private static final long LOG_INTERVAL_MILLIS = 60_000L;

    private final UltiToolsPlugin plugin;
    private final LoginService loginService;
    private final Map<UUID, Long> lastLogged = new ConcurrentHashMap<>();
    private final AtomicBoolean failureLogged = new AtomicBoolean();
    private volatile LongSupplier clock = System::currentTimeMillis;

    public SameNameConnectionListener(UltiToolsPlugin plugin, LoginService loginService) {
        this.plugin = plugin;
        this.loginService = loginService;
    }

    /** Replace the clock that spaces the console lines (tests). */
    void setClock(LongSupplier clock) {
        this.clock = clock;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onConnectionValidated(PlayerConnectionValidateLoginEvent event) {
        if (!(event.getConnection() instanceof PlayerLoginConnection connection) || !event.isAllowed()) {
            return;
        }
        try {
            if (Bukkit.getOnlineMode()) {
                return;
            }
            InetSocketAddress address = connection.getClientAddress();
            Player online = playerHoldingTheName(connection.getAuthenticatedProfile(), address);
            if (online != null) {
                event.kickMessage(loginService.text(Audience.empty(), "login.auth.name_in_use"));
                logRefusal(online, address);
            }
        } catch (RuntimeException e) {
            if (failureLogged.compareAndSet(false, true)) {
                plugin.getLogger().warn(e, loginService.logText("login.log.name_check_failed"));
            }
        }
    }

    /** The logged-in player the new connection may not replace, or null when it may go on. */
    private Player playerHoldingTheName(PlayerProfile profile, InetSocketAddress address) {
        boolean matchNames = Bukkit.getServerConfig().isProxyOnlineMode();
        boolean sessions = loginService.getConfig().isSessionEnabled();
        for (Player online : Bukkit.getOnlinePlayers()) {
            boolean sameIdentity = online.getUniqueId().equals(profile.getId())
                    || matchNames && online.getName().equalsIgnoreCase(profile.getName());
            if (sameIdentity && loginService.isLoggedIn(online.getUniqueId())
                    && !(sessions && sameHost(online.getAddress(), address))) {
                return online;
            }
        }
        return null;
    }

    private static boolean sameHost(InetSocketAddress first, InetSocketAddress second) {
        return first != null && second != null && first.getAddress() != null
                && first.getAddress().equals(second.getAddress());
    }

    private void logRefusal(Player online, InetSocketAddress address) {
        long now = clock.getAsLong();
        lastLogged.values().removeIf(logged -> now - logged >= LOG_INTERVAL_MILLIS);
        if (lastLogged.putIfAbsent(online.getUniqueId(), now) == null) {
            String host = address == null || address.getAddress() == null
                    ? "unknown" : address.getAddress().getHostAddress();
            plugin.getLogger().info(loginService.logText("login.log.name_in_use",
                    Arg.string("address", host), Arg.string("player", online.getName())));
        }
    }
}
