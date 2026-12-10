package com.novabank.identity.domain;

/** Why a refresh session was revoked. A revoked token is reuse unless it was rotated just now. */
public enum RevokedReason {
    /** Rotation: a refresh exchanged this token for a newer one. */
    ROTATED,
    /** The client logged out. */
    LOGOUT,
    /** Reuse: a token was presented again outside the grace window and killed the family. */
    REUSE,
    /** The user went over the per-user session cap and this was the oldest session. Not an attack. */
    SESSION_CAP
}
