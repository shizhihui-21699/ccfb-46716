package org.chem.namer.parse;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 英文名 → NameSpec。先定位母体词，再从其前缀中扫描取代基。
 * 支持教学范围：直链/环烃、烯炔、醇醛酮酸腈酰胺酯胺、卤素/烷基/苯基/羟基/氨基/硝基。
 */
public final class EnglishNameParser {

    private static final Map<String, Integer> STEMS = new LinkedHashMap<>();
    private static final Map<String, String> HALO = Map.of(
            "fluoro", "F", "chloro", "Cl", "bromo", "Br", "iodo", "I");
    private static final List<String> GROUP_WORDS = List.of(
            "methyl", "ethyl", "propyl", "butyl", "pentyl", "isopropyl",
            "phenyl", "hydroxy", "amino", "nitro", "fluoro", "chloro", "bromo", "iodo",
            "methoxy", "ethoxy", "propoxy");

    static {
        String[] en = {"meth", "eth", "prop", "but", "pent", "hex", "hept", "oct", "non", "dec",
                "undec", "dodec", "tridec", "tetradec", "pentadec", "hexadec"};
        for (int i = 0; i < en.length; i++) STEMS.put(en[i], i + 1);
    }

    public NameSpec parse(String raw) {
        String s = raw.trim().toLowerCase();
        NameSpec spec = new NameSpec();

        // 立体描述符
        Matcher st = Pattern.compile("\\(([\\drs ez,]+)\\)-?").matcher(s);
        while (st.find()) {
            for (String part : st.group(1).split(",")) {
                Matcher m = Pattern.compile("(\\d+)([rsez])").matcher(part.trim());
                if (m.matches()) {
                    NameSpec.StereoSpec ss = new NameSpec.StereoSpec();
                    ss.locant = Integer.parseInt(m.group(1));
                    ss.descriptor = m.group(2).toUpperCase();
                    spec.stereos.add(ss);
                }
            }
        }
        s = st.replaceAll("").replaceAll("\\s+", " ").trim();

        // 酯：alkyl alkanoate
        if (s.endsWith("oate")) {
            spec.principal = "ester";
            String[] parts = s.split("\\s+");
            if (parts.length >= 2) {
                String alkyl = parts[0].replace("yl", "");
                if (alkyl.endsWith("an")) alkyl = alkyl.substring(0, alkyl.length() - 2);
                spec.esterAlcoholCarbons = Math.max(1, stemCount(alkyl));
                s = parts[parts.length - 1];
            }
        }

        boolean wasCyclo = s.contains("cyclo");
        if (wasCyclo) {
            spec.ring = true;
            s = s.replace("cyclo", "");
        }
        if (s.equals("benzene")) {
            spec.ring = true;
            spec.benzene = true;
            spec.parentCarbons = 6;
            spec.principal = "alkane";
            return spec;
        }
        // 多词后缀先合并为一个 token，避免空格把 ethanoic acid 切开
        s = s.replace("oic acid", "oicacid").replace("sulfonic acid", "sulfonicacid")
             .replace("oyl chloride", "oylchloride").replace("oyl bromide", "oylbromide");

        // 母体词与取代基前缀分离：最后一个空格后的 token 为母体（无空格则整体含内嵌取代基）
        String prefix = "";
        String core;
        int sp = s.lastIndexOf(' ');
        if (sp >= 0) { prefix = s.substring(0, sp); core = s.substring(sp + 1); }
        else { core = s; }

        scanSubstituentPrefix(prefix, core, spec);
        scanBareGroupWords(core, spec); // chloroethane 这类无位次的端位基团，位次记 1
        if (core.endsWith("benzene")) {
            spec.ring = true;
            spec.benzene = true;
            spec.parentCarbons = 6;
            String before = core.substring(0, core.length() - "benzene".length()).replaceAll("^[\\d-]+", "");
            if (!before.isEmpty() && spec.substituents.isEmpty()) {
                String g = before.endsWith("yl") ? before : before + "yl";
                if (isGroupWord(g)) {
                    NameSpec.SubSpec sub = new NameSpec.SubSpec();
                    sub.name = g; sub.locant = 1; sub.locants.add(1);
                    spec.substituents.add(sub);
                }
            }
            spec.principal = "alkane";
            return spec;
        }
        String stripped = stripBareWords(stripEmbeddedSubstituents(core), spec);
        if (wasCyclo) {
            // 环母体：剥掉取代基后剩余即 hexane 这类，直接解析其碳数与后缀
            parseCore(stripped, spec);
            spec.ring = true;
            return spec;
        }
        parseCore(stripped, spec);
        if (spec.benzene) { spec.ring = true; spec.parentCarbons = 6; }
        return spec;
    }

