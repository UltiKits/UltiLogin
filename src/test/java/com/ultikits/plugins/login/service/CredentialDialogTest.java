package com.ultikits.plugins.login.service;

import com.ultikits.plugins.login.ConnectedPlayer;
import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.plugins.login.entity.AccountData;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.services.EmailService;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.log.CapturedLog;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.testkit.ui.TestDialogs;
import com.ultikits.ultitools.testkit.ui.TestLayout;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.Notice;
import com.ultikits.ultitools.ui.UiService;
import com.ultikits.ultitools.ui.layout.FormPage;
import com.ultikits.ultitools.ui.layout.Node;
import com.ultikits.ultitools.ui.layout.Theme;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent.Status;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;

import java.net.InetSocketAddress;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@UltiToolsTest(value = UltiLogin.class, config = {
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "dialog-enabled", value = "true"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "session-enabled", value = "false"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "security.lockout-type", value = "UUID"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "security.max-login-attempts", value = "2")
})
class CredentialDialogTest {
    @Autowired private UltiLogin module;
    @Autowired private LoginService service;
    @Autowired private LoginConfig config;
    @Autowired private UiService ui;
    private static final String SAMPLE = "Sample<red>37";

    @Autowired private com.ultikits.ultitools.text.Messages messages;

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void gateFitsBothLanguagesAndKeepsHeaderHeight(boolean english, ServerMock server) {
        var locale = english ? Locale.US : Locale.SIMPLIFIED_CHINESE;
        var player = join(server, english ? "GateEnglish12345" : "GateChinese12345");
        player.setLocale(locale);
        var prompts = new CredentialDialogs(service);
        for (boolean login : new boolean[]{false, true}) {
            for (boolean retry : new boolean[]{false, true}) {
                var feedback = service.text(player, login ? "login.dialog.commands_unavailable" : "login.auth.registration_paused");
                var state = new CredentialDialogs.State(login, retry ? feedback : null);
                var layout = prompts.form(player, state, prompts.fields(player));
                var scope = TestLayout.scope(layout, locale, t -> messages.render(t, locale));
                var drawing = TestLayout.record(layout, scope);
                assertThat(drawing.lines().toString()).doesNotContain("item.minecraft.", "block.minecraft.")
                        .contains(english ? "visible" : "明文");
                if (retry) assertThat(drawing.lines().toString()).contains(PlainTextComponentSerializer.plainText().serialize(feedback));
                else if (login) assertThat(drawing.lines().toString()).contains("60");
                assertThat(layout.noTitle()).isTrue();
                var leave = layout.parts().style(layout.theme(), com.ultikits.ultitools.ui.layout.LayoutPart.LEAVE, layout.partState());
                assertThat(leave.fill()).isEqualTo(0x252c41);
                assertThat(leave.topLeftRadius()).isZero();
                var page = (FormPage<?>) layout.root();
                assertThat(page.controls()).isEmpty();
                var header = (Node.Stack<?>) ((CredentialDialogs.Header) page.header()).build(scope);
                int lineY = login ? 54 : 27;
                if (login || retry) assertThat(header.layers()).anyMatch(layer ->
                        layer.y() == lineY && layer.child() instanceof Node.Label<?>);
                assertThat(header.width()).isEqualTo(288);
                assertThat(header.height()).isEqualTo(login ? 63 : 45);
                assertThat(header.height() + page.form().inputs().size() * 43 + 26).isLessThanOrEqualTo(162);
                assertThat(header.layers()).anyMatch(l -> l.child() instanceof Node.Stack<?>);
                assertThat(header.layers()).anyMatch(l -> l.child() instanceof Node.Icon<?> icon
                        && icon.icon().equals(com.ultikits.ultitools.ui.UiIcon.item(org.bukkit.Material.TRIAL_KEY)));
                int bytes = new com.google.gson.GsonBuilder()
                        .registerTypeAdapter(Node.class, (com.google.gson.JsonSerializer<Node<?>>)
                                (node, type, context) -> context.serialize(node, node.getClass()))
                        .create().toJson(java.util.List.of(header, page.form().inputs(), page.form().submit()))
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
                System.out.printf("%s login=%s retry=%s layout JSON bytes %d%n", locale, login, retry, bytes);
                assertThat(bytes).isBetween(2000, 120 * 1024 - 1);
            }
        }
    }

