package org.chem.namer.json;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 极简递归下降 JSON 解析器。 */
public final class JsonParser {
    private final String s;
    private int pos;

    private JsonParser(String s) {
        this.s = s;
    }

    public static Object parse(String text) {
        JsonParser p = new JsonParser(text);
        p.ws();
        Object v = p.value();
        p.ws();
        if (p.pos != p.s.length()) throw new IllegalArgumentException("JSON 尾部有多余字符，位置 " + p.pos);
        return v;
    }

    private Object value() {
        ws();
        if (pos >= s.length()) throw err("意外结束");
        char c = s.charAt(pos);
        return switch (c) {
            case '{' -> object();
            case '[' -> array();
            case '"' -> string();
            case 't', 'f' -> bool();
            case 'n' -> nul();
            default -> number();
        };
    }

    private Map<String, Object> object() {
        Map<String, Object> m = new LinkedHashMap<>();
        expect('{');
        ws();
        if (peek() == '}') { pos++; return m; }
        while (true) {
            ws();
            String k = string();
            ws();
            expect(':');
            Object v = value();
            m.put(k, v);
            ws();
            char c = next();
            if (c == '}') return m;
            if (c != ',') throw err("对象中应为 , 或 }");
        }
    }

    private List<Object> array() {
        List<Object> l = new ArrayList<>();
        expect('[');
        ws();
        if (peek() == ']') { pos++; return l; }
        while (true) {
            l.add(value());
            ws();
            char c = next();
            if (c == ']') return l;
            if (c != ',') throw err("数组中应为 , 或 ]");
        }
    }

    private String string() {
        expect('"');
        StringBuilder b = new StringBuilder();
        while (true) {
            char c = next();
            if (c == '"') return b.toString();
            if (c == '\\') {
                char e = next();
                switch (e) {
                    case '"' -> b.append('"');
                    case '\\' -> b.append('\\');
                    case '/' -> b.append('/');
                    case 'n' -> b.append('\n');
                    case 'r' -> b.append('\r');
                    case 't' -> b.append('\t');
                    case 'b' -> b.append('\b');
                    case 'f' -> b.append('\f');
                    case 'u' -> {
                        int hex = Integer.parseInt(s.substring(pos, pos + 4), 16);
                        pos += 4;
                        b.append((char) hex);
                    }
                    default -> throw err("非法转义 \\" + e);
                }
            } else {
                b.append(c);
            }
        }
    }

    private Object number() {
        int start = pos;
        if (peek() == '-') pos++;
        while (pos < s.length() && Character.isDigit(s.charAt(pos))) pos++;
        boolean isDouble = false;
        if (peek() == '.') {
            isDouble = true;
            pos++;
            while (pos < s.length() && Character.isDigit(s.charAt(pos))) pos++;
        }
        if (peek() == 'e' || peek() == 'E') {
            isDouble = true;
            pos++;
            if (peek() == '+' || peek() == '-') pos++;
            while (pos < s.length() && Character.isDigit(s.charAt(pos))) pos++;
        }
        String t = s.substring(start, pos);
        if (t.isEmpty() || "-".equals(t)) throw err("非法数字");
        return isDouble ? Double.valueOf(t) : Long.valueOf(t);
    }

    private Boolean bool() {
        if (s.startsWith("true", pos)) { pos += 4; return Boolean.TRUE; }
        if (s.startsWith("false", pos)) { pos += 5; return Boolean.FALSE; }
        throw err("非法字面量");
    }

    private Object nul() {
        if (s.startsWith("null", pos)) { pos += 4; return null; }
        throw err("非法字面量");
    }

    private void ws() {
        while (pos < s.length()) {
            char c = s.charAt(pos);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') pos++;
            else break;
        }
    }

    private char peek() {
        return pos >= s.length() ? '\0' : s.charAt(pos);
    }

    private char next() {
        if (pos >= s.length()) throw err("意外结束");
        return s.charAt(pos++);
    }

    private void expect(char c) {
        if (pos >= s.length() || s.charAt(pos) != c) throw err("期望 '" + c + "'");
        pos++;
    }

    private IllegalArgumentException err(String msg) {
        return new IllegalArgumentException("JSON 解析失败（位置 " + pos + "）：" + msg);
    }
}
