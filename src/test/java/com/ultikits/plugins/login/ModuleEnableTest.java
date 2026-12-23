package com.ultikits.plugins.login;

import com.ultikits.plugins.login.logging.PasswordLogFilterInstaller;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.UltiTools;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.PostConstruct;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import org.bukkit.Bukkit;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.logging.Logger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@UltiToolsTest(UltiLogin.class)
class ModuleEnableTest {
    @Autowired private UltiLogin loadedModule;
    @Autowired private LoginService loginService;

    @Test
    void enableDoesNotReadLegacyServerVersion() {
        UltiLogin module = spy(loadedModule);
        doNothing().when(module).activatePlayerLinks();
        doReturn(null).when(module).sensitiveCommandRegistry();
        doNothing().when(module).publishPlayerEmails();
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
             MockedStatic<PasswordLogFilterInstaller> filters = mockStatic(PasswordLogFilterInstaller.class)) {
            bukkit.when(Bukkit::getLogger).thenReturn(Logger.getGlobal());
            bukkit.when(Bukkit::getBukkitVersion)
                    .thenThrow(new AssertionError("Module enable read the legacy server version"));
            assertThat(module.registerSelf()).isTrue();
            verify(module).activatePlayerLinks();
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
