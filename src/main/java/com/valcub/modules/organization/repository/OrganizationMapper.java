package com.valcub.modules.organization.repository;

import com.valcub.modules.organization.domain.rule.OrganizationDecider.LevelUpdate;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * MyBatis mapper for {@code sys_org}.
 */
@Mapper
public interface OrganizationMapper {

    record OrganizationRow(
            String id,
            String parentId,
            String name,
            int level,
            boolean enabled
    ) {
    }

    List<OrganizationRow> selectAll();

    List<OrganizationRow> searchPage(@Param("q") String q, @Param("offset") long offset, @Param("size") int size);

    long countSearch(@Param("q") String q);

    int insert(
            @Param("id") String id,
            @Param("name") String name,
            @Param("parentId") String parentId,
            @Param("level") int level,
            @Param("enabled") boolean enabled,
            @Param("createBy") String createBy,
            @Param("createTime") Instant createTime,
            @Param("createIp") String createIp
    );

    int update(
            @Param("id") String id,
            @Param("name") String name,
            @Param("parentId") String parentId,
            @Param("level") int level,
            @Param("enabled") boolean enabled,
            @Param("updateBy") String updateBy,
            @Param("updateTime") Instant updateTime,
            @Param("updateIp") String updateIp
    );

    int updateLevels(
            @Param("cascades") List<LevelUpdate> cascades,
            @Param("updateBy") String updateBy,
            @Param("updateTime") Instant updateTime,
            @Param("updateIp") String updateIp
    );

    int deleteById(@Param("id") String id);
}
