package com.ultikits.plugins.login.i18n;

import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public final class CatalogueText {
    private CatalogueText() {
    }

    public static Map<String, String> entries(String language) {
        var resource = Objects.requireNonNull(CatalogueText.class.getResourceAsStream("/i18n/legacy-" + language + ".json"));
        try (var reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
            Map<String, String> values = new LinkedHashMap<>();
            JsonParser.parseReader(reader).getAsJsonObject().entrySet().forEach(
                    entry -> values.put(entry.getKey(), entry.getValue().getAsString()));
            return Map.copyOf(values);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    public static String text(String language, String key) {
        return Objects.requireNonNull(entries(language).get(key), () -> "No 6.x key " + key + " in " + language);
    }

}
