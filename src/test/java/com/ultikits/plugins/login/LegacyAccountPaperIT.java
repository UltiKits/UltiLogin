package com.ultikits.plugins.login;

import com.ultikits.plugins.login.probe.LegacyAccountProbe;
import com.ultikits.ultitools.UltiTools;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.geysermc.mcprotocollib.network.Session;
import org.geysermc.mcprotocollib.network.event.session.DisconnectedEvent;
import org.geysermc.mcprotocollib.network.event.session.SessionAdapter;
import org.geysermc.mcprotocollib.network.factory.ClientNetworkSessionFactory;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.network.session.ClientNetworkSession;
import org.geysermc.mcprotocollib.protocol.MinecraftConstants;
import org.geysermc.mcprotocollib.protocol.MinecraftProtocol;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.HandPreference;
import org.geysermc.mcprotocollib.protocol.data.game.setting.ChatVisibility;
import org.geysermc.mcprotocollib.protocol.data.game.setting.ParticleStatus;
import org.geysermc.mcprotocollib.protocol.packet.common.serverbound.ServerboundClientInformationPacket;
import org.geysermc.mcprotocollib.protocol.packet.configuration.clientbound.ClientboundSelectKnownPacks;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundDisguisedChatPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundPlayerChatPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundSystemChatPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.player.ClientboundPlayerPositionPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.ServerboundChatCommandPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.ServerboundChatPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.level.ServerboundAcceptTeleportationPacket;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.fail;

@EnabledIfEnvironmentVariable(named = "ULTITOOLS_ACCEPT_MOJANG_EULA", matches = "(?i)true")
class LegacyAccountPaperIT {
    private static final String PAPER_DIGEST = "c5df5fb9f6155e48380c67c6e2b2dc2581b7db1a4b665d2c3818057b7efb6692";
    private static final Pattern ACCOUNT_FIELD = Pattern.compile("\\[LegacyAccountProbe] ACCOUNT (\\w+)=(.*)");
    private static final String PASSWORD = "LocalFixture53";
    private static final String LOGIN_PROMPT = "Please use /login <password> to login";
    private static final String BLOCKED_CHAT = "migration-chat-blocked";
    private static final String DELIVERED_CHAT = "migration-chat-delivered";
    private static final String VIEWER = "MigrationViewer";
    private static final Map<String, String> LEGACY_ROW = Map.ofEntries(
            Map.entry("Id", "96c50c65-e5cf-4b1e-a24b-ca9d30c10938"),
            Map.entry("PlayerUuid", "2bda0049-361f-3b4d-b1b6-f0ca8ea55afb"),
            Map.entry("PlayerName", "LegacyFixture"),
            Map.entry("PasswordHash", "Vd9hWCzhYADOhXJfoYtQLagpjMXRRSpOBfItC1BqlVc="),
            Map.entry("Salt", "shTKt0aCVu030V3AvgbZWg=="),
            Map.entry("LastIp", "127.0.0.1"),
            Map.entry("LastLogin", "1796404948350"),
            Map.entry("RegisterTime", "1796404948350"),
            Map.entry("RegisterIp", "127.0.0.1"),
            Map.entry("Email", "<SQL NULL>"),
            Map.entry("EmailVerified", "false"),
            Map.entry("LoginCount", "0"),
            Map.entry("FailedAttempts", "0"),
            Map.entry("LastFailedTime", "0"));

    @Test
    void readsReleasedLegacyAccountAndAuthenticatesThroughTheRealChatPipeline(
            @TempDir(cleanup = CleanupMode.ON_SUCCESS) Path directory) throws Exception {
        int port = loopbackPort();
        stage(directory, port);
        try (var paper = new PaperProcess(directory)) {
            paper.await("Paper startup", () -> paper.log().matches("(?s).*Done \\(.*?s\\)! For help.*"), 180);
            assertThat(paper.log()).contains("UltiLogin loaded! Version: " + BuiltModule.version(Path.of("target")));
            paper.console("legacyaccountread");
            paper.await("data-operator readback", () -> paper.log().contains("ACCOUNT_READ_COMPLETE"), 15);
            assertThat(paper.log()).contains("ACCOUNT_ROWS=1\n");
            Map<String, String> actual = new HashMap<>();
            ACCOUNT_FIELD.matcher(paper.log()).results().forEach(match -> actual.put(match.group(1), match.group(2)));
            assertThat(actual).containsExactlyInAnyOrderEntriesOf(LEGACY_ROW);
            System.out.println("Read all 14 fields of the legacy account through UltiLogin's data operator");

            try (var viewer = new PlayerConnection(VIEWER, port);
                 var legacy = new PlayerConnection(LEGACY_ROW.get("PlayerName"), port)) {
                paper.await("fresh viewer registration prompt", () -> viewer.received("/register"), 20, viewer, legacy);
                viewer.command("register " + PASSWORD + " " + PASSWORD);
                paper.await("fresh viewer registered", () -> viewer.received("Registration successful!"), 15, viewer, legacy);
                paper.await("legacy account requires a password", () -> legacy.received(LOGIN_PROMPT), 15, viewer, legacy);

                legacy.command("login WrongFixture53");
                paper.await("invalid password rejected", () -> legacy.received("Wrong password!"), 15, viewer, legacy);
                long initialPrompts = legacy.loginPrompts();
                legacy.chat(BLOCKED_CHAT);
                paper.await("both observers see unauthenticated chat cancelled",
                        () -> paper.observed(BLOCKED_CHAT, true), 15, viewer, legacy);
                paper.await("chat triggers the authentication prompt", () -> legacy.loginPrompts() > initialPrompts,
                        15, viewer, legacy);

                legacy.command("login " + PASSWORD);
                paper.await("the original password authenticates", () -> legacy.received("Login successful! Welcome back!"),
                        15, viewer, legacy);
                legacy.chat(DELIVERED_CHAT);
                paper.await("authenticated chat delivered to the second player", () -> viewer.received(DELIVERED_CHAT),
                        15, viewer, legacy);
                assertThat(paper.observed(DELIVERED_CHAT, false)).isTrue();
                assertThat(legacy.loginPrompts() - initialPrompts).isEqualTo(1);
                assertThat(viewer.received(BLOCKED_CHAT)).isFalse();
                assertThat(paper.log()).doesNotContain("Could not pass event", "Exception while executing command");
                System.out.println("Original password accepted; both chat observers agree and the receiver sees only authenticated chat");
            }
        }
    }

