package com.ultikits.plugins.login.config;

import com.google.gson.JsonObject;
import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.ultitools.UltiTools;
import com.ultikits.ultitools.abstracts.AbstractConfigEntity;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.ConfigEntity;
import com.ultikits.ultitools.annotations.ConfigEntry;
import com.ultikits.ultitools.annotations.config.NotEmpty;
import com.ultikits.ultitools.annotations.config.Range;
import com.ultikits.ultitools.exceptions.ConfigurationException;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.text.Messages;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** UltiKits/UltiLogin#133, on the framework's real binder, reload and panel edit. */
@DisplayName("A wrong configuration value is replaced by the default at start-up and refused at reload")
@UltiToolsTest(UltiLogin.class)
class InvalidConfigValuesTest {
    private static final String CONSTRAINTS = NotEmpty.class.getPackageName();
    @Autowired private UltiLogin module;
    @Autowired private Messages messages;
    private ConfigDiskFixture files;

    @BeforeEach
    void setUp() throws IOException {
        files = new ConfigDiskFixture(module);
        files.useLanguage("en");
    }

    @AfterEach
    void tearDown() throws IOException {
        files.close();
    }

    /** Every configuration class in the compiled module, so that a class added later is held to the same rule. */
    static Stream<Class<?>> configClasses() throws Exception {
        Path root = Path.of(LoginConfig.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        List<Class<?>> found = new ArrayList<>();
        try (Stream<Path> classes = Files.walk(root)) {
            for (Path file : classes.filter(path -> path.toString().endsWith(".class")).toList()) {
                String name = root.relativize(file).toString().replace(java.io.File.separatorChar, '.');
                Class<?> type = Class.forName(name.substring(0, name.length() - ".class".length()), false,
                        InvalidConfigValuesTest.class.getClassLoader());
                if (type.isAnnotationPresent(ConfigEntity.class)) {
                    found.add(type);
                }
            }
        }
        assertThat(found).contains(LoginConfig.class, EmailConfig.class);
        return found.stream();
    }

    /** Every setting that carries a constraint, so that one added later is checked without a new test. */
    static Stream<Arguments> checkedSettings() throws Exception {
        List<Arguments> found = new ArrayList<>();
        configClasses().forEach(type -> Arrays.stream(type.getDeclaredFields())
                .filter(field -> field.isAnnotationPresent(ConfigEntry.class))
                .filter(field -> Arrays.stream(field.getAnnotations()).anyMatch(InvalidConfigValuesTest::isConstraint))
                .forEach(field -> found.add(Arguments.of(type.getSimpleName(), key(field), type, field))));
        assertThat(found).hasSizeGreaterThan(35);
        return found.stream();
    }

    private static boolean isConstraint(Annotation annotation) {
        return annotation.annotationType().getPackageName().equals(CONSTRAINTS);
    }

    @ParameterizedTest
    @MethodSource("configClasses")
    void everyConfigurationClassFallsBackAndItsOwnDefaultsAreAccepted(Class<?> type) throws Exception {
        assertThat(DefaultingConfigEntity.class).isAssignableFrom(type);
        DefaultingConfigEntity config = fresh(type);
        Files.delete(files.file(config.getConfigFilePath()));
        assertThat(warningsOf(files.load(config))).isEmpty();
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("checkedSettings")
    void everyCheckedSettingFallsBackToItsDefaultAndTheFileStays(String owner, String key, Class<?> type, Field field)
            throws Exception {
        field.setAccessible(true);
        Path file = files.file(fresh(type).getConfigFilePath());
        write(file, key, wrongValue(field));
        byte[] before = Files.readAllBytes(file);

        DefaultingConfigEntity config = files.load(fresh(type));

        assertThat(field.get(config)).isEqualTo(field.get(fresh(type)));
        assertThat(Files.readAllBytes(file)).isEqualTo(before);
        if (!Collection.class.isAssignableFrom(field.getType())) {
            // The framework itself replaces an empty list and logs its own warning for it.
            assertThat(warningsOf(config)).singleElement().asString()
                    .startsWith(config.getConfigFilePath() + ": '" + key + "' is ");
        }
        config.save();
        assertThat(Files.readAllBytes(file)).as("after save()").isEqualTo(before);
    }

    @Test
    void theWarningNamesTheKeyTheValueWrittenAndWhatIsUsedInstead() throws Exception {
        Path file = files.file(LoginConfig.CONFIG_FILE);
        write(file, "login-timeout", 5);
        write(file, "messages.login-success", " ");
        write(file, "spawn-location.world", "");

        assertThat(warningsOf(files.load(new LoginConfig()))).containsExactlyInAnyOrder(
                "config/login.yml: 'login-timeout' is 5, which this module cannot use. It runs with 60 instead."
                        + " The file was not changed: correct the value, then run /ul reload UltiLogin.",
                "config/login.yml: 'messages.login-success' is \" \", which this module cannot use. It runs with the"
                        + " built-in text instead. The file was not changed: correct the value, then run /ul reload UltiLogin.",
                "config/login.yml: 'spawn-location.world' is \"\", which this module cannot use. It runs with \"world\""
                        + " instead. The file was not changed: correct the value, then run /ul reload UltiLogin.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"sixty", "~", "[60]"})
    void aNumberWrittenAsSomethingElseUsesTheDefault(String text) throws Exception {
        Path file = files.file(LoginConfig.CONFIG_FILE);
        String changed = Files.readString(file).replaceFirst("(?m)^login-timeout: .*$", "login-timeout: " + text);
        Files.writeString(file, changed);
        assertThat(files.load(new LoginConfig()).getLoginTimeout()).isEqualTo(60);
        assertThat(Files.readString(file)).isEqualTo(changed);
    }

    @Test
    void aFileThatIsNotYamlRunsOnTheDefaultsAndIsLeftAlone() throws Exception {
        Path file = files.file(LoginConfig.CONFIG_FILE);
        byte[] broken = "login-timeout: [5\n  messages: {".getBytes(StandardCharsets.UTF_8);
        Files.write(file, broken);
        assertThat(files.load(new LoginConfig()).getLoginTimeout()).isEqualTo(60);
        assertThat(Files.readAllBytes(file)).isEqualTo(broken);
    }

    @Test
    void aReloadWithAWrongValueKeepsTheSettingsInUseAndSaysWhatTheNextStartWouldDo() throws Exception {
        Path file = files.file(LoginConfig.CONFIG_FILE);
        LoginConfig config = module.getConfig(LoginConfig.class);
        write(file, "login-timeout", 90);
        module.reloadSelf();
        write(file, "login-timeout", 5);
        write(file, "messages.login-success", "");
        write(file, "session-timeout", 45);

        assertThatThrownBy(module::reloadSelf).isInstanceOf(ConfigurationException.class)
                .hasMessage("config/login.yml has values this module cannot use (login-timeout: 5, messages.login-success: \"\")."
                        + " The settings of this file were not changed: the ones that were in use stay in use. Correct the file and reload again."
                        + " If the server restarts before that, the module uses the built-in default for each of these keys.");

        assertThat(config.getLoginTimeout()).isEqualTo(90);
        assertThat(config.getSessionTimeout()).isEqualTo(30);
        assertThat(config.getLoginSuccess()).isEqualTo(LoginConfig.SHIPPED_LOGIN_SUCCESS);
    }

    @Test
    void afterAStartOnDefaultsAReloadIsRefusedUntilTheFileIsCorrected() throws Exception {
        Path file = files.file(LoginConfig.CONFIG_FILE);
        write(file, "login-timeout", 5);
        LoginConfig config = files.load(new LoginConfig());

        assertThatThrownBy(config::reload).isInstanceOf(ConfigurationException.class).hasMessageContaining("login-timeout: 5");
        assertThat(config.getLoginTimeout()).isEqualTo(60);

        write(file, "login-timeout", 120);
        List<String> logged = warningsLoggedBy(config::reload);
        assertThat(config.getLoginTimeout()).isEqualTo(120);
        assertThat(logged).isEmpty();
        assertThat(warningsOf(config)).isEmpty();
    }

    @Test
    void aPanelEditThatCorrectsTheValueIsKeptByTheNextReload() throws Exception {
        Path file = files.file(LoginConfig.CONFIG_FILE);
        write(file, "login-timeout", 5);
        LoginConfig config = files.load(new LoginConfig());
        JsonObject wrong = new JsonObject();
        wrong.addProperty("login-timeout", 7);
        assertThatThrownBy(() -> config.updateProperties(wrong)).isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("configuration edit was not applied");
        assertThat(config.getLoginTimeout()).isEqualTo(60);

        JsonObject corrected = new JsonObject();
        corrected.addProperty("login-timeout", 60);
        config.updateProperties(corrected);
        assertThat(YamlConfiguration.loadConfiguration(file.toFile()).getInt("login-timeout")).isEqualTo(60);
        config.reload();
        assertThat(config.getLoginTimeout()).isEqualTo(60);
    }

    private static DefaultingConfigEntity fresh(Class<?> type) throws ReflectiveOperationException {
        return (DefaultingConfigEntity) type.getDeclaredConstructor().newInstance();
    }

    private static String key(Field field) {
        return field.getAnnotation(ConfigEntry.class).path();
    }

    private static Object wrongValue(Field field) {
        if (field.isAnnotationPresent(Range.class)) {
            return (int) field.getAnnotation(Range.class).max() + 1;
        }
        assertThat(field.isAnnotationPresent(NotEmpty.class)).as("%s: teach this test a wrong value", field).isTrue();
        return Collection.class.isAssignableFrom(field.getType()) ? List.of() : "";
    }

    private static void write(Path file, String key, Object value) throws IOException {
        var yaml = YamlConfiguration.loadConfiguration(file.toFile());
        yaml.options().width(10_000);
        yaml.set(key, value);
        yaml.save(file.toFile());
    }

    private List<String> warningsOf(DefaultingConfigEntity config) {
        List<String> warnings = new ArrayList<>();
        config.warnAboutReplacedValues(warnings::add, messages);
        return warnings;
    }

    @FunctionalInterface
    private interface Action {
        void run() throws IOException;
    }

    private static List<String> warningsLoggedBy(Action action) throws IOException {
        List<String> warnings = new ArrayList<>();
        Handler capture = new Handler() {
            @Override public void publish(LogRecord record) {
                if (record.getLevel().intValue() >= Level.WARNING.intValue()) {
                    warnings.add(record.getMessage());
                }
            }
            @Override public void flush() { }
            @Override public void close() { }
        };
        var loggers = List.of(UltiTools.getInstance().getLogger(),
                java.util.logging.Logger.getLogger(AbstractConfigEntity.class.getName()));
        loggers.forEach(logger -> logger.addHandler(capture));
        try {
            action.run();
        } finally {
            loggers.forEach(logger -> logger.removeHandler(capture));
        }
        return warnings;
    }
}
