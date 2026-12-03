package org.ccfb.naming.naming;

import org.ccfb.naming.cip.Cip;
import org.ccfb.naming.model.Molecule;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 把前缀条目按“相同名称合并、位次收集、规则排序”组装成名称块。 */
public final class NameAssembler {
    private NameAssembler() {}

    public static final class Group {
        public PrefixItem template;
        public List<Integer> locs = new ArrayList<>();
        public int count;
        public boolean nLocant;
        /** 环上唯一取代基在 1 位时，名称中省略位次（如 乙基环己烷、硝基苯）。 */
        public boolean omitLocant;

        public String cnBlock() {
            if (omitLocant) {
                return template.complex ? "(" + template.cn + ")" : template.cn;
            }
            String locText;
            if (nLocant) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < count; i++) { if (i > 0) sb.append(','); sb.append('N'); }
                locText = sb.toString();
            } else {
                List<Integer> sorted = new ArrayList<>(locs);
                sorted.sort(Integer::compareTo);
                locText = Chinese.locantsCsv(sorted);
            }
            return template.blockCn(locText, count);
        }

        public String enBlock() {
            if (omitLocant) {
                return template.complex ? "(" + template.en + ")" : template.en;
            }
            String locText;
            if (nLocant) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < count; i++) { if (i > 0) sb.append(','); sb.append('N'); }
                locText = sb.toString();
            } else {
                List<Integer> sorted = new ArrayList<>(locs);
                sorted.sort(Integer::compareTo);
                locText = Chinese.locantsCsv(sorted);
            }
            String mult = enMultiplier(count, template.en);
            String name = template.complex ? "(" + template.en + ")" : template.en;
            return locText + "-" + mult + name;
        }
    }

    /**
     * 环母体且只有一个碳前缀、其位次恰为 1 时，省略该块的位次（CCS/教材惯例）。
     * N-取代块不受影响。
     */
    public static void applyRingSingleOmission(List<Group> groups, boolean ringParent) {
        if (!ringParent) return;
        List<Group> carbonGroups = new ArrayList<>();
        for (Group g : groups) if (!g.nLocant) carbonGroups.add(g);
        if (carbonGroups.size() == 1) {
            Group g = carbonGroups.get(0);
            if (g.count == 1 && g.locs.size() == 1 && g.locs.get(0) == 1) g.omitLocant = true;
        }
    }

    public static String enMultiplier(int count, String baseEn) {
        if (count <= 1) return "";
        // 单一取代基名内部已含 di/tri 的情况（如 dimethyl）不在此处理；外层合并用 di/tri
        return switch (count) {
            case 2 -> "di";
            case 3 -> "tri";
            case 4 -> "tetra";
            case 5 -> "penta";
            case 6 -> "hexa";
            case 7 -> "hepta";
            case 8 -> "octa";
            case 9 -> "nona";
            case 10 -> "deca";
            default -> Chinese.numeral(count);
        };
    }

    /**
     * 分组并排序。orderMode: alpha=CCS2017 英文名字母序（默认）；sequence=传统次序规则（低优先在前）；pinyin=拼音序。
     */
    public static List<Group> groupAndSort(Molecule m, List<PrefixItem> items, String orderMode) {
        Map<String, Group> map = new LinkedHashMap<>();
        for (PrefixItem it : items) {
            String key = (it.nLocant ? "N|" : "C|") + it.cn;
            Group g = map.get(key);
            if (g == null) {
                g = new Group();
                g.template = it;
                g.nLocant = it.nLocant;
                map.put(key, g);
            }
            g.locs.add(it.loc);
        }
        List<Group> groups = new ArrayList<>(map.values());
        groups.forEach(g -> g.count = g.locs.size());

        Comparator<Group> cmp;
        if ("pinyin".equals(orderMode)) {
            cmp = Comparator.comparing(g -> g.template.pinyinKey);
        } else if ("sequence".equals(orderMode)) {
            cmp = (a, b) -> {
                PrefixItem pa = a.template, pb = b.template;
                if (pa.cipRoot < 0 || pb.cipRoot < 0 || m == null) {
                    return pa.alphaKey.compareTo(pb.alphaKey);
                }
                int c = Cip.compareRoots(m, pa.cipRoot, pa.cipBlocked, pb.cipRoot, pb.cipBlocked);
                return -c; // 次序规则：CIP 较优基团后列出 => 低优先在前
            };
        } else {
            // alpha（CCS-2017 英文字母序，默认）
            cmp = Comparator.comparing((Group g) -> g.template.alphaKey)
                    .thenComparing(g -> g.template.cn);
        }
        groups.sort(cmp);
        return groups;
    }

    public static String joinCn(List<Group> groups) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < groups.size(); i++) {
            if (i > 0) sb.append('-');
            sb.append(groups.get(i).cnBlock());
        }
        // 前缀块与母体词根之间不加连字符（块内已含“位次-名称”）；
        // 但若最后一个块本身以位次片段结尾（不会，块以名称结尾），无需处理。
        return sb.toString();
    }

    public static String joinEn(List<Group> groups) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < groups.size(); i++) {
            if (i > 0) sb.append(' ');
            sb.append(groups.get(i).enBlock());
        }
        return sb.toString();
    }
}
