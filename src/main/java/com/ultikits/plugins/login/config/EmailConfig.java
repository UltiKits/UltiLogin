package com.ultikits.plugins.login.config;

import java.util.Arrays;
import java.util.List;

import com.ultikits.ultitools.annotations.ConfigEntity;
import com.ultikits.ultitools.annotations.ConfigEntry;
import com.ultikits.ultitools.annotations.config.Range;

import lombok.Getter;
import lombok.Setter;

/**
 * Configuration for email binding and password recovery.
 * <p>
 * 邮箱绑定和密码找回配置。
 *
 * @author wisdomme
 * @version 1.0.0
 */
@Getter
@Setter
@ConfigEntity("config/email.yml")
public class EmailConfig extends DefaultingConfigEntity {

    // ==================== 验证码设置 ====================

    @Range(min = 4, max = 8)
    @ConfigEntry(path = "verification.code-length", comment = "{login.config.comment.email.verification.code.length}")
    private int codeLength = 6;

    @Range(min = 60, max = 1800)
    @ConfigEntry(path = "verification.code-expiry-seconds", comment = "{login.config.comment.email.verification.code.expiry.seconds}")
    private int codeExpirySeconds = 300;

    @Range(min = 1, max = 10)
    @ConfigEntry(path = "verification.max-attempts", comment = "{login.config.comment.email.verification.max.attempts}")
    private int maxAttempts = 3;

    @Range(min = 30, max = 600)
    @ConfigEntry(path = "verification.cooldown-seconds", comment = "{login.config.comment.email.verification.cooldown.seconds}")
    private int cooldownSeconds = 60;

    // ==================== 邮箱域名黑名单 ====================

    @ConfigEntry(path = "domain-blacklist", comment = "{login.config.comment.email.domain.blacklist}")
    private List<String> domainBlacklist = Arrays.asList(
            "10minutemail.com",
            "tempmail.com",
            "guerrillamail.com",
            "mailinator.com",
            "throwaway.email"
    );

    // ==================== 账号限制 ====================

    @Range(min = 1, max = 10)
    @ConfigEntry(path = "max-accounts-per-email", comment = "{login.config.comment.email.max.accounts.per.email}")
    private int maxAccountsPerEmail = 1;

    // ==================== 绑定奖励 ====================

    @ConfigEntry(path = "reward.enabled", comment = "{login.config.comment.email.reward.enabled}")
    private boolean rewardEnabled = false;

    // The default reaches only a file without this key; an existing value is never rewritten (UltiKits/UltiLogin#132).
    @ConfigEntry(path = "reward.commands", comment = "{login.config.comment.email.reward.commands}",
            previousComments = {"Commands run as the binding reward (%player% is replaced with the player name)",
                    "绑定奖励命令（%player% 替换为玩家名）"})
    private List<String> rewardCommands = Arrays.asList("eco give %player% 500");

    public EmailConfig() {
        super("config/email.yml");
    }
}
