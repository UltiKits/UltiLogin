package com.ultikits.plugins.login.logging;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.ultitools.UltiTools;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(UltiLogin.class)
class CredentialRedactionDispatchTest {
    @Test
    void moduleEnablesBothRedactionPathsForQuotedCommands() {
        String password = "\"Synthetic Password\"";
        String reset = "/UltiTools:loginadmin reset Fixture " + password;
        String login = "/l " + password;
        String code = "/regs 345678";
        String control = "/list";
        String prefix = "Fixture issued server command: ";
        var registry = UltiTools.getInstance().getSensitiveCommandRegistry();

        assertThat(registry.registeredNames()).containsAll(CloudSensitiveCommands.names());
        assertThat(registry.redactCommandLine(reset)).isEqualTo("/UltiTools:loginadmin ***");
        assertThat(registry.redactText(prefix + login)).isEqualTo(prefix + "/l ***");
        assertThat(registry.redactText(prefix + control)).isEqualTo(prefix + control);

        var context = Log4jTestSupport.context();
        var root = Log4jTestSupport.root();
        var previousLevel = root.getLevel();
        var appender = new Log4jTestSupport.CapturingAppender("credential-migration-capture");
        assertThat(Log4jTestSupport.passwordFiltersOnRoot()).isEqualTo(1);
        try {
            root.setLevel(Level.INFO);
            root.addAppender(appender, null, null);
            context.updateLoggers();
            var logger = LogManager.getLogger("net.minecraft.server.network.ServerGamePacketListenerImpl");
            logger.info("{} issued server command: {}", "Fixture", reset);
            logger.info("{} issued server command: {}", "Fixture", login);
            logger.info("{} issued server command: {}", "Fixture", code);
            logger.info("{} issued server command: {}", "Fixture", control);
            assertThat(appender.messages()).containsExactly(prefix + "/UltiTools:loginadmin reset ******",
                    prefix + "/l ******", prefix + "/regs ******", prefix + control);
        } finally {
            root.removeAppender(appender.getName());
            root.setLevel(previousLevel);
            context.updateLoggers();
            appender.stop();
        }
    }
}
