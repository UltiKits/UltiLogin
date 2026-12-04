package com.ultikits.plugins.login.config;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.ultitools.UltiTools;
import com.ultikits.ultitools.abstracts.AbstractConfigEntity;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;

final class ConfigDiskFixture implements AutoCloseable {
    static final String EMAIL_CONFIG_FILE = "config/email.yml";

    private final UltiLogin module;
    private final UltiTools core = UltiTools.getInstance();
    private final Path frameworkConfig = core.getDataFolder().toPath().resolve("config.yml");
    private final Map<Path, byte[]> original;

    ConfigDiskFixture(UltiLogin module) throws IOException {
        this.module = module;
        Path login = file(LoginConfig.CONFIG_FILE);
        Path email = file(EMAIL_CONFIG_FILE);
        original = Map.of(frameworkConfig, Files.readAllBytes(frameworkConfig),
                login, Files.readAllBytes(login), email, Files.readAllBytes(email));
    }

    Path file(String relative) {
        return Path.of(module.getResourceFolderPath(), relative);
    }

    void useLanguage(String language) throws IOException {
        YamlConfiguration config = YamlConfiguration.loadConfiguration(frameworkConfig.toFile());
        if (!language.equals(config.getString("language")) || !language.equals(config.getString("fallback-language"))) {
            config.set("language", language);
            config.set("fallback-language", language);
            config.save(frameworkConfig.toFile());
            core.reloadPluginsAndReport();
        }
    }

    <T extends AbstractConfigEntity> T load(T config) throws IOException {
        config.init(module);
        return config;
    }

    @Override
    public void close() throws IOException {
        boolean restoreLanguage = !Arrays.equals(Files.readAllBytes(frameworkConfig), original.get(frameworkConfig));
        for (Map.Entry<Path, byte[]> entry : original.entrySet()) {
            Path file = entry.getKey();
            if (!Files.exists(file) || !Arrays.equals(Files.readAllBytes(file), entry.getValue())) {
                Files.write(file, entry.getValue());
            }
        }
        if (restoreLanguage) {
            core.reloadPluginsAndReport();
        } else {
            module.reloadSelf();
        }
    }
}
