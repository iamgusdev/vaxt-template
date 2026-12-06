package com.valcub.integrations.persistence;

import com.valcub.shared.port.DataPageMenuBindingPort.Binding;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

@Mapper
public interface DataPageMenuBindingMapper {

    Binding selectActiveByPageId(@Param("pageId") String pageId);

    Binding selectAnyByPageId(@Param("pageId") String pageId);

    Binding selectActiveByMenuId(@Param("menuId") String menuId);

    List<Binding> selectActiveByPageIds(@Param("pageIds") Collection<String> pageIds);

    List<Binding> selectAllActive();

    String selectMenuIdByPath(@Param("path") String path);

    int insertManagedMenu(
            @Param("id") String id,
            @Param("parentId") String parentId,
            @Param("name") String name,
            @Param("path") String path,
            @Param("sortOrder") int sortOrder,
            @Param("actorId") String actorId,
            @Param("now") Instant now,
            @Param("clientIp") String clientIp
    );

    int upsertBinding(
            @Param("pageId") String pageId,
            @Param("menuId") String menuId,
            @Param("menuPath") String menuPath,
            @Param("actorId") String actorId,
            @Param("now") Instant now
    );

    int deactivateBinding(
            @Param("pageId") String pageId,
            @Param("expectedMenuId") String expectedMenuId,
            @Param("expectedRevision") long expectedRevision
    );
}
