package com.ultikits.plugins.login.service;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.time.Instant;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

import static com.ultikits.plugins.login.service.PlayerLinkPort.CompletionResult;
import static com.ultikits.plugins.login.service.PlayerLinkPort.LinkProof;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@UltiToolsTest(value = UltiLogin.class, config = {
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "gui-mode.enabled", value = "false"),
        @ConfigOverride(module = UltiLogin.class, entity = LoginConfig.class, key = "ulticloud.enabled", value = "true")})
class PlayerLinkDispatchTest {
    private static final String OLD_PASSWORD = "LinkedExample7";
    private static final String URL = "https://example.test/link";
    @Autowired private LoginService service;
    @Autowired private Messages messages;
    private PlayerLinkPort gateway;
    private PlayerLinkPort.LinkEventHandler handler;

    @BeforeEach
    void attachGateway() {
        gateway = mock(PlayerLinkPort.class);
        when(gateway.registerHandler(any())).thenAnswer(call -> {
            handler = call.getArgument(0);
            return true;
        });
        service.setPlayerLinkPort(gateway);
        service.registerPlayerLinkHandler();
        assertThat(handler).isNotNull();
    }

    @Test
    void dispatchedPanelForAnAuthenticatedPlayerPublishesAClickableLink(ServerMock server) {
        PlayerMock player = server.addPlayer("LinkedCommand");
        assertThat(service.register(player, OLD_PASSWORD)).isTrue();
        drain(player);
        var workerWasPrimary = new CompletableFuture<Boolean>();
        var proofs = Set.of(LinkProof.IN_GAME_SESSION, LinkProof.LINKED_WEB_ACCOUNT);
        when(gateway.create(any(), any(), anyBoolean(), anyBoolean(), anySet())).thenAnswer(call -> {
            workerWasPrimary.complete(Bukkit.isPrimaryThread());
            return CompletableFuture.completedFuture(PlayerLinkPort.LinkCreation.created("linked-command", URL,
                    Instant.now().plusSeconds(120), proofs));
        });

        assertThat(server.dispatchCommand(player, "panel")).isTrue();
        new MessageAssertions(messages).assertMessage(player, messages.key("login.panel.generating"));
        TestTime time = new TestTime(server);
        Component received = null;
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (received == null && System.nanoTime() < deadline) {
            time.advanceTicks(1);
            received = player.nextComponentMessage();
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(1));
        }

