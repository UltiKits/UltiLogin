package com.ultikits.plugins.login.listener;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Messages;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.kyori.adventure.chat.SignedMessage;
import net.kyori.adventure.text.Component;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(value = UltiLogin.class, config = @ConfigOverride(module = UltiLogin.class,
        entity = LoginConfig.class, key = "gui-mode.enabled", value = "false"))
@SuppressWarnings("deprecation")
class LoginChatDispatchTest {
    @Autowired private LoginService loginService;
    @Autowired private Messages messages;
    private PlayerMock player;
    private ChatObserver observer;

    @BeforeEach
    void setUp(ServerMock server) {
        player = server.addPlayer("ChatSender");
        drainMessages();
        observer = new ChatObserver();
        server.getPluginManager().registerEvents(observer, server.getPluginManager().getPlugin("UltiTools"));
    }

    @Test
    void unauthenticatedChatIsAlreadyCancelledForBothConsumersAndPromptsOnlyOnce(ServerMock server) throws Exception {
        dispatchChat(server);
        assertThat(observer.legacyCancelled).isTrue();
        assertThat(observer.modernCancelled).isTrue();

        new TestTime(server).advanceTicks(1);
        new MessageAssertions(messages).assertMessage(player, messages.key("login.auth.register_prompt"));
        assertThat(player.nextComponentMessage()).isNull();
    }

    @Test
    void modernGuardStillCancelsWhenAnotherLegacyListenerClearsCancellation(ServerMock server) throws Exception {
        observer.clearLegacyCancellation = true;
        dispatchChat(server);
        assertThat(observer.legacyCancelled).isTrue();
        assertThat(observer.modernCancelled).isTrue();

        new TestTime(server).advanceTicks(1);
        new MessageAssertions(messages).assertMessage(player, messages.key("login.auth.register_prompt"));
        assertThat(player.nextComponentMessage()).isNull();
    }

    @Test
    void authenticatedChatReachesBothConsumersWithoutAPrompt(ServerMock server) throws Exception {
        assertThat(loginService.register(player, "SyntheticChatTestPassword7")).isTrue();
        assertThat(loginService.isLoggedIn(player.getUniqueId())).isTrue();
        drainMessages();

        dispatchChat(server);
        assertThat(observer.legacyCancelled).isFalse();
        assertThat(observer.modernCancelled).isFalse();
        new TestTime(server).advanceTicks(1);
        assertThat(player.nextComponentMessage()).isNull();
    }

    private void dispatchChat(ServerMock server) throws Exception {
        CompletableFuture.runAsync(() -> {
            String body = "chat protection test";
            var legacy = new AsyncPlayerChatEvent(true, player, body, Set.of());
            server.getPluginManager().callEvent(legacy);
            Component message = Component.text(body);
            var modern = new AsyncChatEvent(true, player, Set.of(), ChatRenderer.defaultRenderer(),
                    message, message, SignedMessage.system(body, message));
            modern.setCancelled(legacy.isCancelled());
            server.getPluginManager().callEvent(modern);
        }).get(5, TimeUnit.SECONDS);
    }

    private void drainMessages() {
        while (player.nextComponentMessage() != null) {
            continue;
        }
    }

    public static final class ChatObserver implements Listener {
        private Boolean legacyCancelled;
        private Boolean modernCancelled;
        private boolean clearLegacyCancellation;

        @EventHandler(priority = EventPriority.NORMAL)
        public void legacy(AsyncPlayerChatEvent event) {
            legacyCancelled = event.isCancelled();
            if (clearLegacyCancellation) {
                event.setCancelled(false);
            }
        }

        @EventHandler(priority = EventPriority.NORMAL)
        public void modern(AsyncChatEvent event) {
            modernCancelled = event.isCancelled();
        }
    }
}
