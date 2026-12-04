package com.valcub.modules.organization.queries;

import com.valcub.modules.organization.domain.error.OrganizationError;
import com.valcub.modules.organization.domain.model.OrganizationNode;
import com.valcub.modules.organization.repository.OrganizationRepository;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.vaxt.model.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;

/**
 * Vertical slice for listing organization options ({@code GET /system/organizations/options/organizations/{action}}).
 */
@RestController
public class ListOrganizationOptions {

    private static final Set<String> VALID_ACTIONS = Set.of("query", "create", "update");

    public record OrganizationOption(String id, String parentId, String name, int level, boolean enabled) {
    }

    private final AccessRevisionPort accessRevisionPort;
    private final OrganizationRepository organizationRepository;

    public ListOrganizationOptions(
            AccessRevisionPort accessRevisionPort,
            OrganizationRepository organizationRepository
    ) {
        this.accessRevisionPort = accessRevisionPort;
        this.organizationRepository = organizationRepository;
    }

    @GetMapping("/system/organizations/options/organizations/{action}")
    public ApiResponse<List<OrganizationOption>> handle(@PathVariable String action) {
        if (!VALID_ACTIONS.contains(action)) {
            return ApiResponse.fail(OrganizationError.INVALID_ACTION);
        }
        long revision = accessRevisionPort.currentRevision();
        List<OrganizationOption> options = organizationRepository.findAll(revision).stream()
                .filter(org -> "query".equals(action) || org.enabled())
                .map(org -> new OrganizationOption(org.id(), org.parentId(), org.name(), org.level(), org.enabled()))
                .toList();
        return ApiResponse.ok(options);
    }
}
