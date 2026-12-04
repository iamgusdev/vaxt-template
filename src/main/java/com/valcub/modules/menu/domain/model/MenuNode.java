package com.valcub.modules.menu.domain.model;

import com.valcub.vaxt.kernel.VersionedAggregate;

/**
 * Menu aggregate node in {@code sys_menu}.
 */
public record MenuNode(
        String id,
        String parentId,
        String name,
        MenuKind kind,
        String path,
        String permission,
        int sortOrder,
        boolean visible,
        boolean cacheable,
        boolean openInNewTab,
        String icon,
        long version
) implements VersionedAggregate {
}
