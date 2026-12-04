package com.valcub.modules.position.queries;

import com.valcub.shared.port.MenuReadPort;
import com.valcub.shared.port.MenuReadPort.MenuSummary;
import com.valcub.shared.port.OrganizationReadPort;
import com.valcub.shared.port.OrganizationReadPort.OrganizationSummary;
import com.valcub.shared.port.UserReadPort;
import com.valcub.shared.port.UserReadPort.UserSummary;
import com.valcub.vaxt.model.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;

/**
 * Vertical slice providing user, menu, and organization options for position management.
 */
@RestController
@RequestMapping("/system/positions/options")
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

    @GetMapping({"/users/query", "/users/create", "/users/update"})
    public ApiResponse<List<UserSummary>> userOptions() {
        return ApiResponse.ok(userReadPort.listAllUsers());
    }

    @GetMapping({"/menus/query", "/menus/create", "/menus/update"})
    public ApiResponse<List<MenuSummary>> menuOptions() {
        return ApiResponse.ok(menuReadPort.listAllMenus());
    }

    @GetMapping({"/organizations/query", "/organizations/create", "/organizations/update"})
    public ApiResponse<List<OrganizationSummary>> organizationOptions() {
        return ApiResponse.ok(organizationReadPort.listByIds(Set.of()));
    }
}
