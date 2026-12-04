package com.valcub.modules.auth;

import com.valcub.modules.auth.repository.AuthAccountMapper;
import com.valcub.modules.auth.repository.AuthAccountMapper.DbUserRecord;
import com.valcub.shared.port.MenuReadPort;
import com.valcub.vaxt.model.AuthUser;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.port.UserCredentialsProvider;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * {@link UserCredentialsProvider} backed by {@code sys_user} via MyBatis.
 */
@Component
public class DatabaseUserCredentialsProvider implements UserCredentialsProvider {

    private final AuthAccountMapper authAccountMapper;
    private final MenuReadPort menuReadPort;

    public DatabaseUserCredentialsProvider(AuthAccountMapper authAccountMapper, MenuReadPort menuReadPort) {
        this.authAccountMapper = authAccountMapper;
        this.menuReadPort = menuReadPort;
    }

    @Override
    public Optional<AuthUser> loadByUsername(String username) {
        DbUserRecord dbUser = authAccountMapper.findByUsername(username);
        if (dbUser == null || !dbUser.enabled()) {
            return Optional.empty();
        }
        long numericId = parseNumericId(dbUser.id());
        List<String> dbPerms = menuReadPort.listGrantedPermissionsByUserId(dbUser.id());
        Set<String> roles = new LinkedHashSet<>(dbPerms);
        roles.add("USER");
        if ("1".equals(dbUser.id()) || "admin".equalsIgnoreCase(dbUser.username())) {
            roles.add("ADMIN");
        }
        return Optional.of(new AuthUser(
                new CurrentUser(numericId, dbUser.username(), roles, Map.of(
                        "sysUserId", dbUser.id(),
                        "fullName", dbUser.fullName(),
                        "deptId", dbUser.deptId() == null ? "" : dbUser.deptId()
                )),
                dbUser.password()
        ));
    }

    private static long parseNumericId(String id) {
        try {
            return Long.parseLong(id);
        } catch (NumberFormatException ignored) {
            return Math.abs((long) id.hashCode());
        }
    }
}
