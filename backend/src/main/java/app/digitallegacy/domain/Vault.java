package app.digitallegacy.domain;

import java.time.Instant;
import java.util.UUID;

public record Vault(UUID id, String name, Instant createdAt) { }
