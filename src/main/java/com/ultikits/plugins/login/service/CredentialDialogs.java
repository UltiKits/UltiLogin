package com.ultikits.plugins.login.service;

import com.ultikits.plugins.login.config.ConfigTextDefaults;
import com.ultikits.plugins.login.listener.LoginProtectionListener;
import com.ultikits.ultitools.scheduling.Ticks;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.Ack;
import com.ultikits.ultitools.ui.CloseCause;
import com.ultikits.ultitools.ui.Form;
import com.ultikits.ultitools.ui.Layout;
import com.ultikits.ultitools.ui.TextInput;
import com.ultikits.ultitools.ui.UiPage;
import com.ultikits.ultitools.ui.UiResult;
import com.ultikits.ultitools.ui.UiService;
import com.ultikits.ultitools.ui.UiSession;
import com.ultikits.ultitools.ui.layout.FormPage;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** A prompt belongs to one connection and one credential generation. */
final class CredentialDialogs {
    private final LoginService service;
    private final Map<UUID, UiSession<Ack>> sessions = new ConcurrentHashMap<>();

    CredentialDialogs(LoginService service) {
        this.service = service;
    }

    private record State(boolean registered, Component feedback) {}

    // Transient action only. Never put a FormResponse in state, a result or a diagnostic.
    record Submit(String password, String confirmation) {
        @Override public String toString() { return "Submit[redacted]"; }
    }

    private Layout<Submit> form(Player player, State state) {
        var title = state.registered ? ConfigTextDefaults.GUI_LOGIN_TITLE : ConfigTextDefaults.GUI_REGISTER_TITLE;
        var password = input(player, "password", "login.dialog.password");
        var confirm = input(player, "confirm", "login.dialog.confirm");
        var form = Form.builder(Text.literal(service.text(player, title)))
                .addBody(Text.literal(service.text(player, "login.dialog.warning")))
                .input(password)
                .submit(Text.literal(service.text(player, state.registered ? "login.dialog.login" : "login.dialog.register")));
        if (!state.registered) form.input(confirm);
        if (state.feedback != null) form.status(Text.literal(state.feedback));
        // Framework validation retries repopulate inputs. Only the service validates, on a fresh form each time.
        return FormPage.of(form.build(), response -> new Submit(response.get(password),
                state.registered ? null : response.get(confirm))).build();
    }

    private TextInput input(Player player, String key, String label) {
        // Never silently truncate to today's registration limit: older passwords can be longer.
        return TextInput.builder(key, Text.literal(service.text(player, label))).maxLength(256).build();
    }

    private boolean waiting(Player player) {
        UUID id = player.getUniqueId();
        return player.isOnline() && player.isConnected() && Bukkit.getPlayer(id) == player
                && !LoginProtectionListener.isPluginNpc(player) && !service.isLoggedIn(id);
    }

    void show(Player player, UiService ui) {
        UUID id = player.getUniqueId();
        if (!waiting(player) || player.isDead() || !service.getConfig().useDialog() || sessions.containsKey(id)) return;
        service.cancelPendingCredentialGuiReopen(id);
        var account = service.getAccount(id);
        boolean registered = account != null;
        if (registered && LoginService.isEmptyHash(account.getPasswordHash())) {
            player.sendMessage(service.text(player, "login.auth.login_no_game_password_backup"));
            return;
        }
        if (!registered && service.isRegistrationPaused()) {
            player.sendMessage(service.text(player, "login.auth.registration_paused"));
            return;
        }
        long generation = service.credentialGeneration(id);
        var world = player.getWorld();
        var session = UiPage.of(new State(registered, null))
                .view(state -> form(player, state))
                .on((state, submission) -> {
                    if (!waiting(player) || player.isDead() || player.getWorld() != world
                            || generation != service.credentialGeneration(id)
                            || !service.getConfig().useDialog()) return UiPage.end();
                    return submit(player, state, submission);
                }).show(ui, player);
        sessions.put(id, session);
        session.result().thenAccept(result -> {
            if (!sessions.remove(id, session) || !waiting(player)) return;
            if (result instanceof UiResult.Closed<Ack> closed) {
                switch (closed.reason()) {
                    case PLAYER, REPLACED, TIMED_OUT -> refresh(player);
                    case INTERRUPTED -> {
                        // A failed render/action also interrupts the page. Never loop on a persistent failure.
                        if (session.closeCause().orElse(CloseCause.OTHER) != CloseCause.OTHER) refresh(player);
                    }
                    case UNSUPPORTED -> player.sendMessage(service.text(player,
                            registered ? ConfigTextDefaults.LOGIN_PROMPT : ConfigTextDefaults.REGISTER_PROMPT));
                    default -> { /* Disconnect, shutdown or deliberate close. */ }
                }
            } else {
                refresh(player);
            }
        });
    }

    private Optional<State> submit(Player player, State state, Submit submitted) {
        // LoginService commits the login, including player effects and the server-thread-only RegistrationGate.
        var result = state.registered ? service.login(player, submitted.password)
                : service.registerConfirmed(player, submitted.password, submitted.confirmation);
        player.sendMessage(result.getMessage());
        if (result.isSuccess()) return UiPage.end();
        if (state.registered != service.isRegistered(player.getUniqueId())) return UiPage.end();
        return UiPage.next(new State(state.registered, result.getMessage()));
    }

    /** A finished pack offer may have covered an otherwise live dialog. Coalesce both packs and close events. */
    void refresh(Player player) {
        if (!waiting(player)) return;
        var id = player.getUniqueId();
        var previous = sessions.get(id);
        var task = service.scheduler().entity(player).runLater(Ticks.of(10), () -> {
            service.clearCredentialGuiReopenTask(id);
            if (!waiting(player) || player.isDead() || sessions.get(id) != previous
                    || service.isCredentialGuiTransitioning(id) || service.isCredentialGuiOpen(id)) return;
            close(id);
            service.presentCredentialPrompt(player);
        });
        service.registerCredentialGuiReopenTask(id, task);
    }

    void close(UUID id) {
        var session = sessions.remove(id);
        if (session != null) session.close();
    }

    void shutdown() {
        sessions.keySet().forEach(this::close);
    }
}