        assertThat(received).isEqualTo(messages.render(messages.key("login.panel.link_sent"), player, Arg.string("url", URL))
                .clickEvent(ClickEvent.openUrl(URL))
                .hoverEvent(messages.render(messages.key("login.panel.hover"), player)));
        assertThat(workerWasPrimary).isCompletedWithValue(false);
        verify(gateway).create(player.getUniqueId(), player.getName(), true, true, proofs);
        assertThat(service.hasPendingPanelRequest(player.getUniqueId())).isTrue();
        assertThat(player.nextComponentMessage()).isNull();
    }

    @Test
    void loggedOutExistingAccountOffersOnlyLinkedIdentityAndAcceptsItsOwnCompletion(ServerMock server) throws Exception {
        PlayerMock player = server.addPlayer("LinkedAccount");
        assertThat(service.register(player, OLD_PASSWORD)).isTrue();
        service.invalidateSession(player.getUniqueId());
        link(server, player, "existing", false, true, Set.of(LinkProof.LINKED_WEB_ACCOUNT));

        assertThat(complete(server, player, "existing", LinkProof.LINKED_WEB_ACCOUNT, false))
                .isEqualTo(CompletionResult.NOT_REQUESTED);
        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
        assertThat(service.hasPendingPanelRequest(player.getUniqueId())).isFalse();
    }

    @Test
    void creativeModeComesBackAfterAWebSignIn(ServerMock server) throws Exception {
        PlayerMock player = server.addPlayer("LinkedCreative");
        assertThat(service.register(player, OLD_PASSWORD)).isTrue();
        player.setOp(true);
        player.setGameMode(GameMode.CREATIVE);
        service.invalidateSession(player.getUniqueId());
        assertThat(player.getGameMode()).isEqualTo(GameMode.SURVIVAL);
        link(server, player, "creative", false, true, Set.of(LinkProof.LINKED_WEB_ACCOUNT));
        assertThat(player.getGameMode()).isEqualTo(GameMode.SURVIVAL);

        complete(server, player, "creative", LinkProof.LINKED_WEB_ACCOUNT, false);

        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
        assertThat(player.getGameMode()).isEqualTo(GameMode.CREATIVE);
    }

    @Test
    void staleLinkAfterCredentialResetDoesNotAuthenticateThePlayer(ServerMock server) throws Exception {
        PlayerMock player = server.addPlayer("ResetLinkAccount");
        assertThat(service.register(player, OLD_PASSWORD)).isTrue();
        service.invalidateSession(player.getUniqueId());
        link(server, player, "revoked", false, true, Set.of(LinkProof.LINKED_WEB_ACCOUNT));
        assertThat(service.resetPassword(player.getUniqueId(), "ResetExample7")).isTrue();
        assertThat(service.hasPendingPanelRequest(player.getUniqueId())).isFalse();

        assertThat(complete(server, player, "revoked", LinkProof.LINKED_WEB_ACCOUNT, false))
                .isEqualTo(CompletionResult.NOT_REQUESTED);
        assertThat(service.isLoggedIn(player.getUniqueId())).isFalse();
        assertThat(service.login(player, OLD_PASSWORD).isSuccess()).isFalse();
        assertThat(service.login(player, "ResetExample7").isSuccess()).isTrue();
    }

    @Test
    void genuineWebRegistrationNeedsASeparateBackupPassword(ServerMock server) throws Exception {
        PlayerMock player = server.addPlayer("WebAccount");
        link(server, player, "provision", false, false, Set.of(LinkProof.LINKED_WEB_ACCOUNT, LinkProof.WEB_REGISTRATION));
        assertThat(complete(server, player, "provision", LinkProof.WEB_REGISTRATION, true))
                .isEqualTo(CompletionResult.CREATED);
        var account = service.getAccount(player.getUniqueId());
        assertThat(account.getPasswordHash()).isEmpty();
        assertThat(account.getSalt()).isEmpty();
        assertThat(account.getRegisterIp()).isEqualTo(service.getPlayerIp(player));
        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();

        drain(player);
        server.dispatchCommand(player, "setpassword BackupExample7 BackupExample7");
        new MessageAssertions(messages).assertMessage(player, messages.key("login.setpassword.success"));
        assertThat(service.isLoggedIn(player.getUniqueId())).isTrue();
        assertThat(service.hasNoGamePassword(player.getUniqueId())).isFalse();
        service.invalidateSession(player.getUniqueId());
        assertThat(service.login(player, "BackupExample7").isSuccess()).isTrue();
    }

    private void link(ServerMock server, PlayerMock player, String linkId, boolean authenticated, boolean registered,
                      Set<LinkProof> proofs) throws Exception {
        when(gateway.create(player.getUniqueId(), player.getName(), authenticated, registered, proofs))
                .thenReturn(CompletableFuture.completedFuture(
                        PlayerLinkPort.LinkCreation.created(linkId, URL, Instant.now().plusSeconds(60), proofs)));
        var publication = CompletableFuture.supplyAsync(() -> service.requestPanelLink(player));
        var time = new TestTime(server);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!publication.isDone() && System.nanoTime() < deadline) {
            time.advanceTicks(1);
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(1));
        }
        assertThat(publication).isCompleted();
        var result = publication.get();
        assertThat(result.isSuccess()).as(result.getError()).isTrue();
        assertThat(result.getUrl()).isEqualTo(URL);
        assertThat(service.hasPendingPanelRequest(player.getUniqueId())).isTrue();
        verify(gateway).create(player.getUniqueId(), player.getName(), authenticated, registered, proofs);
    }

    private CompletionResult complete(ServerMock server, PlayerMock player, String linkId, LinkProof proof,
                                      boolean provision) throws Exception {
        var event = new PlayerLinkPort.LinkCompletion("completion-" + linkId, linkId, proof,
                player.getUniqueId(), player.getName(), provision, provision ? "WebFixture" : null);
        var answer = CompletableFuture.supplyAsync(() -> handler.onCompleted(event)).get(5, TimeUnit.SECONDS);
        assertThat(answer).isNotDone();
        new TestTime(server).advanceTicks(1);
        assertThat(answer).isCompleted();
        return answer.get(5, TimeUnit.SECONDS);
    }

    private static void drain(PlayerMock player) {
        while (player.nextComponentMessage() != null) {
            continue;
        }
    }
}
