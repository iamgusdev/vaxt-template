package com.valcub.modules.organization.repository;

import com.valcub.modules.organization.domain.model.OrganizationNode;
import com.valcub.modules.organization.domain.rule.OrganizationDecider.LevelUpdate;
import com.valcub.shared.kernel.SqlLikeUtils;
import com.valcub.vaxt.model.PageQuery;
import com.valcub.vaxt.model.PageResult;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

/**
 * Persistence adapter for organization nodes.
 */
@Repository
public class OrganizationRepository {

    private final OrganizationMapper mapper;

    public OrganizationRepository(OrganizationMapper mapper) {
        this.mapper = mapper;
    }

    public List<OrganizationNode> findAll(long revision) {
        return mapper.selectAll().stream()
                .map(row -> toDomain(row, revision))
                .toList();
    }

    public PageResult<OrganizationNode> search(String q, PageQuery page, long revision) {
        String query = SqlLikeUtils.escape(q);
        long total = mapper.countSearch(query);
        if (total == 0) {
            return new PageResult<>(List.of(), 0L, page.page(), page.size());
        }
        List<OrganizationNode> items = mapper.searchPage(query, page.offset(), page.size()).stream()
                .map(row -> toDomain(row, revision))
                .toList();
        return new PageResult<>(items, total, page.page(), page.size());
    }

    public void insert(OrganizationNode node, List<LevelUpdate> cascades, String actorId, Instant now, String ip) {
        mapper.insert(
                node.id(),
                node.name(),
                node.parentId(),
                node.level(),
                node.enabled(),
                actorId,
                now,
                ip
        );
        applyCascades(cascades, actorId, now, ip);
    }

    public void update(OrganizationNode node, List<LevelUpdate> cascades, String actorId, Instant now, String ip) {
        mapper.update(
                node.id(),
                node.name(),
                node.parentId(),
                node.level(),
                node.enabled(),
                actorId,
                now,
                ip
        );
        applyCascades(cascades, actorId, now, ip);
    }

    public void deleteById(String id) {
        mapper.deleteById(id);
    }

    private void applyCascades(List<LevelUpdate> cascades, String actorId, Instant now, String ip) {
        if (cascades == null || cascades.isEmpty()) {
            return;
        }
        mapper.updateLevels(cascades, actorId, now, ip);
    }

    private static OrganizationNode toDomain(OrganizationMapper.OrganizationRow row, long revision) {
        return new OrganizationNode(
                row.id(),
                row.parentId(),
                row.name(),
                row.level(),
                row.enabled(),
                revision
        );
    }
}
