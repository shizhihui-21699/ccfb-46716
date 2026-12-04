package org.chem.namer.engine;

import org.chem.namer.chem.CIP;
import org.chem.namer.chem.FunctionalGroup;
import org.chem.namer.chem.FunctionalOccurrence;
import org.chem.namer.chem.FunctionalDetector;
import org.chem.namer.chem.Nomenclature;
import org.chem.namer.chem.Stereo;
import org.chem.namer.model.Bond;
import org.chem.namer.model.Molecule;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 命名总流水线：识别 → 选母体 → 编号 → 取代基 → 立体化学 → 拼装名称。 */
public final class NamingEngine {

    public static final class Result {
        public String cn2017;        // 中国化学会 2017 式
        public String cnTraditional; // 教材传统式
        public String english;       // IUPAC 英文名
        public FunctionalGroup principal;
        public boolean ringParent;
        public int parentSize;
        public List<String> steps = new ArrayList<>();
        public List<String> warnings = new ArrayList<>();
    }

    private final Molecule mol;
    private final Result result = new Result();

    private NamingEngine(Molecule mol) {
        this.mol = mol;
    }

    public static Result name(Molecule mol) {
        return new NamingEngine(mol).run();
    }

    private Result run() {
        List<FunctionalOccurrence> occurrences = FunctionalDetector.detect(mol);
        FunctionalGroup principal = choosePrincipal(occurrences);
        result.principal = principal;
        result.steps.add("① 官能团识别：检出 " + summarize(occurrences));
        result.steps.add("② 确定主官能团（后缀）：" + principal.cnName
                + "（优先次序 " + principal.rank + "），其余基团降为取代基词头");

        ParentSelector.Parent parent = new ParentSelector(mol, occurrences, principal).select();
        result.ringParent = parent.ring;
        result.parentSize = parent.skeleton.size();
        result.steps.add("③ 母体选择：" + (parent.ring
                ? "环与链并存，按规则以 " + parent.skeleton.size() + " 元环为母体"
                : "以含主官能团的最长碳链为母体，主链 " + parent.skeleton.size() + " 个碳"));

        Numbering numbering = new Numbering(mol, occurrences, principal);
        Numbering.Scheme scheme = numbering.best(parent.skeleton, parent.ring);
        result.steps.add("④ 编号：按最低系列原则确定方向，母体位次 1…" + parent.skeleton.size());

        boolean[] claimed = new boolean[mol.atoms.size()];
        for (int id : scheme.order) claimed[id] = true;
        boolean[] heteroClaimed = new boolean[mol.atoms.size()];
        for (FunctionalOccurrence occ : occurrences) {
            for (int h : occ.heteroAtoms) heteroClaimed[h] = true;
            for (int c : occ.skeletonCarbons) claimed[c] = true;
        }

        SubstituentNamer namer = new SubstituentNamer(mol, claimed, heteroClaimed);
        List<SubstituentNamer.Sub> subs = new ArrayList<>();
        for (int atomId : scheme.order) {
            for (SubstituentNamer.Sub s : namer.enumerate(atomId)) {
                s.locant = scheme.locantOf(atomId);
                subs.add(s);
            }
        }
        if (principal == FunctionalGroup.ESTER) {
            subs.removeIf(s -> s.en.endsWith("oxy"));
        }
        result.steps.add("⑤ 取代基：" + (subs.isEmpty() ? "无" : describeSubs(subs)));

        List<Stereo.ChiralCenter> chirals = Stereo.findChiralCenters(mol);
        List<Stereo.DoubleBondGeo> geos = Stereo.findDoubleBondGeometries(mol);
        if (!chirals.isEmpty() || !geos.isEmpty()) {
            result.steps.add("⑥ 立体化学：按 CIP 序列规则得 " + stereoSummary(chirals, geos, scheme));
        }

        assemble(occurrences, principal, parent, scheme, subs, chirals, geos);
        return result;
    }

    private FunctionalGroup choosePrincipal(List<FunctionalOccurrence> occurrences) {
        FunctionalGroup best = FunctionalGroup.ALKANE;
        for (FunctionalOccurrence occ : occurrences) {
            if (occ.group.rank < best.rank) best = occ.group;
        }
        return best;
    }