    private static int loopbackPort() throws IOException {
        String port = System.getenv("ULTILOGIN_PAPER_PORT");
        if (port != null) {
            return Integer.parseInt(port);
        }
        try (var reservation = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            return reservation.getLocalPort();
        }
    }

    private static void stage(Path directory, int port) throws Exception {
        Path plugins = Files.createDirectory(directory.resolve("plugins"));
        Path framework = plugins.resolve("UltiTools");
        Path moduleDirectory = Files.createDirectories(framework.resolve("plugins"));
        Path database = Files.createDirectories(framework.resolve("sqliteDB")).resolve("UltiLogin.db");
        Path loginConfig = Files.createDirectories(framework.resolve("pluginConfig/UltiLogin/config")).resolve("login.yml");
        try (InputStream fixture = resource("/legacy-account/UltiLogin-2.1.0.db")) {
            Files.copy(fixture, database);
        }
        Files.copy(BuiltModule.jar(Path.of("target"), "UltiLogin"), moduleDirectory.resolve("UltiLogin.jar"));
        Path frameworkJar = Path.of(UltiTools.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Files.copy(frameworkJar, plugins.resolve("UltiTools-API.jar"));
        try (var probe = new JarOutputStream(Files.newOutputStream(plugins.resolve("LegacyAccountProbe.jar")))) {
            String observer = LegacyAccountProbe.class.getName().replace('.', '/') + ".class";
            addResource(probe, "/" + observer, observer);
            addResource(probe, "/legacy-account/plugin.yml", "plugin.yml");
        }

        Files.writeString(framework.resolve("config.yml"), "datasource:\n  type: sqlite\nlanguage: en\nfallback-language: en\n");
        Files.writeString(loginConfig, "session-enabled: false\n");
        Files.writeString(directory.resolve("eula.txt"), "eula=true\n");
        Files.writeString(directory.resolve("bukkit.yml"), "settings:\n  allow-end: false\n");
        UUID viewerUuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + VIEWER).getBytes(StandardCharsets.UTF_8));
        Files.writeString(directory.resolve("whitelist.json"), """
                [{"uuid":"%s","name":"%s"},{"uuid":"%s","name":"%s"}]
                """.formatted(LEGACY_ROW.get("PlayerUuid"), LEGACY_ROW.get("PlayerName"), viewerUuid, VIEWER));
        Files.writeString(directory.resolve("server.properties"), """
                server-ip=127.0.0.1
                server-port=%d
                online-mode=false
                white-list=true
                enforce-secure-profile=false
                level-type=minecraft:flat
                generator-settings={"layers":[{"block":"minecraft:bedrock","height":1}],"biome":"minecraft:plains"}
                generate-structures=false
                view-distance=3
                simulation-distance=3
                spawn-protection=0
                """.formatted(port));
        stagePaperJar(directory.resolve("paper.jar"));
    }

    private static void stagePaperJar(Path destination) throws Exception {
        String cached = System.getenv("ULTILOGIN_PAPER_JAR");
        if (cached == null) {
            URI url = URI.create("https://fill-data.papermc.io/v1/objects/" + PAPER_DIGEST + "/paper-26.3-258.jar");
            try (var client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build()) {
                var request = HttpRequest.newBuilder(url).timeout(Duration.ofMinutes(2))
                        .header("User-Agent", "UltiLogin/3.0 (+https://github.com/UltiKits/UltiLogin)").build();
                var response = client.send(request, HttpResponse.BodyHandlers.ofFile(destination));
                assertThat(response.statusCode()).as("Paper download response").isEqualTo(200);
            }
        } else {
            Files.copy(Path.of(cached), destination);
        }
        var digest = MessageDigest.getInstance("SHA-256");
        try (var input = new java.security.DigestInputStream(Files.newInputStream(destination), digest)) {
            input.transferTo(java.io.OutputStream.nullOutputStream());
        }
        assertThat(HexFormat.of().formatHex(digest.digest())).as("Pinned Paper binary SHA-256").isEqualTo(PAPER_DIGEST);
    }

    private static InputStream resource(String path) {
        InputStream stream = LegacyAccountPaperIT.class.getResourceAsStream(path);
        assertThat(stream).as(path).isNotNull();
        return stream;
    }

    private static void addResource(JarOutputStream jar, String resource, String entry) throws IOException {
        jar.putNextEntry(new JarEntry(entry));
        try (InputStream input = resource(resource)) {
            input.transferTo(jar);
        }
        jar.closeEntry();
    }

    private static final class PaperProcess implements AutoCloseable {
        private final Path logFile;
        private final Process process;

        private PaperProcess(Path directory) throws IOException {
            logFile = directory.resolve("console.log");
            String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
            process = new ProcessBuilder(java, "-XX:ActiveProcessorCount=4", "-Xmx1200m", "-jar", "paper.jar", "--nogui")
                    .directory(directory.toFile()).redirectErrorStream(true).redirectOutput(logFile.toFile()).start();
            System.out.println("Starting the legacy account chat probe; Paper console: " + logFile);
        }

        private String log() {
            try {
                return Files.readString(logFile);
            } catch (IOException exception) {
                throw new java.io.UncheckedIOException(exception);
            }
        }

        private void console(String command) throws IOException {
            var stdin = process.outputWriter();
            stdin.write(command);
            stdin.newLine();
            stdin.flush();
        }

        private boolean observed(String message, boolean cancelled) {
            String trace = log();
            return trace.contains("CHAT legacy " + message + " cancelled=" + cancelled)
                    && trace.contains("CHAT modern " + message + " cancelled=" + cancelled);
        }

        private void await(String label, BooleanSupplier result, long seconds, PlayerConnection... players)
                throws InterruptedException {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
            do {
                assertThat(process.isAlive()).withFailMessage(() -> "Paper stopped before " + label + "\n" + log()).isTrue();
                for (PlayerConnection player : players) {
                    assertThat(player.errors).as("Disconnected before %s", label).isEmpty();
                }
                if (result.getAsBoolean()) return;
                Thread.sleep(50);
            } while (System.nanoTime() < deadline);
            fail("Timed out waiting for " + label + "\n" + log());
        }

        @Override
        public void close() throws IOException, InterruptedException {
            if (process.isAlive()) {
                try {
                    console("stop");
                    process.waitFor(20, TimeUnit.SECONDS);
                } finally {
                    if (process.isAlive()) process.destroyForcibly().waitFor();
                }
            }
        }
    }

    private static final class PlayerConnection extends SessionAdapter implements AutoCloseable {
        private final ClientNetworkSession session;
        private final List<String> messages = new CopyOnWriteArrayList<>();
        private final List<String> errors = new CopyOnWriteArrayList<>();

        private PlayerConnection(String name, int port) {
            session = ClientNetworkSessionFactory.factory().setAddress("127.0.0.1", port)
                    .setProtocol(new MinecraftProtocol(name)).create();
            session.setFlag(MinecraftConstants.FOLLOW_TRANSFERS, false);
            session.addListener(this);
            session.connect();
        }

        @Override
        public void packetReceived(Session connection, Packet packet) {
            switch (packet) {
                case ClientboundSelectKnownPacks ignored ->
                        connection.send(new ServerboundClientInformationPacket("en_us", 3, ChatVisibility.FULL, true,
                                List.of(), HandPreference.RIGHT_HAND, false, false, ParticleStatus.ALL));
                case ClientboundPlayerPositionPacket position ->
                        connection.send(new ServerboundAcceptTeleportationPacket(position.getId(),
                                position.getPosition().getX(), position.getPosition().getY(), position.getPosition().getZ(),
                                position.getYRot(), position.getXRot()));
                case ClientboundSystemChatPacket system -> messages.add(PlainTextComponentSerializer.plainText().serialize(system.getContent()));
                case ClientboundDisguisedChatPacket disguised -> messages.add(PlainTextComponentSerializer.plainText().serialize(disguised.getMessage()));
                case ClientboundPlayerChatPacket chat -> messages.add(chat.getContent());
                default -> { }
            }
        }

        @Override
        public void disconnected(DisconnectedEvent event) {
            errors.add(event.getReason() + ": " + event.getCause());
        }

        private void command(String command) {
            session.send(new ServerboundChatCommandPacket(command));
        }

        private void chat(String message) {
            session.send(new ServerboundChatPacket(message, System.currentTimeMillis(), 0, null, 0, new BitSet(), 0));
        }

        private boolean received(String text) {
            return messages.stream().anyMatch(message -> message.contains(text));
        }

        private long loginPrompts() {
            return messages.stream().filter(LOGIN_PROMPT::equals).count();
        }

        @Override
        public void close() {
            session.disconnect("Probe complete");
        }
    }
}
