package com.ultikits.plugins.login.commands;

import com.ultikits.plugins.login.entity.AccountData;
import com.ultikits.plugins.login.service.LoginService;
import com.ultikits.ultitools.interfaces.DataOperator;

import java.lang.reflect.Field;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

final class AccountWriteFault implements AutoCloseable {
    private final Field field;
    private final LoginService service;
    private final DataOperator<AccountData> original;
    private final DataOperator<AccountData> fault;

    @SuppressWarnings("unchecked")
    AccountWriteFault(LoginService service) throws ReflectiveOperationException {
        this.service = service;
        field = LoginService.class.getDeclaredField("dataOperator");
        field.setAccessible(true);
        original = (DataOperator<AccountData>) field.get(service);
        fault = spy(original);
        doReturn(0).when(fault).updateCounted(any(AccountData.class));
        field.set(service, fault);
    }

    void assertWriteAttempted() {
        verify(fault).updateCounted(any(AccountData.class));
    }

    @Override
    public void close() throws IllegalAccessException {
        field.set(service, original);
    }
}
