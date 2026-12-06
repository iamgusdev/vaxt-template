package com.valcub.modules.datapage.repository;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

@Mapper
public interface DataPageMapper {

    record PageRow(
            String id,
            String name,
            String datasetId,
            String datasetRevision,
            String draftSpecJson,
            String dataScopePolicy,
            boolean workflowEnabled,
            String workflowNodesJson,
            long draftRevision,
            int publishedVersion,
            String publishedReleaseId,
            String createBy,
            Instant createTime,
            String updateBy,
            Instant updateTime
    ) {
    }

    record ReleaseRow(
            String id,
            String pageId,
            int version,
            String datasetId,
            String datasetRevision,
            String specJson,
            String dataScopePolicy,
            boolean workflowEnabled,
            String workflowNodesJson,
            Long workflowDefId,
            String workflowFlowCode,
            String publishedBy,
            Instant publishedTime
    ) {
    }

    record TagRow(String pageId, String tag) {
    }

    record GroupOptionRow(String id, String code, String name) {
    }

    List<PageRow> selectCatalog(
            @Param("tag") String tag,
            @Param("keyword") String keyword,
            @Param("offset") int offset,
            @Param("limit") int limit
    );

    long countCatalog(
            @Param("tag") String tag,
            @Param("keyword") String keyword
    );

    PageRow selectById(@Param("id") String id);

    List<PageRow> selectPublishedPages();

    List<TagRow> selectTagsByPageIds(@Param("pageIds") List<String> pageIds);

    List<String> selectTagsByPageId(@Param("pageId") String pageId);

    int insertPage(
            @Param("id") String id,
            @Param("name") String name,
            @Param("datasetId") String datasetId,
            @Param("datasetRevision") String datasetRevision,
            @Param("draftSpecJson") String draftSpecJson,
            @Param("dataScopePolicy") String dataScopePolicy,
            @Param("workflowEnabled") boolean workflowEnabled,
            @Param("workflowNodesJson") String workflowNodesJson,
            @Param("actorId") String actorId,
            @Param("now") Instant now
    );

    int updateDraft(
            @Param("id") String id,
            @Param("draftSpecJson") String draftSpecJson,
            @Param("dataScopePolicy") String dataScopePolicy,
            @Param("workflowEnabled") boolean workflowEnabled,
            @Param("workflowNodesJson") String workflowNodesJson,
            @Param("expectedRevision") long expectedRevision,
            @Param("actorId") String actorId,
            @Param("now") Instant now
    );

    int updateMetadata(
            @Param("id") String id,
            @Param("name") String name,
            @Param("expectedRevision") long expectedRevision,
            @Param("actorId") String actorId,
            @Param("now") Instant now
    );

    int deleteTagsByPageId(@Param("pageId") String pageId);

    int insertTags(@Param("pageId") String pageId, @Param("tags") List<String> tags);

    int insertRelease(
            @Param("id") String id,
            @Param("pageId") String pageId,
            @Param("version") int version,
            @Param("datasetId") String datasetId,
            @Param("datasetRevision") String datasetRevision,
            @Param("specJson") String specJson,
            @Param("dataScopePolicy") String dataScopePolicy,
            @Param("workflowEnabled") boolean workflowEnabled,
            @Param("workflowNodesJson") String workflowNodesJson,
            @Param("workflowDefId") Long workflowDefId,
            @Param("workflowFlowCode") String workflowFlowCode,
            @Param("actorId") String actorId,
            @Param("now") Instant now
    );

    int markPublished(
            @Param("id") String id,
            @Param("publishedVersion") int publishedVersion,
            @Param("publishedReleaseId") String publishedReleaseId,
            @Param("expectedRevision") long expectedRevision,
            @Param("actorId") String actorId,
            @Param("now") Instant now
    );

    ReleaseRow selectReleaseById(@Param("id") String id);

    List<ReleaseRow> selectReleasesByIds(@Param("ids") Collection<String> ids);

    ReleaseRow selectReleaseByWorkflowDefId(@Param("workflowDefId") long workflowDefId);

    String selectIdempotencyResult(@Param("scopeKey") String scopeKey);

    int insertIdempotency(
            @Param("scopeKey") String scopeKey,
            @Param("resultId") String resultId,
            @Param("now") Instant now
    );

    List<GroupOptionRow> selectAccessGroupsByKind(
            @Param("kind") String kind,
            @Param("q") String q
    );
}
