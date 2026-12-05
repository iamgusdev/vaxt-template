package com.valcub.modules.user.queries;

import com.valcub.shared.port.OrganizationReadPort;
import com.valcub.shared.port.OrganizationReadPort.OrganizationSummary;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.ResponseCode;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Vertical slice for listing organization options for user actions
 * ({@code GET /users/options/organizations/{action}}).
 */
@RestController
public class ListUserOptions {

    private static final Set<String> VALID_ACTIONS = Set.of("query", "create", "update");

    private final OrganizationReadPort organizationReadPort;

    public ListUserOptions(OrganizationReadPort organizationReadPort) {
        this.organizationReadPort = organizationReadPort;
    }

    @GetMapping("/users/options/organizations/{action}")
    @PreAuthorize("hasAuthority('users:query') or hasAuthority('users:create') or hasAuthority('users:update')")
    public ApiResponse<List<OrganizationSummary>> handle(@PathVariable String action) {
        String normalizedAction = action == null ? "" : action.trim().toLowerCase(Locale.ROOT);
        if (!VALID_ACTIONS.contains(normalizedAction)) {
            return ApiResponse.fail(ResponseCode.REQ_INVALID_PARAM, "Invalid action: " + action);
        }
        List<OrganizationSummary> organizations = organizationReadPort.listAll();
        if ("create".equals(normalizedAction) || "update".equals(normalizedAction)) {
            organizations = organizations.stream()
                    .filter(OrganizationSummary::enabled)
                    .toList();
        }
        return ApiResponse.ok(organizations);
    }
}
