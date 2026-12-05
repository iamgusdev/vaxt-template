package com.valcub.modules.position.queries;

import com.valcub.shared.port.MenuReadPort;
import com.valcub.shared.port.MenuReadPort.MenuSummary;
import com.valcub.shared.port.OrganizationReadPort;
import com.valcub.shared.port.OrganizationReadPort.OrganizationSummary;
import com.valcub.shared.port.UserReadPort;
import com.valcub.shared.port.UserReadPort.UserIdentity;
import com.valcub.vaxt.model.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Vertical slice providing user, menu, and organization options for position management.
 */
@RestController
@RequestMapping("/positions/options")
public class ListPositionOptions {

    private final UserReadPort userReadPort;
    private final MenuReadPort menuReadPort;
    private final OrganizationReadPort organizationReadPort;

    public ListPositionOptions(
            UserReadPort userReadPort,
            MenuReadPort menuReadPort,
            OrganizationReadPort organizationReadPort
    ) {
        this.userReadPort = userReadPort;
        this.menuReadPort = menuReadPort;
        this.organizationReadPort = organizationReadPort;
    }

    @GetMapping("/users/query")
    @PreAuthorize("hasAuthority('positions:query')")
    public ApiResponse<List<UserIdentity>> userOptionsForQuery(@RequestParam(required = false) String q) {
        return ApiResponse.ok(userReadPort.findUsersByIdentity(q));
    }

    @GetMapping("/users/create")
    @PreAuthorize("hasAuthority('positions:create')")
    public ApiResponse<List<UserIdentity>> userOptionsForCreate(@RequestParam(required = false) String q) {
        return ApiResponse.ok(userReadPort.findUsersByIdentity(q));
    }

    @GetMapping("/users/update")
    @PreAuthorize("hasAuthority('positions:update')")
    public ApiResponse<List<UserIdentity>> userOptionsForUpdate(@RequestParam(required = false) String q) {
        return ApiResponse.ok(userReadPort.findUsersByIdentity(q));
    }

    @GetMapping("/menus/query")
    @PreAuthorize("hasAuthority('positions:query')")
    public ApiResponse<List<MenuSummary>> menuOptionsForQuery() {
        return ApiResponse.ok(menuReadPort.listAllMenus());
    }

    @GetMapping("/menus/create")
    @PreAuthorize("hasAuthority('positions:create')")
    public ApiResponse<List<MenuSummary>> menuOptionsForCreate() {
        return ApiResponse.ok(menuReadPort.listAllMenus());
    }

    @GetMapping("/menus/update")
    @PreAuthorize("hasAuthority('positions:update')")
    public ApiResponse<List<MenuSummary>> menuOptionsForUpdate() {
        return ApiResponse.ok(menuReadPort.listAllMenus());
    }

    @GetMapping("/organizations/query")
    @PreAuthorize("hasAuthority('positions:query')")
    public ApiResponse<List<OrganizationSummary>> organizationOptionsForQuery() {
        return ApiResponse.ok(organizationReadPort.listAll());
    }

    @GetMapping("/organizations/create")
    @PreAuthorize("hasAuthority('positions:create')")
    public ApiResponse<List<OrganizationSummary>> organizationOptionsForCreate() {
        return ApiResponse.ok(organizationReadPort.listAll());
    }

    @GetMapping("/organizations/update")
    @PreAuthorize("hasAuthority('positions:update')")
    public ApiResponse<List<OrganizationSummary>> organizationOptionsForUpdate() {
        return ApiResponse.ok(organizationReadPort.listAll());
    }
}
