package com.ultikits.plugins.login.service;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.plugins.login.entity.AccountData;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.interfaces.DataOperator;
import com.ultikits.ultitools.services.EmailService;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.time.TestTime;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static com.ultikits.plugins.login.service.PlayerLinkPort.CompletionResult;
import static com.ultikits.plugins.login.service.PlayerLinkPort.LinkProof;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

/**
 * The fixed format of a storage error report in the server log, in the replies and in the thrown exception:
 * the operation, the error types and their codes. The statements run on real SQLite.
 */
@UltiToolsTest(value = UltiLogin.class, config = {
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "gui-mode.enabled", value = "false"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "max-register-per-ip", value = "0"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "ulticloud.enabled", value = "true")})
class StorageErrorReportTest {
    private static final String PASSWORD = "ExampleOld7";
    private static final String REPLACEMENT = "ExampleNew7";
    private static final String CODE = "345678";
    private static int sequence;

    @Autowired private UltiLogin module;
    @Autowired private LoginService service;
    @Autowired private EmailVerificationService emailService;
    private final Set<String> outsideFormat = new TreeSet<>();
    private DataOperator<AccountData> operator;
    private ServerMock server;
    private PlayerMock player;

    @BeforeEach
    void prepareFixture(ServerMock server) throws Exception {
        this.server = server;
        operator = module.getDataOperator(AccountData.class);
        DataOperator<AccountData> watched = spy(operator);
        doAnswer(call -> {
            collectOutsideFormat(call.getArgument(0));
            return call.callRealMethod();
        }).when(watched).insert(any(AccountData.class));
        doAnswer(call -> {
            collectOutsideFormat(call.getArgument(0));
            return call.callRealMethod();
        }).when(watched).updateCounted(any(AccountData.class));
        useOperator(watched);
        player = server.addPlayer("StorageFixture" + ++sequence);
        player.setOp(true);
    }

    @AfterEach
    void restoreOperator() throws Exception {
        useOperator(operator);
    }

    @Test
    void registration() throws Exception {
        assertCommandReportFormat("INSERT", "register " + PASSWORD + " " + PASSWORD);
        assertThrownReportFormat("INSERT", () -> service.register(player, PASSWORD));
        assertThat(service.isRegistered(player.getUniqueId())).isFalse();
    }

    @Test
    void login() throws Exception {
        register();
        service.invalidateSession(player.getUniqueId());
        assertCommandReportFormat("UPDATE", "login " + PASSWORD);
        assertThrownReportFormat("UPDATE", () -> service.login(player, PASSWORD));
    }

    @Test
    void passwordChange() throws Exception {
        register();
        assertCommandReportFormat("UPDATE", "changepassword " + PASSWORD + " " + REPLACEMENT + " " + REPLACEMENT);
        assertThrownReportFormat("UPDATE", () -> service.changePassword(player.getUniqueId(), PASSWORD, REPLACEMENT));
        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
    }

    @Test
    void administratorReset() throws Exception {
        register();
        assertCommandReportFormat("UPDATE", "logadmin reset " + player.getName());
        assertCommandReportFormat("UPDATE", "logadmin reset " + player.getName() + " " + REPLACEMENT);
        assertThrownReportFormat("UPDATE", () -> service.resetPassword(player.getUniqueId()));
        assertThrownReportFormat("UPDATE", () -> service.resetPassword(player.getUniqueId(), REPLACEMENT));
    }

    @Test
    void administratorRemoval() throws Exception {
        register();
        collectOutsideFormat(service.getAccount(player.getUniqueId()));
        assertCommandReportFormat("DELETE", "logadmin unregister " + player.getName());
        assertThrownReportFormat("DELETE", () -> service.unregister(player.getUniqueId()));
    }