    private String summarize(List<FunctionalOccurrence> occurrences) {
        Map<FunctionalGroup, Integer> count = new LinkedHashMap<>();
        for (FunctionalOccurrence o : occurrences) count.merge(o.group, 1, Integer::sum);
        List<String> parts = new ArrayList<>();
        for (Map.Entry<FunctionalGroup, Integer> e : count.entrySet()) {
            parts.add(e.getKey().cnName + "×" + e.getValue());
        }
        return String.join("、", parts);
    }

    private String describeSubs(List<SubstituentNamer.Sub> subs) {
        List<String> parts = new ArrayList<>();
        for (SubstituentNamer.Sub s : subs) parts.add(s.locant + "-" + s.cn);
        return String.join("，", parts);
    }

    private String stereoSummary(List<Stereo.ChiralCenter> chirals,
                                 List<Stereo.DoubleBondGeo> geos, Numbering.Scheme scheme) {
        List<String> parts = new ArrayList<>();
        for (Stereo.DoubleBondGeo g : geos) {
            Bond bd = mol.bonds.get(g.bondId);
            int loc = Math.min(scheme.locantOf(bd.a), scheme.locantOf(bd.b));
            parts.add(loc + " 位双键 " + g.descriptor);
        }
        for (Stereo.ChiralCenter c : chirals) parts.add(scheme.locantOf(c.atom) + " 位碳 " + c.descriptor);
        return String.join("，", parts);
    }

    // ============================ 名称拼装 ============================

    private static final class Ctx {
        FunctionalGroup principal;
        ParentSelector.Parent parent;
        Numbering.Scheme scheme;
        final List<Integer> eneLocs = new ArrayList<>();
        final List<Integer> yneLocs = new ArrayList<>();
        final List<Integer> principalLocs = new ArrayList<>();
        boolean benzene;
        int n;
        String esterAlcoholStem = "";
    }

    private void assemble(List<FunctionalOccurrence> occurrences, FunctionalGroup principal,
                          ParentSelector.Parent parent, Numbering.Scheme scheme,
                          List<SubstituentNamer.Sub> subs,
                          List<Stereo.ChiralCenter> chirals, List<Stereo.DoubleBondGeo> geos) {
        Ctx ctx = new Ctx();
        ctx.principal = principal;
        ctx.parent = parent;
        ctx.scheme = scheme;
        ctx.n = parent.skeleton.size();
        ctx.benzene = isBenzeneRing(parent);
        for (FunctionalOccurrence o : occurrences) {
            if (o.group == FunctionalGroup.ALKENE) ctx.eneLocs.add(unsatLoc(o, scheme));
            else if (o.group == FunctionalGroup.ALKYNE) ctx.yneLocs.add(unsatLoc(o, scheme));
            if (o.group == principal) {
                int loc = scheme.locantOf(o.anchor);
                if (loc > 0) ctx.principalLocs.add(loc);
            }
        }
        ctx.eneLocs.sort(Integer::compareTo);
        ctx.yneLocs.sort(Integer::compareTo);
        ctx.principalLocs.sort(Integer::compareTo);
        for (FunctionalOccurrence o : occurrences) {
            if (o.group == FunctionalGroup.ESTER && !o.sideRoots.isEmpty()) {
                ctx.esterAlcoholStem = Nomenclature.chineseStem(
                        countCarbonComponent(o.sideRoots.get(0), -1));
            }
        }

        String cnStem = Nomenclature.chineseStem(ctx.n);
        String enStem = Nomenclature.englishStem(ctx.n);
        String stereo = stereoPrefix(chirals, geos, scheme);

        // 中文：酯的醇部分（如“乙酯”的“乙”）置于全名末尾
        String cnSub2017 = assembleCnSubstituents(subs, true, parent.ring);
        String cnSubTrad = assembleCnSubstituents(subs, false, parent.ring);
        String esterTailCn = esterTailCn(occurrences);
        result.cn2017 = stereo + cnSub2017 + baseCn(cnStem, ctx, true) + suffixCn(principal, ctx, true) + esterTailCn;
        result.cnTraditional = stereo + cnSubTrad + baseCn(cnStem, ctx, false) + suffixCn(principal, ctx, false) + esterTailCn;

        // 英文：立体描述符用连字符接名；酯烷基用空格；取代基与母体词干连写
        String parentEn = baseEn(enStem, ctx) + suffixEn(principal, ctx);
        List<String> spaceWords = new ArrayList<>();
        String stereoWord = stereo.replaceAll("-$", "");
        String esterEn = esterAlkylEn(occurrences).trim();
        if (!esterEn.isEmpty()) spaceWords.add(esterEn);
        List<String> subTokens = enSubstituentTokens(subs, parent.ring);
        String joinedSubs = String.join("-", subTokens); // 2-chloro-3-methyl
        String full = String.join(" ", spaceWords);
        if (!full.isEmpty()) full += " ";
        full += joinedSubs + parentEn;
        if (!stereoWord.isEmpty()) full = stereoWord + "-" + full;
        result.english = full.trim();
    }

