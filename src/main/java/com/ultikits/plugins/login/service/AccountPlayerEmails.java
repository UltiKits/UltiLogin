package com.ultikits.plugins.login.service;

import com.ultikits.plugins.login.api.PlayerEmails;
import com.ultikits.plugins.login.entity.AccountData;
import com.ultikits.ultitools.abstracts.UltiToolsPlugin;
import com.ultikits.ultitools.annotations.Service;
import com.ultikits.ultitools.interfaces.DataOperator;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/** {@link PlayerEmails} over the account rows. It never logs an address. */
@Service
public class AccountPlayerEmails implements PlayerEmails {
    private final LoginService loginService;
    private final DataOperator<AccountData> dataOperator;

    public AccountPlayerEmails(UltiToolsPlugin plugin, LoginService loginService) {
        this.loginService = loginService;
        this.dataOperator = plugin.getDataOperator(AccountData.class);
    }

    @Override
    public Optional<String> emailOf(UUID playerUuid) {
        return verifiedEmail(loginService.getAccount(playerUuid));
    }

    @Override
    public Map<UUID, String> registeredEmails() {
        // Pick each player's row before testing its address, so both methods agree when a player has several rows.
        Map<String, List<AccountData>> rowsByPlayer = dataOperator.getAll().stream()
                .filter(account -> account.getPlayerUuid() != null)
                .collect(Collectors.groupingBy(AccountData::getPlayerUuid));
        Map<UUID, String> emails = new HashMap<>();
        rowsByPlayer.forEach((playerUuid, rows) -> verifiedEmail(LoginService.selectCanonicalAccount(rows))
                .ifPresent(email -> emails.put(UUID.fromString(playerUuid), email)));
        return Collections.unmodifiableMap(emails);
    }

    private static Optional<String> verifiedEmail(AccountData account) {
        return Optional.ofNullable(account)
                .filter(AccountData::isEmailVerified)
                .map(AccountData::getEmail)
                .filter(email -> !email.isBlank());
    }
}
