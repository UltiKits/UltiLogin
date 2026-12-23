package com.example.mailconsumer;

import com.ultikits.plugins.login.api.PlayerEmails;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The README's caller must keep working on a server that has no UltiLogin JAR at all. */
class MissingUltiLoginTest {
    @Test
    void callerFallsBackWhenTheContractTypeDoesNotExist() throws Exception {
        var withoutUltiLogin = new WithoutUltiLogin();
        assertThatThrownBy(() -> withoutUltiLogin.loadClass(PlayerEmails.class.getName()))
                .as("control: the type is missing").isInstanceOf(ClassNotFoundException.class);

        Class<?> caller = withoutUltiLogin.loadClass(RegisteredMailboxes.class.getName());
        assertThat(caller.getClassLoader()).isSameAs(withoutUltiLogin);
        // What a component scanner does to each class of a module.
        for (Class<?> type : new Class<?>[]{caller, caller.getDeclaredClasses()[0]}) {
            assertThat(type.getDeclaredMethods()).isNotEmpty();
        }
        var all = caller.getDeclaredMethod("all");
        all.setAccessible(true);
        assertThat(all.invoke(null)).isEqualTo(Optional.empty());

        var contract = caller.getDeclaredClasses()[0].getDeclaredMethod("all");
        contract.setAccessible(true);
        assertThatThrownBy(() -> contract.invoke(null)).as("control: the guarded call really fails")
                .isInstanceOf(InvocationTargetException.class).hasCauseInstanceOf(NoClassDefFoundError.class);
    }

    private static final class WithoutUltiLogin extends ClassLoader {
        WithoutUltiLogin() {
            super(MissingUltiLoginTest.class.getClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.startsWith("com.ultikits.plugins.login.")) {
                throw new ClassNotFoundException(name);
            }
            if (!name.startsWith(RegisteredMailboxes.class.getName())) {
                return super.loadClass(name, resolve);
            }
            Class<?> loaded = findLoadedClass(name);
            if (loaded != null) {
                return loaded;
            }
            try (var bytes = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                byte[] code = bytes.readAllBytes();
                return defineClass(name, code, 0, code.length);
            } catch (IOException failure) {
                throw new ClassNotFoundException(name, failure);
            }
        }
    }
}
