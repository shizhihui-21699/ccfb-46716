package org.chem.namer.json;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 极简 JSON 序列化（保持插入顺序）。 */
public final class JsonWriter {
    private final StringBuilder sb = new StringBuilder();

    public static String write(Object v) {
        JsonWriter w = new JsonWriter();
        w.value(v);
        return w.sb.toString();
    }

    public static Map<String, Object> obj(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    private void value(Object v) {
        if (v == null) {
            sb.append("null");
        } else if (v instanceof String s) {
            string(s);
        } else if (v instanceof Boolean b) {
            sb.append(b.booleanValue());
        } else if (v instanceof Number n) {
            number(n);
        } else if (v instanceof Map<?, ?> m) {
            object(m);
        } else if (v instanceof List<?> l) {
            array(l);
        } else if (v instanceof Object[] arr) {
            sb.append('[');
            for (int i = 0; i < arr.length; i++) {
                if (i > 0) sb.append(',');
                value(arr[i]);
            }
            sb.append(']');
        } else {
            string(v.toString());
        }
    }

    private void number(Number n) {
        if (n instanceof Double d) {
            if (d.isNaN() || d.isInfinite()) {
                sb.append("null");
            } else if (d == Math.rint(d) && !Double.isInfinite(d) && Math.abs(d) < 1e15) {
                sb.append(d.longValue());
            } else {
                sb.append(d);
            }
        } else if (n instanceof Float f) {
            number(f.doubleValue());
        } else {
            sb.append(n);
        }
    }

    private void object(Map<?, ?> m) {
        sb.append('{');
        boolean first = true;
        for (Map.Entry<?, ?> e : m.entrySet()) {
            if (!first) sb.append(',');
            first = false;
            string(String.valueOf(e.getKey()));
            sb.append(':');
            value(e.getValue());
        }
        sb.append('}');
    }

    private void array(List<?> l) {
        sb.append('[');
        for (int i = 0; i < l.size(); i++) {
            if (i > 0) sb.append(',');
            value(l.get(i));
        }
        sb.append(']');
    }

    private void string(String s) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        sb.append('"');
    }
}
