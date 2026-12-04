package com.valcub.modules.user.repository;

import com.valcub.modules.user.domain.SysUser;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * MyBatis mapper for {@code sys_user} and related {@code sys_group_member} cleanup.
 */
@Mapper
public interface UserMapper {

    int insert(SysUser user);

    int updateProfile(SysUser user);

    int updateStatus(
            @Param("id") String id,
            @Param("enabled") boolean enabled,
            @Param("updateBy") String updateBy,
            @Param("updateTime") Instant updateTime,
            @Param("updateIp") String updateIp
    );

    int updatePassword(
            @Param("id") String id,
            @Param("passwordHash") String passwordHash,
            @Param("updateBy") String updateBy,
            @Param("updateTime") Instant updateTime,
            @Param("updateIp") String updateIp
    );

    SysUser selectById(@Param("id") String id);

    long countByUsername(@Param("username") String username);

    long countUsers(@Param("organizationId") String organizationId, @Param("q") String q);

    List<SysUser> selectUsersPage(
            @Param("organizationId") String organizationId,
            @Param("q") String q,
            @Param("offset") long offset,
            @Param("size") int size
    );

    int deleteById(@Param("userId") String userId);
}
