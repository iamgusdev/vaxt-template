package com.valcub.modules.menu.repository;

import com.valcub.modules.menu.domain.model.MenuKind;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * MyBatis mapper for {@code sys_menu} and {@code sys_permission}.
 */
@Mapper
public interface MenuMapper {

    record MenuRow(
            String id,
            String parentId,
            String name,
            MenuKind kind,
            String path,
            String permission,
            int sortOrder,
            boolean visible,
            boolean cacheable,
            boolean openInNewTab,
            String icon
    ) {
    }

    List<MenuRow> selectAll();

    List<MenuRow> searchPage(@Param("q") String q, @Param("offset") long offset, @Param("size") int size);

    long countSearch(@Param("q") String q);

    List<String> selectChildIds(@Param("parentId") String parentId);

    int insertMenu(
            @Param("id") String id,
            @Param("parentId") String parentId,
            @Param("name") String name,
            @Param("kind") MenuKind kind,
            @Param("path") String path,
            @Param("permission") String permission,
            @Param("sortOrder") int sortOrder,
            @Param("visible") boolean visible,
            @Param("cacheable") boolean cacheable,
            @Param("openInNewTab") boolean openInNewTab,
            @Param("icon") String icon,
            @Param("createBy") String createBy,
            @Param("createTime") Instant createTime,
            @Param("createIp") String createIp
    );

    int updateMenu(
            @Param("id") String id,
            @Param("parentId") String parentId,
            @Param("name") String name,
            @Param("kind") MenuKind kind,
            @Param("path") String path,
            @Param("permission") String permission,
            @Param("sortOrder") int sortOrder,
            @Param("visible") boolean visible,
            @Param("cacheable") boolean cacheable,
            @Param("openInNewTab") boolean openInNewTab,
            @Param("icon") String icon,
            @Param("updateBy") String updateBy,
            @Param("updateTime") Instant updateTime,
            @Param("updateIp") String updateIp
    );

    int updateSortOrder(
            @Param("id") String id,
            @Param("sortOrder") int sortOrder,
            @Param("updateBy") String updateBy,
            @Param("updateTime") Instant updateTime,
            @Param("updateIp") String updateIp
    );

    int deleteById(@Param("id") String id);

    long countPermission(@Param("code") String code);

    int insertPermission(
            @Param("code") String code,
            @Param("name") String name,
            @Param("createBy") String createBy,
            @Param("createTime") Instant createTime,
            @Param("createIp") String createIp
    );
}
