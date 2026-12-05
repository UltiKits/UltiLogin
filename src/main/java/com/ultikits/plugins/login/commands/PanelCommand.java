package com.ultikits.plugins.login.commands;

import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.abstracts.command.BaseCommandExecutor;
import com.ultikits.ultitools.annotations.command.*;

import com.ultikits.ultitools.text.Arg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * Panel command: asks the framework's UltiCloud player-link API for a one-time link that signs the player in to the
 * web panel, and sends it as a clickable chat line. The link's completion and expiry arrive later as events.
 * 面板命令：通过框架的 UltiCloud 玩家链接接口生成一次性网页面板登录链接。
 *
 * @author wisdomme
 * @version 1.0.0
 */
@CmdTarget(CmdTarget.CmdTargetType.PLAYER)
@CmdExecutor(
    alias = {"panel"},
    description = "login.command.panel.description"
)
public class PanelCommand extends BaseCommandExecutor {

    private final LoginService loginService;

    public PanelCommand(LoginService loginService) {
        this.loginService = loginService;
    }

    @CmdMapping(format = "")
    public void openPanel(@CmdSender Player player) {
        if (!loginService.isPanelEnabled()) {
            player.sendMessage(loginService.text(player, "login.panel.not_enabled"));
            return;
        }

        // Send generating message
        player.sendMessage(loginService.text(player, "login.panel.generating"));

        // Capture the invalidation generation now, before scheduling the async worker below --
        // not inside it. An admin reset/unregister landing between this line and the worker's
        // call to requestPanelLink() finds nothing to cancel yet (the request has not been
        // published), so requestPanelLink() itself refuses to publish a request whose captured
        // generation no longer matches. See PR #18.
        long invalidationGeneration = loginService.getInvalidationGeneration(player.getUniqueId());

        // Run async: the worker waits for the framework's answer to the create, never on the main thread
        loginService.scheduler().async().run(() -> {
            LoginService.PanelLinkResult result = loginService.requestPanelLink(player, invalidationGeneration);

            // Send result back on main thread
            loginService.scheduler().entity(player).run(() -> {
                if (!player.isOnline()) {
                    return;
                }

                // Revalidate the link one last time, right here, before acting on it. This
                // callback is itself scheduled -- requestPanelLink()'s own re-check after the create
                // only closes the gap up to the moment that method returned; an invalidation landing
                // between that return and this callback actually running on the main thread would
                // otherwise still let a revoked player receive the link. See PR #18.
                boolean current = result.isSuccess()
                        && loginService.isPanelRequestCurrent(player.getUniqueId(),
                                result.getLinkId(), invalidationGeneration);

                if (current) {
                    String url = result.getUrl();
                    Component message = loginService.text(player, "login.panel.link_sent", Arg.string("url", url))
                            .clickEvent(ClickEvent.openUrl(url))
                            .hoverEvent(loginService.text(player, "login.panel.hover"));
                    player.sendMessage(message);

                    // The countdown has been paused since the request existed; say so now that the
                    // player actually holds a link. The outcome arrives as an event, nothing polls.
                    loginService.announcePanelPause(player);
                } else if (result.isSuccess()
                        && loginService.isPanelRequestSuperseded(player.getUniqueId(), result.getLinkId())) {
                    // A newer /panel replaced this link before it reached the player (the gateway cancels the
                    // older link): the newer request answers for itself, so this one ends silently
                    // (UltiKits/UltiLogin#74 item 3).
                    return;
                } else {
                    player.sendMessage(loginService.text(player, failureKey(result)));
                }
            });
        });
    }

    /**
     * The text for a link that was not delivered: not connected, a rate limit, a refusal to issue links and the
     * per-address registration limit each have their own message; everything else, including a result discarded as
     * stale, is the generic failure.
     */
    private String failureKey(LoginService.PanelLinkResult result) {
        if (!result.isSuccess() && result.getFailure() != null) {
            switch (result.getFailure()) {
                case LINK_ERROR:
                    return "login.panel.link_error";
                case RATE_LIMITED:
                    return "login.panel.create_rate_limited";
                case NOT_PERMITTED:
                    return "login.panel.create_not_permitted";
                case IP_LIMIT:
                    // The same red line /register answers at the limit.
                    return "login.auth.ip_limit_reached";
                default:
                    break;
            }
        }
        return "login.panel.error";
    }

    @Override
    protected void handleHelp(CommandSender sender) {
        sender.sendMessage(loginService.text(sender, "login.help.panel"));
    }
}
