package com.ultikits.plugins.login.util;

import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

public final class LoginText {
    private LoginText() {
    }

    public static String serverPlain(Messages messages, String key, Arg... args) {
        return PlainTextComponentSerializer.plainText().serialize(messages.render(messages.key(key), Audience.empty(), args));
    }
}