    private int unsatLoc(FunctionalOccurrence o, Numbering.Scheme scheme) {
        Bond bd = mol.bonds.get(o.bondId);
        int l1 = scheme.locantOf(bd.a);
        int l2 = scheme.locantOf(bd.b);
        return Math.min(l1 < 0 ? Integer.MAX_VALUE : l1, l2 < 0 ? Integer.MAX_VALUE : l2);
    }

    /**
     * 英文片段连接。规则：
     * 立体描述符、酯烷基（ethyl）等纯词与后面用空格；
     * 取代基片段（含位次数字）直接与母体词干连写，位次与词之间用连字符（2-methylbutane）；
     * 母体内部已自带连字符（but-2-ene、butan-2-ol）。
     */
    private String joinEn(String... parts) {
        List<String> tokens = new ArrayList<>();
        for (String p : parts) {
            if (p == null || p.isEmpty()) continue;
            for (String t : p.trim().split("\\s+")) {
                if (!t.isEmpty()) tokens.add(t);
            }
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < tokens.size(); i++) {
            String t = tokens.get(i);
            if (i == 0) {
                b.append(t);
                continue;
            }
            boolean prevEndsHyphen = b.toString().endsWith("-");
            boolean tStartsHyphen = t.startsWith("-");
            boolean tHasDigit = t.matches(".*\\d.*");
            if (prevEndsHyphen || tStartsHyphen) {
                b.append(t); // 位次连字符直接接续
            } else if (tHasDigit) {
                b.append('-').append(t); // 含位次的新片段（一般不会走到，取代基段已带尾连字符）
            } else {
                b.append(' ').append(t); // 纯单词：空格（ethyl ethanoate、oic acid）
            }
        }
        String r = b.toString();
        while (r.contains("--")) r = r.replace("--", "-");
        return r;
    }

    // ---------------- 中文 ----------------

    /** 特征官能团（高于烯）做后缀时，中文词干省略“烷”。 */
    private boolean dropWan(FunctionalGroup g) {
        return g.rank < FunctionalGroup.ALKYNE.rank;
    }

    private String baseCn(String stem, Ctx ctx, boolean style2017) {
        if (ctx.benzene && ctx.eneLocs.isEmpty() && ctx.yneLocs.isEmpty()) return "苯";
        String ring = ctx.parent.ring ? "环" : "";
        if (ctx.eneLocs.isEmpty() && ctx.yneLocs.isEmpty()) {
            return dropWan(ctx.principal) ? ring + stem : ring + stem + "烷";
        }
        return ring + stem + unsatCn(ctx.eneLocs, "烯", style2017)
                + unsatCn(ctx.yneLocs, "炔", style2017);
    }

    private String unsatCn(List<Integer> locs, String suffix, boolean style2017) {
        if (locs.isEmpty()) return "";
        String l = Nomenclature.locants(locs);
        return style2017 ? "-" + l + "-" + suffix : l + suffix;
    }

    /** 链母体上单组特征官能团、位次仅为 1 时省略位次。 */
    private String cnPrincipalLocant(Ctx ctx) {
        if (!ctx.parent.ring && ctx.principalLocs.size() == 1 && ctx.principalLocs.get(0) == 1) return "";
        if (ctx.principalLocs.isEmpty()) return "";
        return Nomenclature.locants(ctx.principalLocs);
    }

    private String suffixCn(FunctionalGroup g, Ctx ctx, boolean style2017) {
        String loc = cnPrincipalLocant(ctx, style2017);
        return switch (g) {
            case ALKANE, ALKENE, ALKYNE -> "";
            case ALCOHOL, KETONE, AMINE -> loc + g.cnSuffix;
            case ALDEHYDE -> "醛";
            case NITRILE -> "腈";
            case CARBOXYLIC_ACID -> "酸";
            case AMIDE -> "酰胺";
            case ACYL_HALIDE -> "酰" + halogenOfCn();
            case ESTER -> "酸" + ctx.esterAlcoholStem + "酯";
            case SULFONIC_ACID -> "磺酸";
        };
    }

