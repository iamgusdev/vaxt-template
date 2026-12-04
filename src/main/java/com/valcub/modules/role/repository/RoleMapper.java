package com.valcub.modules.role.repository;

import com.valcub.modules.role.domain.model.RoleGroup;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * MyBatis mapper for role persistence across {@code sys_access_group}, {@code sys_group_menu},
 * {@code sys_group_member}, and {@code sys_data_scope}.
 */
@Mapper
public interface RoleMapper {

    record MemberScopeRow(String userId, String orgId) {
    }

    final class MemberInsertRow {
        private Long id;
        private final String groupId;
        private final String userId;
        private final String actorId;
        private final String clientIp;

        public MemberInsertRow(String groupId, String userId, String actorId, String clientIp) {
            this.groupId = groupId;
            this.userId = userId;
            this.actorId = actorId;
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
            @Param("clientIp") String clientIp
    );

    int updateGroup(
            @Param("id") String id,
            @Param("code") String code,
            @Param("name") String name,
            @Param("actorId") String actorId,
            @Param("clientIp") String clientIp
    );

    int deleteGroup(@Param("id") String id);

    int deleteGroupMenus(@Param("groupId") String groupId);

    int insertGroupMenu(
            @Param("groupId") String groupId,
            @Param("menuId") String menuId,
            @Param("actorId") String actorId,
            @Param("clientIp") String clientIp
    );

    int deleteMemberScopesByGroup(@Param("groupId") String groupId);

    int deleteGroupMembers(@Param("groupId") String groupId);

    int insertGroupMember(MemberInsertRow row);

    int insertMemberScope(
            @Param("roleMemberId") long roleMemberId,
            @Param("orgId") String orgId,
            @Param("actorId") String actorId,
            @Param("clientIp") String clientIp
    );

    int deleteMemberScopesByUserId(@Param("userId") String userId);

    int deleteGroupMembersByUserId(@Param("userId") String userId);
}
