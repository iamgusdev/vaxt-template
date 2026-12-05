package com.valcub.modules.auth;

import com.valcub.modules.auth.repository.AuthAccountMapper;
import com.valcub.modules.auth.repository.AuthAccountMapper.DbUserRecord;
import com.valcub.shared.kernel.ActorId;
import com.valcub.shared.port.AccessRevisionPort;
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
    private final AccessRevisionPort accessRevisionPort;

    public DatabaseUserCredentialsProvider(
            AuthAccountMapper authAccountMapper,
            MenuReadPort menuReadPort,
            AccessRevisionPort accessRevisionPort
    ) {
        this.authAccountMapper = authAccountMapper;
        this.menuReadPort = menuReadPort;
        this.accessRevisionPort = accessRevisionPort;
    }

    @Override
    public Optional<AuthUser> loadByUsername(String username) {
        if (username == null || username.isBlank()) {
            return Optional.empty();
        }
        DbUserRecord dbUser = authAccountMapper.findByUsername(username.trim());
        if (dbUser == null) {
            return Optional.empty();
        }
        long numericId = parseNumericId(dbUser.id());
        List<String> dbPerms = menuReadPort.listGrantedPermissionsByUserId(dbUser.id());
        List<String> roleCodes = menuReadPort.listRoleCodesByUserId(dbUser.id());
        Set<String> roles = new LinkedHashSet<>(dbPerms);
        roles.addAll(roleCodes);
        roles.add("USER");
        long sessionVersion = accessRevisionPort.currentUserSessionVersion(dbUser.id());
        return Optional.of(new AuthUser(
                new CurrentUser(numericId, dbUser.username(), roles, Map.of(
                        ActorId.SYS_USER_ID_KEY, dbUser.id(),
                        ActorId.SESSION_VERSION_KEY, sessionVersion,
                        "fullName", dbUser.fullName() == null ? "" : dbUser.fullName(),
                        "deptId", dbUser.deptId() == null ? "" : dbUser.deptId()
                )),
                dbUser.password(),
                dbUser.enabled(),
                false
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
