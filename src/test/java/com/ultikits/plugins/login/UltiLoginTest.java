package com.ultikits.plugins.login;

import com.ultikits.plugins.login.logging.PasswordLogFilterInstaller;
import com.ultikits.ultitools.UltiTools;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.interfaces.impl.logger.PluginLogger;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@UltiToolsTest(UltiLogin.class)
@DisplayName("UltiLogin Main Class Tests")
class UltiLoginTest {
    @Autowired private Messages messages;

    private UltiLogin hookFixture() {
        UltiLogin fixture = mock(UltiLogin.class);
        try {
            var field = UltiLogin.class.getDeclaredField("messages");
            field.setAccessible(true);
            field.set(fixture, messages);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
        return fixture;
    }

    @AfterEach
    void tearDown() throws Exception {
        UltiLoginTestHelper.tearDown();
        // registerSelf() installs the password log filter in this JVM's Log4j context.
        PasswordLogFilterInstaller.uninstall();
    }

    @Test
    @DisplayName("registerSelf should return true")
    void registerSelf() throws Exception {
        UltiLogin plugin = hookFixture();
        PluginLogger logger = mock(PluginLogger.class);
        when(plugin.getLogger()).thenReturn(logger);
        when(plugin.registerSelf()).thenCallRealMethod();

        boolean result = plugin.registerSelf();

        assertThat(result).isTrue();
        verify(logger).info(PlainTextComponentSerializer.plainText()
                .serialize(messages.render(messages.key("login.auth.login_enabled"), Audience.empty())));
    }

    /**
     * UltiKits/UltiLogin#29: UltiTools 6.3.0 makes {@code unregisterSelf()} and
     * {@code reloadSelf()} {@code final} template methods. This module's two overrides only
     * logged a line (the reload one after calling the framework's own reload, UltiLogin#13), so
     * both were deleted rather than renamed to a hook: unload and reload are performed entirely by
     * the framework's final methods, and the reload one is what re-reads {@code login.yml} into
     * {@code LoginConfig}. Neither template method may be declared here.
     * <p>
     * Rewritten for UltiKits/UltiLogin#23: an {@code onReload()} hook now exists, and its only work
     * is the removed-key warning (see {@link RemovedKeyCheckWiring}) -- so that an operator who edits
     * the dead {@code messages.wrong-password} and runs {@code /ul reload UltiLogin} is told it has
     * no effect.
     * <p>
     * Rewritten again for the password log filter: the module now has unload work of its
     * own, removing the Log4j filter it installed on enable, so it declares the {@code onUnregister()}
     * hook -- the hook, never the final template method. {@code PasswordLogFilterWiring} guards what
     * the hook does.
     */
    @Nested
    @DisplayName("Lifecycle template methods (UltiKits/UltiLogin#29)")
    class LifecycleTemplateMethods {

        @Test
        @DisplayName("declares neither framework template method, unregisterSelf() nor reloadSelf()")
        void declaresNoTemplateMethodOverride() {
            assertThat(declaredMethodNames())
                    .doesNotContain("unregisterSelf", "reloadSelf");
        }

        @Test
        @DisplayName("declares the onUnregister() hook, which removes the password log filter")
        void declaresTheUnloadHook() {
            assertThat(declaredMethodNames())
                    .contains("onUnregister");
        }

        private List<String> declaredMethodNames() {
            List<String> names = new ArrayList<>();
            for (Method method : UltiLogin.class.getDeclaredMethods()) {
                names.add(method.getName());
            }
            return names;
        }
    }

    /**
     * UltiKits/UltiLogin#23. {@code RemovedConfigKeysTest} guards the check's predicate; these
     * tests guard its WIRING, which is a separate claim: with the call sites deleted the predicate
     * tests stay green, and a server with a leftover key prints nothing, exactly like a server
     * without one. Both entry points are covered -- module enable and {@code /ul reload
     * UltiLogin} -- because a guard on one would leave the other free to lose its call silently.
     * <p>
     * The operator's file is reached through {@code operatorConfigFile()}, a package-private seam:
     * the framework's {@code getConfigFile} is {@code protected final}, so this package can neither
     * call nor stub it, and a mocked plugin returns {@code null} from it.
     */
    @Nested
    @DisplayName("the removed-key check is actually called (UltiKits/UltiLogin#23)")
    class RemovedKeyCheckWiring {

        private static final String FILE_WITH_THE_REMOVED_KEY =
                "messages:\n  login-success: 'ok'\n  wrong-password: 'x'\n";

        private static final String FILE_WITHOUT_THE_REMOVED_KEY =
                "messages:\n  login-success: 'ok'\n";

        private PluginLogger logger;

        private UltiLogin pluginReading(File dir, String body) throws IOException {
            File file = new File(dir, "login.yml");
            Files.write(file.toPath(), body.getBytes(StandardCharsets.UTF_8));

            UltiLogin plugin = hookFixture();
            logger = mock(PluginLogger.class);
            when(plugin.getLogger()).thenReturn(logger);
            when(plugin.operatorConfigFile()).thenReturn(file);
            return plugin;
        }

        private List<String> warnings() {
            ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
            verify(logger, atLeast(0)).warn(captor.capture());
            return captor.getAllValues();
        }

        @Test
        @DisplayName("POSITIVE CONTROL: enabling the module warns about the leftover key")
        void registerSelfWarns(@TempDir File dir) throws IOException {
            UltiLogin plugin = pluginReading(dir, FILE_WITH_THE_REMOVED_KEY);
            when(plugin.registerSelf()).thenCallRealMethod();

            assertThat(plugin.registerSelf()).isTrue();

            assertThat(warnings()).hasSize(1);
            assertThat(warnings().get(0)).contains("messages.wrong-password");
        }

        @Test
        @DisplayName("POSITIVE CONTROL: /ul reload UltiLogin warns about the leftover key")
        void onReloadWarns(@TempDir File dir) throws IOException {
            UltiLogin plugin = pluginReading(dir, FILE_WITH_THE_REMOVED_KEY);
            doCallRealMethod().when(plugin).onReload();

            plugin.onReload();

            assertThat(warnings()).hasSize(1);
            assertThat(warnings().get(0)).contains("messages.wrong-password");
        }

        @Test
        @DisplayName("the check reads the same file LoginConfig declares, from one source")
        void readsTheFileLoginConfigDeclares() {
            // Every other test here stubs operatorConfigFile(), so if the path the check
            // resolves ever drifted from the file LoginConfig binds, the production check would
            // read a file that does not exist, return silently, and look exactly like a server
            // with no leftover key. The path the check uses must equal both places LoginConfig
            // names its file: the @ConfigEntity value and the constructor argument.
            UltiLogin plugin = hookFixture();
            when(plugin.operatorConfigPath()).thenCallRealMethod();

            String declared = com.ultikits.plugins.login.config.LoginConfig.class
                    .getAnnotation(com.ultikits.ultitools.annotations.ConfigEntity.class).value();

            assertThat(declared).isEqualTo("config/login.yml");
            assertThat(new com.ultikits.plugins.login.config.LoginConfig().getConfigFilePath())
                    .isEqualTo(declared);
            assertThat(plugin.operatorConfigPath()).isEqualTo(declared);
        }

        @Test
        @DisplayName("a failure inside the check never costs the module its enable or its reload")
        void aFailingCheckNeverFailsEnableOrReload() {
            // The check is advisory and sits on the enable path of the module whose absence means
            // nobody is asked to log in, so an exception escaping it would fail open for the
            // whole server. Simulated with the file lookup itself failing.
            UltiLogin plugin = hookFixture();
            logger = mock(PluginLogger.class);
            when(plugin.getLogger()).thenReturn(logger);
            when(plugin.operatorConfigFile())
                    .thenThrow(new java.io.UncheckedIOException(new IOException("disk unavailable")));
            when(plugin.registerSelf()).thenCallRealMethod();
            doCallRealMethod().when(plugin).onReload();

            assertThat(plugin.registerSelf()).isTrue();
            assertThatCode(plugin::onReload).doesNotThrowAnyException();

            ArgumentCaptor<String> messages = ArgumentCaptor.forClass(String.class);
            verify(logger, times(2)).warn(any(Throwable.class), messages.capture());
            assertThat(messages.getAllValues())
                    .allSatisfy(m -> assertThat(m).contains("removed").contains("login.yml"));
        }

        @Test
        @DisplayName("neither entry point warns when the file holds no removed key")
        void neitherWarnsOnACleanFile(@TempDir File dir) throws IOException {
            // Paired with the two controls above: same entry points, same file, the one key
            // taken out and nothing else changed.
            UltiLogin onEnable = pluginReading(dir, FILE_WITHOUT_THE_REMOVED_KEY);
            when(onEnable.registerSelf()).thenCallRealMethod();
            assertThat(onEnable.registerSelf()).isTrue();
            assertThat(warnings()).isEmpty();

            UltiLogin onReload = pluginReading(dir, FILE_WITHOUT_THE_REMOVED_KEY);
            doCallRealMethod().when(onReload).onReload();
            onReload.onReload();
            assertThat(warnings()).isEmpty();
        }
    }
    /**
     * UltiKits/UltiLogin#37 (maintainer decision: refuse and name the value): a
     * {@code security.lockout-type} the module cannot use is named in a warning at enable and at
     * reload, with the value as written and the default it falls back to.
     */
    @Nested
    @DisplayName("an unusable security.lockout-type is named at enable and reload (UltiKits/UltiLogin#37)")
    class UnusableLockoutTypeWarning {

        private PluginLogger logger;

        private UltiLogin pluginWithLockoutType(String lockoutType) {
            UltiLogin plugin = hookFixture();
            logger = mock(PluginLogger.class);
            when(plugin.getLogger()).thenReturn(logger);
            com.ultikits.plugins.login.config.LoginConfig config =
                    mock(com.ultikits.plugins.login.config.LoginConfig.class);
            when(config.getLockoutType()).thenReturn(lockoutType);
            when(plugin.getConfig(com.ultikits.plugins.login.config.LoginConfig.class)).thenReturn(config);
            return plugin;
        }

        private List<String> warnings() {
            ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
            verify(logger, atLeast(0)).warn(captor.capture());
            return captor.getAllValues();
        }

        @Test
        @DisplayName("enabling the module names the value and the default")
        void registerSelfWarns() {
            UltiLogin plugin = pluginWithLockoutType("NONE");
            when(plugin.registerSelf()).thenCallRealMethod();

            plugin.registerSelf();

            assertThat(warnings()).anySatisfy(w -> assertThat(w)
                    .contains("security.lockout-type").contains("'NONE'").contains("IP"));
        }

        @Test
        @DisplayName("/ul reload UltiLogin names the value and the default")
        void onReloadWarns() {
            UltiLogin plugin = pluginWithLockoutType("IPs");
            doCallRealMethod().when(plugin).onReload();

            plugin.onReload();

            assertThat(warnings()).anySatisfy(w -> assertThat(w)
                    .contains("security.lockout-type").contains("'IPs'").contains("IP"));
        }

        @Test
        @DisplayName("POSITIVE CONTROL: a recognised value, in any case, is not warned about")
        void recognisedValueIsQuiet() {
            UltiLogin plugin = pluginWithLockoutType("both");
            when(plugin.registerSelf()).thenCallRealMethod();

            plugin.registerSelf();

            assertThat(warnings()).noneSatisfy(w -> assertThat(w).contains("security.lockout-type"));
        }

        @Test
        @DisplayName("a value that contains a placeholder token is named as written (the one-pass fill)")
        void valueWithAPlaceholderTokenIsNamedAsWritten() {
            UltiLogin plugin = pluginWithLockoutType("x{DEFAULT}");
            when(plugin.registerSelf()).thenCallRealMethod();

            plugin.registerSelf();

            assertThat(warnings()).anySatisfy(w -> assertThat(w).contains("'x{DEFAULT}'"));
        }
    }

    /** {@code password.min-length} above {@code password.max-length} leaves no password anyone could register with. */
    @Nested
    @DisplayName("password.min-length above password.max-length is named at enable and reload (UltiKits/UltiLogin#135)")
    class PasswordLengthWarning {

        private PluginLogger logger;

        private UltiLogin pluginWithLengths(int min, int max) {
            UltiLogin plugin = hookFixture();
            logger = mock(PluginLogger.class);
            when(plugin.getLogger()).thenReturn(logger);
            var config = new com.ultikits.plugins.login.config.LoginConfig();
            config.setMinPasswordLength(min);
            config.setMaxPasswordLength(max);
            when(plugin.getConfig(com.ultikits.plugins.login.config.LoginConfig.class)).thenReturn(config);
            when(plugin.registerSelf()).thenCallRealMethod();
            doCallRealMethod().when(plugin).onReload();
            return plugin;
        }

        private void assertWarnedOnce() {
            verify(logger, times(1)).warn(argThat((String line) -> line.contains("config/login.yml")
                    && line.contains("'password.min-length' is 20") && line.contains("'password.max-length' (10)")));
        }

        @Test
        @DisplayName("enabling the module names both keys and values, and the module still enables")
        void enable() {
            UltiLogin plugin = pluginWithLengths(20, 10);

            assertThat(plugin.registerSelf()).isTrue();

            assertWarnedOnce();
        }

        @Test
        @DisplayName("/ul reload UltiLogin names both keys and values")
        void reload() {
            pluginWithLengths(20, 10).onReload();

            assertWarnedOnce();
        }

        @Test
        @DisplayName("POSITIVE CONTROL: equal lengths allow passwords of that length and are not warned about")
        void equalLengths() {
            UltiLogin plugin = pluginWithLengths(10, 10);

            plugin.registerSelf();
            plugin.onReload();

            verify(logger, never()).warn(anyString());
        }
    }

    /**
     * The console line a failed removed-key check prints follows the language setting
     * (UltiKits/UltiLogin#20). Here, not in the language test, because the file seam is
     * package-private.
     */
    @Nested
    @DisplayName("the check-failed console line follows the language setting (UltiKits/UltiLogin#20)")
    class CheckFailedLanguage {

        @Test
        @DisplayName("reported in Chinese under language: zh")
        void chinese() throws Exception {
            var core = UltiTools.getInstance();
            var config = core.getDataFolder().toPath().resolve("config.yml");
            byte[] prior = Files.readAllBytes(config);
            try {
                var changed = YamlConfiguration.loadConfiguration(config.toFile());
                changed.set("language", "zh");
                changed.set("fallback-language", "zh");
                changed.save(config.toFile());
                core.reloadPluginsAndReport();

                UltiLogin plugin = hookFixture();
                PluginLogger logger = mock(PluginLogger.class);
                when(plugin.getLogger()).thenReturn(logger);
                when(plugin.operatorConfigFile())
                        .thenThrow(new java.io.UncheckedIOException(new IOException("disk unavailable")));
                when(plugin.registerSelf()).thenCallRealMethod();
                assertThat(plugin.registerSelf()).isTrue();

                String expected = PlainTextComponentSerializer.plainText().serialize(messages.render(
                        messages.key("login.log.removed_key_check_failed"), Audience.empty(),
                        Arg.string("file", com.ultikits.plugins.login.config.LoginConfig.CONFIG_FILE)));
                assertThat(expected).contains("无法检查", "config/login.yml");
                verify(logger).warn(any(Throwable.class), eq(expected));
            } finally {
                Files.write(config, prior);
                core.reloadPluginsAndReport();
            }
        }
    }

    /**
     * Enabling the module registers its argument-taking commands with UltiTools-API 6.3.1's
     * sensitive-command registry (D-01), so their arguments are redacted in what the framework sends
     * to UltiCloud. The registry is reached through the package-private seam
     * {@code sensitiveCommandRegistry()}; a mocked plugin returns {@code null} from it, which is why
     * every other test here enables without static mocking.
     */
    @Nested
    @DisplayName("the argument-taking commands are registered with the framework's sensitive-command registry")
    class SensitiveCommandRegistration {

        @Test
        @DisplayName("enable registers exactly the derived names in the framework's registry")
        void enableRegistersTheDerivedNames() {
            var registry = UltiTools.getInstance().getSensitiveCommandRegistry();
            assertThat(registry.registeredNames())
                    .containsAll(com.ultikits.plugins.login.logging.CloudSensitiveCommands.names());
            assertThat(registry.redactText("Steve issued server command: /login hunter2"))
                    .isEqualTo("Steve issued server command: /login ***");
        }

        @Test
        @DisplayName("POSITIVE CONTROL: without the enable call the registry stays empty")
        void registryStartsEmpty() {
            assertThat(new com.ultikits.ultitools.websocket.SensitiveCommandRegistry().registeredNames()).isEmpty();
        }
    }

    /**
     * enabling the module installs the password log filter on Log4j's root logger and
     * unloading it removes the filter, so an unload leaves none behind and a re-enable never stacks
     * two. A failed install warns and never costs the module its enable.
     */
    @Nested
    @DisplayName("the password log filter is installed on enable and removed on unload")
    class PasswordLogFilterWiring {

        private PluginLogger logger;

        private UltiLogin plugin() {
            UltiLogin plugin = hookFixture();
            logger = mock(PluginLogger.class);
            when(plugin.getLogger()).thenReturn(logger);
            when(plugin.registerSelf()).thenCallRealMethod();
            doCallRealMethod().when(plugin).onUnregister();
            return plugin;
        }

        @Test
        @DisplayName("enable installs exactly one filter, and unload removes it")
        void enableInstallsUnloadRemoves() {
            UltiLogin plugin = plugin();

            assertThat(plugin.registerSelf()).isTrue();
            assertThat(PasswordLogFilterInstaller.isInstalled()).isTrue();
            assertThat(com.ultikits.plugins.login.logging.Log4jTestSupport.passwordFiltersOnRoot()).isEqualTo(1);

            plugin.onUnregister();

            assertThat(PasswordLogFilterInstaller.isInstalled()).isFalse();
            assertThat(com.ultikits.plugins.login.logging.Log4jTestSupport.passwordFiltersOnRoot()).isZero();
            verify(logger, never()).warn(anyString());
        }

        @Test
        @DisplayName("unload puts the values read back, so the framework reports no unsaved change")
        void unloadRestoresReplacedConfigValues() {
            UltiLogin plugin = plugin();
            var config = mock(com.ultikits.plugins.login.config.DefaultingConfigEntity.class);
            when(plugin.getConfigs(com.ultikits.plugins.login.config.DefaultingConfigEntity.class))
                    .thenReturn(List.of(config));

            plugin.onUnregister();

            verify(config).restoreValuesAsRead();
        }

        @Test
        @DisplayName("enable, unload, enable leaves exactly one filter; two enables in a row never stack")
        void reEnableNeverStacks() {
            UltiLogin plugin = plugin();

            plugin.registerSelf();
            plugin.onUnregister();
            plugin.registerSelf();
            plugin.registerSelf();

            assertThat(com.ultikits.plugins.login.logging.Log4jTestSupport.passwordFiltersOnRoot()).isEqualTo(1);
        }

        @Test
        @DisplayName("a failed install warns with the reason, and the module still enables")
        void failedInstallWarns() {
            UltiLogin plugin = plugin();
            try (org.mockito.MockedStatic<PasswordLogFilterInstaller> installer =
                         mockStatic(PasswordLogFilterInstaller.class)) {
                installer.when(() -> PasswordLogFilterInstaller.install(any())).thenReturn("Log4j Core is missing");

                assertThat(plugin.registerSelf()).isTrue();
            }

            ArgumentCaptor<String> warning = ArgumentCaptor.forClass(String.class);
            verify(logger).warn(warning.capture());
            assertThat(warning.getValue())
                    .contains("Log4j Core is missing")
                    .contains("plain text")
                    .doesNotContain("{REASON}");
        }

        @Test
        @DisplayName("a failed removal warns with the reason")
        void failedRemovalWarns() {
            UltiLogin plugin = plugin();
            try (org.mockito.MockedStatic<PasswordLogFilterInstaller> installer =
                         mockStatic(PasswordLogFilterInstaller.class)) {
                installer.when(PasswordLogFilterInstaller::uninstall).thenReturn("root logger is gone");

                plugin.onUnregister();
            }

            ArgumentCaptor<String> warning = ArgumentCaptor.forClass(String.class);
            verify(logger).warn(warning.capture());
            assertThat(warning.getValue()).contains("root logger is gone").doesNotContain("{REASON}");
        }
    }
}
