package com.ultikits.plugins.login.config;

import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

public enum ConfigTextDefaults {
    GUI_LOGIN_TITLE(LoginConfig::getGuiLoginTitle, "login.gui.enter_password", LoginConfig.SHIPPED_GUI_LOGIN_TITLE,
            "&6Enter Password"),
    GUI_REGISTER_TITLE(LoginConfig::getGuiRegisterTitle, "login.gui.set_password", LoginConfig.SHIPPED_GUI_REGISTER_TITLE,
            "&6Set Password"),
    GUI_CONFIRM_TITLE(LoginConfig::getGuiConfirmTitle, "login.gui.confirm_password", LoginConfig.SHIPPED_GUI_CONFIRM_TITLE,
            "&6Confirm Password"),
    REGISTER_PROMPT(LoginConfig::getRegisterPrompt, "login.auth.register_prompt", LoginConfig.SHIPPED_REGISTER_PROMPT,
            "&ePlease use /register <password> <confirm> to register"),
    REGISTER_PROMPT_GUI(LoginConfig::getRegisterPromptGui, "login.auth.register_prompt_gui", LoginConfig.SHIPPED_REGISTER_PROMPT_GUI,
            "&ePlease set your password in the popup"),
    LOGIN_PROMPT(LoginConfig::getLoginPrompt, "login.auth.login_prompt", LoginConfig.SHIPPED_LOGIN_PROMPT,
            "&ePlease use /login <password> to login"),
    LOGIN_PROMPT_GUI(LoginConfig::getLoginPromptGui, "login.auth.login_prompt_gui", LoginConfig.SHIPPED_LOGIN_PROMPT_GUI,
            "&ePlease enter your password in the popup"),
    REGISTER_SUCCESS(LoginConfig::getRegisterSuccess, "login.auth.register_success", LoginConfig.SHIPPED_REGISTER_SUCCESS,
            "&aRegistration successful! Welcome to the server!"),
    LOGIN_SUCCESS(LoginConfig::getLoginSuccess, "login.auth.login_success", LoginConfig.SHIPPED_LOGIN_SUCCESS,
            "&aLogin successful! Welcome back!"),
    ALREADY_LOGGED(LoginConfig::getAlreadyLogged, "login.auth.already_logged", LoginConfig.SHIPPED_ALREADY_LOGGED,
            "&eYou are already logged in!"),
    NOT_REGISTERED(LoginConfig::getNotRegistered, "login.auth.not_registered", LoginConfig.SHIPPED_NOT_REGISTERED,
            "&cYou are not registered! Please register first."),
    ALREADY_REGISTERED(LoginConfig::getAlreadyRegistered, "login.auth.already_registered", LoginConfig.SHIPPED_ALREADY_REGISTERED,
            "&cYou are already registered! Please login."),
    PASSWORD_MISMATCH(LoginConfig::getPasswordMismatch, "login.auth.password_mismatch", LoginConfig.SHIPPED_PASSWORD_MISMATCH,
            "&cPasswords do not match!"),
    PASSWORD_TOO_SHORT(LoginConfig::getPasswordTooShort, "login.auth.password_too_short", LoginConfig.SHIPPED_PASSWORD_TOO_SHORT,
            "&cPassword too short! At least {MIN} characters required."),
    PASSWORD_TOO_LONG(LoginConfig::getPasswordTooLong, "login.auth.password_too_long", LoginConfig.SHIPPED_PASSWORD_TOO_LONG,
            "&cPassword too long! Maximum {MAX} characters allowed."),
    TIMEOUT_KICK(LoginConfig::getTimeoutKick, "login.auth.timeout_kick", LoginConfig.SHIPPED_TIMEOUT_KICK,
            "&cLogin timeout! Please reconnect."),
    ACCOUNT_LOCKED(LoginConfig::getAccountLocked, "login.auth.account_locked", LoginConfig.SHIPPED_ACCOUNT_LOCKED,
            "&cToo many failed login attempts! Please try again in {TIME} seconds."),
    ATTEMPTS_REMAINING(LoginConfig::getAttemptsRemaining, "login.auth.attempts_remaining", LoginConfig.SHIPPED_ATTEMPTS_REMAINING,
            "&cWrong password! Remaining attempts: {COUNT}"),
    GUI_PASSWORD_INVALID(LoginConfig::getGuiPasswordInvalid, "login.gui.password_invalid", LoginConfig.SHIPPED_GUI_PASSWORD_INVALID,
            "&cPassword must be {LENGTH} digits!"),
    ADMIN_PASSWORD_RESET(LoginConfig::getAdminPasswordReset, "login.admin.password_reset", LoginConfig.SHIPPED_ADMIN_PASSWORD_RESET,
            "&aReset password for player {PLAYER} to: {PASSWORD}"),
    ADMIN_FORCE_LOGIN(LoginConfig::getAdminForceLogin, "login.admin.force_login", LoginConfig.SHIPPED_ADMIN_FORCE_LOGIN,
            "&aForce logged in player {PLAYER}"),
    ADMIN_UNREGISTER(LoginConfig::getAdminUnregister, "login.admin.unregister", LoginConfig.SHIPPED_ADMIN_UNREGISTER,
            "&aDeleted account for player {PLAYER}"),
    ADMIN_PLAYER_NOT_FOUND(LoginConfig::getAdminPlayerNotFound, "login.admin.player_not_found", LoginConfig.SHIPPED_ADMIN_PLAYER_NOT_FOUND,
            "&cPlayer {PLAYER} not found"),
    ADMIN_ACCOUNT_NOT_FOUND(LoginConfig::getAdminAccountNotFound, "login.admin.account_not_found", LoginConfig.SHIPPED_ADMIN_ACCOUNT_NOT_FOUND,
            "&cPlayer {PLAYER} is not registered");

    private final Function<LoginConfig, String> value;
    private final String key;
    private final List<String> legacyDefaults;

    ConfigTextDefaults(Function<LoginConfig, String> value, String key, String... legacyDefaults) {
        this.value = value;
        this.key = key;
        this.legacyDefaults = List.of(legacyDefaults);
    }

    /** Whether {@code value} is a text this module ships, which players see in their own language. */
    public static boolean isShipped(Object value) {
        return Arrays.stream(values()).anyMatch(text -> text.legacyDefaults.contains(value));
    }

    /** Require an exact shipped component so catalog overrides keep their own style. */
    public boolean matchesShippedText(LoginConfig config, Component rendered) {
        String configured = value.apply(config);
        if (configured != null && !legacyDefaults.contains(configured)) {
            return false;
        }
        return legacyDefaults.stream()
                .map(LegacyComponentSerializer.legacyAmpersand()::deserialize)
                .anyMatch(candidate -> candidate.equals(rendered));
    }

    public Component render(LoginConfig config, Messages messages, Audience recipient, Arg... args) {
        String configured = value.apply(config);
        if (configured == null || legacyDefaults.contains(configured)) {
            return messages.render(messages.key(key), recipient, args);
        }
        Component text = LegacyComponentSerializer.legacyAmpersand().deserialize(configured);
        for (Arg arg : args) {
            String replacement = switch (arg) {
                case Arg.Unparsed unparsed -> unparsed.value();
                case Arg.Numeric numeric -> numeric.value().toString();
                default -> throw new IllegalArgumentException("Unsupported argument for a legacy configuration value");
            };
            String placeholder = "{" + arg.name().toUpperCase(Locale.ROOT) + "}";
            text = text.replaceText(builder -> builder.matchLiteral(placeholder).replacement(Component.text(replacement)));
        }
        return text;
    }
}
