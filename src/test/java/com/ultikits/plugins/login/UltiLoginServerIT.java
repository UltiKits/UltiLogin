package com.ultikits.plugins.login;

import com.ultikits.ultitools.testkit.server.RealServer;
import com.ultikits.ultitools.testkit.server.UltiToolsServerTest;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsServerTest
class UltiLoginServerIT {
    @Test
    void packagedModuleRegistersCommandsAndRepliesToConsole(RealServer server) {
        server.assertModuleLoaded("UltiLogin");
        for (String command : List.of("login", "l", "register", "reg", "changepassword", "changepw", "cpw",
                "setpassword", "setpw", "regs", "recover", "panel", "logadmin", "loginadmin")) {
            server.assertCommandRegistered(command);
        }
        assertThat(server.console("logadmin")).contains("/logadmin info");
        String missing = "ProbeMissing";
        assertThat(server.console("loginadmin info " + missing)).containsAnyOf(
                "Player " + missing + " is not registered", "玩家 " + missing + " 尚未注册");
        server.assertNoErrors();
    }
}
