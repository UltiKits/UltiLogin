package com.ultikits.plugins.login.service;

import com.ultikits.plugins.login.entity.AccountData;
import com.ultikits.ultitools.exceptions.DataAccessException;
import com.ultikits.ultitools.exceptions.ErrorCode;
import com.ultikits.ultitools.interfaces.DataOperator;
import com.ultikits.ultitools.interfaces.impl.logger.PluginLogger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.SocketTimeoutException;
import java.sql.SQLException;
import java.sql.SQLRecoverableException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@code AccountWrites#update} is the one way this module writes an account row (UltiKits/UltiLogin#47):
 * a count of 0 and the wrapped {@link IllegalAccessException} are failures that are logged and returned as
 * {@code false}; every other storage failure propagates, reported by its error types and codes.
 */
@DisplayName("AccountWrites (#47)")
class AccountWritesTest {

    @SuppressWarnings("unchecked")
    private final DataOperator<AccountData> operator = mock(DataOperator.class);
    private final PluginLogger logger = mock(PluginLogger.class);
    private final AccountData account = new AccountData();

    @Test
    @DisplayName("one stored row written: true, nothing logged")
    void rowWritten() {
        when(operator.updateCounted(account)).thenReturn(1);

        assertThat(AccountWrites.update(operator, logger, account, "FAILED", "ROW GONE")).isTrue();

        verifyNoInteractions(logger);
    }

    @Test
    @DisplayName("no stored row matched: false, the caller's line followed by the reason is logged")
    void rowGone() {
        when(operator.updateCounted(account)).thenReturn(0);

        assertThat(AccountWrites.update(operator, logger, account, "FAILED", "ROW GONE")).isFalse();

        verify(logger).error("FAILED: ROW GONE");
    }

    @Test
    @DisplayName("the IllegalAccessException the framework wraps: false, the caller's line and the error types are logged")
    void unreadableEntity() {
        IllegalAccessException cause = new IllegalAccessException("no access");
        when(operator.updateCounted(account)).thenThrow(
                new DataAccessException(ErrorCode.DATA_ENTITY_INVALID, "Failed to access entity fields", cause));

        assertThat(AccountWrites.update(operator, logger, account, "FAILED", "ROW GONE")).isFalse();

        verify(logger).error("FAILED: DataAccessException ULTI-3007 > IllegalAccessException");
        verify(logger, never()).error("FAILED: ROW GONE");
    }

    @Test
    @DisplayName("any other storage failure propagates with its error code, types and SQL codes, and nothing else")
    void otherStorageFailurePropagates() {
        SQLException statement = new SQLException("statement text", "08S01", 0);
        statement.setNextException(new SQLRecoverableException("driver text", "08S01", 1159, new SocketTimeoutException("socket text")));
        DataAccessException failure = new DataAccessException(ErrorCode.DATA_PERSISTENCE_FAILED, "storage text", statement);
        failure.addSuppressed(new IllegalStateException("cleanup text"));
        when(operator.updateCounted(any(AccountData.class))).thenThrow(failure);

        assertThatThrownBy(() -> AccountWrites.update(operator, logger, account, "FAILED", "ROW GONE"))
                .isInstanceOfSatisfying(DataAccessException.class, report -> {
                    assertThat(report.getErrorCode()).isEqualTo(ErrorCode.DATA_PERSISTENCE_FAILED);
                    assertThat(report.getSuppressed()).isEmpty();
                    assertThat(report.getStackTrace()).isEqualTo(failure.getStackTrace());
                })
                .hasNoCause()
                .hasMessage("Account update reported a storage error (DataAccessException ULTI-3002 > SQLException SQLState=08S01 code=0"
                        + " > SQLRecoverableException SQLState=08S01 code=1159 > SocketTimeoutException)"
                        + "; the change may or may not have been saved");

        verifyNoInteractions(logger);
    }

    @Test
    @DisplayName("a failure of another type is reported the same way; a read claims nothing about a change")
    void otherTypes() {
        when(operator.updateCounted(account)).thenThrow(new IllegalStateException("closed text"));
        assertThatThrownBy(() -> AccountWrites.update(operator, logger, account, "FAILED", "ROW GONE"))
                .isInstanceOf(DataAccessException.class).hasNoCause()
                .hasMessage("Account update reported a storage error (IllegalStateException); the change may or may not have been saved");

        when(operator.query()).thenThrow(new IllegalStateException("closed text"));
        assertThatThrownBy(() -> AccountWrites.find(operator, "player_name", "Steve"))
                .isInstanceOf(DataAccessException.class).hasNoCause()
                .hasMessage("Account read reported a storage error (IllegalStateException)");
    }
}
