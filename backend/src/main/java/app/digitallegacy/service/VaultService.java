package app.digitallegacy.service;

import app.digitallegacy.api.ApiFailure;
import app.digitallegacy.domain.InputRules;
import app.digitallegacy.domain.Vault;
import app.digitallegacy.repository.AccountRepository;
import app.digitallegacy.repository.VaultRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class VaultService {
    private final AccountRepository accounts;
    private final VaultRepository vaults;
    private final Clock clock;

    public VaultService(AccountRepository accounts, VaultRepository vaults, Clock clock) {
        this.accounts = accounts; this.vaults = vaults; this.clock = clock;
    }

    @Transactional(timeout = 5)
    public Vault create(UUID owner, UUID key, String input) {
        InputRules.require(Objects.nonNull(owner) && Objects.nonNull(key));
        String name = InputRules.name(input);
        // All creates for one account serialize on its row; unrelated owners remain independent.
        accounts.lock(owner);
        var existing = vaults.byKey(owner, key);
        if (existing.isPresent()) {
            if (!existing.orElseThrow().name().equals(name)) throw new ApiFailure(ApiFailure.Code.IDEMPOTENCY_CONFLICT);
            return existing.orElseThrow();
        }
        if (vaults.count(owner) >= 100) throw new ApiFailure(ApiFailure.Code.VAULT_LIMIT_REACHED);
        Vault vault = new Vault(UUID.randomUUID(), name, clock.instant().truncatedTo(ChronoUnit.MICROS));
        vaults.insert(owner, key, vault);
        return vault;
    }

    public Vault find(UUID owner, UUID id) {
        return vaults.find(owner, id).orElseThrow(() -> new ApiFailure(ApiFailure.Code.VAULT_NOT_FOUND));
    }

    public Page list(UUID owner, int limit, String cursor) {
        InputRules.require(limit >= 1 && limit <= 100);
        List<Vault> rows;
        if (Objects.isNull(cursor)) {
            rows = vaults.page(owner, limit + 1);
        } else {
            Cursor after = decode(cursor);
            rows = vaults.pageAfter(owner, after.time(), after.id(), limit + 1);
        }
        boolean more = rows.size() > limit;
        List<Vault> items = List.copyOf(rows.subList(0, Math.min(rows.size(), limit)));
        return new Page(items, more ? encode(items.get(items.size() - 1)) : null);
    }

    private String encode(Vault vault) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(
                (vault.createdAt() + "|" + vault.id()).getBytes(StandardCharsets.US_ASCII));
    }

    private Cursor decode(String cursor) {
        InputRules.require(cursor.length() >= 1 && cursor.length() <= 256 && cursor.matches("[A-Za-z0-9_-]+"));
        try {
            String value = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.US_ASCII);
            String[] parts = value.split("\\|", -1);
            InputRules.require(parts.length == 2);
            Instant time = Instant.parse(parts[0]);
            InputRules.require(time.getEpochSecond() >= 0 && time.isBefore(Instant.parse("9999-12-31T23:59:59Z")));
            return new Cursor(time, InputRules.uuid(parts[1]));
        } catch (IllegalArgumentException | DateTimeParseException failure) {
            throw new ApiFailure(ApiFailure.Code.VALIDATION_FAILED);
        }
    }

    private record Cursor(Instant time, UUID id) { }
    public record Page(List<Vault> items, String nextCursor) { }
}
