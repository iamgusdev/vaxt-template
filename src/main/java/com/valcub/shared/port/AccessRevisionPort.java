package com.valcub.shared.port;

/**
 * Optimistic revision and user session revocation port for system management modules.
 */
public interface AccessRevisionPort {

    long currentRevision();

    long bumpRevision();

    boolean verifyAndBumpRevision(long expectedRevision);

    void revokeUserSessions(String userId);

    void deleteUserSessionVersion(String userId);
}
