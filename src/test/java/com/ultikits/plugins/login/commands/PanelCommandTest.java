package com.ultikits.plugins.login.commands;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.plugins.login.service.LoginService.PanelLinkResult;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.scheduling.TaskContext;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@UltiToolsTest(UltiLogin.class)
class PanelCommandTest {
    private static final String URL = "https://panel.example/link";
    private static final String LINK_ID = "panel-fixture";
    private static final long GENERATION = 7;

    @Autowired private LoginService liveService;
    @Autowired private Messages messages;
    private LoginService service;
    private PlayerMock player;
    private PanelCommand command;
    private TestTime time;
    private MessageAssertions inbox;
    private CompletableFuture<Void> deliveryQueued;
    private CompletableFuture<Boolean> requestOnPrimaryThread;

    @BeforeEach
    void setUp(ServerMock server) {
        player = server.addPlayer("PanelCommand");
        player.setLocale(Locale.US);
        while (player.nextComponentMessage() != null) {
            continue;
        }
        time = new TestTime(server);
        inbox = new MessageAssertions(messages);
        service = mock(LoginService.class);
        when(service.text(eq(player), anyString(), any(Arg[].class)))
                .thenAnswer(call -> messages.render(messages.key(call.getArgument(1)), player,
                        call.getRawArguments().length == 3 ? (Arg[]) call.getRawArguments()[2] : new Arg[0]));
        when(service.getInvalidationGeneration(player.getUniqueId())).thenReturn(GENERATION);
        Scheduler scheduler = mock(Scheduler.class);
        TaskContext delivery = mock(TaskContext.class);
        deliveryQueued = new CompletableFuture<>();
        requestOnPrimaryThread = new CompletableFuture<>();
        when(service.scheduler()).thenReturn(scheduler);
        when(scheduler.async()).thenReturn(liveService.scheduler().async());
        when(scheduler.entity(player)).thenReturn(delivery);
        when(delivery.run(any())).thenAnswer(call -> {
            var handle = liveService.scheduler().entity(player).run(call.getArgument(0));
            deliveryQueued.complete(null);
            return handle;
        });
        command = new PanelCommand(service);
    }

    @Test
    void disabledIntegrationNamesTheReasonWithoutRequestingALink() {
        command.openPanel(player);

        inbox.assertMessage(player, messages.key("login.panel.not_enabled"));
        assertThat(player.nextComponentMessage()).isNull();
        verify(service, never()).requestPanelLink(any(), anyLong());
    }

    @Test
    void onlyTheStillCurrentLinkGetsAClickActionAndPauseAnnouncement() throws Exception {
        queueDelivery(success());
        when(service.isPanelRequestCurrent(player.getUniqueId(), LINK_ID, GENERATION)).thenReturn(true);

        time.advanceTicks(1);

        var link = player.nextComponentMessage();
        assertThat(link).isEqualTo(messages.render(messages.key("login.panel.link_sent"), player, Arg.string("url", URL))
                .clickEvent(ClickEvent.openUrl(URL))
                .hoverEvent(messages.render(messages.key("login.panel.hover"), player)));
        verify(service).announcePanelPause(player);
        assertThat(player.nextComponentMessage()).isNull();
    }

    @Test
    void invalidationAfterTheRequestReturnsDeliversOnlyTheGenericFailure() throws Exception {
        when(service.isPanelRequestCurrent(player.getUniqueId(), LINK_ID, GENERATION)).thenReturn(true);
        queueDelivery(success());
        when(service.isPanelRequestCurrent(player.getUniqueId(), LINK_ID, GENERATION)).thenReturn(false);

        time.advanceTicks(1);

        assertFailure("login.panel.error");
    }

    @Test
    void successfulSupersededLinkEndsSilently() throws Exception {
        queueDelivery(success());
        when(service.isPanelRequestSuperseded(player.getUniqueId(), LINK_ID)).thenReturn(true);

        time.advanceTicks(1);

        assertThat(player.nextComponentMessage()).isNull();
        verify(service, never()).announcePanelPause(any());
    }

    @Test
    void disconnectedPlayerDoesNotReceiveTheQueuedResult() throws Exception {
        queueDelivery(success());
        player.disconnect();

        time.advanceTicks(1);

        assertThat(player.nextComponentMessage()).isNull();
        verify(service, never()).isPanelRequestCurrent(any(), any(), anyLong());
        verify(service, never()).announcePanelPause(any());
    }

    @ParameterizedTest
    @CsvSource({"LINK_ERROR, login.panel.link_error", "RATE_LIMITED, login.panel.create_rate_limited",
            "NOT_PERMITTED, login.panel.create_not_permitted", "GENERIC, login.panel.error",
            "IP_LIMIT, login.auth.ip_limit_reached"})
    void reportsTheActualFailureWithoutALink(PanelLinkResult.Failure failure, String key) throws Exception {
        queueDelivery(new PanelLinkResult(false, null, "fixture refusal", null, failure));
        when(service.isPanelRequestSuperseded(player.getUniqueId(), LINK_ID)).thenReturn(true);

        time.advanceTicks(1);

        assertFailure(key);
        verify(service, never()).isPanelRequestSuperseded(any(), any());
        if (failure == PanelLinkResult.Failure.IP_LIMIT) {
            assertThat(messages.render(messages.key(key), player).color()).isEqualTo(NamedTextColor.RED);
        }
    }

    @Test
    void registeredCommandShowsHelpThroughDispatch() {
        player.setOp(true);

        assertThat(Bukkit.dispatchCommand(player, "panel help")).isTrue();

        inbox.assertMessage(player, messages.key("login.help.panel"));
    }

    private void queueDelivery(PanelLinkResult result) throws Exception {
        when(service.isPanelEnabled()).thenReturn(true);
        when(service.requestPanelLink(player, GENERATION)).thenAnswer(call -> {
            requestOnPrimaryThread.complete(Bukkit.isPrimaryThread());
            return result;
        });

        command.openPanel(player);
        inbox.assertMessage(player, messages.key("login.panel.generating"));
        time.advanceTicksAndAwait(1, deliveryQueued, Duration.ofSeconds(5));
        assertThat(requestOnPrimaryThread.get(5, TimeUnit.SECONDS)).isFalse();
        assertThat(player.nextComponentMessage()).as("the entity callback waits for a server tick").isNull();
    }

    private void assertFailure(String key) {
        inbox.assertMessage(player, messages.key(key));
        assertThat(player.nextComponentMessage()).isNull();
        verify(service, never()).announcePanelPause(any());
    }

    private static PanelLinkResult success() {
        return new PanelLinkResult(true, URL, null, LINK_ID);
    }
}
