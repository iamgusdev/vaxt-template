package com.valcub.shared.port;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Coordinates 1:1 active bindings between published data pages and {@code PAGE} menus across
 * {@code modules/datapage}, {@code modules/menu}, and {@code modules/auth}.
 */
public interface DataPageMenuBindingPort {

    String MANAGED_PREFIX = "/data-pages/";

    record Binding(
            String pageId,
            String menuId,
            String menuPath,
            boolean active,
            long revision,
            String boundBy,
            Instant boundTime
    ) {
    }

    static String canonicalPath(String pageId) {
        return MANAGED_PREFIX + pageId;
    }

    static boolean isReservedPath(String path) {
        return path != null && path.startsWith(MANAGED_PREFIX) && path.length() > MANAGED_PREFIX.length();
    }

    Optional<Binding> findActiveByPageId(String pageId);

    Optional<Binding> findActiveByMenuId(String menuId);

    Map<String, Binding> findActiveByPageIds(Collection<String> pageIds);

    List<Binding> listActiveBindings();

    Binding bindNewMenu(String pageId, String parentMenuId, String menuName, String actorId, String clientIp);

    boolean unbind(String pageId, String expectedMenuId, long expectedRevision);
}
