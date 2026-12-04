package com.valcub.modules.auth.repository;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * MyBatis mapper for loading authenticated user credentials from {@code sys_user}.
 */
@Mapper
public interface AuthAccountMapper {

    record DbUserRecord(String id, String username, String password, String fullName, String deptId, boolean enabled) {
    }

    DbUserRecord findByUsername(@Param("username") String username);

    DbUserRecord findById(@Param("id") String id);
}
