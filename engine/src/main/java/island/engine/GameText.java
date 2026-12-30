package island.engine;

import java.util.*;

/** 게임 글 만들기: 말·대상·효과의 이름, 한글 조사. 판의 상태를 쓰지 않는다 */
public final class GameText {
    private GameText() { }

    static String kindName(String k) {
        switch (k) {
            case "explorer": return "침식Ⅰ"; case "town": return "침식Ⅱ"; case "fort": return "침식Ⅲ";
            case "native": return "주민"; case "invader": return "침식(침식Ⅰ/침식Ⅱ)"; case "any_invader": return "침식";
            case "beast": return "병정"; case "wilds": return "미로"; case "disease": return "다과회"; case "strife": return "말다툼"; case "blight": return "얼룩";
            default: return k;
        }
    }
    /** 손패용 짧은 대상 이름 */
    static String targetShort(String t) {
        List<String> out = new ArrayList<>();
        for (String a : t.split("/")) {
            switch (a) {
                case "any": out.add("아무 땅"); break; case "invaders": out.add("침식 땅"); break;
                case "natives": out.add("주민 땅"); break; case "blight": out.add("얼룩 땅"); break;
                case "coastal": out.add("경계"); break; case "inland": out.add("내륙"); break;
                case "building": out.add("침식Ⅱ·침식Ⅲ 땅"); break; case "noblight": out.add("얼룩 없는 땅"); break;
                case "beasts": out.add("병정 땅"); break; case "wilds": out.add("미로 땅"); break;
                case "disease": out.add("다과회 땅"); break; case "strife": out.add("말다툼 땅"); break;
                case "ravage": out.add("공격 지형"); break; case "build": out.add("강화 지형"); break;
                case "grove": out.add("성소"); break; case "nobuilding": out.add("침식Ⅱ·Ⅲ 없는 땅"); break; case "presence": out.add("내 꿈조각 땅"); break;
                case "natives&building": out.add("주민+침식Ⅱ·Ⅲ 땅"); break; case "natives&invaders": out.add("주민+침식 땅"); break;
                default: out.add(targetText(a));
            }
        }
        return String.join("/", out);
    }
    static String targetText(String t) {
        List<String> out = new ArrayList<>();
        for (String a : t.split("/")) {
            switch (a) {
                case "any": out.add("아무 땅"); break; case "invaders": out.add("침식이 있는 땅"); break;
                case "natives": out.add("주민이 있는 땅"); break; case "blight": out.add("얼룩이 있는 땅"); break;
                case "coastal": out.add("경계 땅"); break; case "inland": out.add("내륙 땅"); break;
                case "building": out.add("침식Ⅱ/침식Ⅲ이 있는 땅"); break; case "noblight": out.add("얼룩이 없는 땅"); break;
                case "beasts": out.add("병정이 있는 땅"); break; case "wilds": out.add("미로가 있는 땅"); break;
                case "disease": out.add("다과회가 있는 땅"); break; case "strife": out.add("말다툼이 있는 땅"); break;
                case "ravage": out.add("이번 공격 지형"); break; case "build": out.add("이번 강화 지형"); break;
                case "grove": out.add("성소"); break; case "nobuilding": out.add("침식Ⅱ/침식Ⅲ이 없는 땅"); break; case "presence": out.add("수호자의 꿈조각이 있는 땅"); break;
                case "natives&invaders": out.add("주민+침식 있는 땅"); break;
                case "natives&building": out.add("주민과 침식Ⅱ/침식Ⅲ이 있는 땅"); break;
                default: out.add(a.replace("&", "이면서 "));
            }
        }
        return String.join(" 또는 ", out);
    }
    /** 손패 부채꼴용 아주 짧은 효과 요약: 한 줄에 효과 하나 ("피해 2", "황폐 -1"). */
    static String briefText(String effect) {
        if (effect != null && effect.contains("|")) { // 둘 중 하나 고르기
            List<String> alts = new ArrayList<>();
            for (String a : effect.split("\\|")) alts.add(briefText(a).replace("\n", ", "));
            return String.join("\n또는 ", alts);
        }
        List<String> out = new ArrayList<>();
        if (effect == null) return "";
        for (String op : effect.split(";")) {
            String[] p = op.trim().split(":");
            String n = p.length > 1 ? p[p.length - 1] : "";
            String k = p.length > 2 ? shortKind(p[1]) : "";
            String t;
            switch (p[0]) {
                case "damage": t = "피해 " + n; break;
                case "damage_each": t = "각각 피해 " + n; break;
                case "fear": t = "혼란 " + n; break;
                case "add_presence": t = "꿈조각 +" + n; break;
                case "defend": t = "방어 +" + n; break;
                case "native_strike": t = "주민 반격"; break;
                case "add_native": t = "주민 +" + n; break;
                case "remove_blight": t = "얼룩 -" + n; break;
                case "push": t = k + " 밀기 " + n; break;
                case "gather": t = k + " 끌기 " + n; break;
                case "remove": t = k + " -" + n; break;
                case "destroy": t = k + " 파괴 " + n; break;
                case "add": t = k + " +" + n; break;
                case "blight": t = "얼룩 +" + n; break;
                case "skip_build": t = "강화 막기"; break;
                case "skip_ravage": t = "공격 막기"; break;
                case "energy": case "energy_present": t = "에너지 +" + n; break;
                case "beast_strike": t = "병정 습격"; break;
                case "beast_if_none": t = "병정 없으면 +1"; break;
                case "damage_per_presence": t = "꿈조각당 피해 " + n; break;
                case "spread": t = "꿈조각 " + p[1] + "곳 피해 " + n; break;
                case "reclaim": t = "카드 회수 " + n; break;
                case "damage_per_native": t = "주민당 피해 " + n; break;
                case "shelter": t = "주민 보호"; break;
                case "native_first": t = "주민 선제"; break;
                case "downgrade": t = "격하 " + n; break;
                case "upgrade": t = "격상 " + n; break;
                case "s_energy": t = "동료 에너지 +" + n; break;
                case "s_plays": t = "동료 카드 +" + n; break;
                case "s_haste": t = "동료 빠르게"; break;
                case "s_reclaim": t = "동료 회수 " + n; break;
                case "s_elem": t = "동료 원소"; break;
                default: t = null;
            }
            if (t != null && !out.contains(t)) out.add(t);
        }
        return String.join("\n", out);
    }
    private static String shortKind(String k) {
        switch (k) {
            case "invader": case "any_invader": return "침식";
            default: return kindName(k);
        }
    }
    /** 효과 코드를 읽기 쉬운 말로 (카드 강화 설명 등). */
    static String unit(String kind) { return kind.equals("native") ? "명" : kind.equals("beast") ? "마리" : "개"; }
    /** beast_strike / native_strike 뒤에 붙은 배수 (거대 버섯 땅이면 2, 없으면 1) */
    static int times(String[] op) { return op.length > 1 ? Integer.parseInt(op[1].trim()) : 1; }
    static String effectText(String effect) {
        if (effect.contains("|")) { // 둘 중 하나 고르기
            List<String> alts = new ArrayList<>();
            for (String a : effect.split("\\|")) alts.add(effectText(a));
            return String.join(" 또는 ", alts);
        }
        List<String> out = new ArrayList<>();
        for (String op : effect.split(";")) {
            String[] p = op.trim().split(":");
            String n = p.length > 1 ? p[p.length - 1] : "";
            switch (p[0]) {
                case "damage": out.add("피해 " + n); break;
                case "damage_each": out.add("모든 침식에 각각 피해 " + n); break;
                case "fear": out.add("혼란 " + n); break;
                case "defend": out.add("방어 " + n); break;
                case "native_strike": out.add("주민이 맞서 싸움(침식에 먼저 맞고, 살아남은 최대 3명이 1명당 피해 " + 2 * times(p) + ")"); break;
                case "add_native": out.add("주민 " + n); break;
                case "remove_blight": out.add("얼룩 " + n + "개 제거"); break;
                case "blight": out.add("이 땅에 얼룩 " + n); break;
                case "add_presence": out.add("내 꿈조각 " + n + "개 놓기"); break;
                case "push": out.add(kindName(p[1]) + " " + n + unit(p[1]) + " 밀어내기"); break;
                case "gather": out.add(kindName(p[1]) + " " + n + unit(p[1]) + " 끌어오기"); break;
                case "remove": out.add(kindName(p[1]) + " " + n + unit(p[1]) + " 제거"); break;
                case "destroy": out.add(kindName(p[1]) + " " + n + unit(p[1]) + " 파괴"); break;
                case "add": out.add(kindName(p[1]) + " " + n); break;
                case "skip_build": out.add("다음 강화 무효"); break;
                case "skip_ravage": out.add("다음 공격 무효"); break;
                case "energy": out.add("에너지 " + n); break;
                case "beast_strike": out.add("병정 습격(병정 1마리당 피해 " + 2 * times(p) + ")"); break;
                case "beast_if_none": out.add("병정이 없으면 병정 1"); break;
                case "damage_per_presence": out.add("이 땅의 내 꿈조각 1개당 피해 " + n); break;
                case "spread": out.add("내 꿈조각이 있는 다른 땅 " + p[1] + "곳까지 피해 " + n + "씩"); break;
                case "reclaim": out.add("버린 카드 " + n + "장 회수"); break;
                case "damage_per_native": out.add("주민 1명당 피해 " + n); break;
                case "shelter": out.add("주민 공격 피해 없음"); break;
                case "native_first": out.add("공격 전 주민이 먼저 반격"); break;
                case "downgrade": out.add("격하 " + n + "번"); break;
                case "upgrade": out.add("격상 " + n + "번"); break;
                case "energy_present": out.add("이 땅에 꿈조각이 있는 수호자 에너지 " + n); break;
                case "s_energy": out.add("대상 수호자 에너지 +" + n); break;
                case "s_plays": out.add("대상 수호자 다음 턴 카드 사용 +" + n); break;
                case "s_haste": out.add("대상 수호자 느린 능력을 빠르게"); break;
                case "s_reclaim": out.add("대상 수호자 카드 " + n + "장 회수"); break;
                case "s_elem": out.add("대상 수호자 원소 " + n.replace(",", " ")); break;
                default: out.add(op.trim());
            }
        }
        return String.join(", ", out);
    }
    static String slotText(String card) { return card == null ? "-" : card.replace("+", " 또는 "); }
    static boolean batchim(String w) {
        if (w == null || w.isEmpty()) return false;
        char c = w.charAt(w.length() - 1);
        if (c >= '0' && c <= '9') return "013678".indexOf(c) >= 0; // 영, 일, 삼, 육, 칠, 팔
        if (c < 0xAC00 || c > 0xD7A3) return false;
        return (c - 0xAC00) % 28 != 0;
    }
    static boolean rieul(String w) { char c = w.isEmpty() ? 0 : w.charAt(w.length() - 1); return c >= 0xAC00 && c <= 0xD7A3 && (c - 0xAC00) % 28 == 8; }
    /** 단어 + 조사. p = "을" "이" "은" "로" "과" 중 하나 (받침 없는 꼴은 자동) */
    public static String j(String w, String p) {
        boolean b = batchim(w);
        switch (p) {
            case "을": return w + (b ? "을" : "를");
            case "이": return w + (b ? "이" : "가");
            case "은": return w + (b ? "은" : "는");
            case "과": return w + (b ? "과" : "와");
            case "로": return w + (b && !rieul(w) ? "으로" : "로");
            default: return w + p;
        }
    }
}
