package com.ultikits.plugins.login.config;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.ConfigEntry;
import com.ultikits.ultitools.annotations.config.NotEmpty;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.IOException;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(UltiLogin.class)
class ConfigTextDispatchTest {
    @Autowired private UltiLogin module;
    @Autowired private LoginService service;
    @Autowired private Messages messages;
    private Path configFile;
    private byte[] original;

    @BeforeEach
    void rememberConfig() throws IOException {
        configFile = Path.of(module.getResourceFolderPath(), LoginConfig.CONFIG_FILE);
        original = Files.readAllBytes(configFile);
    }

    @AfterEach
    void restoreConfig() throws IOException {
        if (!Arrays.equals(Files.readAllBytes(configFile), original)) {
            Files.write(configFile, original);
            module.reloadSelf();
        }
    }

    @Test
    void reloadedLegacyDefaultFollowsEachClientAndCustomValueIsPreserved(ServerMock server) throws IOException {
        String stockPrompt = "&ePlease use /register <password> <confirm> to register";
        String customSuccess = "&dCustom <red> greeting";
        var file = configFile.toFile();
        var yaml = YamlConfiguration.loadConfiguration(file);
        yaml.set("messages.register-prompt", stockPrompt);
        yaml.set("messages.register-success", customSuccess);
        yaml.save(file);
        module.reloadSelf();

        PlayerMock english = server.addPlayer("EnglishClient");
        PlayerMock chinese = server.addPlayer("ChineseClient");
        english.setLocale(Locale.US);
        chinese.setLocale(Locale.SIMPLIFIED_CHINESE);
        assertPrompt(server, english, "Please use /register <password> <confirm> to register");
        assertPrompt(server, chinese, "请使用 /register <密码> <确认密码> 注册账号");

        server.dispatchCommand(chinese, "register SyntheticPass7 SyntheticPass7");
        assertThat(service.isLoggedIn(chinese.getUniqueId())).isTrue();
        assertThat(chinese.nextComponentMessage()).isEqualTo(Component.text("Custom <red> greeting", NamedTextColor.LIGHT_PURPLE));
        var disk = YamlConfiguration.loadConfiguration(file);
        assertThat(disk.getString("messages.register-prompt")).isEqualTo(stockPrompt);
        assertThat(disk.getString("messages.register-success")).isEqualTo(customSuccess);
    }

    @Test
    void allHistoricalDefaultsFollowTheirRecipientWithoutReplacingOnDiskValues(ServerMock server) throws IOException {
        List<LegacySetting> settings = legacySettings();
        assertThat(settings.stream().map(LegacySetting::option)).containsExactlyInAnyOrder(ConfigTextDefaults.values());
        var file = configFile.toFile();
        var english = server.addPlayer("EnglishDefaults");
        var chinese = server.addPlayer("ChineseDefaults");
        english.setLocale(Locale.US);
        chinese.setLocale(Locale.SIMPLIFIED_CHINESE);
        for (Locale stored : List.of(Locale.US, Locale.SIMPLIFIED_CHINESE)) {
            var yaml = YamlConfiguration.loadConfiguration(file);
            for (LegacySetting setting : settings) {
                yaml.set(setting.path(), setting.value(stored));
            }
            yaml.save(file);
            module.reloadSelf();
            var disk = YamlConfiguration.loadConfiguration(file);
            for (LegacySetting setting : settings) {
                Arg[] args = setting.arguments();
                assertThat(disk.getString(setting.path())).as(setting.path()).isEqualTo(setting.value(stored));
                assertThat(service.text(english, setting.option(), args)).as("English %s", setting.path())
                        .isEqualTo(messages.render(messages.key(setting.message()), english, args));
                assertThat(service.text(chinese, setting.option(), args)).as("Chinese %s", setting.path())
                        .isEqualTo(messages.render(messages.key(setting.message()), chinese, args));
            }
        }
    }

