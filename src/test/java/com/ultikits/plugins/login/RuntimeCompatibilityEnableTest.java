package com.ultikits.plugins.login;

import com.ultikits.plugins.login.logging.PasswordLogFilterInstaller;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.UltiTools;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.PostConstruct;
import com.ultikits.ultitools.interfaces.impl.logger.PluginLogger;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginDescriptionFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

import java.nio.file.Files;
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
        when(module.refusesUnsupportedRuntime()).thenCallRealMethod();
        return module;
    }

    private org.bukkit.plugin.PluginManager runtime(MockedStatic<Bukkit> bukkit, String minecraft, String framework) {
        org.bukkit.plugin.PluginManager plugins = mock(org.bukkit.plugin.PluginManager.class);
        Plugin core = mock(Plugin.class);
        when(core.getDescription()).thenReturn(new PluginDescriptionFile("UltiTools", framework, "example.Core"));
        when(plugins.getPlugin("UltiTools")).thenReturn(core);
        bukkit.when(Bukkit::getBukkitVersion).thenReturn(minecraft);
        bukkit.when(Bukkit::getPluginManager).thenReturn(plugins);
        bukkit.when(Bukkit::getLogger).thenReturn(Logger.getLogger("runtime-compatibility-test"));
        return plugins;
    }

    @Test
    void refusesBeforeAnyModuleActivation() throws Exception {
        UltiLogin module = module();
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
             MockedStatic<PasswordLogFilterInstaller> filters = mockStatic(PasswordLogFilterInstaller.class)) {
            org.bukkit.plugin.PluginManager plugins = runtime(bukkit, "1.20.6-R0.1-SNAPSHOT", "6.3.1-SNAPSHOT");
            assertThat(module.registerSelf()).isFalse();
            verify(plugins).getPlugin("UltiTools");
            verifyNoMoreInteractions(plugins);
            bukkit.verify(() -> Bukkit.getScheduler(), never());
            verify(module.getLogger()).error(render("login.log.runtime_incompatible", "1.20.6-R0.1-SNAPSHOT", "6.3.1-SNAPSHOT"));
            verify(module.getLogger(), never()).info(anyString());
            verify(module, never()).sensitiveCommandRegistry();
            verify(module, never()).activatePlayerLinks();
            verify(module, never()).registerEquipmentSwapProtection();
            // UltiKits/UltiLogin#85's old-event fallback hooks (mount, pick-item, open-sign) stay off too.
            verify(module, never()).registerVersionedProtections();
            // Order: the gate runs first and nothing hook-related follows it on refusal.
            org.mockito.InOrder order = inOrder(module);
            order.verify(module).refusesUnsupportedRuntime();
            order.verify(module, never()).activatePlayerLinks();
            order.verify(module, never()).registerVersionedProtections();
            order.verify(module, never()).registerEquipmentSwapProtection();
            verify(module, never()).getConfig(any(Class.class));
            filters.verifyNoInteractions();
        }
    }

    @Test
    void refusalMessageUsesChineseCatalogue() throws Exception {
        var core = UltiTools.getInstance();
        var config = core.getDataFolder().toPath().resolve("config.yml");
        byte[] previous = Files.readAllBytes(config);
        try {
            var changed = YamlConfiguration.loadConfiguration(config.toFile());
            changed.set("language", "zh");
            changed.set("fallback-language", "zh");
            changed.save(config.toFile());
            core.reloadPluginsAndReport();
            UltiLogin module = module();
            try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
                runtime(bukkit, "1.19.2", "6.3.0");
                assertThat(module.registerSelf()).isFalse();
                String expected = render("login.log.runtime_incompatible", "1.19.2", "6.3.0");
                assertThat(expected).contains("请更新 UltiTools").contains("1.19.2", "6.3.0");
                verify(module.getLogger()).error(expected);
                verify(module, never()).activatePlayerLinks();
                verify(module, never()).registerVersionedProtections();
                verify(module, never()).registerEquipmentSwapProtection();
            }
        } finally {
            Files.write(config, previous);
            core.reloadPluginsAndReport();
        }
    }

    @Test
    void unknownVersionWarnsAndStillEnables() throws Exception {
        UltiLogin module = module();
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
             MockedStatic<PasswordLogFilterInstaller> filters = mockStatic(PasswordLogFilterInstaller.class)) {
            runtime(bukkit, "unknown", "6.3.0");
            assertThat(module.registerSelf()).isTrue();
            verify(module.getLogger()).warn(render("login.log.runtime_unknown", "unknown", "6.3.0"));
            verify(module).activatePlayerLinks();
        }
    }

    @Test
    void allowedVersionKeepsActivation() throws Exception {
        UltiLogin module = module();
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
             MockedStatic<PasswordLogFilterInstaller> filters = mockStatic(PasswordLogFilterInstaller.class)) {
            runtime(bukkit, "26.3.build.258-stable", "7.1.0");
            assertThat(module.registerSelf()).isTrue();
            verify(module).activatePlayerLinks();
            verify(module.getLogger(), never()).error(anyString());
            verify(module.getLogger(), never()).warn(anyString());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"6.4.0", "6.4.0-SNAPSHOT"})
    void oldServerWithCompatibleFrameworkActivatesBothHooks(String framework) throws Exception {
        UltiLogin module = module();
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
             MockedStatic<PasswordLogFilterInstaller> filters = mockStatic(PasswordLogFilterInstaller.class)) {
            runtime(bukkit, "1.19.2-R0.1-SNAPSHOT", framework);
            assertThat(module.registerSelf()).isTrue();
            org.mockito.InOrder hooks = inOrder(module);
            hooks.verify(module).refusesUnsupportedRuntime();
            hooks.verify(module).activatePlayerLinks();
            hooks.verify(module).registerVersionedProtections();
            hooks.verify(module).registerEquipmentSwapProtection();
            verify(module.getLogger(), never()).error(anyString());
            verify(module.getLogger(), never()).warn(anyString());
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

    private String render(String key, String server, String framework) {
        return PlainTextComponentSerializer.plainText().serialize(messages.render(messages.key(key), Audience.empty(),
                Arg.string("server", server), Arg.string("framework", framework)));
    }
}
