package com.valcub.modules.dictionary.domain;

import java.math.BigInteger;
import java.util.Set;

public final class DictionaryValues {
    private static final BigInteger MAX_INTEGER = BigInteger.valueOf(9_007_199_254_740_991L);
    public static final Set<String> TYPES = Set.of("string", "boolean", "integer");

    private DictionaryValues() {}

    /** Returns null for a value that cannot round-trip between JSON, the database and a browser. */
    public static String encode(String type, Object value) {
        return switch (type) {
            case "boolean" -> value instanceof Boolean b ? b.toString() : null;
            case "string" -> value instanceof String s && !s.isBlank() && s.strip().equals(s)
                    && s.codePointCount(0, s.length()) <= 128 ? s : null;
            case "integer" -> {
                if (!(value instanceof Integer || value instanceof Long || value instanceof BigInteger
                        || value instanceof Short || value instanceof Byte)) {
                    yield null;
                }
                BigInteger integer = new BigInteger(value.toString());
                yield integer.abs().compareTo(MAX_INTEGER) <= 0 ? integer.toString() : null;
            }
            default -> throw new IllegalStateException("Unsupported dictionary type: " + type);
        };
    }

    public static Object decode(String type, String value) {
        return switch (type) {
            case "boolean" -> switch (value) {
                case "true" -> true;
                case "false" -> false;
                default -> throw new IllegalStateException("Invalid stored boolean");
            };
            case "integer" -> Long.valueOf(value);
            case "string" -> value;
            default -> throw new IllegalStateException("Unsupported dictionary type: " + type);
        };
    }
}
