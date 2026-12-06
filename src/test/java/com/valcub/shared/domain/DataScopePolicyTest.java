package com.valcub.shared.domain;

import com.valcub.shared.port.UrlDataScopePort.PositionScope;
import com.valcub.shared.port.UrlDataScopePort.RoleScope;
import com.valcub.shared.port.UrlDataScopePort.UrlDataScope;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DataScopePolicyTest {

    @Test
    void evaluatesAllFourDataScopePolicies() {
        Set<String> merged = Set.of("org-sh", "org-bj");

        DataScopePolicy all = DataScopePolicy.of(DataScopePolicy.Kind.ALL);
        assertEquals(DataScopePolicy.Kind.ALL, all.kind());
        assertTrue(all.allowsRecord("u1", "org-sh", Set.of(), "u2", "org-sz"));

        DataScopePolicy self = DataScopePolicy.of(DataScopePolicy.Kind.SELF);
        assertEquals(DataScopePolicy.Kind.SELF, self.kind());
        assertTrue(self.allowsRecord("u1", "org-sh", merged, "u1", "org-sz"));
        assertFalse(self.allowsRecord("u1", "org-sh", merged, "u2", "org-sh"));
        assertFalse(self.allowsRecord(" ", "org-sh", merged, " ", "org-sh"));

        DataScopePolicy selfOrg = DataScopePolicy.of(DataScopePolicy.Kind.SELF_ORG);
        assertEquals(DataScopePolicy.Kind.SELF_ORG, selfOrg.kind());
        assertTrue(selfOrg.allowsRecord("u1", "org-sh", Set.of(), "u2", "org-sh"));
        assertFalse(selfOrg.allowsRecord("u1", "org-sh", merged, "u1", "org-bj"));
        assertFalse(selfOrg.allowsRecord("u1", null, merged, "u1", "org-sh"));

        DataScopePolicy menuOrg = DataScopePolicy.of(DataScopePolicy.Kind.MENU_ORG_SCOPE);
        assertEquals(DataScopePolicy.Kind.MENU_ORG_SCOPE, menuOrg.kind());
        assertTrue(menuOrg.allowsRecord("u1", "org-sz", merged, "u2", "org-bj"));
        assertFalse(menuOrg.allowsRecord("u1", "org-sz", merged, "u1", "org-sz"));
        assertFalse(menuOrg.allowsRecord("u1", "org-sh", Set.of(), "u1", "org-sh"));
    }

    @Test
    void isolatesPerRoleAndPerPositionOrgScopesFromMergedUnion() {
        UrlDataScope scope = new UrlDataScope(
                "u1",
                "org-sh",
                "m-101",
                "/data-pages/101",
                List.of(
                        new RoleScope("r-purchase", "PURCHASE", "采购角色", 10L, Set.of("org-sh")),
                        new RoleScope("r-finance", "FINANCE", "财务角色", 11L, Set.of("org-bj"))
                ),
                List.of(
                        new PositionScope("p-ops", "OPS", "运营岗位", Set.of("org-gz"))
                ),
                Set.of("org-sh", "org-bj", "org-gz")
        );

        assertEquals(Set.of("org-sh"), scope.orgIdsForRoles(Set.of("r-purchase")));
        assertEquals(Set.of("org-bj"), scope.orgIdsForRoles(Set.of("r-finance")));
        assertEquals(Set.of("org-sh", "org-bj"), scope.orgIdsForRoles(Set.of("r-purchase", "r-finance")));
        assertEquals(Set.of(), scope.orgIdsForRoles(Set.of("r-other")));
        assertEquals(Set.of("org-gz"), scope.orgIdsForPositions(Set.of("p-ops")));
        assertEquals(Set.of(), scope.orgIdsForPositions(Set.of()));
    }
}