    @Test
    void emailBindingAndRecovery() throws Exception {
        EmailService mail = mock(EmailService.class);
        when(mail.isEnabled()).thenReturn(true);
        when(mail.generateVerificationCode(anyInt())).thenReturn(CODE);
        when(mail.sendVerificationCodeEmailAsync(anyString(), anyString(), anyString(), anyInt()))
                .thenReturn(java.util.concurrent.CompletableFuture.completedFuture(true));
        module.getBeanRegistry().registerType(EmailService.class, mail);
        register();
        String address = player.getName().toLowerCase(java.util.Locale.ROOT) + "@example.test";
        server.dispatchCommand(player, "regs " + address);
        new TestTime(server).advanceTicks(1);
        assertCommandReportFormat("UPDATE", "regs " + CODE);

        AccountData account = service.getAccount(player.getUniqueId());
        account.setEmail(address);
        account.setEmailVerified(true);
        operator.update(account);
        service.invalidateSession(player.getUniqueId());
        assertThat(clearCooldown()).isNotNull();
        server.dispatchCommand(player, "recover");
        new TestTime(server).advanceTicks(1);
        assertCommandReportFormat("UPDATE", "recover " + CODE + " " + REPLACEMENT + " " + REPLACEMENT);
        assertThrownReportFormat("UPDATE", () -> service.resetPasswordForRecovery(player, REPLACEMENT));
        assertThat(service.isLoggedIn(player.getUniqueId())).isFalse();
    }

    @Test
    void linkRegistrationAndItsFirstPassword() throws Exception {
        PlayerLinkPort gateway = mock(PlayerLinkPort.class);
        var handler = new AtomicReference<PlayerLinkPort.LinkEventHandler>();
        when(gateway.registerHandler(any())).thenAnswer(call -> {
            handler.set(call.getArgument(0));
            return true;
        });
        service.setPlayerLinkPort(gateway);
        service.registerPlayerLinkHandler();

        assertReportFormat("insert", outputOf("INSERT", () -> assertThat(complete(handler.get(), "refused"))
                .isEqualTo(CompletionResult.AUTH_PLUGIN_UNAVAILABLE)));
        assertThat(complete(handler.get(), "stored")).isEqualTo(CompletionResult.CREATED);
        assertThat(service.forceLogin(player)).isTrue();
        assertCommandReportFormat("UPDATE", "setpassword " + PASSWORD + " " + PASSWORD);
        assertThrownReportFormat("UPDATE", () -> service.setInitialPassword(player.getUniqueId(), PASSWORD));
    }

    @Test
    void lookups() throws Exception {
        register();
        UUID id = player.getUniqueId();
        outsideFormat.add(player.getName());
        List<Runnable> lookups = List.of(() -> service.isRegistered(id), () -> service.getAccount(id),
                () -> service.isRegisteredByName(player.getName()), () -> service.getAccountByName(player.getName()),
                service::isRegistrationPaused);
        execute("ALTER TABLE login_accounts RENAME TO login_accounts_away");
        try {
            for (Runnable lookup : lookups) {
                assertThat(catchThrowable(lookup::run)).isNotNull()
                        .satisfies(failure -> assertReportFormat("read", fullReport(failure)));
            }
        } finally {
            execute("ALTER TABLE login_accounts_away RENAME TO login_accounts");
        }
    }

    private void register() {
        assertThat(service.register(player, PASSWORD)).isTrue();
    }

    private CompletionResult complete(PlayerLinkPort.LinkEventHandler handler, String id) {
        var answer = handler.onCompleted(new PlayerLinkPort.LinkCompletion("completion-" + id, "link-" + id,
                LinkProof.WEB_REGISTRATION, player.getUniqueId(), player.getName(), true, "WebFixture"));
        new TestTime(server).advanceTicks(1);
        assertThat(answer).isCompleted();
        return answer.join();
    }

    /** Checks the report format in the console and in the reply to {@code command}. */
    private void assertCommandReportFormat(String statement, String command) throws Exception {
        String output = outputOf(statement, () -> server.dispatchCommand(player, command));
        assertReportFormat(statement.toLowerCase(java.util.Locale.ROOT), output);
    }

    private void assertThrownReportFormat(String statement, Runnable action) throws Exception {
        var thrown = new AtomicReference<Throwable>();
        outputOf(statement, () -> thrown.set(catchThrowable(action::run)));
        assertThat(thrown.get()).isNotNull();
        assertReportFormat(statement.toLowerCase(java.util.Locale.ROOT), fullReport(thrown.get()));
    }