    @Test
    void eachTextSettingKeepsItsBoundStringContractAndOriginalDefault() throws IOException, IllegalAccessException {
        var fresh = new LoginConfig();
        var settings = legacySettings();
        Set<String> required = new TreeSet<>(Set.of("security.lockout-type", "spawn-location.world", "allowed-commands"));
        for (LegacySetting setting : settings) {
            Field field = Arrays.stream(LoginConfig.class.getDeclaredFields())
                    .filter(candidate -> candidate.isAnnotationPresent(ConfigEntry.class)
                            && candidate.getAnnotation(ConfigEntry.class).path().equals(setting.path()))
                    .findFirst().orElseThrow();
            field.setAccessible(true);
            assertThat(field.get(fresh)).as(setting.path()).isEqualTo(setting.chinese());
            required.add(setting.path());
        }
        assertThat(Arrays.stream(LoginConfig.class.getDeclaredFields()).filter(field -> field.isAnnotationPresent(NotEmpty.class))
                .map(field -> field.getAnnotation(ConfigEntry.class).path())).containsExactlyInAnyOrderElementsOf(required);
    }

    @Test
    void customizedFormattingAndPlaceholdersAreRenderedAsLegacyText(ServerMock server) throws IOException {
        String path = "messages.admin.password-reset";
        String custom = "&b{PLAYER} =&d <red>{PASSWORD}";
        var file = configFile.toFile();
        var yaml = YamlConfiguration.loadConfiguration(file);
        yaml.set(path, custom);
        yaml.save(file);
        module.reloadSelf();
        var operator = server.addPlayer("Operator");
        Component rendered = service.text(operator, ConfigTextDefaults.ADMIN_PASSWORD_RESET,
                Arg.string("player", "Example"), Arg.string("password", "<green>{PLAYER}"));
        assertThat(PlainTextComponentSerializer.plainText().serialize(rendered)).isEqualTo("Example = <red><green>{PLAYER}");
        assertThat(LegacyComponentSerializer.legacyAmpersand().serialize(rendered)).isEqualTo("&bExample =&d <red><green>{PLAYER}");
        assertThat(YamlConfiguration.loadConfiguration(file).getString(path)).isEqualTo(custom);
    }

    private void assertPrompt(ServerMock server, PlayerMock player, String expected) {
        while (player.nextComponentMessage() != null) {
            continue;
        }
        var event = new PlayerCommandPreprocessEvent(player, "/say text control");
        assertThat(messages.isDefined(messages.key("login.auth.register_prompt"), player.locale())).isTrue();
        server.getPluginManager().callEvent(event);
        assertThat(event.isCancelled()).isTrue();
        assertThat(PlainTextComponentSerializer.plainText().serialize(player.nextComponentMessage())).isEqualTo(expected);
        server.getPluginManager().callEvent(new PlayerCommandPreprocessEvent(player, "/say text control"));
        new MessageAssertions(messages).assertMessage(player, messages.key("login.auth.register_prompt"));
    }

    private static List<LegacySetting> legacySettings() throws IOException {
        var resource = Objects.requireNonNull(ConfigTextDispatchTest.class.getResourceAsStream("/i18n/config-text-2.1.0.tsv"));
        try (var reader = new BufferedReader(new InputStreamReader(resource, StandardCharsets.UTF_8))) {
            return reader.lines().filter(line -> !line.startsWith("#")).map(line -> line.split("\t", -1))
                    .map(parts -> new LegacySetting(ConfigTextDefaults.valueOf(parts[0]), parts[1], parts[2], parts[3], parts[4]))
                    .toList();
        }
    }

    private record LegacySetting(ConfigTextDefaults option, String message, String path, String chinese, String english) {
        String value(Locale locale) {
            return locale.equals(Locale.US) ? english : chinese;
        }

        Arg[] arguments() {
            return java.util.regex.Pattern.compile("\\{([A-Z]+)}").matcher(english).results().map(match -> {
                String name = match.group(1).toLowerCase(Locale.ROOT);
                return name.equals("player") || name.equals("password") ? Arg.string(name, "Example<red>") : Arg.number(name, 12);
            }).toArray(Arg[]::new);
        }
    }
}
