package com.ultikits.plugins.login;

import com.ultikits.plugins.login.config.DefaultingConfigEntity;
import com.ultikits.plugins.login.config.LoginConfig;
import com.ultikits.plugins.login.config.RemovedConfigKeys;
import com.ultikits.plugins.login.logging.CloudSensitiveCommands;
import com.ultikits.plugins.login.logging.PasswordCommandMask;
import com.ultikits.plugins.login.logging.PasswordLogFilterInstaller;
import com.ultikits.plugins.login.util.LoginText;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.UltiTools;
import com.ultikits.ultitools.abstracts.UltiToolsPlugin;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.UltiToolsModule;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.websocket.SensitiveCommandRegistry;

import java.io.File;

/**
 * UltiLogin - Player login and registration system.
 * <p>
 * Features:
 * - Player registration with password
 * - Login authentication
 * - Session persistence by IP
 * - Movement/action restriction before login
 * - Auto-kick on login timeout
 * </p>
 * <p>
 * Reload is performed by the framework's final {@code reloadSelf()}, which re-reads
 * {@code login.yml} into {@code LoginConfig} (UltiKits/UltiLogin#13, #29). The {@link #onReload()}
 * hook adds only the removed-key warning (UltiKits/UltiLogin#23).
 * </p>
 * <p>
 * On enable the module installs a filter on the server's Log4j root logger that masks the
 * arguments of its password commands in the console, {@code logs/latest.log} and the framework's
 * panel log mirror ({@link PasswordLogFilterInstaller}); {@link #onUnregister()} removes it.
 * It also registers every argument-taking command with UltiTools-API 6.3.1's sensitive-command
 * registry, so their arguments are redacted in everything the framework sends to UltiCloud
 * ({@link CloudSensitiveCommands}).
 * </p>
 *
 * @author wisdomme
 * @version 1.0.0
 */
@UltiToolsModule(scanBasePackages = {"com.ultikits.plugins.login"})
public class UltiLogin extends UltiToolsPlugin {

    @Autowired
    private Messages messages;

    private String logText(String key, Arg... args) {
        return LoginText.serverPlain(messages, key, args);
    }

    void activatePlayerLinks() {
        LoginService loginService = getBeanRegistry().getBean(LoginService.class);
        loginService.registerPlayerLinkHandler();
        loginService.checkStoredAccounts();
    }

    @Override
    public boolean registerSelf() {
        activatePlayerLinks();
        getLogger().info(logText("login.auth.login_enabled"));
        registerSensitiveCommands();
        installPasswordLogFilter();
        // Deleting a key from LoginConfig does nothing to the operator's existing file, so tell
        // them about any key this version no longer reads (UltiKits/UltiLogin#23).
        warnAboutRemovedConfigKeys();
        warnAboutReplacedConfigValues();
        warnAboutUnusableLockoutType();
        warnAboutContradictingPasswordLengths();
        return true;
    }

    /**
     * Runs after the framework has re-read {@code login.yml}, on every reload of this module -- a bare
     * {@code /ul reload} as well as {@code /ul reload UltiLogin}. Repeats the removed-key warning, so
     * an operator who edits a key this version no longer reads and reloads is told it has no effect.
     */
    @Override
    protected void onReload() {
        warnAboutRemovedConfigKeys();
        warnAboutUnusableLockoutType();
        warnAboutContradictingPasswordLengths();
    }

    /**
     * Removes the password log filter, so a disabled module leaves no filter behind and the next
     * enable installs exactly one again. Runs before the framework unregisters this module's commands.
     */
    @Override
    protected void onUnregister() {
        // Otherwise the framework reports the defaults used for wrong values as changes that were never saved.
        getConfigs(DefaultingConfigEntity.class).forEach(DefaultingConfigEntity::restoreValuesAsRead);
        String problem = PasswordLogFilterInstaller.uninstall();
        if (problem != null) {
            getLogger().warn(logText("login.log.password_filter_removal_failed", Arg.string("reason", problem)));
        }
    }

    /**
     * Registers this module's argument-taking commands with the framework's sensitive-command
     * registry, so their arguments never reach UltiCloud. Idempotent, so a reload is harmless; the
     * framework has no unregister, so {@link #onUnregister()} has nothing to undo. No guard is
     * needed: the {@code api-version} in {@code plugin.yml} makes an older framework refuse this
     * module before it enables, and every accepted framework has the registry.
     */
    private void registerSensitiveCommands() {
        CloudSensitiveCommands.registerWith(sensitiveCommandRegistry());
    }

