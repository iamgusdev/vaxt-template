package com.valcub.modules.menu.repository;

import com.valcub.modules.menu.domain.model.MenuNode;
import com.valcub.shared.kernel.SqlLikeUtils;
import com.valcub.vaxt.model.PageQuery;
import com.valcub.vaxt.model.PageResult;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

/**
 * Persistence adapter for menu nodes and button permissions.
 */
@Repository
public class MenuRepository {

    private final MenuMapper mapper;

    public MenuRepository(MenuMapper mapper) {
        this.mapper = mapper;
    }

    public List<MenuNode> findAll(long revision) {
        return mapper.selectAll().stream()
                .map(row -> toDomain(row, revision))
                .toList();
    }

    public PageResult<MenuNode> search(String q, PageQuery page, long revision) {
        String query = SqlLikeUtils.escape(q);
        long total = mapper.countSearch(query);
        if (total == 0) {
            return new PageResult<>(List.of(), 0L, page.page(), page.size());
        }
        List<MenuNode> items = mapper.searchPage(query, page.offset(), page.size()).stream()
                .map(row -> toDomain(row, revision))
                .toList();
        return new PageResult<>(items, total, page.page(), page.size());
    }

    public List<String> findChildIds(String parentId) {
        return mapper.selectChildIds(parentId);
    }

    public void insert(MenuNode menu, String actorId, Instant now, String ip) {
        registerPermissionIfNeeded(menu, actorId, now, ip);
        mapper.insertMenu(
                menu.id(),
                menu.parentId(),
                menu.name(),
                menu.kind(),
                menu.path(),
                menu.permission(),
                menu.sortOrder(),
                menu.visible(),
                menu.cacheable(),
                menu.openInNewTab(),
                menu.icon(),
                actorId,
                now,
                ip
        );
    }

    public void update(MenuNode menu, String previousPermission, String actorId, Instant now, String ip) {
        registerPermissionIfNeeded(menu, actorId, now, ip);
        mapper.updateMenu(
                menu.id(),
                menu.parentId(),
                menu.name(),
                menu.kind(),
                menu.path(),
                menu.permission(),
                menu.sortOrder(),
                menu.visible(),
                menu.cacheable(),
                menu.openInNewTab(),
                menu.icon(),
                actorId,
                now,
                ip
        );
        if (previousPermission != null && !previousPermission.equals(menu.permission())) {
            mapper.deleteUnusedPermission(previousPermission);
        }
    }

    public void updateSortOrders(List<String> orderedIds, String actorId, Instant now, String ip) {
        if (orderedIds == null || orderedIds.isEmpty()) {
            return;
        }
        mapper.updateSortOrders(orderedIds, actorId, now, ip);
    }

    public void deleteById(String id, String previousPermission) {
        mapper.deleteById(id);
        if (previousPermission != null) {
            mapper.deleteUnusedPermission(previousPermission);
        }
    }

    private void registerPermissionIfNeeded(MenuNode menu, String actorId, Instant now, String ip) {
        if (menu.permission() != null) {
            mapper.upsertPermission(menu.permission(), menu.name(), actorId, now, ip);
        }
    }

    private static MenuNode toDomain(MenuMapper.MenuRow row, long revision) {
        return new MenuNode(
                row.id(),
                row.parentId(),
                row.name(),
                row.kind(),
                row.path(),
                row.permission(),
                row.sortOrder(),
                row.visible(),
                row.cacheable(),
                row.openInNewTab(),
                row.icon(),
                revision
        );
    }
}
