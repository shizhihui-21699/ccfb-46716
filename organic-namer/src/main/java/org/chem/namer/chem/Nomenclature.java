package org.chem.namer.chem;

import java.util.List;

/** 命名用词表：碳数天干、希腊数字前缀、常见取代基中英文名。 */
public final class Nomenclature {

    private Nomenclature() {}

    /** 中文碳数词干（天干 + 扩展），n 从 1 开始。 */
    public static String chineseStem(int n) {
        List<String> s = List.of(
                "甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸",
                "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十");
        if (n >= 1 && n <= s.size()) return s.get(n - 1);
        return String.valueOf(n);
    }

    /** 英文碳数词干。 */
    public static String englishStem(int n) {
        List<String> s = List.of(
                "meth", "eth", "prop", "but", "pent", "hex", "hept", "oct", "non", "dec",
                "undec", "dodec", "tridec", "tetradec", "pentadec", "hexadec", "heptadec",
                "octadec", "nonadec", "icos");
        if (n >= 1 && n <= s.size()) return s.get(n - 1);
        return n + "ane-"; // 超出范围时的兜底
    }

    /** 中文倍数词头。 */
    public static String chineseMultiplier(int n) {
        return switch (n) {
            case 2 -> "二";
            case 3 -> "三";
            case 4 -> "四";
            case 5 -> "五";
            case 6 -> "六";
            case 7 -> "七";
            case 8 -> "八";
            case 9 -> "九";
            case 10 -> "十";
            default -> String.valueOf(n);
        };
    }

    /** 英文倍数词头（简单取代基用 di/tri…，复杂取代基用 bis/tris…）。 */
    public static String englishMultiplier(int n, boolean complex) {
        if (!complex) {
            return switch (n) {
                case 2 -> "di";
                case 3 -> "tri";
                case 4 -> "tetra";
                case 5 -> "penta";
                case 6 -> "hexa";
                case 7 -> "hepta";
                case 8 -> "octa";
                case 9 -> "nona";
                case 10 -> "deca";
                default -> String.valueOf(n);
            };
        }
        return switch (n) {
            case 2 -> "bis";
            case 3 -> "tris";
            case 4 -> "tetrakis";
            case 5 -> "pentakis";
            case 6 -> "hexakis";
            default -> englishMultiplier(n, false) + "kis";
        };
    }

    /** 位次列表转字符串：中文用逗号，英文同样用逗号。 */
    public static String locants(List<Integer> locs) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < locs.size(); i++) {
            if (i > 0) b.append(',');
            b.append(locs.get(i));
        }
        return b.toString();
    }
}
