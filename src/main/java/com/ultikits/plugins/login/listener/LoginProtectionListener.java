package com.ultikits.plugins.login.listener;

import com.ultikits.plugins.login.config.ConfigTextDefaults;
import com.ultikits.plugins.login.gui.CredentialGuiPage;
import com.ultikits.plugins.login.gui.LoginGUIPage;
import com.ultikits.plugins.login.gui.RegisterGUIPage;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.abstracts.UltiToolsPlugin;
import com.ultikits.ultitools.annotations.EventListener;
import com.ultikits.ultitools.scheduling.Ticks;
import com.ultikits.ultitools.text.Arg;
import com.destroystokyo.paper.event.player.PlayerPickupExperienceEvent;
import com.destroystokyo.paper.event.player.PlayerStartSpectatingEntityEvent;
import io.papermc.paper.event.player.AsyncChatEvent;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import io.papermc.paper.event.world.WorldGameRuleChangeEvent;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.util.BoundingBox;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.plugin.Plugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.vehicle.VehicleMoveEvent;
import org.bukkit.entity.Entity;
import org.bukkit.inventory.Inventory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Listener for login protection.
 *
 * <h2>Why each blocked interaction needs its own handler</h2>
 *
 * Bukkit registers and delivers an event on the {@code HandlerList} of its <em>registration
 * class</em> — the nearest class, starting at the event's own class and walking up, that
 * <em>declares</em> a static {@code getHandlerList()}. A subclass declaring its own
 * {@code HandlerList} therefore has a separate dispatch list, and a handler registered for the
 * superclass never receives it.
 * <p>
 * That is what UltiKits/UltiLogin#24 reported: an unauthenticated player could still equip an item
 * onto an armor stand even though {@link PlayerInteractEntityEvent} was handled. Measured in the
 * historical {@code paper-api} 1.21.11-R0.1-SNAPSHOT ({@code javap -p}):
 * {@link PlayerInteractEntityEvent}, {@link PlayerInteractAtEntityEvent} and
 * {@link PlayerArmorStandManipulateEvent} each declare their own {@code HANDLER_LIST}, and the
 * latter two extend {@link PlayerInteractEntityEvent} <em>directly</em> — they are siblings, not a
 * chain. So covering only the interact-at event (which #24's suggested fix named) would still not
 * have covered the armor-stand event itself.
 * <p>
 * Because that gap cannot be seen by reading this class, the set of events an unauthenticated player
 * must not act through is declared as data in
 * {@code LoginProtectionEventCoverageTest}, which asserts this listener against it and fails when a
 * future {@code paper-api} adds a new diverted subclass of anything handled here. Add a handler
 * below and the entry there together.
 *
 * <h2>Sibling listener</h2>
 *
 * The framework registers the recipe-book, mount, item-pick, sign-open and equipment-swap
 * listeners alongside this bean. The mount listener delegates to {@link #protectMount}
 * so it shares this bean's connection state.
 *
 * <h2>One event covered defensively</h2>
 *
 * {@link #onInventoryDrag} is here even though no reachable bypass was demonstrated for it: an
 * unreachable handler in a security net costs nothing, while a wrong premise costs a bypass.
 * <strong>Its presence is not evidence that the bypass existed.</strong> Its javadoc records what
 * was and was not measured.
 * <p>
 * {@link #onSignChange} and {@link #onPlayerEditBook} were both in this group until their premises
 * were measured and disproved — {@code onSignChange} by the {@code PLUGIN} sign-open finding,
 * {@code onPlayerEditBook} by a real-server run of {@code
 * ultilogin.protection.world-interaction-block}. Both are load-bearing, each is the only thing
 * refusing its write, and neither may be deleted as unreachable. See their own javadoc.
 *
 * <h2>Priority, and who gets the last word</h2>
 *
 * Every handler that refuses an action runs at {@link EventPriority#LOWEST} with no {@code ignoreCancelled}, which is
 * this class's long-standing convention and is deliberate: it lets another plugin see these events
 * after this listener and make its own decision. The consequence, recorded so it is not a surprise, is
 * that a plugin listening at {@code HIGH}/{@code HIGHEST} can call {@code setCancelled(false)} and
 * undo any protection here. Raising the priority would stop that, but would also start overriding
 * other plugins' deliberate allowances, so it is not changed unilaterally. The two handlers that keep track of an
 * administrator's game mode ({@link #onCreativeModeBeforeLogin}, {@link #onGameModeChangedBeforeLogin}) run late and
 * ignore cancelled events instead: a change that another plugin refused must not be remembered.
 *
 * <h2>Events deliberately left uncovered</h2>
 *
 * Two subclasses of events handled here declare their own {@code HandlerList} and are left
 * uncovered on purpose. The same two, with the same reasons, are listed in that test's
 * {@code DELIBERATELY_UNCOVERED} map:
 * <ul>
 *   <li>{@link PlayerPortalEvent} — an unauthenticated player may rejoin inside a portal block or
 *   fall into a portal below them, since descending is allowed. This movement listener does not
 *   cancel portal teleports; cancelling them could trap a player inside the portal until they
 *   log in there.</li>
 *   <li>{@code AsyncPlayerChatPreviewEvent} — a preview renders text and mutates no world or
 *   inventory state. Chat itself is already cancelled by {@link #onPlayerChat}, and the class is
 *   {@code @Deprecated} in {@code paper-api} 1.21.11.</li>
 * </ul>
 * Of {@link PlayerTeleportEvent} only the {@code SPECTATE} cause is refused ({@link #onPlayerTeleport}). The others
 * stay allowed on purpose: this module teleports unauthenticated players itself
 * ({@code LoginService#applyNoSessionProtections} sends them to the configured spawn while still unauthenticated,
 * recording the original location to restore on login), and an operator must be able to rescue a stuck player with
 * {@code /tp}. {@link #onPlayerMove} already freezes walking.
 *
 * @author wisdomme
 * @version 1.1.0
 */
@EventListener
public class LoginProtectionListener implements Listener {

    private final UltiToolsPlugin plugin;
    private final LoginService loginService;
    private final Plugin bukkitPlugin;

    /**
     * Connections past their join/vehicle-restore window. Paper 1.19.2-307 and 1.21.4-232 restore
     * before {@link PlayerJoinEvent}, while 1.21.11-132 restores after it (measured with javap).
     * A new connection is absent until the one-tick task, regardless of that event order. Existing
     * online players are seeded when this listener is enabled, so they receive no new exemption.
     * <p>
     * Identity is deliberate: CraftPlayer.equals compares UUIDs on modern Paper, and isOnline only
     * asks whether that UUID has any online player. Neither distinguishes reconnecting objects.
     * This set is accessed only by synchronous join/quit/mount handlers and the main-thread task.
     */
    private final Set<Player> mountProtectionReady =
            Collections.newSetFromMap(new IdentityHashMap<Player, Boolean>());

    public LoginProtectionListener(UltiToolsPlugin plugin, LoginService loginService) {
        this.plugin = plugin;
        this.loginService = loginService;
        this.bukkitPlugin = Bukkit.getPluginManager().getPlugin("UltiTools");
        mountProtectionReady.addAll(Bukkit.getOnlinePlayers());
    }
    
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (isPluginNpc(player)) {
            // Not a person who can log in: no tracking, no prompt, no timeout (UltiKits/UltiLogin#42).
            return;
        }
        mountProtectionReady.remove(player);

        // Older Paper restores the saved vehicle before this event; 1.21.11 restores after it.
        // Both have already inserted the player into the UUID table, so !isOnline cannot identify
        // the restore. Leave this connection exempt until the next tick, then dismount it instead
        // of refusing the restore (which would make Paper discard the vehicle and its riders).
        UUID joining = player.getUniqueId();
        loginService.scheduler().entity(player).runLater(Ticks.of(1), () -> {
            // A stale task must neither promote nor dismount an old connection sharing this UUID.
            if (Bukkit.getPlayer(joining) != player) {
                return;
            }
            mountProtectionReady.add(player);
            if (player.isInsideVehicle() && shouldCancel(player)) {
                player.leaveVehicle();
            }
        });
        // Register the end of the window even if a join-time account/session lookup fails.
        loginService.onPlayerJoin(player);

        // Open GUI if enabled (with delay for proper loading)
        if (loginService.getConfig().useDialog()) {
            loginService.scheduler().entity(player).runLater(Ticks.of(20), () -> {
                if (Bukkit.getPlayer(joining) == player && !loginService.isLoggedIn(joining)
                        && !loginService.isLoginKeypadDismissed(joining) && !loginService.hasValidSession(player)) {
                    loginService.showCredentialDialog(player);
                }
            });
        } else if (loginService.getConfig().isGuiModeEnabled()) {
            loginService.scheduler().entity(player).runLater(Ticks.of(20), () -> {
                if (Bukkit.getPlayer(joining) == player && !loginService.isLoggedIn(joining)) {
                    // Check if already has valid session (handled in onPlayerJoin)
                    if (loginService.hasValidSession(player)) {
                        return;
                    }
                    
                    if (loginService.isRegistered(player.getUniqueId())) {
                        // An account created on the web has no game password: no number pad; the
                        // join prompt already pointed the player at /panel.
                        // Nor for a player who already left the keypad to type /login.
                        if (loginService.hasNoGamePassword(player.getUniqueId())
                                || loginService.isLoginKeypadDismissed(joining)) {
                            return;
                        }
                        LoginGUIPage.open(player, plugin, loginService);
                    } else if (!loginService.isRegistrationPaused()) {
                        RegisterGUIPage.open(player, plugin, loginService);
                    }
                }
            }); // 1 second delay for compatibility with skin plugins
        }
    }
    
    @EventHandler
    public void onDialogRespawn(PlayerRespawnEvent event) {
        if (loginService.getConfig().useDialog()) loginService.refreshCredentialDialog(event.getPlayer());
    }

    @EventHandler
    public void onDialogPackStatus(PlayerResourcePackStatusEvent event) {
        if (!loginService.getConfig().useDialog()) return;
        switch (event.getStatus()) {
            case ACCEPTED, DOWNLOADED -> { /* Wait for the final status. */ }
            default -> loginService.refreshCredentialDialog(event.getPlayer());
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        mountProtectionReady.remove(event.getPlayer());
        loginService.onPlayerQuit(event.getPlayer());
    }
    
    /**
     * Paper fires {@link PlayerMoveEvent} only when the squared distance from the last position it
     * fired for exceeds {@code 1/256} (or the facing turns by more than 10 degrees); a smaller step is
     * accepted without any event ({@code ServerGamePacketListenerImpl#handleMovePlayer}, Paper
     * 1.21.11, read with {@code javap -c}). So every position this handler lets stand must lie more
     * than {@code 1/16} block from the edges of its column, or an unseen step crosses into the
     * neighbouring column (measured: a landing at X=100.96 crept to X=101.0174, UltiKits/UltiLogin#74).
     */
    static final double EDGE_MARGIN = 0.07;

    /**
     * Keep an unauthenticated player in the block column of the move's origin, and refuse upward
     * block changes, without holding a falling player at the old Y when a lower safe Y exists
     * (UltiKits/UltiLogin#73, #74).
     * <p>
     * One rule covers every move that shifts X/Z: the destination must stay inside the from-column
     * shrunk by {@link #EDGE_MARGIN}, so the event-free steps Paper accepts below its movement
     * threshold cannot reach the next column. A destination outside that interior is redirected:
     * <ul>
     *   <li>a descending move goes to the centre of the from-column with the previous facing. Paper
     *   treats a changed destination as a teleport and returns before updating its floating flag;
     *   that same-world teleport does not reset the floating counter. Returning a fall to the
     *   previous fractional X/Z lets repeated moves converge on the interior's edge (a teleport every
     *   tick, then the flying kick). The centre leaves ordinary free-fall ticks between redirects to
     *   clear the flag. At the centre the lowest noncolliding Y from the descended Y through the
     *   original Y is chosen, within world height; if the whole interval is obstructed, the move is
     *   cancelled instead of creating an unsafe destination;</li>
     *   <li>any other move goes back to its origin.</li>
     * </ul>
     * Rotation-only moves and descent inside the interior remain untouched. The rule assumes the
     * origin itself lies inside the interior, which holds for every origin this handler produced; a
     * player who joins within {@code 1/16} block of a column edge can still drift that far into the
     * neighbour without an event (documented in UAT-CHECKLIST.md). See
     * {@code ultilogin.protection.movement-block.airborne-rejoin} and the collision scenarios there.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerMove(PlayerMoveEvent event) {
        if (!shouldCancel(event.getPlayer())) {
            return;
        }
        Location from = event.getFrom();
        Location to = event.getTo();
        boolean leavesColumnInterior = from.getBlockX() != to.getBlockX()
                || from.getBlockZ() != to.getBlockZ()
                || leavesInterior(from.getX(), to.getX(), from.getBlockX())
                || leavesInterior(from.getZ(), to.getZ(), from.getBlockZ());
        if (to.getY() < from.getY()) {
            if (leavesColumnInterior) {
                Location falling = from.clone();
                falling.setX(from.getBlockX() + 0.5);
                falling.setZ(from.getBlockZ() + 0.5);
                double safeY = lowestSafeDescentY(event.getPlayer(), falling, to.getY());
                if (Double.isNaN(safeY)) {
                    event.setCancelled(true);
                } else {
                    falling.setY(safeY);
                    event.setTo(falling);
                }
            }
        } else if (leavesColumnInterior || from.getBlockY() != to.getBlockY()) {
            event.setTo(from);
        }
    }

    /**
     * Whether a move along one horizontal axis ends within {@link #EDGE_MARGIN} of the edges of
     * block {@code block}. An axis the move does not shift never counts, so a look-only move keeps
     * its destination wherever the player stands.
     */
    private static boolean leavesInterior(double from, double to, int block) {
        return to != from && (to < block + EDGE_MARGIN || to > block + 1 - EDGE_MARGIN);
    }

    /**
     * Sweep the open intervals of feet Y blocked by actual block-shape components. Their endpoints
     * are safe face contact, so fractional surfaces and exact-fit gaps must not be rounded to blocks.
     * The entity box is world-space; block collision-shape boxes are block-local in CraftBukkit.
     */
    private static double lowestSafeDescentY(Player player, Location from, double descendedY) {
        World world = from.getWorld();
        Location current = player.getLocation();
        BoundingBox relative = player.getBoundingBox().clone().shift(
                -current.getX(), -current.getY(), -current.getZ());
        double lower = Math.max(descendedY, world.getMinHeight() - relative.getMinY());
        double upper = Math.min(from.getY(), world.getMaxHeight() - relative.getMaxY());
        if (lower > upper) {
            return Double.NaN;
        }

        BoundingBox footprint = relative.clone().shift(from.getX(), 0, from.getZ());
        List<BoundingBox> obstacles = new ArrayList<>();
        // Neighbouring owning blocks can protrude into the swept box (e.g. a 1.5-high fence).
        int minX = (int) Math.floor(footprint.getMinX()) - 1;
        int maxX = (int) Math.floor(footprint.getMaxX()) + 1;
        int minZ = (int) Math.floor(footprint.getMinZ()) - 1;
        int maxZ = (int) Math.floor(footprint.getMaxZ()) + 1;
        int minY = Math.max(world.getMinHeight(),
                (int) Math.floor(lower + relative.getMinY()) - 1);
        int maxY = Math.min(world.getMaxHeight() - 1,
                (int) Math.floor(upper + relative.getMaxY()) + 1);
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = minY; y <= maxY; y++) {
                    for (BoundingBox local : world.getBlockAt(x, y, z)
                            .getCollisionShape().getBoundingBoxes()) {
                        BoundingBox shape = local.clone().shift(x, y, z);
                        if (footprint.getMinX() < shape.getMaxX()
                                && footprint.getMaxX() > shape.getMinX()
                                && footprint.getMinZ() < shape.getMaxZ()
                                && footprint.getMaxZ() > shape.getMinZ()) {
                            obstacles.add(shape);
                        }
                    }
                }
            }
        }

        obstacles.sort(Comparator.comparingDouble(BoundingBox::getMinY));
        double candidate = lower;
        for (BoundingBox obstacle : obstacles) {
            double start = obstacle.getMinY() - relative.getMaxY();
            double end = obstacle.getMaxY() - relative.getMinY();
            if (candidate <= start) {
                break;
            }
            if (candidate < end) {
                candidate = end;
                if (candidate > upper) {
                    return Double.NaN;
                }
            }
        }
        return candidate;
    }

    /**
     * Refuse a mount by an unauthenticated player (UltiKits/UltiLogin#41).
     * <p>
     * {@link #onPlayerMove} holds a walking player in place, and a player steering a vehicle too:
     * Paper fires {@link PlayerMoveEvent} for the rider who controls the vehicle. A passenger who does
     * not steer — a minecart rider, a boat's second seat, a rider carried by rails or water — gets no
     * such event, and the vehicle's own motion carried an unauthenticated player across blocks
     * (the carriage measured on a real server, 2026-09-25; the missing event read from the server's
     * bytecode). So an unauthenticated player rides nothing.
     * <p>
     * One mount is let through: the vehicle Paper restores in the join tick for a player who quit
     * while riding ({@code Entity#startRiding} fires this event for it too). Refusing it makes Paper
     * discard the vehicle and its riders, so the player is taken off it one tick later instead
     * ({@link #onPlayerJoin}).
     */
    public void protectMount(Entity entity, Cancellable event) {
        if (entity instanceof Player) {
            Player player = (Player) entity;
            if (mountProtectionReady.contains(player)) {
                cancelIfNotLoggedIn(player, event);
            }
        }
    }

    /**
     * Drop an unauthenticated passenger from a moving minecart or boat (UltiKits/UltiLogin#41).
     * <p>
     * A backstop for {@link #protectMount} and the one-tick check after a join: whatever put an
     * unauthenticated player into a vehicle, the vehicle does not carry them. {@link VehicleMoveEvent}
     * cannot be cancelled, and holding the vehicle back would also hold back its other riders, so the
     * unauthenticated passenger is dismounted instead — what {@link #onPlayerMove} already does to an
     * unauthenticated player who steers (the server's teleport back dismounts them).
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onVehicleMove(VehicleMoveEvent event) {
        // A copy: removing a passenger must not disturb the list being walked.
        for (Entity passenger : new ArrayList<>(event.getVehicle().getPassengers())) {
            if (passenger instanceof Player && shouldCancel((Player) passenger)) {
                event.getVehicle().removePassenger(passenger);
            }
        }
    }

    /**
     * Keep the legacy guard so Paper 26.3's legacy chat consumers see cancellation before the
     * modern event is dispatched. Cancelling AsyncChatDecorateEvent only discards decoration;
     * it does not stop the chat message. This handler alone issues the authentication prompt.
     */
    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerChat(AsyncPlayerChatEvent event) {
        if (shouldCancel(event.getPlayer())) {
            event.setCancelled(true);
            sendLoginPrompt(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onModernPlayerChat(AsyncChatEvent event) {
        if (shouldCancel(event.getPlayer())) {
            event.setCancelled(true);
        }
    }
    
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (shouldCancel(player)) {
            if (!loginService.isCommandAllowed(event.getMessage())) {
                event.setCancelled(true);
                sendLoginPrompt(player);
            }
        }
    }
    
    @EventHandler(priority = EventPriority.LOWEST)
    public void onBlockBreak(BlockBreakEvent event) {
        cancelIfNotLoggedIn(event.getPlayer(), event);
    }
    
    @EventHandler(priority = EventPriority.LOWEST)
    public void onBlockPlace(BlockPlaceEvent event) {
        cancelIfNotLoggedIn(event.getPlayer(), event);
    }
    
    /**
     * Cancel an inventory click for an unauthenticated player, except a click on the credential GUI
     * itself.
     * <p>
     * The allowance is decided by what the open GUI is, not by what its title says
     * (UltiKits/UltiLogin#35): the view's top inventory must be the inventory of the player's current
     * {@link LoginGUIPage} or {@link RegisterGUIPage}, and the click must land in that top inventory.
     * A view's title covers the whole view, including the player's own inventory rows, so a title
     * test let an unauthenticated player rearrange, merge or split their own stacks while the keypad
     * was open; it also let any other inventory titled like the keypad through, and refused the
     * keypad itself under a title the check did not know. A click outside the window has no clicked
     * inventory and is refused too.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player) {
            Player player = (Player) event.getWhoClicked();
            if (shouldCancel(player)) {
                Inventory top = event.getView().getTopInventory();
                boolean inCredentialGui = CredentialGuiPage.owns(player, top)
                        && top.equals(event.getClickedInventory());
                if (!inCredentialGui) {
                    event.setCancelled(true);
                }
            }
        }
    }
    
    /**
     * Cancel an inventory drag for an unauthenticated player.
     * <p>
     * Found by the same sweep as UltiKits/UltiLogin#24, and justified on the same structural ground:
     * {@link InventoryDragEvent} is a sibling of {@link InventoryClickEvent} — both extend
     * {@code InventoryInteractEvent} and both declare their own {@code HandlerList} — so
     * {@link #onInventoryClick} never receives a drag, and a drag moves items.
     * <p>
     * <strong>Covered defensively: no reachable drag bypass was demonstrated.</strong> An earlier
     * revision of this javadoc, and of the changelog entry, implied one was live. A review measured
     * otherwise, and the measurement points the other way on both branches. A meaningful drag needs
     * a non-empty cursor, and the only way to load the cursor is a pick-up click: with {@code
     * gui-mode.enabled: false} (the shipped default) {@link #onInventoryClick} refuses every click,
     * so the cursor can never be loaded; with it {@code true} the click is allowed inside the
     * credential GUI, but dragging is always refused explicitly rather than relying on the cursor remaining empty. It is now
     * the only handler here in that register: {@link #onPlayerEditBook} was its peer until a
     * real-server run measured that premise and disproved it.
     * <p>
     * Unlike {@link #onInventoryClick} this deliberately does <em>not</em> mirror the credential-GUI
     * allowance. A drag cannot enter a digit into {@code LoginGUIPage}/{@code RegisterGUIPage},
     * so allowing it buys no functionality; and because the credential GUI's view includes the
     * player's own inventory rows, allowing drags there would let an unauthenticated player
     * rearrange their items and push stacks toward the GUI's container slots. Cancelling
     * unconditionally is both simpler and strictly safer.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player) {
            cancelIfNotLoggedIn((Player) event.getWhoClicked(), event);
        }
    }

    /**
     * Cancel an inventory open for an unauthenticated player unless it is the credential GUI's own
     * inventory, decided by identity as in {@link #onInventoryClick} (UltiKits/UltiLogin#35).
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (event.getPlayer() instanceof Player) {
            Player player = (Player) event.getPlayer();
            if (shouldCancel(player)
                    && !CredentialGuiPage.owns(player, event.getInventory())) {
                event.setCancelled(true);
            }
        }
    }
    
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerInteract(PlayerInteractEvent event) {
        cancelIfNotLoggedIn(event.getPlayer(), event);
    }
    
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerInteractEntity(PlayerInteractEntityEvent event) {
        cancelIfNotLoggedIn(event.getPlayer(), event);
    }

    /**
     * Cancel a precise-position entity interaction ("interact at") for an unauthenticated player.
     * <p>
     * Paper 26.3 dispatches this event through the ordinary interaction handler list. Retain
     * the dedicated guard from UltiKits/UltiLogin#24; cancelling twice is idempotent.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerInteractAtEntity(PlayerInteractAtEntityEvent event) {
        cancelIfNotLoggedIn(event.getPlayer(), event);
    }

    /**
     * Cancel armor-stand equipping and un-equipping for an unauthenticated player — the interaction
     * UltiKits/UltiLogin#24 was reported against.
     * <p>
     * {@link PlayerArmorStandManipulateEvent} is a sibling of {@link PlayerInteractAtEntityEvent},
     * not a subclass of it, and still declares its own {@code HandlerList} on Paper 26.3.
     * Cancelling the interact-at event above therefore does not make
     * this handler redundant — it would only stop the equip when the server happens to fire
     * interact-at first, which is a behavioural assumption about the server rather than a structural
     * guarantee. This handler is what closes the reported hole.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerArmorStandManipulate(PlayerArmorStandManipulateEvent event) {
        cancelIfNotLoggedIn(event.getPlayer(), event);
    }

    /**
     * Cancel an off-hand swap for an unauthenticated player.
     * <p>
     * Found by the same sweep as #24, and the same shape of hole: the swap arrives as its own client
     * intent with its own {@code HandlerList}, and is not preceded by any event this listener
     * handles — no {@link PlayerInteractEvent}, no {@link InventoryClickEvent} — so nothing else here
     * stops an unauthenticated player rearranging their hands.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerSwapHandItems(PlayerSwapHandItemsEvent event) {
        cancelIfNotLoggedIn(event.getPlayer(), event);
    }

    /**
     * Cancel writing or signing a book for an unauthenticated player.
     * <p>
     * <strong>This handler is load-bearing — do not delete it as unreachable.</strong> An earlier
     * revision of this javadoc called it defensive, on the premise that the client opens the book
     * editor only after a server packet following an uncancelled {@link PlayerInteractEvent}, so
     * that {@link #onPlayerInteract} would already have stopped everything downstream. A
     * real-server run of {@code ultilogin.protection.world-interaction-block} measured that
     * premise and it is false: an unauthenticated player right-clicking a writable book at air
     * <em>does</em> get the editor, and the edit packet then arrives at the server on its own.
     * <p>
     * Three measurements on the server that ran it (Paper 1.21.11, mojang-mapped, {@code javap -c}):
     * <ul>
     *   <li>{@code Player#openItemGui(ItemStack, InteractionHand)} — the only thing
     *   {@code WritableBookItem#use} calls to open the editor — has an empty body on the server
     *   ({@code 0: return}). The screen is opened by the client's own override during its local
     *   prediction of item use, so the server neither opens it, sends it, nor observes it, and
     *   cancelling {@link PlayerInteractEvent} cannot suppress it. There is also no book-editor-open
     *   event to cancel: {@code paper-api} 1.21.11 carries seven book events (recipe book, lectern,
     *   and this one) and none of them is an "editor opened" — unlike signs, which have
     *   {@code PlayerOpenSignEvent}, which is why {@link OpenSignProtectionListener#onPlayerOpenSign}
     *   can prevent that editor and nothing can prevent this one.</li>
     *   <li>{@code ServerGamePacketListenerImpl#handleEditBook} reaches
     *   {@code CraftEventFactory#handleEditBookEvent} — which fires this event unconditionally —
     *   for a plain writable book in a hotbar slot. Its three earlier refusal sites were all
     *   excluded by the recorded state of the run: the book-size and rate-limit checks disconnect
     *   the player rather than refusing silently (the player stayed connected), and the
     *   {@code isHotbarSlot(slot) || slot == 40} check passed because the book was in hotbar slot 2.
     *   {@code signBook}'s own {@code has(WRITABLE_BOOK_CONTENT)} guard passes too:
     *   {@code Items.WRITABLE_BOOK} registers that component as a <em>default</em>, and
     *   {@code PatchedDataComponentMap#get} falls back to the prototype when the patch has no entry,
     *   so it is present on a book with no NBT at all.</li>
     *   <li>On cancellation {@code handleEditBookEvent} skips the write entirely and calls
     *   {@code containerMenu.forceSlot(...)} to resync the slot — which is exactly what the run
     *   observed: the book came back {@code writable_book}, count 1, with no text component.</li>
     * </ul>
     * So this handler is the <em>only</em> thing refusing that write. It was also the only handler
     * on this event anywhere in that deployment (all 22 installed plugin jars scanned, nested jars
     * included; {@code PlayerEditBookEvent} appears in this class and nowhere else).
     * <p>
     * The client-side editor opening is a documented limitation, not a defect — see the
     * {@code ultilogin.protection.world-interaction-block} rows in {@code FEATURES.md} and
     * {@code UAT-CHECKLIST.md}. <strong>Do not try to close it with a client-side suppression</strong>;
     * there is no server-side hook to hang one on.
     * <p>
     * {@link PlayerEditBookEvent} declares its own {@code HandlerList} and is not a subclass of
     * anything else handled here, so it is a separate client-intent entry point rather than an
     * instance of #24's diverted-subclass shape.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerEditBook(PlayerEditBookEvent event) {
        cancelIfNotLoggedIn(event.getPlayer(), event);
    }

    /**
     * Cancel writing a sign for an unauthenticated player.
     * <p>
     * <strong>This handler is load-bearing — do not delete it as unreachable.</strong> An earlier
     * revision of this javadoc called it defensive, on the premise that a sign editor only ever opens
     * after an uncancelled {@link PlayerInteractEvent} or
     * {@link org.bukkit.event.block.BlockPlaceEvent}. That premise was measured, and it is false:
     * {@link org.bukkit.event.player.PlayerSignOpenEvent}'s {@code Cause} enum has four constants —
     * {@code INTERACT}, {@code PLACE}, <strong>{@code PLUGIN}</strong> and {@code UNKNOWN} — and
     * {@code HumanEntity#openSign(Sign, Side)} is public API ("Opens an editor window for the
     * specified sign"). {@code INTERACT} and {@code PLACE} are both already refused here; {@code
     * PLUGIN} is not, and cannot be, because it follows no player interaction at all. So any
     * co-installed plugin that opens a sign editor for a joining player reaches this event, and this
     * handler is the only thing refusing the write.
     * <p>
     * {@link OpenSignProtectionListener#onPlayerOpenSign} refuses the editor at the point it opens;
     * the two are complementary rather than redundant — that one prevents, this one is the backstop.
     * <p>
     * {@code SignChangeEvent#getPlayer()} is annotated {@code @NotNull}, so the null branch below
     * should be unreachable. It is there anyway because the annotation is not enforced at runtime and
     * the wrong side of that bet is fail-open: an exception thrown out of a handler is logged and
     * swallowed by Bukkit, leaving the event <em>uncancelled</em>.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onSignChange(SignChangeEvent event) {
        Player player = event.getPlayer();
        if (player == null) {
            event.setCancelled(true);
            return;
        }
        cancelIfNotLoggedIn(player, event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        // What the server drops for a player who has left belongs on the ground.
        if (shouldCancel(event.getPlayer()) && event.getPlayer().isConnected()) {
            event.setCancelled(true);
        }
    }
    
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerPickupItem(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player) {
            cancelIfNotLoggedIn((Player) event.getEntity(), event);
        }
    }
    
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player) {
            Player player = (Player) event.getEntity();
            if (shouldCancel(player)) {
                event.setCancelled(true);
            }
        }
    }
    
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerDamageEntity(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player) {
            cancelIfNotLoggedIn((Player) event.getDamager(), event);
        }
    }

    /** An unauthenticated player's attack on an entity does nothing. {@link #onPlayerDamageEntity} works beside it. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerAttackEntity(PrePlayerAttackEntityEvent event) {
        cancelIfNotLoggedIn(event.getPlayer(), event);
    }

    /** An unauthenticated player breaks no painting, item frame or lead tied to a fence. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerBreakHanging(HangingBreakByEntityEvent event) {
        if (event.getRemover() instanceof Player) {
            cancelIfNotLoggedIn((Player) event.getRemover(), event);
        }
    }

    /** Arrows and tridents have a pickup event of their own beside {@link #onPlayerPickupItem}. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerPickupArrow(PlayerPickupArrowEvent event) {
        cancelIfNotLoggedIn(event.getPlayer(), event);
    }

    /** Experience stays on the ground until the login. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerPickupExperience(PlayerPickupExperienceEvent event) {
        cancelIfNotLoggedIn(event.getPlayer(), event);
    }

    /** An unauthenticated player's items do not wear. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerItemDamage(PlayerItemDamageEvent event) {
        cancelIfNotLoggedIn(event.getPlayer(), event);
    }

    /** An unauthenticated player cannot change game rules. Changes made by the console or a plugin are not affected. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onGameRuleChange(WorldGameRuleChangeEvent event) {
        if (event.getCommandSender() instanceof Player) {
            cancelIfNotLoggedIn((Player) event.getCommandSender(), event);
        }
    }

    /** An unauthenticated spectator cannot teleport to an entity. No other teleport is refused; see the class comment. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        if (event.getCause() == PlayerTeleportEvent.TeleportCause.SPECTATE) {
            cancelIfNotLoggedIn(event.getPlayer(), event);
        }
    }

    /** An unauthenticated spectator cannot take the view of an entity. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerStartSpectating(PlayerStartSpectatingEntityEvent event) {
        cancelIfNotLoggedIn(event.getPlayer(), event);
    }

    /**
     * An unauthenticated player cannot change their own game mode. A game mode set by an administrator, another plugin
     * or the server is not refused here.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onGameModeSwitcher(PlayerGameModeChangeEvent event) {
        if (event.getCause() == PlayerGameModeChangeEvent.Cause.GAMEMODE_SWITCHER) {
            cancelIfNotLoggedIn(event.getPlayer(), event);
        }
    }

    /** Creative mode given to an administrator who has not logged in waits for the login. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCreativeModeBeforeLogin(PlayerGameModeChangeEvent event) {
        if (event.getNewGameMode() == GameMode.CREATIVE && shouldCancel(event.getPlayer())
                && loginService.postponeCreativeMode(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    /** Any other game mode given before the login takes effect and stays after it. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameModeChangedBeforeLogin(PlayerGameModeChangeEvent event) {
        if (event.getNewGameMode() != GameMode.CREATIVE && shouldCancel(event.getPlayer())) {
            loginService.onGameModeChangedBeforeLogin(event.getPlayer());
        }
    }
    
    /**
     * Whether the login protection refuses this player's actions: a player who has not logged in and
     * is not a plugin NPC ({@link #isPluginNpc}).
     */
    private boolean shouldCancel(Player player) {
        return !isPluginNpc(player) && !loginService.isLoggedIn(player.getUniqueId());
    }

    /**
     * Whether {@code entity} is a plugin NPC rather than a person: it carries the {@code NPC}
     * metadata that NPC plugins such as Citizens set on their player-type NPCs. Such an NPC never
     * joins through the login flow, so it would otherwise read as permanently unauthenticated --
     * invulnerable, unable to ride, dropped from moving vehicles. The whole login protection leaves
     * it alone (maintainer decision on UltiKits/UltiLogin#42, following AuthMe's
     * {@code PlayerUtils#isNpc}, which is the same metadata test).
     *
     * @param entity the entity to check
     * @return true if it carries {@code NPC} metadata
     */
    public static boolean isPluginNpc(Entity entity) {
        return entity != null && entity.hasMetadata("NPC");
    }
    
    /**
     * Cancel event if player not logged in.
     */
    private void cancelIfNotLoggedIn(Player player, Cancellable event) {
        if (shouldCancel(player)) {
            event.setCancelled(true);
        }
    }
    
    /**
     * Send login prompt to player.
     */
    private void sendLoginPrompt(Player player) {
        presentCredentialPrompt(player, plugin, loginService, bukkitPlugin);
    }

    /**
     * Present the login or register credential prompt -- the GUI page or a plain chat message,
     * chosen by {@code loginService}'s config and the player's current registration state.
     * <p>
     * {@code static} and package-visible via a full parameter list (rather than an instance
     * method reached through a bean reference) so {@link LoginService#presentCredentialPrompt
     * (Player)} can call this exact same branching after an administrative credential change (PR #18) without duplicating it a second time, and
     * without introducing a circular bean dependency between the listener and the service --
     * {@code LoginService} already has {@code plugin} and {@code bukkitPlugin} as constructor-
     * injected fields, so it can call this like any other static utility. This class's own
     * mock-based unit tests are unaffected: {@link #sendLoginPrompt(Player)} still exercises the
     * identical branching with the identical field values, just via this extracted method.
     * <p>
     * Both branches are dispatched onto the main thread via {@link #dispatchOnMainThread}:
     * inventory APIs are not thread-safe, and a caller revoking a session (e.g. an admin
     * command) is not guaranteed to already be on the main thread. The text branch used to send synchronously
     * on whatever thread the caller was on, safe only because every current caller of {@code
     * LoginService.invalidateSession(UUID)} happens to be a synchronous command body. Dispatching
     * it the same way as the GUI branch removes that latent assumption, so a future async caller
     * (e.g. a WebSocket-driven remote admin action) cannot call a Bukkit player API off-thread
     * through this path.
     *
     * @param player the player to prompt; must be online
     * @param plugin the UltiTools plugin instance, passed through to the GUI pages
     * @param loginService the login service to read registration/login state and config from
     * @param bukkitPlugin the framework plugin instance the scheduler task is registered under
     */
    public static void presentCredentialPrompt(Player player, UltiToolsPlugin plugin,
            LoginService loginService, Plugin bukkitPlugin) {
        if (loginService.getConfig().useDialog()) {
            dispatchOnMainThread(player, plugin, bukkitPlugin, loginService,
                    () -> loginService.showCredentialDialog(player));
        } else if (loginService.getConfig().isGuiModeEnabled()) {
            // Reopen GUI
            dispatchOnMainThread(player, plugin, bukkitPlugin, loginService, () -> {
                UUID uuid = player.getUniqueId();
                if (Bukkit.getPlayer(uuid) == player && !loginService.isLoggedIn(uuid)) {
                    // An account created on the web has no game password, so the number pad can
                    // never succeed and would keep the player from typing /panel: tell them to
                    // log in with /panel and set a backup password (maintainer decision 2026-10-09).
                    if (loginService.isRegistered(uuid) && loginService.hasNoGamePassword(uuid)) {
                        player.sendMessage(loginService.text(player, "login.auth.login_no_game_password_backup"));
                        return;
                    }
                    // The player left the keypad to type /login: opening it now would interrupt that.
                    if (loginService.isRegistered(uuid) && loginService.isLoginKeypadDismissed(uuid)) {
                        player.sendMessage(loginService.text(player, ConfigTextDefaults.LOGIN_PROMPT));
                        return;
                    }
                    // No keypad for a registration that would be refused.
                    if (!loginService.isRegistered(uuid) && loginService.isRegistrationPaused()) {
                        player.sendMessage(loginService.text(player, "login.auth.registration_paused"));
                        return;
                    }
                    // Mark this player as mid-transition before opening the new credential GUI.
                    // In real Bukkit, opening a new inventory implicitly closes whatever the
                    // player currently has open, which runs that GUI's own onClose reopen hook
                    // synchronously, on this same call -- without this marker, that hook could
                    // schedule its own reopen of the GUI being replaced, fighting (in the
                    // unregister case, permanently) the GUI this method is deliberately opening.
                    // Cleared in the finally block once the new GUI has actually been opened, so
                    // it never leaks past this call.
                    // A GUI the player already closed for an unrelated reason may have a delayed
                    // reopen queued (see LoginGUIPage/RegisterGUIPage#onClose). Cancel it before
                    // opening this fresh GUI so it cannot fire afterward and stack a second
                    // credential GUI on top of this one, whose own onClose would then queue yet
                    // another reopen in turn.
                    loginService.cancelPendingCredentialGuiReopen(uuid);
                    loginService.beginCredentialGuiTransition(uuid);
                    try {
                        if (loginService.isRegistered(uuid)) {
                            LoginGUIPage.open(player, plugin, loginService);
                        } else {
                            RegisterGUIPage.open(player, plugin, loginService);
                        }
                    } finally {
                        loginService.endCredentialGuiTransition(uuid);
                    }
                }
            });
        } else {
            // Send text prompt
            dispatchOnMainThread(player, plugin, bukkitPlugin, loginService, () -> {
                // Unlike the GUI branch above, this queued callback used to send
                // unconditionally, with no re-check of the player's state at execution time.
                // AsyncPlayerChatEvent from a chat packet runs off the main thread, so this callback is
                // *always* queued for a later tick here, not just occasionally -- if the player
                // was force-logged-in (or otherwise authenticated) in the gap between queuing
                // and this tick, it still sent the login/register instruction to an
                // already-authenticated player. Re-check exactly what the GUI branch checks
                // before sending anything.
                UUID uuid = player.getUniqueId();
                if (Bukkit.getPlayer(uuid) == player && !loginService.isLoggedIn(uuid)) {
                    if (loginService.isRegistered(uuid) && loginService.hasNoGamePassword(uuid)) {
                        // No password can match an account created on the web: point it at /panel
                        // and the backup password, as the GUI branch does.
                        player.sendMessage(loginService.text(player, "login.auth.login_no_game_password_backup"));
                    } else if (loginService.isRegistered(uuid)) {
                        player.sendMessage(loginService.text(player, ConfigTextDefaults.LOGIN_PROMPT));
                    } else if (loginService.isRegistrationPaused()) {
                        player.sendMessage(loginService.text(player, "login.auth.registration_paused"));
                    } else {
                        player.sendMessage(loginService.text(player, ConfigTextDefaults.REGISTER_PROMPT));
                    }
                }
            });
        }
    }

    /**
     * Run {@code task} on the main thread, without letting the scheduling API's
     * unchecked exception on a disabling plugin escape to the caller.
     * <p>
     * Both branches of {@link #presentCredentialPrompt} call {@code
     * TaskContext.run(...)} unconditionally. Bukkit's scheduler
     * validates {@code plugin.isEnabled()} before accepting a task and throws an unchecked
     * exception if the owning plugin is disabled at the moment {@code runTask} is called -- and
     * nothing upstream of this method (including {@code LoginService.invalidateSession}/{@code
     * forceReauthenticationIfOnline}) catches it. Three rules close that gap and its symmetric
     * restriction against needlessly hopping threads:
     * <ol>
     *   <li>Already on the main thread ({@link Bukkit#isPrimaryThread()}) -- run {@code task}
     *   inline. Scheduling a task from the main thread to run on the main thread only adds a tick
     *   of latency for no safety benefit, and this is also what keeps a caller that is already the
     *   main thread from having to depend on the scheduler validating {@code bukkitPlugin} at
     *   all.</li>
     *   <li>Off the main thread and {@code bukkitPlugin} is still enabled -- schedule via {@code scheduler.entity(player).run(task)}, exactly as before.</li>
     *   <li>Off the main thread and {@code bukkitPlugin} is disabled -- the plugin is disabling
     *   (or already disabled) and cannot usefully prompt a player through its own scheduler
     *   anyway; skip and log a warning instead of letting the scheduler's unchecked exception
     *   propagate out of the credential-invalidation call chain that triggered this prompt.</li>
     * </ol>
     * <p>
     * Widened from {@code private} to {@code public} so {@code LoginService}'s own {@code
     * applyNoSessionProtections(Player)} -- the blind-effect and spawn-teleport reapplication
     * shared with {@link com.ultikits.plugins.login.service.LoginService#onPlayerJoin(Player)}
     * -- can dispatch through the identical main-thread rules, since potion effects and
     * teleports are exactly as main-thread-only as the GUI/text prompt this method already
     * guards.
     *
     * @param player the player the prompt is for, used only for the skip warning's message
     * @param plugin the UltiTools plugin instance, used to log the skip warning
     * @param bukkitPlugin the framework plugin instance the scheduler task would be registered
     *                     under
     * @param loginService the module-owned scheduler and log catalogue
     * @param task the prompt body to run
     */
    public static void dispatchOnMainThread(Player player, UltiToolsPlugin plugin,
            Plugin bukkitPlugin, LoginService loginService, Runnable task) {
        if (Bukkit.isPrimaryThread()) {
            task.run();
        } else if (bukkitPlugin.isEnabled()) {
            loginService.scheduler().entity(player).run(task);
        } else {
            plugin.getLogger().warn(loginService.logText("login.log.prompt_skipped_disabling", Arg.string("player", player.getName())));
        }
    }
}