    @Test
    void wideCommandCaptionKeepsFullHintAndHeaderAction(ServerMock server) {
        var player = join(server, "CustomCommands");
        var caption = "Use the login or registration command in chat instead";
        var prompts = new CredentialDialogs(service);
        var normal = prompts.header(player, new CredentialDialogs.State(true, null));
        var header = new CredentialDialogs.Header(normal.title(), Component.text("Long feedback ".repeat(10)),
                Text.plain(caption), normal.panelTitle(), normal.warning(), true, normal.timeout());
        var layout = com.ultikits.ultitools.ui.Layout.<CredentialDialogs.Action>builder(normal.panelTitle())
                .noTitle().theme(Theme.DARK).root(header).build();
        var scope = TestLayout.scope(layout, Locale.US, t -> messages.render(t, Locale.US));
        var drawing = TestLayout.record(layout, scope);
        assertThat(drawing.clickKey("commands")).isInstanceOf(CredentialDialogs.UseCommands.class);
        assertThat(drawing.targets()).anyMatch(t -> "commands".equals(t.key()) && caption.equals(t.hint()));
    }

    private static void advanceUntil(TestTime time, BooleanSupplier ready) {
        for (int tick = 0; tick < 30 && !ready.getAsBoolean(); tick++) {
            time.advanceTicks(1);
        }
        assertThat(ready.getAsBoolean()).as("dialog outcome within 30 ticks").isTrue();
    }

    private static void awaitFeedback(TestTime time, TestDialogs dialogs, ConnectedPlayer player, String text) {
        advanceUntil(time, () -> dialogs.current(player)
                .map(form -> String.join(" ", form.body()).contains(text)).orElse(false));
    }

