package com.valcub.modules.user.repository;

import com.valcub.modules.user.domain.SysUser;
import com.valcub.shared.kernel.SqlLikeUtils;
import com.valcub.vaxt.model.PageQuery;
import com.valcub.vaxt.model.PageResult;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * MyBatis-backed repository for {@link SysUser}.
 */
@Repository
public class UserRepository {

    private final UserMapper userMapper;

    public UserRepository(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    public void insert(SysUser user) {
        userMapper.insert(user);
    }

    public void updateProfile(SysUser user) {
        userMapper.updateProfile(user);
    }

    public void updateStatus(SysUser user) {
        userMapper.updateStatus(
                user.id(),
                user.enabled(),
                user.updateBy(),
                user.updateTime(),
                user.updateIp()
        );
    }

    public void updatePassword(SysUser user) {
        userMapper.updatePassword(
                user.id(),
                user.passwordHash(),
                user.updateBy(),
                user.updateTime(),
                user.updateIp()
        );
    }

    public Optional<SysUser> findById(String id) {
        return Optional.ofNullable(userMapper.selectById(id));
    }

    public boolean existsByUsername(String username) {
        if (username == null || username.isBlank()) {
            return false;
        }
        return userMapper.countByUsername(username.trim()) > 0;
    }

    public PageResult<SysUser> findPage(String organizationId, String q, PageQuery query) {
        String normalizedOrgId = (organizationId == null || organizationId.isBlank()) ? null : organizationId.trim();
        String escapedQ = SqlLikeUtils.escape(q);
        String normalizedQ = escapedQ.isEmpty() ? null : escapedQ;
        long total = userMapper.countUsers(normalizedOrgId, normalizedQ);
        if (total == 0) {
            return PageResult.empty(query);
        }
        List<SysUser> items = userMapper.selectUsersPage(normalizedOrgId, normalizedQ, query.offset(), query.size());
        return PageResult.of(items, total, query);
    }

    public boolean deleteById(String userId) {
        return userMapper.deleteById(userId) > 0;
    }
}
