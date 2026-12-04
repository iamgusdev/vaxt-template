package com.valcub.modules.user.queries;

import com.valcub.shared.port.OrganizationReadPort;
import com.valcub.shared.port.OrganizationReadPort.OrganizationSummary;
import com.valcub.vaxt.model.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;

/**
 * Vertical slice for listing organization options for user actions
 * ({@code GET /system/users/options/organizations/{action}}).
 */
@RestController
public class ListUserOptions {

    private final OrganizationReadPort organizationReadPort;

    public ListUserOptions(OrganizationReadPort organizationReadPort) {
        this.organizationReadPort = organizationReadPort;
    }

    @GetMapping("/system/users/options/organizations/{action}")
    public ApiResponse<List<OrganizationSummary>> handle(@PathVariable String action) {
        List<OrganizationSummary> organizations = organizationReadPort.listByIds(Set.of());
        if ("create".equalsIgnoreCase(action) || "update".equalsIgnoreCase(action)) {
            organizations = organizations.stream()
                    .filter(OrganizationSummary::enabled)
                    .toList();
        }
        return ApiResponse.ok(organizations);
    }
}
