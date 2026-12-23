package com.example.mailconsumer;

import com.ultikits.ultitools.abstracts.UltiToolsPlugin;
import com.ultikits.ultitools.annotations.UltiToolsModule;
import org.bukkit.Bukkit;

/** A separate module that uses UltiLogin when it is there. {@code PlayerEmailsPaperIT} packages it as its own JAR. */
@UltiToolsModule(scanBasePackages = "com.example.mailconsumer")
public final class MailConsumer extends UltiToolsPlugin {
    @Override
    public boolean registerSelf() {
        Bukkit.getScheduler().runTask(Bukkit.getPluginManager().getPlugin("UltiTools"), () ->
                getLogger().info("MAIL_CONSUMER " + RegisteredMailboxes.all().map(MailConsumer::summary).orElse("fallback")));
        return true;
    }

    /** Never the address itself: the test also proves that no address reaches the server log. */
    private static String summary(java.util.Map<java.util.UUID, String> mailboxes) {
        return "size=" + mailboxes.size() + " hash=" + mailboxes.hashCode();
    }
}
