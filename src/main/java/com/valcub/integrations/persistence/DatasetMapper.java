package com.valcub.integrations.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

@Mapper
public interface DatasetMapper {

    record DatasetRow(
            String id,
            String datasetId,
            String name,
            String sourceType,
            String tableName,
            String sqlText,
            String rowKey,
            String orgField,
            String creatorField,
            boolean allowCreate,
            boolean allowUpdate,
            boolean allowDelete,
            String fieldsJson,
            long revision,
            String createBy,
            Instant createTime,
            String updateBy,
            Instant updateTime
    ) {
    }

    List<DatasetRow> selectAll();

    DatasetRow selectByDatasetId(@Param("datasetId") String datasetId);

    int insert(
            @Param("id") String id,
            @Param("datasetId") String datasetId,
            @Param("name") String name,
            @Param("sourceType") String sourceType,
            @Param("tableName") String tableName,
            @Param("sqlText") String sqlText,
            @Param("rowKey") String rowKey,
            @Param("orgField") String orgField,
            @Param("creatorField") String creatorField,
            @Param("allowCreate") boolean allowCreate,
            @Param("allowUpdate") boolean allowUpdate,
            @Param("allowDelete") boolean allowDelete,
            @Param("fieldsJson") String fieldsJson,
            @Param("actorId") String actorId,
            @Param("now") Instant now
    );

    int update(
            @Param("datasetId") String datasetId,
            @Param("name") String name,
            @Param("sourceType") String sourceType,
            @Param("tableName") String tableName,
            @Param("sqlText") String sqlText,
            @Param("rowKey") String rowKey,
            @Param("orgField") String orgField,
            @Param("creatorField") String creatorField,
            @Param("allowCreate") boolean allowCreate,
            @Param("allowUpdate") boolean allowUpdate,
            @Param("allowDelete") boolean allowDelete,
            @Param("fieldsJson") String fieldsJson,
            @Param("expectedRevision") long expectedRevision,
            @Param("actorId") String actorId,
            @Param("now") Instant now
    );

    int deleteByDatasetId(@Param("datasetId") String datasetId);
}
