package com.valcub.shared.kernel;

import com.valcub.vaxt.model.CurrentUser;

import java.util.Map;

/**
 * Resolves the canonical string user ID ({@code sys_user.id}) from {@link CurrentUser}.
 */
public final class ActorId {

    public static final String SYS_USER_ID_KEY = "sysUserId";
    public static final String SESSION_VERSION_KEY = "sessionVersion";

    private ActorId() {
    }

    public static String resolve(CurrentUser user) {
        if (user == null) {
            return "system";
        }
        Map<String, Object> extra = user.extra();
        if (extra != null) {
            Object raw = extra.get(SYS_USER_ID_KEY);
            if (raw != null) {
                String value = String.valueOf(raw).trim();
                if (!value.isEmpty()) {
                    return value;
                }
            }
        }
        return String.valueOf(user.userId());
    }

    public static long sessionVersion(CurrentUser user) {
        if (user == null || user.extra() == null) {
            return 0L;
        }
        Object raw = user.extra().get(SESSION_VERSION_KEY);
        if (raw instanceof Number n) {
            return n.longValue();
        }
        if (raw instanceof String s) {
            try {
                return Long.parseLong(s.trim());
            } catch (NumberFormatException ignored) {
                return 0L;
            }
        }
        return 0L;
    }
}
