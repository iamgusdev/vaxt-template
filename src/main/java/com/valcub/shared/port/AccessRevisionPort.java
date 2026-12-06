package com.valcub.shared.port;

import java.util.Collection;

/**
 * Optimistic revision and user session revocation port for system management modules.
 */
public interface AccessRevisionPort {

    String SESSION_VERSION_KEY = "sessionVersion";

    long currentRevision();

    long lockRevision();

    long bumpRevision();

    boolean verifyAndBumpRevision(long expectedRevision);

    long currentUserSessionVersion(String userId);

    void revokeUserSessions(String userId);

    void revokeUserSessions(Collection<String> userIds);

    void deleteUserSessionVersion(String userId);
}
