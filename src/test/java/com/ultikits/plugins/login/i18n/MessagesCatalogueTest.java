package com.ultikits.plugins.login.i18n;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.text.Messages;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(UltiLogin.class)
class MessagesCatalogueTest {
    private static final Pattern KEY = Pattern.compile("login(?:\\.[a-z_]+)+");
    private static final Pattern PARAMETER = Pattern.compile("(?<!\\\\)<(address|count|current|default|email|error|file|"
            + "framework|key|length|max|min|operator|password|player|reason|server|time|total|url|value)>");
    private static final Pattern LEGACY_COLOUR = Pattern.compile("(?i)§|&[0-9a-fk-or](?![a-z])");

    @Autowired private Messages messages;

    @Test
    void bothCataloguesContainAllSourceKeysAndMatchingParameters() throws IOException {
        Map<String, String> english = entries("en");
        Map<String, String> chinese = entries("zh");
        assertThat(english).containsKey("login.auth.login_success");
        assertThat(chinese).hasSameSizeAs(english).containsOnlyKeys(english.keySet());
        assertThat(keysFromSource()).containsExactlyInAnyOrderElementsOf(english.keySet());
        english.forEach((key, en) -> {
            String zh = chinese.get(key);
            assertThat(en).as(key).isNotBlank();
            assertThat(zh).as(key).isNotBlank();
            assertThat(I18nSourceScanner.containsCjk(en)).as(key).isFalse();
            assertThat(LEGACY_COLOUR.matcher(en).find()).as(key).isFalse();
            assertThat(LEGACY_COLOUR.matcher(zh).find()).as(key).isFalse();
            assertThat(parameters(en)).as(key).isEqualTo(parameters(zh));
            assertThat(messages.isDefined(messages.key(key), Locale.ENGLISH)).as(key).isTrue();
            assertThat(messages.isDefined(messages.key(key), Locale.SIMPLIFIED_CHINESE)).as(key).isTrue();
        });
    }

    private static Set<String> keysFromSource() throws IOException {
        var sources = I18nSourceScanner.scanMainSources(I18nSourceScanner.moduleRoot());
        Set<String> keys = new TreeSet<>();
        for (var source : sources) {
            for (var literal : source.literals) {
                String value = literal.value;
                String key = value.startsWith("{") && value.endsWith("}")
                        ? value.substring(1, value.length() - 1) : value;
                if (KEY.matcher(key).matches()) {
                    keys.add(key);
                }
            }
        }
        assertThat(keys).contains("login.auth.login_success");
        return keys;
    }

    private static Map<String, String> entries(String language) throws IOException {
        var resource = Objects.requireNonNull(UltiLogin.class.getResourceAsStream("/messages/" + language + ".yml"));
        try (var reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
            var yaml = new YamlConfiguration();
            yaml.options().pathSeparator('/');
            yaml.load(reader);
            return yaml.getKeys(false).stream().collect(Collectors.toMap(Function.identity(), yaml::getString));
        } catch (org.bukkit.configuration.InvalidConfigurationException exception) {
            throw new IOException("Invalid " + language + " catalogue", exception);
        }
    }

    private static Map<String, Long> parameters(String template) {
        return PARAMETER.matcher(template).results().collect(Collectors.groupingBy(match -> match.group(1), Collectors.counting()));
    }
}