    private ConnectedPlayer join(ServerMock server, String name) {
        var player = ConnectedPlayer.join(server, name);
        player.setLocale(Locale.US);
        new TestTime(server).advanceTicks(26);
        return player;
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void freshFieldsAndSharedAuthentication(boolean plain, ServerMock server, TestDialogs dialogs, CapturedLog log) {
        // TestDialogs normally draws a panel. Force the framework's native fallback with a title with a combining mark.
        var login = config.getGuiLoginTitle();
        var register = config.getGuiRegisterTitle();
        try {
            if (plain) {
                config.setGuiLoginTitle("Logi\u0301n");
                config.setGuiRegisterTitle("Regi\u0301ster");
            }
            var player = join(server, plain ? "PlainDialog" : "PanelDialog");
            var id = player.getUniqueId();
            var time = new TestTime(server);
            assertThat(dialogs.current(player).orElseThrow().values()).containsExactlyInAnyOrderEntriesOf(
                    Map.of("password", "", "confirm", ""));
            assertThat(dialogs.layout(player).isEmpty()).isEqualTo(plain);
            assertThat(String.join(" ", dialogs.current(player).orElseThrow().body())).contains("visible");
            dialogs.submit(player, Map.of("password", SAMPLE, "confirm", "OtherSample"));
            awaitFeedback(time, dialogs, player, "do not match");
            // Seeing feedback does not mean the next submit is accepted in the same tick.
            time.advanceTicks(12);
            var retry = dialogs.current(player).orElseThrow();
            assertThat(retry.values().values()).containsOnly("");
            assertThat(String.join(" ", retry.body())).contains("do not match").doesNotContain(SAMPLE);
            assertThat(service.isRegistered(id)).isFalse();
            dialogs.submit(player, Map.of("password", SAMPLE, "confirm", SAMPLE));
            advanceUntil(time, () -> service.isLoggedIn(id) && dialogs.current(player).isEmpty());
            assertThat(service.isLoggedIn(id)).isTrue();
            assertThat(dialogs.current(player)).isEmpty();

            service.invalidateSession(id);
            time.advanceTicks(12);
            assertThat(dialogs.layout(player).isEmpty()).isEqualTo(plain);
            assertThat(dialogs.current(player).orElseThrow().values()).containsExactlyEntriesOf(Map.of("password", ""));
            dialogs.submit(player, Map.of("password", "OtherSample"));
            awaitFeedback(time, dialogs, player, "Remaining attempts");
            time.advanceTicks(12);
            assertThat(service.isLoggedIn(id)).isFalse();
            assertThat(dialogs.current(player).orElseThrow().values().values()).containsOnly("");
            assertThat(String.join(" ", dialogs.current(player).orElseThrow().body())).contains("Remaining attempts: 1");
            dialogs.submit(player, Map.of("password", SAMPLE));
            advanceUntil(time, () -> service.isLoggedIn(id) && dialogs.current(player).isEmpty());
            assertThat(service.isLoggedIn(id)).isTrue();
            assertThat(dialogs.current(player)).isEmpty();
            assertThat(log.entries()).isNotEmpty();
            assertThat(log.entries().toString()).doesNotContain(SAMPLE, "OtherSample");
        } finally {
            config.setGuiLoginTitle(login);
            config.setGuiRegisterTitle(register);
        }
    }

    @Test
    void darkPanelsUsePlainCaptionsAndKeepTheOriginalFallbackTitle(ServerMock server, TestDialogs dialogs) {
        var original = config.getGuiRegisterTitle();
        try {
            config.setGuiRegisterTitle("&0&oCreate\naccount");
            var player = join(server, "DarkPanel");
            var prompts = new CredentialDialogs(service);
            var feedback = Component.text("Wrong\npassword", NamedTextColor.DARK_BLUE);
            for (boolean registered : new boolean[]{false, true}) {
                var layout = prompts.form(player, new CredentialDialogs.State(registered, feedback),
                        prompts.fields(player));
                assertThat(layout.explicitTheme()).isEqualTo(Theme.DARK);
                assertThat(layout.title()).isEqualTo(Text.plain(registered ? "Enter Password" : "Create account"));
                var form = ((FormPage<?>) layout.root()).form();
                assertThat(form.explicitTheme()).isEqualTo(Theme.DARK);
                assertThat(form.submit()).isEqualTo(Text.plain(registered ? "Log in" : "Register"));
                assertThat(form.inputs().getFirst().label()).isEqualTo(Text.plain("Password"));
                var header = prompts.header(player, new CredentialDialogs.State(registered, feedback));
                var scope = TestLayout.scope(layout, Locale.US, text -> Component.empty());
                assertThat(header.commands()).isEqualTo(Text.plain("Use commands"));
                if (!registered) assertThat(header.panelTitle()).isEqualTo(Text.plain("Create account"));
                var packed = (Node.Stack<?>) header.build(scope);
                assertThat(packed.layers()).anyMatch(l -> l.child() instanceof Node.Label<?> label
                        && label.text().equals(Text.plain("Wrong password")));
                assertThat(form.icon()).isNull();
                if (!registered) {
                    assertThat(form.inputs().getLast().label()).isEqualTo(Text.plain("Confirm password"));
                    assertThat(form.title()).isEqualTo(form.submit());
                    var plain = (Node.Flow<?>) header.buildPlain(scope);
                    assertThat(((Node.Label<?>) plain.children().getFirst()).text()).isEqualTo(Text.literal(
                            service.text(player, com.ultikits.plugins.login.config.ConfigTextDefaults.GUI_REGISTER_TITLE)));
                    assertThat(((Node.Label<?>) plain.children().get(1)).text()).isEqualTo(Text.literal(feedback));
                }
            }
            assertThat(dialogs.layout(player)).isPresent();
            assertThat(dialogs.current(player).orElseThrow().title()).isEqualTo("Create account");
        } finally {
            config.setGuiRegisterTitle(original);
        }
    }

    @Test
    void cancelReplacementAndCommandCompletion(ServerMock server, TestDialogs dialogs) {
        var player = join(server, "ClosedDialog");
        var time = new TestTime(server);
        dialogs.close(player);
        time.advanceTicks(6);
        assertThat(dialogs.current(player)).isEmpty();
        time.advanceTicks(12);
        assertThat(dialogs.current(player).orElseThrow().values()).containsKey("confirm");
        ui.show(player, Notice.builder(Text.plain("Other")).build());
        time.advanceTicks(5);
        assertThat(dialogs.current(player).orElseThrow().title()).isEqualTo("Other");
        time.advanceTicks(15);
        assertThat(dialogs.current(player).orElseThrow().values()).containsKey("confirm");
        server.dispatchCommand(player, "register ExamplePass7 ExamplePass7");
        time.advanceTicks(25);
        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
        assertThat(dialogs.current(player)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void longestErrorsFitAndLockoutIsSharedWithCommands(boolean english, ServerMock server, TestDialogs dialogs) {
        var player = new ConnectedPlayer(server, english ? "LongEnglish12345" : "LongChinese12345");
        player.setLocale(english ? Locale.US : Locale.SIMPLIFIED_CHINESE);
        server.addPlayer(player);
        var id = player.getUniqueId();
        var time = new TestTime(server);
        time.advanceTicks(26);
        String longValue = "X".repeat(129);
        dialogs.submit(player, Map.of("password", longValue, "confirm", longValue));
        awaitFeedback(time, dialogs, player, english ? "too long" : "太长");
        time.advanceTicks(12);
        assertThat(dialogs.layout(player)).isPresent();
        assertThat(String.join(" ", dialogs.current(player).orElseThrow().body()))
                .contains(english ? "too long" : "太长").contains("32");
        assertThat(service.isRegistered(id)).isFalse();
        dialogs.submit(player, Map.of("password", "abc", "confirm", "abc"));
        awaitFeedback(time, dialogs, player, english ? "too short" : "太短");
        time.advanceTicks(12);
        assertThat(dialogs.layout(player)).isPresent();
        assertThat(String.join(" ", dialogs.current(player).orElseThrow().body()))
                .contains(english ? "too short" : "太短");
        assertThat(service.isRegistered(id)).isFalse();
        server.dispatchCommand(player, "register ExamplePass7 ExamplePass7");
        service.invalidateSession(id);
        time.advanceTicks(12);
        server.dispatchCommand(player, "login OtherPass8");
        dialogs.submit(player, Map.of("password", "OtherPass9"));
        awaitFeedback(time, dialogs, player, english ? "Too many" : "次数过多");
        time.advanceTicks(12);
        assertThat(service.isLocked(player)).isTrue();
        assertThat(dialogs.layout(player)).isPresent();
        assertThat(String.join(" ", dialogs.current(player).orElseThrow().body()))
                .contains(english ? "Too many" : "次数过多");
        dialogs.submit(player, Map.of("password", "ExamplePass7"));
        time.advanceTicks(12);
        assertThat(service.isLoggedIn(id)).isFalse();
    }

    @Test
    void resetAndRemovalReplaceQueuedPrompts(ServerMock server, TestDialogs dialogs) {
        var player = join(server, "ResetDialog");
        var id = player.getUniqueId();
        var time = new TestTime(server);
        assertThat(service.register(player, SAMPLE)).isTrue();
        service.invalidateSession(id);
        time.advanceTicks(12);
        dialogs.close(player);
        time.advanceTicks(5);
        assertThat(service.resetPassword(id, "NewSample7")).isTrue();
        time.advanceTicks(20);
        assertThat(dialogs.current(player).orElseThrow().values()).containsOnlyKeys("password");
        dialogs.submit(player, Map.of("password", "NewSample7"));
        assertThat(service.unregister(id)).isTrue();
        time.advanceTicks(25);
        assertThat(service.isLoggedIn(id)).isFalse();
        assertThat(dialogs.current(player).orElseThrow().values()).containsOnlyKeys("password", "confirm");
        player.disconnect();
        time.advanceTicks(25);
        assertThat(dialogs.current(player)).isEmpty();
    }

    @Test
    void deadOrDisconnectedViewerCannotRegister(ServerMock server, TestDialogs dialogs) {
        var time = new TestTime(server);
        var player = join(server, "DialogDeath");
        dialogs.submit(player, Map.of("password", SAMPLE, "confirm", SAMPLE));
        player.setHealth(0);
        time.advanceTicks(23);
        assertThat(service.isRegistered(player.getUniqueId())).isFalse();
        assertThat(dialogs.current(player)).isEmpty();
        player.respawn();
        time.advanceTicks(20);
        assertThat(dialogs.current(player).orElseThrow().values()).containsKey("confirm");
        player.connectionEnded();
        dialogs.submit(player, Map.of("password", SAMPLE, "confirm", SAMPLE));
        time.advanceTicks(20);
        assertThat(service.isRegistered(player.getUniqueId())).isFalse();
    }

    @Test
    void dialogsAreOptInAndDoNotOverrideAnExistingKeypad() {
        var defaults = new LoginConfig();
        assertThat(defaults.useDialog()).isFalse();
        defaults.setDialogEnabled(true);
        assertThat(defaults.useDialog()).isTrue();
        defaults.setGuiModeEnabled(true);
        assertThat(defaults.useDialog()).isFalse();
        assertThat(new CredentialDialogs.Submit(SAMPLE, "OtherSample").toString())
                .doesNotContain(SAMPLE, "OtherSample");
    }

    @Test
    void packBeforeAndAfterPromptAndWorldChange(ServerMock server, TestDialogs dialogs) {
        var player = ConnectedPlayer.join(server, "PackDialog");
        var time = new TestTime(server);
        var events = server.getPluginManager();
        events.callEvent(new PlayerResourcePackStatusEvent(player, UUID.randomUUID(), Status.DECLINED));
        time.advanceTicks(25);
        assertThat(dialogs.current(player).orElseThrow().values()).containsKey("confirm");
        player.setLocale(Locale.US);
        dialogs.submit(player, Map.of("password", SAMPLE, "confirm", "Mismatch"));
        time.advanceTicks(12);
        assertThat(String.join(" ", dialogs.current(player).orElseThrow().body())).contains("do not match");
        var pack = UUID.randomUUID();
        events.callEvent(new PlayerResourcePackStatusEvent(player, pack, Status.ACCEPTED));
        time.advanceTicks(14);
        assertThat(String.join(" ", dialogs.current(player).orElseThrow().body())).contains("do not match");
        events.callEvent(new PlayerResourcePackStatusEvent(player, pack, Status.SUCCESSFULLY_LOADED));
        time.advanceTicks(15);
        assertThat(String.join(" ", dialogs.current(player).orElseThrow().body())).doesNotContain("do not match");
        dialogs.submit(player, Map.of("password", SAMPLE, "confirm", SAMPLE));
        events.callEvent(new PlayerChangedWorldEvent(player, player.getWorld()));
        time.advanceTicks(18);
        assertThat(service.isRegistered(player.getUniqueId())).isFalse();
        assertThat(dialogs.current(player).orElseThrow().values()).containsKey("confirm");
    }

    @Test
    void submissionRechecksIpCapAndOnlyCommitsOnce(ServerMock server, TestDialogs dialogs) {
        var player = join(server, "FirstDialog");
        var second = join(server, "SecondDialog");
        // Other tests retain accounts with random MockBukkit addresses in 192.0.2.0/24.
        String ip = "198.51.100.38";
        var accounts = module.getDataOperator(AccountData.class);
        assertThat(AccountWrites.find(accounts, "register_ip", ip)).isEmpty();
        player.setAddress(new InetSocketAddress(ip, 25565));
        second.setAddress(player.getAddress());
        var time = new TestTime(server);
        int limit = config.getMaxRegisterPerIp();
        try {
            config.setMaxRegisterPerIp(1);
            var answers = Map.of("password", SAMPLE, "confirm", SAMPLE);
            dialogs.submit(player, answers);
            dialogs.submit(player, answers);
            dialogs.submit(second, answers);
            awaitFeedback(time, dialogs, second, "registration limit");
            assertThat(AccountWrites.find(accounts, "register_ip", ip))
                    .extracting(AccountData::getPlayerUuid).containsExactly(player.getUniqueId().toString());
            assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
            assertThat(service.isRegistered(second.getUniqueId())).isFalse();
            assertThat(String.join(" ", dialogs.current(second).orElseThrow().body())).contains("registration limit");
            assertThat(dialogs.current(second).orElseThrow().values().values()).containsOnly("");
            service.invalidateSession(player.getUniqueId());
            advanceUntil(time, () -> dialogs.current(player)
                    .map(form -> form.values().size() == 1 && form.values().containsKey("password")).orElse(false));
            dialogs.submit(player, Map.of("password", "WrongExample"));
            dialogs.submit(player, Map.of("password", "WrongExample"));
            awaitFeedback(time, dialogs, player, "Remaining attempts");
            assertThat(service.getRemainingAttempts(player)).isEqualTo(1);
        } finally {
            config.setMaxRegisterPerIp(limit);
            service.unregister(player.getUniqueId());
        }
    }

    @Test
    void aReconnectCannotConsumeAnOldSubmission(ServerMock server, TestDialogs dialogs) {
        var old = join(server, "DialogReconnect");
        var id = old.getUniqueId();
        dialogs.submit(old, Map.of("password", SAMPLE, "confirm", SAMPLE));
        old.disconnect();
        var next = new ConnectedPlayer(server, old.getName(), id);
        server.addPlayer(next);
        new TestTime(server).advanceTicks(30);
        assertThat(service.isRegistered(id)).isFalse();
        assertThat(service.isLoggedIn(id)).isFalse();
        assertThat(dialogs.current(next).orElseThrow().values()).containsOnlyKeys("password", "confirm");
    }

    @Test
    void idleTimeoutReopensOnlyWhileStillWaiting(ServerMock server, TestDialogs dialogs) {
        // Advance the UI clock ten minutes in less than the module's real-time login deadline.
        var player = join(server, "IdleDialog");
        var time = new TestTime(server);
        assertThat(dialogs.current(player)).isPresent();
        time.advanceTicks(12000);
        assertThat(dialogs.current(player)).isEmpty();
        time.advanceTicks(14);
        assertThat(dialogs.current(player).orElseThrow().values()).containsKey("confirm");
    }

    private String messages(ConnectedPlayer player) {
        var lines = new java.util.ArrayList<String>();
        for (var line = player.nextComponentMessage(); line != null; line = player.nextComponentMessage()) {
            lines.add(PlainTextComponentSerializer.plainText().serialize(line));
        }
        return String.join("\n", lines);
    }

    @Test
    void blockedCommandRepeatsThePromptWithAnActiveDialog(ServerMock server, TestDialogs dialogs) {
        var player = join(server, "NoDialog");
        messages(player);
        var blocked = new PlayerCommandPreprocessEvent(player, "/help");
        server.getPluginManager().callEvent(blocked);
        new TestTime(server).advanceTicks(2);
        assertThat(blocked.isCancelled()).isTrue();
        assertThat(messages(player)).contains("/register");
        assertThat(dialogs.current(player)).isPresent();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void useCommandsDiscardsBothFormsButKeepsProtection(boolean plain, ServerMock server, TestDialogs dialogs) throws Exception {
        var mail = mock(EmailService.class);
        when(mail.isEnabled()).thenReturn(!plain);
        module.getBeanRegistry().registerType(EmailService.class, mail);
        var login = config.getGuiLoginTitle();
        var register = config.getGuiRegisterTitle();
        try {
            if (plain) {
                config.setGuiLoginTitle("Logi\u0301n");
                config.setGuiRegisterTitle("Regi\u0301ster");
            }
            var player = join(server, plain ? "PlainCommands" : "PanelCommands");
            player.addAttachment(server.getPluginManager().getPlugin("UltiTools"), "ultilogin.recover", true);
            var id = player.getUniqueId();
            var time = new TestTime(server);
            var events = server.getPluginManager();
            for (boolean registered : new boolean[]{false, true}) {
                assertThat(dialogs.layout(player).isEmpty()).isEqualTo(plain);
                messages(player);
                events.callEvent(new PlayerResourcePackStatusEvent(player, UUID.randomUUID(), Status.DECLINED));
                dialogs.clickName(player, "Use commands");
                time.advanceTicks(18);
                assertThat(dialogs.current(player)).isEmpty();
                assertThat(service.isLoginKeypadDismissed(id)).isTrue();
                var prompt = messages(player);
                assertThat(prompt).containsOnlyOnce(registered ? "/login" : "/register");
                assertThat(prompt.contains("/recover")).isEqualTo(registered && !plain);
                events.callEvent(new PlayerResourcePackStatusEvent(player, UUID.randomUUID(), Status.SUCCESSFULLY_LOADED));
                time.advanceTicks(24);
                assertThat(messages(player)).isEmpty();
                var blocked = new PlayerCommandPreprocessEvent(player, "/help");
                events.callEvent(blocked);
                assertThat(blocked.isCancelled()).isTrue();
                var from = player.getLocation();
                var move = new PlayerMoveEvent(player, from, from.clone().add(3, 0, 0));
                events.callEvent(move);
                assertThat(move.getTo()).isEqualTo(from);
                time.advanceTicks(20);
                assertThat(dialogs.current(player)).isEmpty();
                assertThat(service.isLoggedIn(id)).isFalse();
                assertThat(service.isRegistered(id)).isEqualTo(registered);
                if (!registered) {
                    server.dispatchCommand(player, "register ExamplePass7 ExamplePass7");
                    assertThat(service.isLoggedIn(id)).isTrue();
                    var account = service.getAccount(id);
                    account.setEmail("user@example.org");
                    account.setEmailVerified(true);
                    module.getDataOperator(AccountData.class).update(account);
                    service.invalidateSession(id);
                    time.advanceTicks(20);
                    assertThat(service.isLoginKeypadDismissed(id)).isFalse();
                }
            }
            server.dispatchCommand(player, "login ExamplePass7");
            assertThat(service.isLoggedIn(id)).isTrue();
        } finally {
            config.setGuiLoginTitle(login);
            config.setGuiRegisterTitle(register);
        }
    }

    @Test
    void commandSwitchUsesTheLiveAllowList(ServerMock server, TestDialogs dialogs) {
        var player = join(server, "NoCommands");
        var time = new TestTime(server);
        var original = config.getAllowedCommands();
        try {
            config.setAllowedCommands(java.util.List.of("login"));
            dialogs.clickName(player, "Use commands");
            time.advanceTicks(15);
            assertThat(service.isLoginKeypadDismissed(player.getUniqueId())).isFalse();
            assertThat(String.join(" ", dialogs.current(player).orElseThrow().body())).contains("No sign-in commands");
            config.setAllowedCommands(java.util.List.of("reg"));
            messages(player);
            dialogs.clickName(player, "Use commands");
            time.advanceTicks(18);
            assertThat(dialogs.current(player)).isEmpty();
            assertThat(messages(player)).contains("/reg ").doesNotContain("/register", "/login", "/recover");
        } finally {
            config.setAllowedCommands(original);
        }
    }

    @Test
    void switchingBeforeTheJoinTaskSendsJustOneHint(ServerMock server, TestDialogs dialogs) {
        var player = ConnectedPlayer.join(server, "EarlySwitch");
        player.setLocale(Locale.US);
        var time = new TestTime(server);
        service.showCredentialDialog(player);
        time.advanceTicks(6);
        messages(player);
        dialogs.clickName(player, "Use commands");
        time.advanceTicks(35);
        assertThat(dialogs.current(player)).isEmpty();
        assertThat(messages(player)).containsOnlyOnce("/register");
    }
}
