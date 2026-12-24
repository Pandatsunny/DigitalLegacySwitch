package app.digitallegacy.service;

import app.digitallegacy.api.ApiFailure;
import app.digitallegacy.domain.Account;
import app.digitallegacy.domain.InputRules;
import app.digitallegacy.repository.AccountRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class AccountService {
    private final AccountRepository repository;
    private final PasswordEncoder passwords;
    private final String dummyHash;

    public AccountService(AccountRepository repository, PasswordEncoder passwords) {
        this.repository = repository;
        this.passwords = passwords;
        this.dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    @Transactional(timeout = 5)
    public Account register(String email, String password) {
        Account account = new Account(UUID.randomUUID(), InputRules.email(email));
        String hash = passwords.encode(InputRules.password(password));
        if (!repository.insert(account, hash)) throw new ApiFailure(ApiFailure.Code.ACCOUNT_CONFLICT);
        return account;
    }

    public Account login(String email, String password) {
        String normalized = InputRules.email(email);
        InputRules.password(password);
        var credentials = repository.credentials(normalized);
        boolean matches = passwords.matches(password, credentials.map(AccountRepository.Credentials::hash).orElse(dummyHash));
        if (credentials.isEmpty() || !matches) throw new ApiFailure(ApiFailure.Code.INVALID_CREDENTIALS);
        return credentials.orElseThrow().account();
    }

    public Account find(UUID id) {
        return repository.find(id).orElseThrow(() -> new ApiFailure(ApiFailure.Code.AUTHENTICATION_REQUIRED));
    }
}
