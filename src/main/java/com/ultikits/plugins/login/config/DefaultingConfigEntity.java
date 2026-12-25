package com.ultikits.plugins.login.config;

import com.google.gson.JsonObject;
import com.ultikits.plugins.login.util.LoginText;
import com.ultikits.ultitools.abstracts.AbstractConfigEntity;
import com.ultikits.ultitools.abstracts.UltiToolsPlugin;
import com.ultikits.ultitools.annotations.ConfigEntry;
import com.ultikits.ultitools.exceptions.ConfigurationException;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * A configuration file whose wrong values do not cost the server this module (UltiKits/UltiLogin#133).
 * <p>
 * The framework refuses a module when a value in its file breaks the {@code @Range}, {@code @NotEmpty} or other
 * constraint declared on the setting, and players are then not asked to log in. Every configuration class of this
 * module extends this one instead: at start-up each such value is replaced, in memory only, by the setting's built-in
 * default, and the module names it in one console warning ({@link #warnAboutReplacedValues}). A constraint added to a
 * setting later is covered without further code, because the framework's own check decides which values are wrong.
 * <p>
 * A reload still refuses a file with a wrong value and keeps the values in use. The refusal names the keys and says
 * that the next start would use their defaults.
 * <p>
 * The file is never changed. The framework treats a field that differs from the file as an unsaved change made by the
 * module, so the values read are put back whenever it compares the two: during {@link #save()} and {@link #reload()},
 * and before the module is unloaded ({@link #restoreValuesAsRead()}).
 */
public abstract class DefaultingConfigEntity extends AbstractConfigEntity {

    /** One setting that runs on its built-in default because the value in the file is wrong. */
    private record Replacement(Field field, Object written, Object fallback) {
        String key() {
            String path = field.getAnnotation(ConfigEntry.class).path();
            return path.isEmpty() ? field.getName() : path;
        }
    }

    private final List<Replacement> replaced = new ArrayList<>();
    /** The file as the start-up read it; a key that differs from it since was set through the panel. */
    private JsonObject fileAtStart;
    private boolean started;
    private boolean reloading;

    protected DefaultingConfigEntity(String configFilePath) {
        super(configFilePath);
    }

    /**
     * Start-up replaces wrong values; a reload is refused in the module's own words; a panel edit keeps the framework's
     * refusal.
     */
    @Override
    protected void validateFields() {
        try {
            super.validateFields();
        } catch (ConfigurationException refused) {
            if (started && !reloading) {
                throw refused;
            }
            List<Replacement> wrong = replaceWrongValues();
            super.validateFields();
            if (started) {
                throw reloadRefusal(wrong, refused);
            }
            replaced.addAll(wrong);
        }
    }

    /**
     * Leaves every setting on the value read where the framework accepts it, and on the built-in default where it does
     * not. Starting from the defaults, the values read are put in one at a time, so each refusal is about one setting.
     */
    private List<Replacement> replaceWrongValues() {
        AbstractConfigEntity shipped = shippedDefaults();
        Map<Field, Object> read = new LinkedHashMap<>();
        for (Field field : settings()) {
            read.put(field, get(field, this));
            set(field, get(field, shipped));
        }
        List<Replacement> wrong = new ArrayList<>();
        read.forEach((field, value) -> {
            Object fallback = get(field, this);
            set(field, value);
            try {
                super.validateFields();
            } catch (ConfigurationException refused) {
                set(field, fallback);
                wrong.add(new Replacement(field, value, fallback));
            }
        });
        return wrong;
    }

    /** Runs after a successful start-up read and after a successful reload, which leaves nothing replaced. */
    @Override
    protected void notifyChangeListeners() {
        if (started) {
            replaced.clear();
        }
        started = true;
        fileAtStart = replaced.isEmpty() ? null : toJsonObject();
        super.notifyChangeListeners();
    }

    @Override
    public void reload() throws IOException {
        synchronized (this) {
            reloading = true;
            restoreValuesAsRead();
            try {
                super.reload();
            } finally {
                useFallbacks();
                reloading = false;
            }
        }
    }

    @Override
    public void save() throws IOException {
        synchronized (this) {
            restoreValuesAsRead();
            try {
                super.save();
            } finally {
                useFallbacks();
            }
        }
    }

    /** Puts the wrong values back into the fields, so that the framework finds no change made by this module. */
    public void restoreValuesAsRead() {
        synchronized (this) {
            // A setting the operator has corrected in the panel since then holds the panel's value and is left alone.
            replaced.removeIf(value -> !Objects.equals(fileAtStart.get(value.key()), toJsonObject().get(value.key())));
            replaced.forEach(value -> set(value.field(), value.written()));
        }
    }

    private void useFallbacks() {
        replaced.forEach(value -> set(value.field(), value.fallback()));
    }

    /**
     * Emits one warning for each value the start-up replaced, naming the file, the key, the value written and what is
     * used instead.
     *
     * @param warn     where to send each warning, normally the module logger's warn method
     * @param messages the module's message catalogue
     */
    public void warnAboutReplacedValues(Consumer<String> warn, Messages messages) {
        for (Replacement value : replaced) {
            warn.accept(LoginText.serverPlain(messages, "login.log.config_value_replaced",
                    Arg.string("file", getConfigFilePath()), Arg.string("key", value.key()),
                    Arg.string("value", shown(value.written())),
                    Arg.string("default", ConfigTextDefaults.isShipped(value.fallback())
                            ? LoginText.serverPlain(messages, "login.log.config_built_in_text")
                            : shown(value.fallback()))));
        }
    }

    private ConfigurationException reloadRefusal(List<Replacement> wrong, ConfigurationException refused) {
        UltiToolsPlugin module = getUltiToolsPlugin();
        Messages messages = module == null ? null : module.getBeanRegistry().getBean(Messages.class);
        if (messages == null) {
            return refused;
        }
        String values = wrong.stream().map(value -> value.key() + ": " + shown(value.written()))
                .collect(Collectors.joining(", "));
        return new ConfigurationException(refused.getErrorCode(), LoginText.serverPlain(messages,
                "login.log.config_reload_refused", Arg.string("file", getConfigFilePath()), Arg.string("value", values)),
                refused);
    }

    /** Text is quoted, so that an empty value is visible. */
    private static String shown(Object value) {
        return value instanceof String text ? '"' + text.replaceAll("\\p{Cntrl}", " ") + '"' : String.valueOf(value);
    }

    private AbstractConfigEntity shippedDefaults() {
        try {
            return getClass().getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw ConfigurationException.unconstructable(getClass().getName(), e);
        }
    }

    private List<Field> settings() {
        List<Field> fields = new ArrayList<>();
        for (Class<?> type = getClass(); type != DefaultingConfigEntity.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (field.isAnnotationPresent(ConfigEntry.class)) {
                    field.setAccessible(true);
                    fields.add(field);
                }
            }
        }
        return fields;
    }

    private static Object get(Field field, AbstractConfigEntity from) {
        try {
            return field.get(from);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private void set(Field field, Object value) {
        try {
            field.set(this, value);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
