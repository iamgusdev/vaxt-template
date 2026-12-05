package com.valcub.modules.user.domain;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

/**
 * System user domain record.
 */
public record SysUser(
        String id,
        String username,
        String passwordHash,
        String fullName,
        String organizationId,
        boolean enabled,
        int gender,
        String mobile,
        String email,
        String createBy,
        Instant createTime,
        String createIp,
        String updateBy,
        Instant updateTime,
        String updateIp
) {

    private static final int MIN_PASSWORD_LENGTH = 6;
    private static final int MAX_BCRYPT_BYTES = 72;

    public static boolean isValidRawPassword(String rawPassword) {
        return rawPassword != null
                && !rawPassword.isBlank()
                && rawPassword.length() >= MIN_PASSWORD_LENGTH
                && rawPassword.getBytes(StandardCharsets.UTF_8).length <= MAX_BCRYPT_BYTES;
    }
}