    private void assertReportFormat(String operation, String output) {
        assertThat(outsideFormat).isNotEmpty();
        assertThat(output).doesNotContain(outsideFormat);
        assertThat(output).contains(" " + operation + " ", "ULTI-3008 > SQLException SQLState=", " > SQLiteException SQLState=", "code=");
    }

    /** The log records and the replies to the player while {@code statement} fails. */
    private String outputOf(String statement, Runnable action) throws Exception {
        while (player.nextComponentMessage() != null) {
            continue;
        }
        var output = new StringBuffer();
        Handler capture = new Handler() {
            @Override
            public void publish(LogRecord entry) {
                output.append(entry.getMessage()).append('\n');
                if (entry.getThrown() != null) {
                    output.append(fullReport(entry.getThrown()));
                }
            }

            @Override
            public void flush() {
                // Nothing is buffered.
            }

            @Override
            public void close() {
                // Nothing to release.
            }
        };
        failStatement(statement);
        Logger.getLogger("").addHandler(capture);
        try {
            action.run();
        } finally {
            Logger.getLogger("").removeHandler(capture);
            execute("DROP TRIGGER failing_statement");
        }
        for (Component reply; (reply = player.nextComponentMessage()) != null;) {
            output.append(PlainTextComponentSerializer.plainText().serialize(reply)).append('\n');
        }
        return output.toString();
    }

    private static String fullReport(Throwable failure) {
        var text = new StringWriter();
        var seen = Collections.newSetFromMap(new IdentityHashMap<Throwable, Boolean>());
        var open = new ArrayList<Throwable>(List.of(failure));
        while (!open.isEmpty()) {
            Throwable next = open.removeLast();
            if (next == null || !seen.add(next)) {
                continue;
            }
            next.printStackTrace(new PrintWriter(text, true));
            open.add(next.getCause());
            open.addAll(List.of(next.getSuppressed()));
            if (next instanceof SQLException sql) {
                open.add(sql.getNextException());
            }
        }
        return text.toString();
    }

    /** Collects what is not part of the fixed report format. */
    private void collectOutsideFormat(AccountData row) throws IllegalAccessException {
        for (Field field : AccountData.class.getDeclaredFields()) {
            field.setAccessible(true);
            String value = String.valueOf(field.get(row));
            if (!"playerName".equals(field.getName()) && value.length() > 6 && !"unknown".equals(value)) {
                outsideFormat.add(value);
            }
        }
        if (row.getId() != null) {
            outsideFormat.add(row.getId());
        }
    }

    private void useOperator(DataOperator<AccountData> used) throws Exception {
        for (Object owner : List.of(service, emailService)) {
            Field field = owner.getClass().getDeclaredField("dataOperator");
            field.setAccessible(true);
            field.set(owner, used);
        }
    }

    private Object clearCooldown() throws Exception {
        Field field = EmailVerificationService.class.getDeclaredField("lastSendTime");
        field.setAccessible(true);
        return ((java.util.Map<?, ?>) field.get(emailService)).remove(player.getUniqueId());
    }

    private void failStatement(String statement) throws Exception {
        String row = "DELETE".equals(statement) ? "OLD" : "NEW";
        var text = new StringBuilder("'refused'");
        try (Connection connection = connect();
             var columns = connection.createStatement().executeQuery("PRAGMA table_info(login_accounts)")) {
            while (columns.next()) {
                text.append(" || ' ' || coalesce(").append(row).append('.').append(columns.getString("name")).append(", '')");
            }
        }
        execute("CREATE TRIGGER failing_statement BEFORE " + statement + " ON login_accounts BEGIN SELECT RAISE(ABORT, "
                + text + "); END");
    }

    private void execute(String sql) throws Exception {
        try (Connection connection = connect(); var statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private Connection connect() throws Exception {
        Path data = server.getPluginManager().getPlugin("UltiTools").getDataFolder().toPath();
        try (var files = Files.walk(data)) {
            Path database = files.filter(file -> file.getFileName().toString().endsWith(".db"))
                    .filter(file -> file.toString().contains("UltiLogin")).findFirst().orElseThrow();
            return DriverManager.getConnection("jdbc:sqlite:" + database);
        }
    }
}
