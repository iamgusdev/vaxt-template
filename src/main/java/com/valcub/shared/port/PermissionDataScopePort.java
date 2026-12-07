package com.valcub.shared.port;

import java.util.Map;
import java.util.Set;

/** Resolves the current user's deduplicated enabled {@code orgIds} per exact {@code BUTTON} permission code. */
public interface PermissionDataScopePort {
    Set<String> resolveOrgIds(String permission);
    Map<String, Set<String>> resolveAllOrgIds();
}
