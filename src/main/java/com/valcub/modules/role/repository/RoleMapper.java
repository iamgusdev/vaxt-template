package com.valcub.modules.role.repository;

import com.valcub.modules.role.domain.model.RoleGroup;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

/**
 * MyBatis mapper for role persistence across {@code sys_access_group}, {@code sys_group_menu},
 * {@code sys_group_member}, and {@code sys_data_scope}.
 */
@Mapper
public interface RoleMapper {

    record MemberScopeRow(String userId, String orgId) {
    }

    final class MemberScopeInsertRow {
        private final long roleMemberId;
        private final String orgId;

        public MemberScopeInsertRow(long roleMemberId, String orgId) {
            this.roleMemberId = roleMemberId;
            this.orgId = orgId;
        }

        public long getRoleMemberId() {
            return roleMemberId;
        }

        public String getOrgId() {
            return orgId;
        }
    }

    final class MemberInsertRow {
        private Long id;
        private final String groupId;
        private final String userId;
        private final String actorId;
        private final Instant createTime;
        private final String clientIp;

        public MemberInsertRow(
                String groupId,
                String userId,
                String actorId,
                Instant createTime,
                String clientIp
        ) {
            this.groupId = groupId;
            this.userId = userId;
            this.actorId = actorId;
            this.createTime = createTime;
            this.clientIp = clientIp;
        }

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getGroupId() {
            return groupId;
        }

        public String getUserId() {
            return userId;
        }

        public String getActorId() {
            return actorId;
        }

        public Instant getCreateTime() {
            return createTime;
        }

        public String getClientIp() {
            return clientIp;
        }
    }

    long countByKeyword(@Param("q") String q);

    List<RoleGroup> selectPage(@Param("q") String q, @Param("offset") long offset, @Param("size") int size);

    RoleGroup selectById(@Param("id") String id);

    long countByCode(@Param("code") String code, @Param("excludeId") String excludeId);

    List<String> selectMenuIds(@Param("groupId") String groupId);

    List<MemberScopeRow> selectMemberRows(@Param("groupId") String groupId);

    int insertGroup(
            @Param("id") String id,
            @Param("code") String code,
            @Param("name") String name,
            @Param("actorId") String actorId,
            @Param("createTime") Instant createTime,
            @Param("clientIp") String clientIp
    );

    int updateGroup(
            @Param("id") String id,
            @Param("code") String code,
            @Param("name") String name,
            @Param("actorId") String actorId,
            @Param("updateTime") Instant updateTime,
            @Param("clientIp") String clientIp
    );

    int deleteGroup(@Param("id") String id);

    int deleteGroupMenus(@Param("groupId") String groupId);

    int insertGroupMenus(
            @Param("groupId") String groupId,
            @Param("menuIds") Collection<String> menuIds,
            @Param("actorId") String actorId,
            @Param("createTime") Instant createTime,
            @Param("clientIp") String clientIp
    );

    int deleteMemberScopesByGroup(@Param("groupId") String groupId);

    int deleteGroupMembers(@Param("groupId") String groupId);

    int insertGroupMember(MemberInsertRow row);

    int insertRoleMemberScopes(
            @Param("scopes") Collection<MemberScopeInsertRow> scopes,
            @Param("actorId") String actorId,
            @Param("createTime") Instant createTime,
            @Param("clientIp") String clientIp
    );

    int deleteMemberScopesByUserId(@Param("userId") String userId);

    int deleteGroupMembersByUserId(@Param("userId") String userId);
}
