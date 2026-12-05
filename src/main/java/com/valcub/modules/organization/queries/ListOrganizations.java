package com.valcub.modules.organization.queries;

import com.valcub.modules.organization.domain.model.OrganizationNode;
import com.valcub.modules.organization.repository.OrganizationRepository;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.PageQuery;
import com.valcub.vaxt.model.PageResult;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Vertical slice for paginated organization search ({@code GET /organizations}).
 */
@RestController
public class ListOrganizations {

    public record OrganizationItem(
            String id,
            String parentId,
            String name,
            int level,
            boolean enabled,
            long revision
    ) {
        static OrganizationItem from(OrganizationNode node) {
            return new OrganizationItem(
                    node.id(),
                    node.parentId(),
                    node.name(),
                    node.level(),
                    node.enabled(),
                    node.version()
            );
        }
    }

    private final AccessRevisionPort accessRevisionPort;
    private final OrganizationRepository organizationRepository;

    public ListOrganizations(
            AccessRevisionPort accessRevisionPort,
            OrganizationRepository organizationRepository
    ) {
        this.accessRevisionPort = accessRevisionPort;
        this.organizationRepository = organizationRepository;
    }

    @PreAuthorize("hasAuthority('organizations:query')")
    @GetMapping("/organizations")
    public ApiResponse<PageResult<OrganizationItem>> handle(
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        long revision = accessRevisionPort.currentRevision();
        return ApiResponse.ok(
                organizationRepository.search(q, new PageQuery(page, size), revision)
                        .map(OrganizationItem::from)
        );
    }
}
