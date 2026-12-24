package app.digitallegacy.domain;

import java.util.UUID;

/** Deliberately excludes credentials from every serializable API account. */
public record Account(UUID id, String email) { }
