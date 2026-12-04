package com.valcub.shared.port;

import java.util.List;
import java.util.Set;

/**
 * Fine-grained read-only port for user directory queries and existence checks.
 */
public interface UserReadPort {

    record UserSummary(
            String id,
            String username,
            String fullName,
            String organizationId,
            boolean enabled,
            String mobile,
            String email
    ) {
    }

    boolean existsAllUsers(Set<String> userIds);

    List<UserSummary> listAllUsers();
}
