package com.ultikits.plugins.login.service;

import com.ultikits.plugins.login.entity.AccountData;
import com.ultikits.ultitools.interfaces.impl.data.json.SimpleJsonDataOperator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Collection;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.withSettings;

/** The question whether there is an account, on JSON storage; {@code RegistrationPauseTest} asks it on SQLite. */
@DisplayName("whether the JSON storage holds an account")
class AnyAccountTest {

    @Test
    @DisplayName("is answered from one row")
    @SuppressWarnings("unchecked")
    void oneRow(@TempDir Path folder) {
        var accounts = new SimpleJsonDataOperator<>(folder.resolve("accounts").toString(), AccountData.class);
        var rows = new AtomicInteger();
        SimpleJsonDataOperator<AccountData> counted = mock(SimpleJsonDataOperator.class,
                withSettings().spiedInstance(accounts).defaultAnswer(call -> {
                    Object result = call.callRealMethod();
                    if (result instanceof Collection<?> read) {
                        rows.accumulateAndGet(read.size(), Math::max);
                    }
                    return result;
                }));

        assertThat(AccountWrites.any(counted)).isFalse();
        for (int i = 0; i < 5; i++) {
            var account = new AccountData();
            account.setPlayerName("Player" + i);
            accounts.insert(account);
        }
        assertThat(AccountWrites.any(counted)).isTrue();
        assertThat(rows).hasValue(1);
    }
}
