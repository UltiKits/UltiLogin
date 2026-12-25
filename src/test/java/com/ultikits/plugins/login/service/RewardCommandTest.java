package com.ultikits.plugins.login.service;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.config.EmailConfig;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.ultitools.UltiTools;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.services.EmailService;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.time.TestTime;
import org.bukkit.command.Command;
import org.bukkit.command.CommandException;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** What the console says about a binding reward command that could not run (UltiKits/UltiLogin#132). */
@DisplayName("a binding reward command that does not exist is reported (UltiKits/UltiLogin#132)")
@UltiToolsTest(value = UltiLogin.class, config = @ConfigOverride(module = UltiLogin.class,
        entity = LoginConfig.class, key = "gui-mode.enabled", value = "false"))
class RewardCommandTest {
    private static final String CODE = "345678";

    @Autowired private UltiLogin module;
    @Autowired private LoginService loginService;
    @Autowired private EmailVerificationService verificationService;
    @Autowired private EmailConfig config;
    // The command map keeps the first test's command, so every test reads the same list.
    private static final List<String> run = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private final Handler logHandler = new Handler() {
        @Override
        public void publish(LogRecord line) {
            if (line.getLevel().intValue() >= Level.WARNING.intValue()) {
                warnings.add(String.valueOf(line.getMessage()));
            }
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }
    };
    private static int sequence;
    private ServerMock server;
    private PlayerMock player;

    @BeforeEach
    void prepare(ServerMock server) {
        this.server = server;
        run.clear();
        EmailService mail = mock(EmailService.class);
        when(mail.isEnabled()).thenReturn(true);
        when(mail.generateVerificationCode(anyInt())).thenReturn(CODE);
        when(mail.sendVerificationCodeEmailAsync(anyString(), anyString(), anyString(), anyInt()))
                .thenReturn(CompletableFuture.completedFuture(true));
        module.getBeanRegistry().registerType(EmailService.class, mail);
        player = server.addPlayer("RewardFixture" + ++sequence);
        assertThat(loginService.register(player, "ExampleOld7")).isTrue();
        register("rewardprobe", null);
        config.setRewardEnabled(true);
        UltiTools.getInstance().getLogger().addHandler(logHandler);
    }

    @AfterEach
    void restore() {
        UltiTools.getInstance().getLogger().removeHandler(logHandler);
        config.setRewardEnabled(false);
        config.setRewardCommands(new EmailConfig().getRewardCommands());
    }

    @Test
    @DisplayName("a missing command: the address is bound, one warning names the command and the key, the other rewards run")
    void missingCommand() {
        config.setRewardCommands(List.of("rewardprobe first %player%", "givemoney %player% 500", "rewardprobe last"));

        bind();

        assertThat(run).containsExactly("first " + player.getName(), "last");
        assertThat(warnings).singleElement().asString()
                .contains("config/email.yml", "'reward.commands'", "'givemoney'", player.getName())
                .doesNotContain("@", "500");
    }

    @Test
    @DisplayName("a command that exists but reports its own problem to the console is not reported as missing")
    void commandWithItsOwnError() {
        server.getCommandMap().register("fixture", new Command("rewardrefuses") {
            @Override
            public boolean execute(CommandSender sender, String label, String[] args) {
                sender.sendMessage("Unknown player");
                return true;
            }
        });
        config.setRewardCommands(List.of("rewardrefuses %player%", "rewardprobe last"));

        bind();

        assertThat(run).containsExactly("last");
        assertThat(warnings).isEmpty();
    }

    @Test
    @DisplayName("a command that throws gets one line with the error type, and the next reward still runs")
    void commandThatThrows() {
        register("rewardthrows", new CommandException("failed for someone@example.test",
                new IllegalStateException("failed for someone@example.test")));
        config.setRewardCommands(List.of("rewardthrows %player%", "rewardprobe last"));

        bind();

        assertThat(run).containsExactly("last");
        assertThat(warnings).singleElement().asString()
                .contains("config/email.yml", "'reward.commands'", "'rewardthrows'", player.getName(), "IllegalStateException")
                .doesNotContain("@");
    }

    private void register(String name, RuntimeException failure) {
        server.getCommandMap().register("fixture", new Command(name) {
            @Override
            public boolean execute(CommandSender sender, String label, String[] args) {
                if (failure != null) {
                    throw failure;
                }
                run.add(String.join(" ", args));
                return true;
            }
        });
    }

    private void bind() {
        verificationService.requestEmailBind(player, "reward" + sequence + "@example.test");
        new TestTime(server).advanceTicks(1);
        warnings.clear();
        assertThat(verificationService.verifyEmailBind(player, CODE).getMessageKey()).isEqualTo("login.email.bind_success");
        new TestTime(server).advanceTicks(1);
        assertThat(loginService.getAccount(player.getUniqueId()).isEmailVerified()).isTrue();
    }
}