    /** 去掉母体词开头的内嵌取代基片段（2-methylpropane → propane）。 */
    private String stripEmbeddedSubstituents(String core) {
        String result = core;
        String prev;
        do {
            prev = result;
            Matcher head = Pattern.compile("^\\d+(?:,\\d+)*-(?:(?:di|tri|tetra|penta|hexa))?").matcher(result);
            if (!head.find()) break;
            String rest = result.substring(head.end()); // 位次与倍数之后
            String word = null;
            for (String g : GROUP_WORDS) {
                if (rest.startsWith(g) && (word == null || g.length() > word.length())) word = g;
            }
            if (word == null) break;
            result = rest.substring(word.length()).replaceFirst("^-", "");
        } while (!result.equals(prev));
        return result;
    }

    /** 从母体词中剥离内嵌取代基（如 2-methylpropane、2-chlorobutane），并扫描独立前缀。 */
    private void scanSubstituentPrefix(String prefix, String core, NameSpec spec) {
        String work = prefix.isEmpty() ? core : prefix + " " + core;
        // 用基团词表做精确边界，避免 [a-z]+ 贪婪吞掉母体（methylpropane 应切成 methyl + propane）
        Pattern p = Pattern.compile("(\\d+(?:,\\d+)*)-((?:di|tri|tetra|penta|hexa))?([a-z]+?)(?=-|\\s|$)");
        Matcher m = p.matcher(work);
        while (m.find()) {
            String word = m.group(3);
            // 非贪婪可能只取部分字符，向词表补齐为最长基团词
            String full = matchGroupWord(work, m.start(3));
            if (full == null) continue;
            NameSpec.SubSpec sub = new NameSpec.SubSpec();
            sub.locants = parseLocants(m.group(1));
            sub.locant = sub.locants.get(0);
            sub.count = sub.locants.size();
            sub.name = full;
            if (spec.substituents.stream().noneMatch(x -> x.name.equals(full) && x.locants.equals(sub.locants))) {
                spec.substituents.add(sub);
            }
        }
    }

    /** 从位置 start 起，返回能匹配的最长已知基团词；否则 null。 */
    private String matchGroupWord(String work, int start) {
        String best = null;
        for (String g : GROUP_WORDS) {
            if (work.startsWith(g, start) && (best == null || g.length() > best.length())) best = g;
        }
        return best;
    }

    /** 剥离开头无位次的基团词（chloroethane → ethane）。 */
    private String stripBareWords(String core, NameSpec spec) {
        String result = core;
        for (NameSpec.SubSpec sub : spec.substituents) {
            if (sub.locants.size() == 1 && sub.locant == 1 && result.startsWith(sub.name)) {
                result = result.substring(sub.name.length());
            }
        }
        return result;
    }

    /** 扫描无位次前缀的基团词（chloroethane → 1-chloroethane）。 */
    private void scanBareGroupWords(String core, NameSpec spec) {
        for (String g : GROUP_WORDS) {
            if (!core.startsWith(g)) continue;
            if (spec.substituents.stream().anyMatch(x -> x.name.equals(g))) continue;
            NameSpec.SubSpec sub = new NameSpec.SubSpec();
            sub.name = g;
            sub.locant = 1;
            sub.locants.add(1);
            spec.substituents.add(sub);
        }
    }

