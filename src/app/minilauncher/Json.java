package app.minilauncher;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads JSON. Plain Java, unlike org.json, so what uses it can be tested on a computer. */
final class Json {
    private final String s;
    private int at;
    private Json(String s) { this.s = s; }

    /** Lists, maps, strings, booleans, null, and numbers as Long or Double. */
    static Object read(String text) {
        Json j = new Json(text);
        Object o = j.value(0);
        j.space();
        if (j.at != text.length()) throw j.bad();
        return o;
    }
    private IllegalArgumentException bad() { return new IllegalArgumentException("not JSON at " + at); }
    private void space() { while (at < s.length() && " \t\r\n".indexOf(s.charAt(at)) >= 0) at++; }
    private char peek() { space(); if (at >= s.length()) throw bad(); return s.charAt(at); }
    private void eat(char c) { if (peek() != c) throw bad(); at++; }

    private Object value(int depth) {
        if (depth > 20) throw bad();
        char c = peek();
        if (c == '"') return string();
        if (c == '[') {
            List<Object> l = new ArrayList<>();
            at++;
            if (peek() == ']') { at++; return l; }
            while (true) { l.add(value(depth + 1)); if (peek() == ']') { at++; return l; } eat(','); }
        }
        if (c == '{') {
            Map<String, Object> m = new LinkedHashMap<>();
            at++;
            if (peek() == '}') { at++; return m; }
            while (true) {
                if (peek() != '"') throw bad();
                String k = string();
                eat(':');
                m.put(k, value(depth + 1));
                if (peek() == '}') { at++; return m; }
                eat(',');
            }
        }
        if (word("true")) return true;
        if (word("false")) return false;
        if (word("null")) return null;
        int from = at;
        while (at < s.length() && "+-.eE0123456789".indexOf(s.charAt(at)) >= 0) at++;
        String n = s.substring(from, at);
        if (n.isEmpty() || n.length() > 40) throw bad();
        try { return Long.valueOf(n); } catch (NumberFormatException e) { return Double.valueOf(n); }
    }
    private boolean word(String w) { if (!s.startsWith(w, at)) return false; at += w.length(); return true; }

    private String string() {
        StringBuilder b = new StringBuilder();
        for (at++; ; at++) {
            if (at >= s.length()) throw bad();
            char c = s.charAt(at);
            if (c == '"') { at++; return b.toString(); }
            if (c < 0x20) throw bad();
            if (c != '\\') { b.append(c); continue; }
            if (++at >= s.length()) throw bad();
            c = s.charAt(at);
            int i = "\"\\/bfnrt".indexOf(c);
            if (i >= 0) { b.append("\"\\/\b\f\n\r\t".charAt(i)); continue; }
            if (c != 'u' || at + 4 >= s.length()) throw bad();
            int n = 0;
            for (int k = 0; k < 4; k++) { int d = Character.digit(s.charAt(++at), 16); if (d < 0) throw bad(); n = n * 16 + d; }
            b.append((char) n);
        }
    }
}
