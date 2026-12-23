package com.ultikits.plugins.login.api;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Looks up the email addresses players have bound and verified with {@code /regs}
 * (UltiKits/UltiLogin#101).
 * <p>
 * UltiLogin registers one implementation with Bukkit's {@link org.bukkit.plugin.ServicesManager}
 * while it is loaded. Look it up each time you need it, and do not keep it: it is withdrawn when
 * UltiLogin unloads.
 * <pre>{@code
 * PlayerEmails emails = Bukkit.getServicesManager().load(PlayerEmails.class); // null when UltiLogin is unloaded
 * }</pre>
 * When UltiLogin is not installed this type does not exist at run time. The README's
 * "For module authors" section shows a caller that handles both cases.
 * <p>
 * <b>Privacy.</b> The addresses are personal data. This contract is for server-side code only;
 * UltiLogin adds no command for it and never logs what it returns. Callers must not log, broadcast
 * or show an address to anyone but its owner.
 * <p>
 * <b>Threads.</b> Both methods may be called from any thread. They read the account store and
 * block until it answers, so call them off the server thread when the store is remote or large.
 * <p>
 * <b>Failures.</b> A storage failure is thrown as the framework's unchecked exception. It is never
 * reported as "no address".
 * <p>
 * <b>Compatibility.</b> This package is UltiLogin's public Java API. Within a major version its
 * types and methods keep their names, signatures and documented meaning, and a new method is added
 * only with a default implementation. Nothing is removed before a new major version, and only after
 * a release that marks it deprecated. UltiLogin's other packages carry no such promise.
 */
public interface PlayerEmails {

    /**
     * The verified email address of one player.
     *
     * @param playerUuid the player's UUID; the player does not need to be online
     * @return the address, or empty when the player has no account or no verified address
     */
    Optional<String> emailOf(UUID playerUuid);

    /**
     * The verified email address of every player who has one.
     *
     * @return an unmodifiable snapshot from player UUID to address, in no particular order; players
     *     without a verified address are absent, and several players may share one address
     */
    Map<UUID, String> registeredEmails();
}
