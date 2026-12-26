package com.ultikits.plugins.login.service;

import com.ultikits.plugins.login.entity.AccountData;
import com.ultikits.ultitools.entities.Comparison;
import com.ultikits.ultitools.entities.WhereCondition;
import com.ultikits.ultitools.exceptions.DataAccessException;
import com.ultikits.ultitools.exceptions.ErrorCode;
import com.ultikits.ultitools.interfaces.DataOperator;
import com.ultikits.ultitools.interfaces.impl.logger.PluginLogger;

import java.sql.SQLException;
import java.util.List;
import java.util.function.Supplier;

/**
 * The one way this module reads and writes account rows (UltiKits/UltiLogin#47).
 * <p>
 * {@code DataOperator#update(T)} writes nothing and returns normally when the stored row has gone, for
 * example because another server on a shared database ran {@code /logadmin unregister} between this
 * module's read and its write. {@link DataOperator#updateCounted} returns {@code 0} then, and this
 * helper turns that into the failure a thrown write already is: the caller's own error line followed by
 * a reason, and {@code false}, so each caller keeps the return value it has for a failed write.
 * <p>
 * 账号行的唯一写入方式：存储的行已不存在时（例如共用数据库的另一台服务器恰好在读写之间删除了账号），
 * 写入落空；这里把落空当作失败处理，而不是当作已写成功。
 * <p>
 * Every storage failure leaves here as one {@link DataAccessException} in a fixed report format: the operation, the
 * error types and their codes.
 */
final class AccountWrites {

    private AccountWrites() {
    }

    /** The account rows whose {@code column} equals {@code value}. */
    static List<AccountData> find(DataOperator<AccountData> operator, String column, String value) {
        return run("read", () -> operator.query().where(column).eq(value).list());
    }

    /**
     * Whether the storage holds at least one account. Reads one row on every storage type. The condition holds for
     * every row; without one, {@code page} answers nothing on JSON storage.
     */
    static boolean any(DataOperator<AccountData> operator) {
        var everyRow = WhereCondition.builder().column("id").comparison(Comparison.STARTSWITH).value("").build();
        return run("read", () -> !operator.page(1, 1, everyRow).isEmpty());
    }

    static void insert(DataOperator<AccountData> operator, AccountData account) {
        run("insert", () -> {
            operator.insert(account);
            return null;
        });
    }

    static void delete(DataOperator<AccountData> operator, String id) {
        run("delete", () -> {
            operator.delById(id);
            return null;
        });
    }

    /** Runs one storage operation on the account table and reports its failure by type and code. */
    static <R> R run(String operation, Supplier<R> action) {
        try {
            return action.get();
        } catch (RuntimeException e) {
            throw report(operation, e);
        }
    }

    private static DataAccessException report(String operation, RuntimeException failure) {
        // A lost connection or a timeout can hide a write that was stored, so a write's outcome is not claimed.
        String outcome = "read".equals(operation) ? "" : "; the change may or may not have been saved";
        ErrorCode code = failure instanceof DataAccessException known ? known.getErrorCode() : ErrorCode.DATA_OPERATION_FAILED;
        var report = new DataAccessException(code,
                "Account " + operation + " reported a storage error (" + codes(failure) + ")" + outcome);
        report.setStackTrace(failure.getStackTrace());
        return report;
    }

    /** The error types from {@code failure} down to the driver's own, with their codes. */
    private static String codes(Throwable failure) {
        var codes = new StringBuilder(failure.getClass().getSimpleName());
        Throwable current = failure;
        for (int depth = 0; depth < 8; depth++) {
            Throwable next = current.getCause();
            if (current instanceof DataAccessException known) {
                codes.append(' ').append(known.getErrorCode().getFormattedCode());
            }
            if (current instanceof SQLException sql) {
                codes.append(" SQLState=").append(sql.getSQLState()).append(" code=").append(sql.getErrorCode());
                next = sql.getNextException() == null ? next : sql.getNextException();
            }
            if (next == null) {
                break;
            }
            codes.append(" > ").append(next.getClass().getSimpleName());
            current = next;
        }
        return codes.toString();
    }

    /**
     * Writes {@code account} by its id.
     *
     * @param operator       the account table's operator
     * @param logger         where a failed write is reported
     * @param account        the account row to write, as read
     * @param failureLine    the caller's own error line, already translated
     * @param rowGoneReason  why a write that matched no row is reported, already translated
     * @return {@code true} when one stored row was written; {@code false} when the row no longer exists or
     *         the entity's fields could not be read (both logged)
     */
    static boolean update(DataOperator<AccountData> operator, PluginLogger logger, AccountData account,
                          String failureLine, String rowGoneReason) {
        try {
            if (operator.updateCounted(account) > 0) {
                return true;
            }
            logger.error(failureLine + ": " + rowGoneReason);
            return false;
        } catch (RuntimeException e) {
            // updateCounted wraps the IllegalAccessException that update(T) declares; that is the failure
            // every site caught before, and it is handled the same way. Any other storage failure
            // propagated before and still does.
            if (e instanceof DataAccessException && e.getCause() instanceof IllegalAccessException) {
                logger.error(failureLine + ": " + codes(e));
                return false;
            }
            throw report("update", e);
        }
    }
}
