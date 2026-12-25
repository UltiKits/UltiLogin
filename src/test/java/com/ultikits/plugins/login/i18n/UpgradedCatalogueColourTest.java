package com.ultikits.plugins.login.i18n;

import com.ultikits.plugins.login.UltiLogin;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(UltiLogin.class)
class UpgradedCatalogueColourTest {
    @Autowired private UltiLogin module;
    @Autowired private LoginService service;
    @Autowired private Messages messages;

    @Test
    void manualOverrideAndPackagedHelpRetainOperatorSelectedStyles(ServerMock server) throws IOException {
        var override = Path.of(module.getResourceFolderPath(), "messages", "zh.yml");
        Files.createDirectories(override.getParent());
        byte[] previous = Files.exists(override) ? Files.readAllBytes(override) : null;
        Files.writeString(override, "login.help.admin_header: '<dark_aqua>===== 自定义管理命令 ====='\n");
        try {
            module.reloadSelf();
            var player = server.addPlayer("TranslatedHelp");
            player.setLocale(Locale.SIMPLIFIED_CHINESE);
            player.setOp(true);
            assertThat(service.register(player, "TranslationProbe7")).isTrue();
            assertHelp(server, player);
        } finally {
            if (previous == null) {
                Files.deleteIfExists(override);
            } else {
                Files.write(override, previous);
            }
            module.reloadSelf();
        }
    }

    private void assertHelp(ServerMock server, PlayerMock player) {
        while (player.nextComponentMessage() != null) {
            continue;
        }
        server.dispatchCommand(player, "logadmin");
        var legacy = LegacyComponentSerializer.legacyAmpersand();
        assertThat(legacy.serialize(player.nextComponentMessage())).isEqualTo("&3===== 自定义管理命令 =====");
        var expected = List.of("&e/logadmin reset <玩家> [密码]&f - 重置玩家密码",
                "&e/logadmin forcelogin <玩家>&f - 强制登录玩家",
                "&e/logadmin unregister <玩家>&f - 删除玩家账号",
                "&e/logadmin unbindemail <玩家>&f - 清除玩家绑定的邮箱",
                "&e/logadmin info <玩家>&f - 查看玩家账号信息");
        for (String line : expected) {
            assertThat(legacy.serialize(player.nextComponentMessage())).isEqualTo(line);
        }
        server.dispatchCommand(player, "loginadmin info NobodyPresent");
        new MessageAssertions(messages).assertMessage(player, messages.key("login.admin.account_not_found"),
                Arg.string("player", "NobodyPresent"));
    }
}
