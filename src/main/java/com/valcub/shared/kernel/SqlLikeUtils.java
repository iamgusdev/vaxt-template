package com.valcub.shared.kernel;

/**
 * Escapes SQL LIKE metacharacters so user-supplied search queries match literally.
 */
public final class SqlLikeUtils {

    private SqlLikeUtils() {
    }

    public static String escape(String query) {
        if (query == null) {
            return "";
        }
        String trimmed = query.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        return trimmed
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
