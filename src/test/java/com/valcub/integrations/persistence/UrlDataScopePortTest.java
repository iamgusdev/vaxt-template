package com.valcub.integrations.persistence;

import com.valcub.shared.domain.DataScopePolicy;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.shared.port.UrlDataScopePort;
import com.valcub.shared.port.UrlDataScopePort.UrlDataScope;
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

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UrlDataScopePortTest {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    UrlDataScopePort urlDataScopePort;

    @Autowired
    AccessRevisionPort accessRevisionPort;

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenProvider tokenProvider;

    @Test
    void resolvesPerSourceRoleAndPositionScopesMergedUnionAndRevocation() {
        seedOrgs();
        seedMenus();
        seedUser("2001", "alice_scope", "org-sh", true);
        seedUser("2002", "bob_scope", "org-sz", true);

        seedGroup("r-purchase", "ROLE", "PURCHASE", "采购角色", null);
        seedGroup("p-beijing", "POSITION", "BJ_POS", "北京岗位", "org-bj");

        long alicePurchaseMemberId = seedMember("r-purchase", "2001");
        long bobPurchaseMemberId = seedMember("r-purchase", "2002");
        seedMember("p-beijing", "2001");

        seedRoleScope(alicePurchaseMemberId, "org-sh");
        seedRoleScope(bobPurchaseMemberId, "org-sz");
        seedPositionScope("p-beijing", "org-bj");

        grantMenu("r-purchase", "m-101");
        grantMenu("p-beijing", "m-102");

        // Unauthenticated context returns empty
        SecurityContextHolder.clearContext();
        assertEquals(Optional.empty(), urlDataScopePort.resolve("/data-pages/101"));

        UrlDataScope page101 = resolveAs("2001", "/data-pages/101").orElseThrow();
        assertEquals("2001", page101.userId());
        assertEquals("m-101", page101.menuId());
        assertEquals("org-sh", page101.deptId());
        assertEquals(1, page101.roles().size());
        assertEquals("r-purchase", page101.roles().getFirst().roleId());
        assertEquals(Set.of("org-sh"), page101.roles().getFirst().orgIds());
        assertTrue(page101.positions().isEmpty());
        assertEquals(Set.of("org-sh"), page101.mergedOrgIds());

        // Grant position to 101 as well -> union becomes {org-sh, org-bj}, bob's org-sz never leaks
        grantMenu("p-beijing", "m-101");
        UrlDataScope expanded = resolveAs("2001", "/data-pages/101").orElseThrow();
        assertEquals(1, expanded.roles().size());
        assertEquals(1, expanded.positions().size());
        assertEquals(Set.of("org-sh"), expanded.roles().getFirst().orgIds());
        assertEquals(Set.of("org-bj"), expanded.positions().getFirst().orgIds());
        assertEquals(Set.of("org-sh", "org-bj"), expanded.mergedOrgIds());
        assertEquals(Set.of("org-sh"), expanded.orgIdsForRoles(Set.of("r-purchase")));
        assertEquals(Set.of("org-bj"), expanded.orgIdsForPositions(Set.of("p-beijing")));

        // Revoke position from 101 -> falls back to {org-sh}
        jdbc.update("DELETE FROM sys_group_menu WHERE group_id = 'p-beijing' AND menu_id = 'm-101'");
        UrlDataScope revoked = resolveAs("2001", "/data-pages/101").orElseThrow();
        assertTrue(revoked.positions().isEmpty());
        assertEquals(Set.of("org-sh"), revoked.mergedOrgIds());
    }

    @Test
    void enforcesDisabledOrgsDisabledUsersEmptyScopeAndExactPageMatch() {
        seedOrgs();
        seedMenus();
        seedUser("2003", "empty_scope", "org-disabled", true);
        seedGroup("r-empty", "ROLE", "EMPTY_ROLE", "空范围角色", null);
        long memberId = seedMember("r-empty", "2003");
        seedRoleScope(memberId, "org-disabled");
        grantMenu("r-empty", "m-101");
        grantMenu("r-empty", "m-dir");

        // Disabled org is filtered out -> empty orgIds, disabled user dept -> null deptId
        UrlDataScope emptyScope = resolveAs("2003", "/data-pages/101").orElseThrow();
        assertNull(emptyScope.deptId());
        assertEquals(1, emptyScope.roles().size());
        assertTrue(emptyScope.roles().getFirst().orgIds().isEmpty());
        assertTrue(emptyScope.mergedOrgIds().isEmpty());
        assertFalse(DataScopePolicy.of(DataScopePolicy.Kind.MENU_ORG_SCOPE)
                .allowsRecord("2003", emptyScope.deptId(), emptyScope.mergedOrgIds(), "2003", "org-disabled"));
        assertFalse(DataScopePolicy.of(DataScopePolicy.Kind.SELF_ORG)
                .allowsRecord("2003", emptyScope.deptId(), emptyScope.mergedOrgIds(), "2003", "org-disabled"));

        // DIRECTORY menu or case-mismatched URL must not resolve
        assertEquals(Optional.empty(), resolveAs("2003", "/data-pages-dir"));
        assertEquals(Optional.empty(), resolveAs("2003", "/Data-Pages/101"));

        // Disabled user returns empty
        jdbc.update("UPDATE sys_user SET enabled = FALSE WHERE id = '2003'");
        assertEquals(Optional.empty(), resolveAs("2003", "/data-pages/101"));
    }

    private Optional<UrlDataScope> resolveAs(String userId, String menuUrl) {
        CurrentUser principal = new CurrentUser(userId, "user_" + userId, Set.of(), Map.of());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, java.util.List.of()));
        try {
            return urlDataScopePort.resolve(menuUrl);
        } finally {
            SecurityContextHolder.clearContext();
        }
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
                MERGE INTO sys_menu (id, parent_id, name, kind, path, sort_order, visible, cacheable, open_in_new_tab, create_by, create_time, create_ip)
                KEY(id) VALUES
                ('m-dir', '0', '业务目录', 'DIRECTORY', '/data-pages-dir', 1, TRUE, FALSE, FALSE, 'test', CURRENT_TIMESTAMP(3), '127.0.0.1'),
                ('m-101', 'm-dir', '商品分类', 'PAGE', '/data-pages/101', 1, TRUE, FALSE, FALSE, 'test', CURRENT_TIMESTAMP(3), '127.0.0.1'),
                ('m-102', 'm-dir', '采购对账', 'PAGE', '/data-pages/102', 2, TRUE, FALSE, FALSE, 'test', CURRENT_TIMESTAMP(3), '127.0.0.1')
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
