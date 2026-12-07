package com.valcub.integrations.persistence;

import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.shared.port.PermissionDataScopePort;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.port.TokenProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PermissionDataScopePortTest {

    @Autowired JdbcTemplate jdbc;
    @Autowired PermissionDataScopePort permissionDataScopePort;
    @Autowired AccessRevisionPort accessRevisionPort;
    @Autowired MockMvc mockMvc;
    @Autowired TokenProvider tokenProvider;

    @Test
    void resolvesDeduplicatedRoleAndPositionOrgIdsByPermissionAndRevocation() {
        seedOrgs();
        seedMenus();
        seedUser("2001", "alice_scope", "org-sh", true);
        seedUser("2002", "bob_scope", "org-sz", true);

        seedGroup("r-purchase", "ROLE", "PURCHASE", "采购角色", null);
        seedGroup("p-beijing", "POSITION", "BJ_POS", "北京岗位", "org-bj");

        long aliceMemberId = seedMember("r-purchase", "2001");
        long bobMemberId = seedMember("r-purchase", "2002");
        seedMember("p-beijing", "2001");

        seedRoleScope(aliceMemberId, "org-sh");
        seedRoleScope(bobMemberId, "org-sz");
        seedPositionScope("p-beijing", "org-bj");

        grantMenu("r-purchase", "m-btn-query");
        grantMenu("p-beijing", "m-btn-create");

        // Unauthenticated context returns empty
        SecurityContextHolder.clearContext();
        assertEquals(Set.of(), permissionDataScopePort.resolveOrgIds("orders:query"));

        // Distinct permissions (e.g. GET vs POST on same URL) never mix
        assertEquals(Set.of("org-sh"), resolveOrgIdsAs("2001", "orders:query"));
        assertEquals(Set.of("org-bj"), resolveOrgIdsAs("2001", "orders:create"));

        // Grant position to orders:query as well -> deduplicated union {org-sh, org-bj}, bob's org-sz never leaks
        grantMenu("p-beijing", "m-btn-query");
        assertEquals(Set.of("org-sh", "org-bj"), resolveOrgIdsAs("2001", "orders:query"));

        Map<String, Set<String>> allScopes = resolveAllOrgIdsAs("2001");
        assertEquals(Set.of("orders:query", "orders:create"), allScopes.keySet());
        assertEquals(Set.of("org-sh", "org-bj"), allScopes.get("orders:query"));
        assertEquals(Set.of("org-bj"), allScopes.get("orders:create"));

        // Revoke position from orders:query -> falls back to {org-sh}
        jdbc.update("DELETE FROM sys_group_menu WHERE group_id = 'p-beijing' AND menu_id = 'm-btn-query'");
        assertEquals(Set.of("org-sh"), resolveOrgIdsAs("2001", "orders:query"));
    }

    @Test
    void enforcesDisabledOrgsDisabledUsersAndExactButtonPermissionMatch() {
        seedOrgs();
        seedMenus();
        seedUser("2003", "empty_scope", "org-disabled", true);
        seedGroup("r-empty", "ROLE", "EMPTY_ROLE", "空范围角色", null);
        long memberId = seedMember("r-empty", "2003");
        seedRoleScope(memberId, "org-disabled");
        grantMenu("r-empty", "m-btn-query");
        grantMenu("r-empty", "m-page");

        // Disabled org is filtered out -> empty orgIds
        assertTrue(resolveOrgIdsAs("2003", "orders:query").isEmpty());

        // Case-mismatched permission or PAGE path must not resolve
        assertEquals(Set.of(), resolveOrgIdsAs("2003", "Orders:Query"));
        assertFalse(resolveAllOrgIdsAs("2003").containsKey("/orders"));

        // Disabled user returns empty
        jdbc.update("UPDATE sys_user SET enabled = FALSE WHERE id = '2003'");
        assertTrue(resolveAllOrgIdsAs("2003").isEmpty());
    }

    @Test
    void updateUserRevokesSessionsWhenOrganizationChanges() throws Exception {
        seedOrgs();
        seedUser("2004", "move_user", "org-sh", true);
        long beforeVersion = accessRevisionPort.currentUserSessionVersion("2004");
        long revision = accessRevisionPort.currentRevision();
        String bearer = "Bearer " + tokenProvider.createToken(
                new CurrentUser("1", "admin", Set.of("users:update"), Map.of()));

        mockMvc.perform(post("/users/2004")
                        .param("revision", String.valueOf(revision))
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"调岗用户","organizationId":"org-bj"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        assertEquals(beforeVersion + 1, accessRevisionPort.currentUserSessionVersion("2004"));
    }

    private Set<String> resolveOrgIdsAs(String userId, String permission) {
        CurrentUser principal = new CurrentUser(userId, "user_" + userId, Set.of(), Map.of());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
        try {
            return permissionDataScopePort.resolveOrgIds(permission);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private Map<String, Set<String>> resolveAllOrgIdsAs(String userId) {
        CurrentUser principal = new CurrentUser(userId, "user_" + userId, Set.of(), Map.of());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
        try {
            return permissionDataScopePort.resolveAllOrgIds();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private void seedOrgs() {
        jdbc.update("""
                MERGE INTO sys_org (id, org_name, parent_id, org_level, enabled, create_by, create_time, create_ip)
                KEY(id) VALUES
                ('org-sh', '上海机构', 'org-root', 2, TRUE, 'test', CURRENT_TIMESTAMP(3), '127.0.0.1'),
                ('org-bj', '北京机构', 'org-root', 2, TRUE, 'test', CURRENT_TIMESTAMP(3), '127.0.0.1'),
                ('org-sz', '深圳机构', 'org-root', 2, TRUE, 'test', CURRENT_TIMESTAMP(3), '127.0.0.1'),
                ('org-disabled', '停用机构', 'org-root', 2, FALSE, 'test', CURRENT_TIMESTAMP(3), '127.0.0.1')
                """);
    }

    private void seedMenus() {
        jdbc.update("""
                MERGE INTO sys_menu (id, parent_id, name, kind, path, permission, sort_order, visible, cacheable, open_in_new_tab, create_by, create_time, create_ip)
                KEY(id) VALUES
                ('m-page', '0', '订单管理', 'PAGE', '/orders', NULL, 1, TRUE, FALSE, FALSE, 'test', CURRENT_TIMESTAMP(3), '127.0.0.1'),
                ('m-btn-query', 'm-page', '订单查询', 'BUTTON', NULL, 'orders:query', 1, TRUE, FALSE, FALSE, 'test', CURRENT_TIMESTAMP(3), '127.0.0.1'),
                ('m-btn-create', 'm-page', '订单新增', 'BUTTON', NULL, 'orders:create', 2, TRUE, FALSE, FALSE, 'test', CURRENT_TIMESTAMP(3), '127.0.0.1')
                """);
    }

    private void seedUser(String id, String username, String deptId, boolean enabled) {
        jdbc.update("""
                INSERT INTO sys_user (id, username, password, full_name, dept_id, enabled, gender, create_by, create_time, create_ip)
                VALUES (?, ?, 'hash', ?, ?, ?, 0, 'test', CURRENT_TIMESTAMP(3), '127.0.0.1')
                """, id, username, username, deptId, enabled);
    }

    private void seedGroup(String id, String kind, String code, String name, String orgId) {
        jdbc.update("""
                INSERT INTO sys_access_group (id, kind, code, name, org_id, create_by, create_time, create_ip)
                VALUES (?, ?, ?, ?, ?, 'test', CURRENT_TIMESTAMP(3), '127.0.0.1')
                """, id, kind, code, name, orgId);
    }

    private long seedMember(String groupId, String userId) {
        jdbc.update("""
                INSERT INTO sys_group_member (group_id, user_id, create_by, create_time, create_ip)
                VALUES (?, ?, 'test', CURRENT_TIMESTAMP(3), '127.0.0.1')
                """, groupId, userId);
        Long id = jdbc.queryForObject(
                "SELECT id FROM sys_group_member WHERE group_id = ? AND user_id = ?",
                Long.class, groupId, userId);
        return id == null ? 0L : id;
    }

    private void seedRoleScope(long memberId, String orgId) {
        jdbc.update("""
                INSERT INTO sys_data_scope (role_member_id, org_id, create_by, create_time, create_ip)
                VALUES (?, ?, 'test', CURRENT_TIMESTAMP(3), '127.0.0.1')
                """, memberId, orgId);
    }

    private void seedPositionScope(String positionId, String orgId) {
        jdbc.update("""
                INSERT INTO sys_data_scope (position_id, org_id, create_by, create_time, create_ip)
                VALUES (?, ?, 'test', CURRENT_TIMESTAMP(3), '127.0.0.1')
                """, positionId, orgId);
    }

    private void grantMenu(String groupId, String menuId) {
        jdbc.update("""
                INSERT INTO sys_group_menu (group_id, menu_id, create_by, create_time, create_ip)
                VALUES (?, ?, 'test', CURRENT_TIMESTAMP(3), '127.0.0.1')
                """, groupId, menuId);
    }
}