    private String esterTailCn(List<FunctionalOccurrence> occurrences) {
        return ""; // 醇部分已并入后缀“酸X酯”
    }

    private String esterAlcoholStem(List<FunctionalOccurrence> occurrences) {
        for (FunctionalOccurrence o : occurrences) {
            if (o.group != FunctionalGroup.ESTER || o.sideRoots.isEmpty()) continue;
            int carbons = countCarbonComponent(o.sideRoots.get(0), -1);
            return Nomenclature.chineseStem(carbons);
        }
        return "";
    }

    private int countCarbonComponent(int root, int prev) {
        int n = 1;
        for (int[] e : mol.adj(root)) {
            if (e[0] != prev && mol.atoms.get(e[0]).isCarbon()) n += countCarbonComponent(e[0], root);
        }
        return n;
    }

    private String halogenOfCn() {
        for (var a : mol.atoms) if (FunctionalDetector.isHalogen(a.element)) return SubstituentNamer.haloCn(a.element);
        return "卤";
    }

    // ---------------- 英文 ----------------

    private String baseEn(String stem, Ctx ctx) {
        if (ctx.benzene && ctx.eneLocs.isEmpty() && ctx.yneLocs.isEmpty()) return "benzene";
        String prefix = ctx.parent.ring ? "cyclo" : "";
        if (ctx.eneLocs.isEmpty() && ctx.yneLocs.isEmpty()) {
            return prefix + stem + (dropWan(ctx.principal) ? "an" : "ane");
        }
        String e = ctx.eneLocs.isEmpty() ? "" : "-" + Nomenclature.locants(ctx.eneLocs) + "-en";
        String y = ctx.yneLocs.isEmpty() ? "" : "-" + Nomenclature.locants(ctx.yneLocs) + "-yn";
        if (!ctx.eneLocs.isEmpty() && !ctx.yneLocs.isEmpty()) return prefix + stem + e + y;
        return prefix + stem + e + y;
    }

    private String suffixEn(FunctionalGroup g, Ctx ctx) {
        String loc = enPrincipalLocant(ctx);
        String lead = loc.isEmpty() ? "" : "-" + loc; // 与词干之间的连字符
        return switch (g) {
            case ALKANE -> "";
            case ALKENE, ALKYNE -> "e";
            case ALCOHOL -> lead + "ol";
            case KETONE -> lead + "one";
            case ALDEHYDE -> "al";
            case NITRILE -> "enitrile"; // 接在 ...an 后：propanenitrile
            case CARBOXYLIC_ACID -> "oic acid";
            case AMIDE -> "amide";
            case ACYL_HALIDE -> "oyl " + halogenOfEn();
            case ESTER -> "oate";
            case AMINE -> lead + "amine";
            case SULFONIC_ACID -> "sulfonic acid";
        };
    }

    private String enPrincipalLocant(Ctx ctx) {
        if (ctx.principalLocs.isEmpty()) return "";
        if (!ctx.parent.ring && ctx.principalLocs.size() == 1 && ctx.principalLocs.get(0) == 1) return "";
        return Nomenclature.locants(ctx.principalLocs) + "-";
    }

    private String cnPrincipalLocant(Ctx ctx, boolean style2017) {
        if (ctx.principalLocs.isEmpty()) return "";
        if (!ctx.parent.ring && ctx.principalLocs.size() == 1 && ctx.principalLocs.get(0) == 1) return "";
        String locs = Nomenclature.locants(ctx.principalLocs);
        return style2017 ? "-" + locs + "-" : locs;
    }

    private String esterAlkylEn(List<FunctionalOccurrence> occurrences) {
        for (FunctionalOccurrence o : occurrences) {
            if (o.group != FunctionalGroup.ESTER || o.sideRoots.isEmpty()) continue;
            int carbons = countCarbonComponent(o.sideRoots.get(0), -1);
            return Nomenclature.englishStem(carbons) + "yl ";
        }
        return "";
    }

    private String halogenOfEn() {
        for (var a : mol.atoms) if (FunctionalDetector.isHalogen(a.element)) return SubstituentNamer.haloEn(a.element);
        return "halo";
    }

    private boolean isBenzeneRing(ParentSelector.Parent parent) {
        if (!parent.ring || parent.skeleton.size() != 6) return false;
        for (int id : parent.skeleton) if (!mol.atoms.get(id).isCarbon()) return false;
        int dbl = 0;
        for (int i = 0; i < 6; i++) {
            int a = parent.skeleton.get(i);
            int b = parent.skeleton.get((i + 1) % 6);
            Bond bd = mol.bondBetween(a, b);
            if (bd != null && bd.order == Bond.DOUBLE) dbl++;
        }
        return dbl == 3;
    }

