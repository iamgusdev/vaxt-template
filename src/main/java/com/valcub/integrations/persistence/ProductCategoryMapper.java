package com.valcub.integrations.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;
import java.util.Set;

@Mapper
public interface ProductCategoryMapper {

    record Row(
            String id,
            String code,
            String name,
            int sortOrder,
            boolean enabled,
            String orgId,
            String workflowStatus,
            Long workflowInstanceId,
            long revision,
            String createBy,
            Instant createTime,
            String updateBy,
            Instant updateTime
    ) {
    }

    List<Row> selectPage(
            @Param("code") String code,
            @Param("name") String name,
            @Param("scopeMode") String scopeMode,
            @Param("actorUserId") String actorUserId,
            @Param("actorDeptId") String actorDeptId,
            @Param("orgIds") Set<String> orgIds,
            @Param("offset") int offset,
            @Param("limit") int limit
    );

    long countPage(
            @Param("code") String code,
            @Param("name") String name,
            @Param("scopeMode") String scopeMode,
            @Param("actorUserId") String actorUserId,
            @Param("actorDeptId") String actorDeptId,
            @Param("orgIds") Set<String> orgIds
    );

    Row selectById(@Param("id") String id);

    int insert(
            @Param("id") String id,
            @Param("code") String code,
            @Param("name") String name,
            @Param("sortOrder") int sortOrder,
            @Param("enabled") boolean enabled,
            @Param("orgId") String orgId,
            @Param("createBy") String createBy,
            @Param("createTime") Instant createTime
    );

    int updateByIdAndRevision(
            @Param("id") String id,
            @Param("code") String code,
            @Param("name") String name,
            @Param("sortOrder") int sortOrder,
            @Param("enabled") boolean enabled,
            @Param("orgId") String orgId,
            @Param("expectedRevision") long expectedRevision,
            @Param("updateBy") String updateBy,
            @Param("updateTime") Instant updateTime
    );

    int deleteByIdAndRevision(
            @Param("id") String id,
            @Param("expectedRevision") long expectedRevision
    );

    int updateWorkflowState(
            @Param("id") String id,
            @Param("workflowStatus") String workflowStatus,
            @Param("workflowInstanceId") Long workflowInstanceId
    );
}