    private boolean isGroupWord(String w) {
        return GROUP_WORDS.contains(w) || HALO.containsKey(w);
    }

    private void parseCore(String core, NameSpec spec) {
        String c = core;
        if (c.endsWith("oic acid") || c.endsWith("oicacid")) {
            spec.principal = "acid";
            c = c.replace("oic acid", "").replace("oicacid", "");
        } else if (c.endsWith("sulfonic acid") || c.endsWith("sulfonicacid")) {
            spec.principal = "acid";
            c = c.replace("sulfonic acid", "").replace("sulfonicacid", "");
        } else if (c.endsWith("nitrile")) { spec.principal = "nitrile"; c = c.substring(0, c.length() - 7); }
        else if (c.endsWith("amide")) { spec.principal = "amide"; c = c.substring(0, c.length() - 5); }
        else if (c.endsWith("al")) { spec.principal = "aldehyde"; c = c.substring(0, c.length() - 2); }
        else if (c.endsWith("ol")) { spec.principal = "alcohol"; c = stripLocant(c, "ol", spec.principalLocs); }
        else if (c.endsWith("one")) { spec.principal = "ketone"; c = stripLocant(c, "one", spec.principalLocs); }
        else if (c.endsWith("amine")) { spec.principal = "amine"; c = stripLocant(c, "amine", spec.principalLocs); }
        else if (c.endsWith("oate")) { spec.principal = "ester"; c = c.substring(0, c.length() - 4); }
        else if (c.endsWith("ane")) { c = c.substring(0, c.length() - 3); }

        Matcher en = Pattern.compile("-(\\d+)-en").matcher(c);
        while (en.find()) spec.eneLocs.add(Integer.parseInt(en.group(1)));
        c = en.replaceAll("");
        Matcher yn = Pattern.compile("-(\\d+)-yn").matcher(c);
        while (yn.find()) spec.yneLocs.add(Integer.parseInt(yn.group(1)));
        c = yn.replaceAll("");
        if (spec.principal.equals("alkane") && (!spec.eneLocs.isEmpty() || !spec.yneLocs.isEmpty())) {
            spec.principal = spec.yneLocs.isEmpty() ? "alkene" : "alkyne";
        }
        // 此时 c 应只剩词干（meth/eth/.../hex）；烯炔处理后可能残留尾缀 e/en/yn，统一清理
        c = c.replaceAll("-(en|yn)$", "").replaceAll("(e|an)$", "");

        spec.parentCarbons = stemCount(c);
        if (spec.parentCarbons <= 0) spec.parentCarbons = guessStem(core);
    }

    private String stripLocant(String c, String suffix, List<Integer> locs) {
        Matcher m = Pattern.compile("-(\\d+(?:,\\d+)*)-?" + suffix + "$").matcher(c);
        if (m.find()) {
            locs.addAll(parseLocants(m.group(1)));
            return c.substring(0, m.start());
        }
        return c.substring(0, c.length() - suffix.length());
    }

    private List<Integer> parseLocants(String s) {
        List<Integer> r = new ArrayList<>();
        for (String p : s.split(",")) r.add(Integer.parseInt(p));
        return r;
    }

    private int stemCount(String stem) {
        Integer n = STEMS.get(stem);
        return n == null ? 0 : n;
    }

    private int guessStem(String core) {
        // 仅在母体词干语境猜测：去掉常见后缀后匹配，避免 methyl 误命中 meth
        String c = core.replaceAll("(yl|ane|ene|yne|ol|one|al|acid|nitrile|amide|oate)$", "");
        for (Map.Entry<String, Integer> e : STEMS.entrySet()) {
            if (c.startsWith(e.getKey())) return e.getValue();
        }
        return 1;
    }

    public static String elementOfHalo(String group) {
        return HALO.getOrDefault(group, "X");
    }
}
