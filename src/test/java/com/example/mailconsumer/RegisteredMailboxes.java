package com.example.mailconsumer;

import com.ultikits.plugins.login.api.PlayerEmails;
import org.bukkit.Bukkit;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** The caller shown in the README. Keep the two identical. */
final class RegisteredMailboxes {
    private RegisteredMailboxes() {
    }

    /** Empty when UltiLogin is missing, unloaded or too old to offer the lookup. */
    static Optional<Map<UUID, String>> all() {
        try {
            return Contract.all();
        } catch (NoClassDefFoundError ultiLoginIsMissing) {
            return Optional.empty();
        }
    }

    /** Names UltiLogin types only inside method bodies, never in a field, a signature or a lambda parameter. */
    private static final class Contract {
        static Optional<Map<UUID, String>> all() {
            PlayerEmails emails = Bukkit.getServicesManager().load(PlayerEmails.class);
            return emails == null ? Optional.empty() : Optional.of(emails.registeredEmails());
        }
    }
}
