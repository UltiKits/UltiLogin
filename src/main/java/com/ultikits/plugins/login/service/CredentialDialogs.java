package com.ultikits.plugins.login.service;

import com.ultikits.plugins.login.config.ConfigTextDefaults;
import com.ultikits.plugins.login.listener.LoginProtectionListener;
import com.ultikits.ultitools.scheduling.Ticks;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.Ack;
import com.ultikits.ultitools.ui.CloseCause;
import com.ultikits.ultitools.ui.Form;
import com.ultikits.ultitools.ui.FormResponse;
import com.ultikits.ultitools.ui.Layout;
import com.ultikits.ultitools.ui.TextInput;
import com.ultikits.ultitools.ui.UiPage;
import com.ultikits.ultitools.ui.UiResult;
import com.ultikits.ultitools.ui.UiService;
import com.ultikits.ultitools.ui.UiSession;
import com.ultikits.ultitools.ui.layout.BuildScope;
import com.ultikits.ultitools.ui.layout.Controls;
import com.ultikits.ultitools.ui.layout.FormPage;
import com.ultikits.ultitools.ui.layout.Node;
import com.ultikits.ultitools.ui.layout.Theme;
import com.ultikits.ultitools.ui.layout.UiComponent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/** A prompt belongs to one connection and one credential generation. */
final class CredentialDialogs {
    private final LoginService service;
    private final Map<UUID, UiSession<Ack>> sessions = new ConcurrentHashMap<>();

    CredentialDialogs(LoginService service) {
        this.service = service;
    }

    record State(boolean registered, Component feedback) {}

    sealed interface Action permits Submit, UseCommands {}
    record UseCommands() implements Action {}

    // Transient action only. Never put a FormResponse in state, a result or a diagnostic.
    record Submit(String password, String confirmation) implements Action {
        @Override public String toString() { return "Submit[redacted]"; }
    }

    // Both appearances must use the same immutable, empty input handles (identity, not key).
    record Fields(TextInput password, TextInput confirm) {
        Submit read(FormResponse response, boolean registered) {
            return new Submit(response.get(password), registered ? null : response.get(confirm));
        }
    }

    Fields fields(Player player) {
        return new Fields(input(player, "password", "login.dialog.password"),
                input(player, "confirm", "login.dialog.confirm"));
    }

    // Header navigation discards edits. A below-input action would retain a password draft.
    record Header(Component title, Component feedback, Text commands) implements UiComponent<Action> {
        @Override public Node<Action> build(BuildScope scope) {
            var button = Controls.<Action>button(commands, new UseCommands());
            return feedback == null ? button : Node.column(2,
                    Node.<Action>text(caption(feedback)).color(scope.theme().warning()), button);
        }

        @Override public Node<Action> buildPlain(BuildScope scope) {
            var button = Controls.<Action>button(commands, new UseCommands());
            var heading = Node.<Action>text(Text.literal(title));
            return feedback == null ? Node.column(2, heading, button)
                    : Node.column(2, heading, Node.text(Text.literal(feedback)), button);
        }
    }

    Header header(Player player, State state) {
        var title = state.registered ? ConfigTextDefaults.GUI_LOGIN_TITLE : ConfigTextDefaults.GUI_REGISTER_TITLE;
        return new Header(service.text(player, title), state.feedback, caption(service.text(player, "login.dialog.commands")));
    }

    Layout<Action> form(Player player, State state, Fields fields) {
        var header = header(player, state);
        var submit = caption(service.text(player, state.registered ? "login.dialog.login" : "login.dialog.register"));
        var form = Form.builder(submit).theme(Theme.DARK).addBody(caption(service.text(player, "login.dialog.warning")))
                .input(fields.password).submit(submit);
        if (!state.registered) form.input(fields.confirm);
        // Only the service validates. An explicit Form fallback would drop the navigation button.
        var page = FormPage.<Action>of(form.build(), response -> fields.read(response, state.registered))
                .theme(Theme.DARK).header(header, state.feedback == null ? 18 : 48).allowDiscardOnNavigation().build();
        return Layout.<Action>builder(caption(header.title)).theme(Theme.DARK).root(page.root()).build();
    }