    // ---------------- 取代基拼装 ----------------

    private String assembleCnSubstituents(List<SubstituentNamer.Sub> subs, boolean style2017, boolean ring) {
        if (subs.isEmpty()) return "";
        List<SubstituentNamer.Sub> ordered = new ArrayList<>(subs);
        if (style2017) orderByCip(ordered);
        else ordered.sort((a, b) -> Integer.compare(a.locant, b.locant));
        Map<String, List<Integer>> groups = new LinkedHashMap<>();
        for (SubstituentNamer.Sub s : ordered) {
            groups.computeIfAbsent(s.cn, k -> new ArrayList<>()).add(s.locant);
        }
        StringBuilder b = new StringBuilder();
        int gi = 0;
        for (Map.Entry<String, List<Integer>> e : groups.entrySet()) {
            List<Integer> locs = e.getValue();
            locs.sort(Integer::compareTo);
            // 链端位或环上唯一取代基、位次为 1 时省略位次
            boolean omitOne = locs.size() == 1 && locs.get(0) == 1;
            if (!omitOne) {
                b.append(Nomenclature.locants(locs));
                if (style2017) b.append('-');
            }
            if (locs.size() > 1) b.append(Nomenclature.chineseMultiplier(locs.size()));
            b.append(e.getKey());
            if (style2017 && gi < groups.size() - 1) b.append('-'); // 2017：不同取代基间连字符
            gi++;
        }
        return b.toString();
    }

    /** 英文取代基段：返回以空格分隔的取代基单词（位次用连字符内含），末尾不接母体。 */
    private List<String> enSubstituentTokens(List<SubstituentNamer.Sub> subs, boolean ring) {
        List<String> tokens = new ArrayList<>();
        if (subs.isEmpty()) return tokens;
        Map<String, List<SubstituentNamer.Sub>> groups = new LinkedHashMap<>();
        for (SubstituentNamer.Sub s : subs) groups.computeIfAbsent(s.en, k -> new ArrayList<>()).add(s);
        List<String> names = new ArrayList<>(groups.keySet());
        names.sort(String::compareTo);
        List<String> ordered = new ArrayList<>();
        for (String name : names) {
            List<SubstituentNamer.Sub> group = groups.get(name);
            List<Integer> locs = new ArrayList<>();
            boolean complex = false;
            for (SubstituentNamer.Sub s : group) {
                locs.add(s.locant);
                complex |= s.complex;
            }
            locs.sort(Integer::compareTo);
            boolean omitOne = locs.size() == 1 && locs.get(0) == 1;
            String locPart = omitOne ? "" : Nomenclature.locants(locs) + "-";
            String mult = locs.size() > 1 ? Nomenclature.englishMultiplier(locs.size(), complex) : "";
            ordered.add(locPart + mult + name);
        }
        return ordered;
    }

    /** 2017 中文排序：同一母体碳上 CIP 优先度低者先列；不同碳按位次。 */
    private void orderByCip(List<SubstituentNamer.Sub> subs) {
        CIP cip = CIP.of(mol);
        subs.sort((x, y) -> {
            if (x.locant != y.locant) return Integer.compare(x.locant, y.locant);
            int p = parentOf(x);
            return Integer.compare(cip.compareLigands(p, x.rootAtom, y.rootAtom), 0);
        });
    }

    private int parentOf(SubstituentNamer.Sub s) {
        for (int id = mol.atoms.size() - 1; id >= 0; id--) {
            for (int[] e : mol.adj(id)) if (e[0] == s.rootAtom) return id;
        }
        return 0;
    }

    private String stereoPrefix(List<Stereo.ChiralCenter> chirals,
                                List<Stereo.DoubleBondGeo> geos, Numbering.Scheme scheme) {
        StringBuilder b = new StringBuilder();
        for (Stereo.DoubleBondGeo g : geos) {
            Bond bd = mol.bonds.get(g.bondId);
            int loc = Math.min(scheme.locantOf(bd.a), scheme.locantOf(bd.b));
            b.append('(').append(loc).append(g.descriptor).append(")-");
        }
        for (Stereo.ChiralCenter c : chirals) {
            b.append('(').append(scheme.locantOf(c.atom)).append(c.descriptor).append(")-");
        }
        return b.toString();
    }
}
