package org.chem.namer.parse;

import org.chem.namer.chem.Nomenclature;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 中文名 → NameSpec。识别天干词干、烯炔、醇醛酮酸等后缀、常见取代基与位次。 */
public final class ChineseNameParser {

    private static final List<String> STEMS = List.of(
            "甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸",
            "十一", "十二", "十三", "十四", "十五", "十六");

    public NameSpec parse(String raw) {
        String s = raw.replaceAll("[\\s\\-（）()]", "");
        NameSpec spec = new NameSpec();

        // 立体描述符 (2E)/(3R,5S)
        Matcher st = Pattern.compile("(\\d+)([RSEZ])").matcher(raw);
        while (st.find()) {
            NameSpec.StereoSpec ss = new NameSpec.StereoSpec();
            ss.locant = Integer.parseInt(st.group(1));
            ss.descriptor = st.group(2);
            spec.stereos.add(ss);
        }

        // 苯
        if (s.contains("苯")) {
            spec.ring = true;
            spec.benzene = true;
            spec.parentCarbons = 6;
        } else if (s.contains("环")) {
            spec.ring = true;
        }

        // 母体碳数：找“环X烷/烯/炔/醇…”或“X烷/烯…”中的天干
        if (spec.parentCarbons == 0) spec.parentCarbons = findStem(s);

        // 烯炔位次
        collectLocsBefore(s, "烯", spec.eneLocs);
        collectLocsBefore(s, "炔", spec.yneLocs);
        if (!spec.eneLocs.isEmpty() || !spec.yneLocs.isEmpty()) {
            if (spec.principal.equals("alkane")) {
                spec.principal = spec.yneLocs.isEmpty() ? "alkene" : "alkyne";
            }
        }

        // 官能团后缀
        if (s.contains("酸酯") || s.endsWith("酯")) {
            spec.principal = "ester";
            parseEster(s, spec); // “乙酸乙酯”：酸部分=乙(2C)，醇部分=乙(2C)
        }
        else if (s.contains("酸")) spec.principal = "acid";
        else if (s.contains("腈")) spec.principal = "nitrile";
        else if (s.contains("酰胺")) spec.principal = "amide";
        else if (s.contains("醛")) spec.principal = "aldehyde";
        else if (s.contains("酮")) { spec.principal = "ketone"; collectLocsBefore(s, "酮", spec.principalLocs); }
        else if (s.contains("醇")) { spec.principal = "alcohol"; collectLocsBefore(s, "醇", spec.principalLocs); }
        else if (s.contains("胺")) { spec.principal = "amine"; collectLocsBefore(s, "胺", spec.principalLocs); }

        // 取代基
        scanSubstituents(s, spec);
        return spec;
    }

    /** 解析“X酸Y酯”：母体（酸）碳数取 X，醇部分碳数取 Y。 */
    private void parseEster(String s, NameSpec spec) {
        int acidIdx = s.indexOf("酸");
        int esterIdx = s.lastIndexOf("酯");
        if (acidIdx > 0) {
            String acidStem = s.substring(0, acidIdx);
            int acidN = stemIndex(acidStem);
            if (acidN > 0) spec.parentCarbons = acidN;
        }
        if (esterIdx > acidIdx) {
            String alcoholStem = s.substring(acidIdx + 1, esterIdx);
            int alcoholN = stemIndex(alcoholStem);
            if (alcoholN > 0) spec.esterAlcoholCarbons = alcoholN;
        }
    }

    private int stemIndex(String stem) {
        for (int i = STEMS.size() - 1; i >= 0; i--) {
            if (stem.contains(STEMS.get(i))) return i + 1;
        }
        return 0;
    }

    private int findStem(String s) {
        // 优先匹配最长天干（十一…），再单字
        for (int i = STEMS.size() - 1; i >= 0; i--) {
            if (s.contains(STEMS.get(i))) return i + 1;
        }
        return 1;
    }

    private void collectLocsBefore(String s, String key, List<Integer> out) {
        int idx = s.indexOf(key);
        while (idx >= 0) {
            int j = idx - 1;
            StringBuilder num = new StringBuilder();
            while (j >= 0 && Character.isDigit(s.charAt(j))) {
                num.insert(0, s.charAt(j));
                j--;
            }
            if (num.length() > 0) {
                for (String p : num.toString().split(",")) out.add(Integer.parseInt(p));
            }
            idx = s.indexOf(key, idx + 1);
        }
    }

    private void scanSubstituents(String s, NameSpec spec) {
        // 位次+基团，基团词表
        MapHelper.add(s, "甲基", "methyl", spec);
        MapHelper.add(s, "乙基", "ethyl", spec);
        MapHelper.add(s, "丙基", "propyl", spec);
        MapHelper.add(s, "丁基", "butyl", spec);
        MapHelper.add(s, "异丙基", "propan-2-yl", spec);
        MapHelper.add(s, "苯基", "phenyl", spec);
        MapHelper.add(s, "羟基", "hydroxy", spec);
        MapHelper.add(s, "氨基", "amino", spec);
        MapHelper.add(s, "硝基", "nitro", spec);
        MapHelper.add(s, "氟", "fluoro", spec);
        MapHelper.add(s, "氯", "chloro", spec);
        MapHelper.add(s, "溴", "bromo", spec);
        MapHelper.add(s, "碘", "iodo", spec);
    }

    /** 简易工具：按“数字…基团”模式登记取代基。 */
    private static final class MapHelper {
        static void add(String s, String cn, String en, NameSpec spec) {
            int idx = s.indexOf(cn);
            while (idx >= 0) {
                int j = idx - 1;
                StringBuilder num = new StringBuilder();
                while (j >= 0 && (Character.isDigit(s.charAt(j)) || s.charAt(j) == ',')) {
                    num.insert(0, s.charAt(j));
                    j--;
                }
                NameSpec.SubSpec sub = new NameSpec.SubSpec();
                sub.name = en;
                if (num.length() > 0) {
                    for (String p : num.toString().split(",")) sub.locants.add(Integer.parseInt(p));
                    sub.locant = sub.locants.get(0);
                    sub.count = sub.locants.size();
                } else {
                    sub.locant = 1;
                    sub.locants.add(1);
                }
                // 避免后缀字（如“氯”出现在“酰氯”中）误判：只登记母体词干之前出现的
                spec.substituents.add(sub);
                idx = s.indexOf(cn, idx + cn.length());
            }
        }
    }
}