    private static Text caption(Component text) {
        return Text.plain(PlainTextComponentSerializer.plainText().serialize(text).replaceAll("\\R", " "));
    }

    private TextInput input(Player player, String key, String label) {
        // Never silently truncate to today's registration limit: older passwords can be longer.
        return TextInput.builder(key, caption(service.text(player, label))).maxLength(256).build();
    }

    private boolean waiting(Player player) {
        UUID id = player.getUniqueId();
        return player.isOnline() && player.isConnected() && Bukkit.getPlayer(id) == player
                && !LoginProtectionListener.isPluginNpc(player) && !service.isLoggedIn(id);
    }

    void show(Player player, UiService ui) {
        UUID id = player.getUniqueId();
        if (!waiting(player) || player.isDead() || !service.getConfig().useDialog()) return;
        if (service.isLoginKeypadDismissed(id) || sessions.containsKey(id)) {
            // A client without dialog support can still have an active server-side session.
            remind(player);
            return;
        }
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
        var fields = fields(player);
        var afterClose = new AtomicReference<Component>();
        var session = UiPage.of(new State(registered, null))
                .view(state -> form(player, state, fields))
                .on((state, submission) -> {
                    if (!waiting(player) || player.isDead() || player.getWorld() != world
                            || generation != service.credentialGeneration(id)
                            || !service.getConfig().useDialog()) return UiPage.end();
                    if (submission instanceof UseCommands) {
                        var prompt = commandPrompt(player);
                        if (prompt == null) return UiPage.next(new State(state.registered,
                                service.text(player, "login.dialog.commands_unavailable")));
                        service.dismissLoginKeypad(id);
                        service.cancelPendingCredentialGuiReopen(id);
                        afterClose.set(prompt);
                        return UiPage.end();
                    }
                    return submit(player, state, (Submit) submission);
                }).show(ui, player);
        sessions.put(id, session);
        session.result().thenAccept(result -> {
            if (!sessions.remove(id, session) || !waiting(player)) return;
            if (afterClose.get() != null) {
                player.sendMessage(afterClose.get());
            } else if (result instanceof UiResult.Closed<Ack> closed) {
                switch (closed.reason()) {
                    case PLAYER, REPLACED, TIMED_OUT -> refresh(player);
                    case INTERRUPTED -> {
                        // A failed render/action also interrupts the page. Never loop on a persistent failure.
                        if (session.closeCause().orElse(CloseCause.OTHER) != CloseCause.OTHER) refresh(player);
                    }
                    case UNSUPPORTED -> remind(player);
                    default -> { /* Disconnect, shutdown or deliberate close. */ }
                }
            } else {
                refresh(player);
            }
        });
    }

    private void remind(Player player) {
        var prompt = commandPrompt(player);
        player.sendMessage(prompt == null ? service.text(player, "login.dialog.commands_unavailable") : prompt);
    }

    private Component commandPrompt(Player player) {
        var account = service.getAccount(player.getUniqueId());
        boolean registered = account != null;
        Component prompt = Component.empty();
        if (service.isCommandAllowed(registered ? "login" : "register")) {
            prompt = service.text(player, registered ? ConfigTextDefaults.LOGIN_PROMPT : ConfigTextDefaults.REGISTER_PROMPT);
        } else if (service.isCommandAllowed(registered ? "l" : "reg")) {
            prompt = service.text(player, registered ? "login.dialog.login_alias" : "login.dialog.register_alias");
        }
        if (service.isPanelEnabled() && service.isCommandAllowed("panel")) {
            prompt = prompt.append(Component.space()).append(service.text(player, "login.help.panel"));
        }
        if (registered && service.isCommandAllowed("recover") && service.canRecover(player, account)) {
            prompt = prompt.append(Component.space()).append(service.text(player, "login.help.recover"));
        }
        return prompt.equals(Component.empty()) ? null : prompt;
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
        if (!waiting(player) || service.isLoginKeypadDismissed(player.getUniqueId())) return;
        var id = player.getUniqueId();
        var previous = sessions.get(id);
        var task = service.scheduler().entity(player).runLater(Ticks.of(10), () -> {
            service.clearCredentialGuiReopenTask(id);
            if (!waiting(player) || player.isDead() || service.isLoginKeypadDismissed(id) || sessions.get(id) != previous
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
