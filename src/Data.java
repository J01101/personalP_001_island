import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * 간단한 블록형 텍스트 데이터 파서.
 *   # 주석
 *   [블록종류]
 *   키=값
 * 같은 키가 여러 번 나오면 순서대로 모두 보관한다.
 */
public class Data {
    static class Block {
        final String type; final String file; final int line;
        final Map<String, List<String>> values = new LinkedHashMap<>();
        Block(String type, String file, int line) { this.type = type; this.file = file; this.line = line; }
        String get(String k) { List<String> v = values.get(k); return v == null ? null : v.get(0); }
        String get(String k, String def) { String v = get(k); return v == null ? def : v; }
        String req(String k) {
            String v = get(k);
            if (v == null) throw new IllegalStateException(file + ":" + line + " [" + type + "] 블록에 '" + k + "' 값이 없습니다.");
            return v;
        }
        int getInt(String k, int def) { String v = get(k); return v == null ? def : Integer.parseInt(v.trim()); }
        List<String> all(String k) { return values.getOrDefault(k, List.of()); }
    }

    static List<Block> parse(Path p) throws IOException {
        List<Block> out = new ArrayList<>();
        Block cur = null;
        List<String> lines = Files.readAllLines(p, StandardCharsets.UTF_8);
        for (int i = 0; i < lines.size(); i++) {
            String raw = lines.get(i);
            if (i == 0 && raw.startsWith("﻿")) raw = raw.substring(1);
            String s = raw.trim();
            if (s.isEmpty() || s.startsWith("#")) continue;
            if (s.startsWith("[") && s.endsWith("]")) {
                cur = new Block(s.substring(1, s.length() - 1).trim(), p.getFileName().toString(), i + 1);
                out.add(cur); continue;
            }
            int eq = s.indexOf('=');
            if (eq < 0 || cur == null) throw new IllegalStateException(p.getFileName() + ":" + (i + 1) + " 해석할 수 없는 줄: " + s);
            cur.values.computeIfAbsent(s.substring(0, eq).trim(), k -> new ArrayList<>()).add(s.substring(eq + 1).trim());
        }
        return out;
    }

    /** "불2,바람1" 또는 "불,불,바람" 형식의 원소 목록을 해석. */
    static Map<String, Integer> elements(String s) {
        Map<String, Integer> m = new LinkedHashMap<>();
        if (s == null || s.isBlank() || s.equals("-")) return m;
        for (String part : s.split(",")) {
            part = part.trim(); if (part.isEmpty()) continue;
            int i = part.length();
            while (i > 0 && Character.isDigit(part.charAt(i - 1))) i--;
            String name = part.substring(0, i);
            int n = i < part.length() ? Integer.parseInt(part.substring(i)) : 1;
            m.merge(name, n, Integer::sum);
        }
        return m;
    }

    static String elemText(Map<String, Integer> m) {
        if (m.isEmpty()) return "-";
        StringBuilder sb = new StringBuilder();
        for (var e : m.entrySet()) { if (sb.length() > 0) sb.append(" "); sb.append(e.getKey()).append(e.getValue()); }
        return sb.toString();
    }
}
