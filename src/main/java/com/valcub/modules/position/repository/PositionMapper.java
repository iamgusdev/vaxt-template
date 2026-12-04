package com.valcub.modules.position.repository;

import com.valcub.modules.position.domain.model.PositionGroup;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * MyBatis mapper for position persistence across {@code sys_access_group}, {@code sys_group_menu},
 * {@code sys_group_member}, and {@code sys_data_scope}.
 */
@Mapper
public interface PositionMapper {

    long countByFilter(@Param("q") String q, @Param("organizationId") String organizationId);

    List<PositionGroup> selectPage(
            @Param("q") String q,
            @Param("organizationId") String organizationId,
            @Param("offset") long offset,
            @Param("size") int size
    );

    List<PositionGroup> selectAll();

    PositionGroup selectById(@Param("id") String id);

    long countByCode(@Param("code") String code, @Param("excludeId") String excludeId);

    List<String> selectMenuIds(@Param("groupId") String groupId);

    List<String> selectPositionScope(@Param("positionId") String positionId);

    List<String> selectMemberUserIds(@Param("groupId") String groupId);

    int insertGroup(
            @Param("id") String id,
            @Param("code") String code,
            @Param("name") String name,
            @Param("organizationId") String organizationId,
            @Param("actorId") String actorId,
            @Param("clientIp") String clientIp
    );

    int updateGroup(
            @Param("id") String id,
            @Param("code") String code,
            @Param("name") String name,
            @Param("organizationId") String organizationId,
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

    int deletePositionScopes(@Param("positionId") String positionId);

    int insertPositionScope(
            @Param("positionId") String positionId,
            @Param("orgId") String orgId,
            @Param("actorId") String actorId,
            @Param("clientIp") String clientIp
    );

    int deleteGroupMembers(@Param("groupId") String groupId);

    int insertGroupMember(
            @Param("groupId") String groupId,
            @Param("userId") String userId,
            @Param("actorId") String actorId,
            @Param("clientIp") String clientIp
    );
}
