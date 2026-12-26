package com.ultikits.plugins.login.service;

import com.ultikits.plugins.login.entity.AccountData;
import com.ultikits.ultitools.abstracts.UltiToolsPlugin;
import com.ultikits.ultitools.interfaces.DataOperator;
import com.ultikits.ultitools.text.Arg;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.BiFunction;
import java.util.function.LongSupplier;

/**
 * The one place that stores a new account. It pauses registration while this server has had accounts and the storage
 * holds none, so that players do not register a second account while the first one cannot be read for a time.
 * <p>
 * The file {@value #FILE_NAME} in the module's folder notes that the server has had accounts. The state is read each
 * time, so registration works again as soon as the accounts are back or the file is deleted. A read that fails is a
 * storage error for the caller and never counts as an empty storage. Server thread only.
 */
final class RegistrationGate {
    static final String FILE_NAME = "accounts-exist.txt";
    private static final long REPORT_INTERVAL = 60_000L;

    private final UltiToolsPlugin plugin;
    private final BiFunction<String, Arg[], String> logText;
    private final LongSupplier clock;
    /** {@code null} without a module folder; registration is never paused then. */
    private final Path file;
    private Long lastReport;
    private boolean writeFailureReported;
    private boolean deleteFailureReported;

    RegistrationGate(UltiToolsPlugin plugin, BiFunction<String, Arg[], String> logText, LongSupplier clock) {
        this.plugin = plugin;
        this.logText = logText;
        this.clock = clock;
        String folder = plugin.getResourceFolderPath();
        this.file = folder == null ? null : Path.of(folder, FILE_NAME).toAbsolutePath().normalize();
    }

    /**
     * Stores {@code account} unless registration is paused.
     *
     * @return {@code false} when registration is paused, and then nothing is stored
     */
    boolean insert(DataOperator<AccountData> operator, AccountData account) {
        if (paused(operator)) {
            return false;
        }
        AccountWrites.insert(operator, account);
        writeFile();
        return true;
    }

    /** Whether registration is paused; the console is told at most once a minute. */
    boolean paused(DataOperator<AccountData> operator) {
        if (!noted() || AccountWrites.any(operator)) {
            return false;
        }
        long now = clock.getAsLong();
        if (lastReport == null || now - lastReport >= REPORT_INTERVAL) {
            lastReport = now;
            for (String key : new String[]{"login.log.registration_paused", "login.log.registration_paused_storage",
                    "login.log.registration_paused_cleared", "login.log.registration_paused_copied"}) {
                plugin.getLogger().error(text(key));
            }
        }
        return true;
    }

    /** At start: notes existing accounts, or tells the console that registration is paused. */
    void started(DataOperator<AccountData> operator) {
        checkAccounts(() -> {
            if (!paused(operator) && !noted() && AccountWrites.any(operator)) {
                writeFile();
            }
        });
    }

    /** After an administrator deleted an account: the file goes with the last one. */
    void accountDeleted(DataOperator<AccountData> operator) {
        checkAccounts(() -> {
            if (noted() && !AccountWrites.any(operator)) {
                deleteFile();
            }
        });
    }

    /** A storage error here is only reported: neither the start nor the deletion depends on the check. */
    private void checkAccounts(Runnable check) {
        try {
            check.run();
        } catch (RuntimeException e) {
            plugin.getLogger().error(text("login.log.accounts_check_failed", Arg.string("error", String.valueOf(e.getMessage()))));
        }
    }

    private boolean noted() {
        return file != null && Files.exists(file);
    }

    private void writeFile() {
        if (file == null || noted()) {
            return;
        }
        try (InputStream text = RegistrationGate.class.getResourceAsStream("/notes/" + FILE_NAME)) {
            Files.createDirectories(file.getParent());
            Files.write(file, text.readAllBytes());
        } catch (IOException e) {
            if (!writeFailureReported) {
                writeFailureReported = true;
                plugin.getLogger().error(text("login.log.accounts_file_write_failed", Arg.string("error", e.toString())));
            }
        }
    }

    private void deleteFile() {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            if (!deleteFailureReported) {
                deleteFailureReported = true;
                plugin.getLogger().error(text("login.log.accounts_file_delete_failed", Arg.string("error", e.toString())));
            }
        }
    }

    private String text(String key, Arg... more) {
        Arg[] args = java.util.Arrays.copyOf(more, more.length + 1);
        args[more.length] = Arg.string("file", String.valueOf(file));
        return logText.apply(key, args);
    }
}
