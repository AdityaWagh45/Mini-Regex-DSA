package server;

import java.util.List;

/**
 * Minimal JSON writing helpers for the API response.
 *
 * <p>The project deliberately avoids a JSON dependency. These helpers cover the
 * small value set the API needs: strings, integers, booleans, and arrays.</p>
 */
final class Json {
    private Json() {
    }

    static String string(String value) {
        if (value == null) {
            return "null";
        }

        StringBuilder out = new StringBuilder(value.length() + 2);
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    // Escape control characters and lone surrogates so the
                    // response is always valid UTF-8 JSON.
                    if (c < 0x20 || Character.isSurrogate(c)) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.append('"').toString();
    }

    static String intArray(List<Integer> values) {
        StringBuilder out = new StringBuilder(values.size() * 4 + 2);
        out.append('[');
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                out.append(',');
            }
            out.append(values.get(i));
        }
        return out.append(']').toString();
    }
}
