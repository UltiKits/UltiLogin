package com.ultikits.plugins.login;

import com.ultikits.plugins.login.logging.PasswordLogFilterInstaller;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.UltiTools;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.PostConstruct;
import com.ultikits.ultitools.interfaces.impl.logger.PluginLogger;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.text.Messages;
import org.bukkit.Bukkit;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.logging.Logger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@UltiToolsTest(UltiLogin.class)
class RuntimeCompatibilityEnableTest {
    @Autowired private UltiLogin loadedModule;
    @Autowired private LoginService loginService;
    @Autowired private Messages messages;

    private UltiLogin module() throws ReflectiveOperationException {
        UltiLogin module = mock(UltiLogin.class);
        when(module.getLogger()).thenReturn(mock(PluginLogger.class));
        var field = UltiLogin.class.getDeclaredField("messages");
        field.setAccessible(true);
        field.set(module, messages);
        when(module.registerSelf()).thenCallRealMethod();
        return module;
    }

    @Test
    void enableDoesNotReadLegacyServerVersion() throws Exception {
        UltiLogin module = module();
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
             MockedStatic<PasswordLogFilterInstaller> filters = mockStatic(PasswordLogFilterInstaller.class)) {
            bukkit.when(Bukkit::getLogger).thenReturn(Logger.getGlobal());
            assertThat(module.registerSelf()).isTrue();
            verify(module).activatePlayerLinks();
            bukkit.verify(Bukkit::getBukkitVersion, never());
        }
    }

    @Test
    void playerLinkRegistrationIsNotAPreEnableHook() throws Exception {
        assertThat(LoginService.class.getMethod("registerPlayerLinkHandler").isAnnotationPresent(PostConstruct.class))
                .isFalse();
    }

    @Test
    void acceptedModulePublishesItsOwnService() {
        assertThat(UltiTools.getInstance().getPluginManager().getPluginList()).contains(loadedModule);
        assertThat(loadedModule.getContext().getBean(LoginService.class)).isSameAs(loginService);
        assertThat(org.bukkit.event.player.PlayerJoinEvent.getHandlerList().getRegisteredListeners())
                .anyMatch(listener -> listener.getListener() instanceof com.ultikits.plugins.login.listener.LoginProtectionListener);
    }
}
