package com.ultikits.plugins.login;

import com.ultikits.plugins.login.LegacyAccountPaperIT.PaperProcess;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.Map;
import java.util.UUID;
import java.util.jar.JarOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Another module, in its own JAR and loaded before UltiLogin, reads registered addresses on real Paper through
 * {@link com.ultikits.plugins.login.api.PlayerEmails}, and falls back when UltiLogin is not installed.
 */
@EnabledIfEnvironmentVariable(named = "ULTITOOLS_ACCEPT_MOJANG_EULA", matches = "(?i)true")
class PlayerEmailsPaperIT {
    private static final String ADDRESS = "legacy-mailbox@example.test";
    private static final UUID PLAYER = UUID.fromString(LegacyAccountPaperIT.LEGACY_ROW.get("PlayerUuid"));

    @Test
    void anotherModuleReadsTheAddressAndNeitherModuleLogsIt(
            @TempDir(cleanup = CleanupMode.ON_SUCCESS) Path directory) throws Exception {
        LegacyAccountPaperIT.stage(directory, LegacyAccountPaperIT.loopbackPort());
        stageConsumer(directory);
        Path database = directory.resolve("plugins/UltiTools/sqliteDB/UltiLogin.db");
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + database);
             var update = connection.prepareStatement(
                     "UPDATE login_accounts SET email = ?, email_verified = 1 WHERE player_uuid = ?")) {
            update.setString(1, ADDRESS);
            update.setString(2, PLAYER.toString());
            assertThat(update.executeUpdate()).isEqualTo(1);
        }
        String log = consumerReport(directory);
        assertThat(log).contains("UltiLogin loaded!")
                .contains("MAIL_CONSUMER size=1 hash=" + Map.of(PLAYER, ADDRESS).hashCode())
                .doesNotContain(ADDRESS);
    }

    @Test
    void anotherModuleFallsBackWithoutUltiLogin(
            @TempDir(cleanup = CleanupMode.ON_SUCCESS) Path directory) throws Exception {
        LegacyAccountPaperIT.stage(directory, LegacyAccountPaperIT.loopbackPort());
        stageConsumer(directory);
        Files.delete(directory.resolve("plugins/UltiTools/plugins/UltiLogin.jar"));
        assertThat(consumerReport(directory)).contains("MAIL_CONSUMER fallback")
                .doesNotContain("UltiLogin loaded!", "NoClassDefFoundError", "ULTI-6017");
    }

    private static String consumerReport(Path directory) throws Exception {
        try (var paper = new PaperProcess(directory)) {
            paper.await("Paper startup", () -> paper.log().matches("(?s).*Done \\(.*?s\\)! For help.*"), 180);
            paper.await("consumer module report", () -> paper.log().contains("MAIL_CONSUMER "), 15);
            return paper.log();
        }
    }

    private static void stageConsumer(Path directory) throws Exception {
        Path jar = directory.resolve("plugins/UltiTools/plugins/AMailConsumer.jar");
        try (var consumer = new JarOutputStream(Files.newOutputStream(jar))) {
            LegacyAccountPaperIT.addResource(consumer, "/mail-consumer/plugin.yml", "plugin.yml");
            for (String type : new String[]{"MailConsumer", "RegisteredMailboxes", "RegisteredMailboxes$Contract"}) {
                String entry = "com/example/mailconsumer/" + type + ".class";
                LegacyAccountPaperIT.addResource(consumer, "/" + entry, entry);
            }
        }
    }
}
