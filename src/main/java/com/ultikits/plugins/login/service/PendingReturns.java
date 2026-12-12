package com.ultikits.plugins.login.service;

import com.ultikits.ultitools.abstracts.UltiToolsPlugin;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Server-thread only. Each file contains a world UUID, three doubles and two angles. */
final class PendingReturns {
    private static final int SIZE = 2 * Long.BYTES + 3 * Double.BYTES + 2 * Float.BYTES;
    // A directory can deny deletion while its existing files remain writable.
    private static final byte[] CONSUMED = {1};
    private final Set<String> cleanupOnly = new HashSet<>();
    private final UltiToolsPlugin plugin;
    private final Path directory;
    private final Set<String> pending = new HashSet<>();

    private boolean retryListing;

    PendingReturns(UltiToolsPlugin plugin) {
        this.plugin = plugin;
        String root = plugin.getResourceFolderPath();
        directory = root == null ? null : Path.of(root, "pending-returns");
        // Avoid a filesystem lookup on every login, especially when spawn is disabled.
        if (directory != null && !Files.notExists(directory) && !loadIndex()) {
            retryListing = true;
            plugin.getLogger().warn("Cannot list pending returns. Check directory permissions.");
        }
    }

    private boolean loadIndex() {
        String[] names = directory.toFile().list();
        if (names == null) {
            return false;
        }
        pending.addAll(java.util.Arrays.asList(names));
        pending.removeAll(cleanupOnly);
        return true;
    }

    void sendToSpawn(Player player, Location spawn) {
        String id = player.getUniqueId().toString();
        if (directory == null) {
            plugin.getLogger().warn("Cannot save return for " + id + ": module folder unavailable");
            return;
        }
        Path file = directory.resolve(id);
        boolean created = false;
        try {
            boolean missing = Files.notExists(file);
            if (cleanupOnly.contains(id) || (!missing && read(file) == null)) {
                Files.deleteIfExists(file);
                cleanupOnly.remove(id);
                missing = true;
            }
            if (missing) {
                save(file, player.getLocation());
                created = true;
            }
            pending.add(id);
        } catch (IOException e) {
            plugin.getLogger().warn("Cannot save or reuse return for " + id + ": " + e.getClass().getSimpleName());
            return;
        }
        // A cancelled first move never established a return. Keep any earlier obligation.
        if (!player.teleport(spawn) && created) {
            remove(file, id);
        }
    }

    private void save(Path file, Location location) throws IOException {
        UUID world = location.getWorld().getUID();
        byte[] bytes = ByteBuffer.allocate(SIZE)
                .putLong(world.getMostSignificantBits()).putLong(world.getLeastSignificantBits())
                .putDouble(location.getX()).putDouble(location.getY()).putDouble(location.getZ())
                .putFloat(location.getYaw()).putFloat(location.getPitch()).array();
        Files.createDirectories(directory);
        Path temp = Files.createTempFile(directory, "return-", ".tmp");
        try {
            // Finish the durable write before publishing it and moving the player.
            Files.write(temp, bytes, StandardOpenOption.SYNC);
            Files.move(temp, file);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private ByteBuffer read(Path file) throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        if (java.util.Arrays.equals(bytes, CONSUMED)) {
            return null;
        }
        if (bytes.length != SIZE) {
            throw new IOException("Invalid return record");
        }
        return ByteBuffer.wrap(bytes);
    }

    void restore(Player player) {
        String id = player.getUniqueId().toString();
        if (retryListing && loadIndex()) {
            retryListing = false;
        }
        if (!pending.contains(id)) {
            return;
        }
        Path file = directory.resolve(id);
        try {
            ByteBuffer data = read(file);
            if (data == null) {
                remove(file, id);
                return;
            }
            World world = Bukkit.getWorld(new UUID(data.getLong(), data.getLong()));
            if (world == null) {
                plugin.getLogger().warn("Return world not loaded for " + id + ". Keeping pending return.");
                return;
            }
            Location destination = new Location(world, data.getDouble(), data.getDouble(),
                    data.getDouble(), data.getFloat(), data.getFloat());
            if (player.teleport(destination)) {
                remove(file, id);
            }
        } catch (IOException e) {
            plugin.getLogger().warn("Cannot read return for " + id + ": " + e.getClass().getSimpleName());
        }
    }

    private void remove(Path file, String id) {
        pending.remove(id);
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            plugin.getLogger().warn("Cannot delete return for " + id + ": " + e.getClass().getSimpleName());
            try {
                Files.write(file, CONSUMED, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.SYNC);
            } catch (IOException failure) {
                cleanupOnly.add(id);
                plugin.getLogger().warn("Cannot mark return consumed for " + id + ". Remove stale file before restart.");
            }
        }
    }
}
