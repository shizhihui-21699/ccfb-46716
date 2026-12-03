package org.ccfb.naming.naming;

import java.util.List;
import java.util.Map;

/** 中文数词、碳数词根与拼音排序键。 */
public final class Chinese {
    private Chinese() {}

    private static final String[] DIGITS = {"零", "一", "二", "三", "四", "五", "六", "七", "八", "九"};
    /** 碳数 1..10 的天干词根。 */
    public static final String[] STEM = {"甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸"};
    /** 英文碳数词根。 */
    public static final String[] STEM_EN = {
            "meth", "eth", "prop", "but", "pent", "hex", "hept", "oct", "non", "dec",
            "undec", "dodec", "tridec", "tetradec", "pentadec", "hexadec", "heptadec", "octadec", "nonadec", "icos"};

    /** 1..n 的中文数词（用于倍数前缀 二/三/四… 与 >10 碳链）。 */
    public static String numeral(int n) {
        if (n <= 0) return String.valueOf(n);
        if (n < 10) return DIGITS[n];
        if (n == 10) return "十";
        if (n < 20) return "十" + DIGITS[n - 10];
        if (n < 100) {
            int t = n / 10, u = n % 10;
            return DIGITS[t] + "十" + (u == 0 ? "" : DIGITS[u]);
        }
        return String.valueOf(n);
    }

    /** 碳数对应的中文母体词根（1=甲 … 10=癸，11=十一 …）。 */
    public static String stemCn(int carbons) {
        if (carbons >= 1 && carbons <= 10) return STEM[carbons - 1];
        return numeral(carbons);
    }

    public static String stemEn(int carbons) {
        if (carbons >= 1 && carbons <= STEM_EN.length) return STEM_EN[carbons - 1];
        return "carbon" + carbons;
    }

    /** 倍数前缀：2=二，3=三…（相同取代基合并时）。1 返回 ""。 */
    public static String multiplier(int count) {
        return count >= 2 ? numeral(count) : "";
    }

    /** 位次列表格式化：[2,3,5] -> "2,3,5"（中英文位次均为阿拉伯数字逗号分隔）。 */
    public static String locantsCsv(List<Integer> locs) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < locs.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(locs.get(i));
        }
        return sb.toString();
    }

    /** 英文名称中的位次组（与中文同为阿拉伯数字）。 */
    public static String locantsCsvEn(List<Integer> locs) { return locantsCsv(locs); }

    /** 常见命名词汇的拼音排序键（仅用于“拼音字母序”可选模式）。 */
    public static String pinyinKey(String cn) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cn.length(); i++) {
            char c = cn.charAt(i);
            String p = PINYIN.get(c);
            sb.append(p == null ? c : p);
        }
        return sb.toString();
    }

    private static final Map<Character, String> PINYIN = new java.util.HashMap<>();
    static {
        String[] chars = ("甲乙丙丁戊己庚辛壬癸一二三四五六七八九十环苯萘基氯溴氟碘羟氨硝亚巯氧硫磺羧酯酰胺腈醛酮醇酚烯炔烷异正叔仲新苄偶氮磷硅碳氢酸酐卤代")
                .split("");
        String[] pys = ("jia yi bing ding wu ji geng xin ren gui yi er san si wu liu qi ba jiu shi huan ben nai ji lv xiu fu dian qiang an xiao ya qiu yang liu huang suo zhi xian an jing quan tong chun fen xi que wan yi zheng shu zhong xin bian ou dan lin gui tan qing suan gan lu dai")
                .split(" ");
        for (int i = 0; i < chars.length && i < pys.length; i++) PINYIN.put(chars[i].charAt(0), pys[i]);
    }
}