    /**
     * Masks the password arguments of this module's commands in the server log (Paper logs every
     * player command line). A server without a usable Log4j Core gets a warning and runs unmasked,
     * as before this filter existed; the module itself still enables.
     */
    private void installPasswordLogFilter() {
        String problem = PasswordLogFilterInstaller.install(PasswordCommandMask.forModuleCommands());
        if (problem != null) {
            getLogger().warn(logText("login.log.password_filter_unavailable", Arg.string("reason", problem)));
        }
    }

    /**
     * Names every configuration value that is out of range or empty and was replaced by its built-in default
     * (UltiKits/UltiLogin#133). Start-up only: a reload with such a value is refused as a whole.
     */
    private void warnAboutReplacedConfigValues() {
        getConfigs(DefaultingConfigEntity.class)
                .forEach(config -> config.warnAboutReplacedValues(getLogger()::warn, messages));
    }

    /**
     * Names a {@code security.lockout-type} the module cannot use, with the value as written and the
     * default it falls back to (UltiKits/UltiLogin#37). The lockout itself already applies the
     * default ({@link LoginConfig#lockoutTypeOrDefault}); this only tells the operator.
     */
    private void warnAboutUnusableLockoutType() {
        LoginConfig config = getConfig(LoginConfig.class);
        if (config == null || LoginConfig.isUsableLockoutType(config.getLockoutType())) {
            return;
        }
        getLogger().warn(logText("login.log.unusable_lockout_type",
                Arg.string("file", LoginConfig.CONFIG_FILE), Arg.string("key", "security.lockout-type"),
                Arg.string("value", String.valueOf(config.getLockoutType())),
                Arg.string("default", LoginConfig.LOCKOUT_TYPE_DEFAULT)));
    }

    /**
     * Names {@code password.min-length} and {@code password.max-length} when the minimum is above the maximum: each is
     * valid in its own range, but together they refuse every command-mode password (UltiKits/UltiLogin#135). Only a
     * warning; the values stay as written.
     */
    private void warnAboutContradictingPasswordLengths() {
        LoginConfig config = getConfig(LoginConfig.class);
        if (config == null || config.getMinPasswordLength() <= config.getMaxPasswordLength()) {
            return;
        }
        getLogger().warn(logText("login.log.password_lengths_contradict", Arg.string("file", LoginConfig.CONFIG_FILE),
                Arg.number("min", config.getMinPasswordLength()), Arg.number("max", config.getMaxPasswordLength())));
    }

    private void warnAboutRemovedConfigKeys() {
        // Advisory only: this runs on the enable path of the module whose absence means nobody is
        // asked to log in, so nothing it throws may cost the module its enable or its reload.
        try {
            RemovedConfigKeys.warnAboutLeftovers(operatorConfigFile(), getLogger()::warn, messages);
        } catch (RuntimeException e) {
            getLogger().warn(e, logText("login.log.removed_key_check_failed", Arg.string("file", LoginConfig.CONFIG_FILE)));
        }
    }

    /**
     * The path of this module's configuration file, relative to its folder -- read from
     * {@link LoginConfig#CONFIG_FILE}, the same constant that entity binds, never a copy of it.
     * Package-private so a test can require the two to be equal.
     *
     * @return {@code config/login.yml}
     */
    String operatorConfigPath() {
        return LoginConfig.CONFIG_FILE;
    }

    /**
     * The operator's own copy of this module's configuration file.
     * <p>
     * A seam, package-private on purpose. {@code UltiToolsPlugin#getConfigFile} is {@code protected}
     * and {@code final}, so a test in this package can neither call it nor stub it, and a mocked
     * plugin returns {@code null} from it -- which means that without this method the removed-key
     * check's wiring could not be asserted at all, only its predicate.
     *
     * @return the file {@code config/login.yml} resolves to for this installation
     */
    File operatorConfigFile() {
        return getConfigFile(operatorConfigPath());
    }

    /**
     * The framework's sensitive-command registry.
     * <p>
     * A seam, package-private on purpose, like {@link #operatorConfigFile()}: a mocked plugin returns
     * {@code null} from it, which {@link CloudSensitiveCommands#registerWith} ignores, so tests that
     * enable a mocked module need no static mock of {@code UltiTools}.
     *
     * @return {@code UltiTools.getInstance().getSensitiveCommandRegistry()}
     */
    SensitiveCommandRegistry sensitiveCommandRegistry() {
        return UltiTools.getInstance().getSensitiveCommandRegistry();
    }
}
