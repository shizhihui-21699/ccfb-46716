package org.ccfb.naming.naming;

import org.ccfb.naming.model.Bond;
import org.ccfb.naming.model.Molecule;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 母体选择 + 编号规划。
 *
 * 母体候选：
 *  - 链候选：由“非环碳原子”构成的所有简单碳路径（环上原子属于环系，不混入链）；
 *  - 环候选：所有简单碳环（苯环按芳香环处理）；萘等稠环做特化。
 *
 * 候选排序（CCS-2017 主链/母体思考顺序 + 环链规则）：
 *  主特性基团承载数多 → 骨架碳数多（链长/环大；环链等大时环优先）→ 重键多 → 双键多
 *  → 主基团位次组低 → 取代基数目多 → 取代基位次组低 → 前缀英文字母序 tie-break。
 *
 * 编号方向比较（最低位次组的逐级判定）：
 *  主特性基团位次组 → 重键位次组 → 双键位次组（同组时双键优先小）→ 取代基位次组
 *  → 字母序靠前的前缀取得小位次。
 */
public final class Planner {
    private Planner() {}

    public static final class Attachment {
        public int skeletonAtom;
        public int outerAtom;
        public Bond bond;
        public PrefixItem prefix;   // 非后缀核心时已解析
        public boolean suffixCore;  // 属于主后缀基团核心（不计取代基位次）
        public FunctionalGroup group;
    }

    public static final class Scheme {
        public String label;
        public Map<Integer, Integer> pos = new HashMap<>(); // 骨架原子 id -> 位次（萘稠合原子为 -1）
        public List<Integer> pcgLocs = new ArrayList<>();
        public List<Integer> multiLocs = new ArrayList<>();
        public List<Integer> doubleLocs = new ArrayList<>();
        public List<Integer> subLocs = new ArrayList<>();
        public List<PrefixItem> tieItems = new ArrayList<>();
        public List<Integer> alphaFlat = new ArrayList<>();
        /** 本方案中每个前缀条目的位次（不直接写回 PrefixItem，待最优方案确定后统一回写）。 */
        public Map<PrefixItem, Integer> locOf = new java.util.IdentityHashMap<>();
        public boolean chosen;
        public String decide; // 该方案为何胜出/落败的说明
    }

    public static final class Candidate {
        public boolean ring;
        public boolean naphthalene;
        public List<Integer> skeleton = new ArrayList<>();
        public Set<Integer> skeletonSet = new HashSet<>();
        public List<Attachment> attachments = new ArrayList<>();
        public List<FunctionalGroup> hosted = new ArrayList<>();
        public List<PrefixItem> nItems = new ArrayList<>(); // 后缀 N 上的取代基（N-前缀）
        public Scheme best;
        public List<Scheme> schemes = new ArrayList<>();

        public int pcgCount;
        public int multiCount;
        public int doubleCount;
        public int prefixCount;
        public String kindLabel;
    }

    public static final class Plan {
        public GroupType pcg;
        public List<FunctionalGroup> groups;
        public List<List<Integer>> cycles;
        public List<Candidate> candidates = new ArrayList<>();
        public Candidate winner;
        public List<String> trace = new ArrayList<>();
    }

    public static Plan plan(Molecule m, List<FunctionalGroup> groups, List<List<Integer>> cycles) {
        Plan plan = new Plan();
        plan.groups = groups;
        plan.cycles = cycles;

        // 全局主特性基团：能作后缀的最高优先类型
        GroupType pcg = null;
        for (FunctionalGroup g : groups) {
            if (!g.type.canBeSuffix()) continue;
            if (pcg == null || g.type.priority < pcg.priority) pcg = g.type;
        }
        plan.pcg = pcg;

        Set<Integer> ringAtoms = new HashSet<>();
        for (List<Integer> c : cycles) ringAtoms.addAll(c);

        // 萘系检测：10 碳、11 条 C-C 键、含 10 元外环与两个共用边的 6 元环
        Set<List<Integer>> naphCycles = detectNaphthaleneCycles(m, cycles);

        // ---- 链候选（仅非环碳路径）----
        List<List<Integer>> paths = m.allCarbonPaths(60, 30000);
        for (List<Integer> p : paths) {
            boolean allAcyclic = true;
            for (int id : p) if (ringAtoms.contains(id)) { allAcyclic = false; break; }
            if (!allAcyclic) continue;
            Candidate c = buildCandidate(m, p, false, false, pcg, groups, cycles);
            if (c != null) plan.candidates.add(c);
        }

        // ---- 环候选 ----
        for (List<Integer> cyc : cycles) {
            if (naphCycles.contains(cyc)) continue;
            Candidate c = buildCandidate(m, cyc, true, false, pcg, groups, cycles);
            if (c != null) plan.candidates.add(c);
        }
        // ---- 萘候选 ----
        for (List<Integer> outer : naphthaleneOuters(m, cycles, naphCycles)) {
            Candidate c = buildNaphCandidate(m, outer, pcg, groups, cycles);
            if (c != null) plan.candidates.add(c);
        }

        // ---- 候选排序 ----
        plan.candidates.sort(Planner::compareCandidates);
        if (!plan.candidates.isEmpty()) {
            plan.winner = plan.candidates.get(0);
            plan.winner.best.chosen = true;
        }
        buildTrace(plan, m);
        return plan;
    }

    // ---------------- 候选构建 ----------------

    private static Candidate buildCandidate(Molecule m, List<Integer> skel, boolean ring, boolean naph,
                                             GroupType pcg, List<FunctionalGroup> groups, List<List<Integer>> cycles) {
        Candidate c = new Candidate();
        c.ring = ring; c.naphthalene = naph;
        c.skeleton = new ArrayList<>(skel);
        c.skeletonSet = new HashSet<>(skel);
        c.kindLabel = ring ? (naph ? "萘环系" : "碳环") : "碳链";

        classifyAttachments(m, c, pcg, groups, cycles);
        evaluateSchemes(m, c, cycles);
        summarize(c);
        return c;
    }

    private static Candidate buildNaphCandidate(Molecule m, List<Integer> outer, GroupType pcg,
                                                List<FunctionalGroup> groups, List<List<Integer>> cycles) {
        Candidate c = buildCandidate(m, outer, true, true, pcg, groups, cycles);
        // 萘的编号方案在 evaluateSchemes 中按固定编号生成（naphthalene=true）
        return c;
    }

    /** 判定候选骨架承载哪些主基团实例，并分类全部外侧键。 */
    private static void classifyAttachments(Molecule m, Candidate c, GroupType pcg,
                                            List<FunctionalGroup> groups, List<List<Integer>> cycles) {
        // 1) 归属主基团
        for (FunctionalGroup g : groups) {
            if (pcg == null || g.type != pcg) continue;
            int anchor = -1;
            boolean appended = false;
            switch (g.type) {
                case CARBOXYLIC_ACID, ESTER, ACYL_HALIDE, AMIDE, NITRILE, ALDEHYDE -> {
                    if (c.skeletonSet.contains(g.keyAtom)) {
                        anchor = g.keyAtom; // 官能碳在骨架上（链端）
                    } else {
                        int r = soleCarbonNeighbor(m, g.keyAtom, g);
                        if (r >= 0 && c.skeletonSet.contains(r)) { anchor = r; appended = true; }
                    }
                }
                case KETONE -> { if (c.skeletonSet.contains(g.keyAtom)) anchor = g.keyAtom; }
                case ALCOHOL, PHENOL, THIOL, SULFONIC_ACID -> {
                    if (c.skeletonSet.contains(g.anchor)) anchor = g.anchor;
                }
                case AMINE -> {
                    for (int cs : g.nCarbonSubs) if (c.skeletonSet.contains(cs)) { anchor = cs; break; }
                    if (anchor < 0 && c.skeletonSet.contains(g.anchor)) anchor = g.anchor;
                }
                default -> { }
            }
            if (anchor >= 0) {
                c.hosted.add(g);
                g.ringAppended = appended && c.ring;
                g.ringAnchor = anchor;
            }
        }

        // 2) 扫描骨架原子的外侧键
        Set<Integer> coreOuter = new HashSet<>(); // 后缀核心外侧原子
        Map<Integer, FunctionalGroup> suffixAnchorGroup = new HashMap<>(); // 骨架锚点 -> 基团
        for (FunctionalGroup g : c.hosted) {
            int anchor = suffixAnchor(g, c);
            suffixAnchorGroup.put(anchor, g);
            collectCoreAtoms(m, g, c, anchor, coreOuter);
        }

        for (int sa : c.skeleton) {
            for (int[] nb : m.neighbors(sa)) {
                int o = nb[0], bid = nb[1];
                Bond b = m.bonds.get(bid);
                if (c.skeletonSet.contains(o)) continue; // 骨架内键
                Attachment at = new Attachment();
                at.skeletonAtom = sa; at.outerAtom = o; at.bond = b;
                FunctionalGroup sg = suffixAnchorGroup.get(sa);
                boolean core = coreOuter.contains(o)
                        || (sg != null && isSuffixLink(sg, c, sa, o));
                at.suffixCore = core;
                at.group = sg;
                if (!core) {
                    at.prefix = SubstituentNamer.resolveAttachment(m, sa, o, b, cycles);
                    if (at.prefix != null) c.prefixCount++;
                }
                c.attachments.add(at);
            }
        }

        // 3) 后缀 N 上的 N-取代基（酰胺/胺）
        for (FunctionalGroup g : c.hosted) {
            if (g.type == GroupType.AMIDE) {
                for (int cr : g.nCarbonSubs) addNItem(m, c, cr, g.nAtom, cycles);
            } else if (g.type == GroupType.AMINE) {
                int parentAnchor = suffixAnchor(g, c);
                for (int cr : g.nCarbonSubs) {
                    if (cr == parentAnchor) continue;
                    addNItem(m, c, cr, g.nAtom, cycles);
                }
            }
        }
    }

    private static void addNItem(Molecule m, Candidate c, int carbonRoot, int nAtom, List<List<Integer>> cycles) {
        SubstituentNamer.SubName sn = SubstituentNamer.carbonFragment(m, carbonRoot, nAtom, cycles);
        PrefixItem pi = new PrefixItem(sn.cn, sn.en, sn.alphaKey, sn.complex, carbonRoot, nAtom, "n-sub");
        pi.nLocant = true;
        c.nItems.add(pi);
    }

    /** 主基团在该候选编号中的锚点骨架原子。 */
    private static int suffixAnchor(FunctionalGroup g, Candidate c) {
        switch (g.type) {
            case CARBOXYLIC_ACID, ESTER, ACYL_HALIDE, AMIDE, NITRILE, ALDEHYDE, KETONE -> {
                if (c.skeletonSet.contains(g.keyAtom)) return g.keyAtom;
                return g.ringAnchor; // 环上外挂
            }
            case ALCOHOL, PHENOL, THIOL, SULFONIC_ACID -> { return g.anchor; }
            case AMINE -> {
                for (int cs : g.nCarbonSubs) if (c.skeletonSet.contains(cs)) return cs;
                return g.anchor;
            }
            default -> { return g.anchor; }
        }
    }

    private static int soleCarbonNeighbor(Molecule m, int keyAtom, FunctionalGroup g) {
        int found = -1;
        for (int[] nb : m.neighbors(keyAtom)) {
            if (m.atom(nb[0]).carbon()) {
                if (found >= 0) return -1; // 不止一个碳邻居（如酮）
                found = nb[0];
            }
        }
        return found;
    }

    /** 收集后缀基团核心中、直接连在骨架上的外侧原子（这些键不计取代基）。 */
    private static void collectCoreAtoms(Molecule m, FunctionalGroup g, Candidate c, int anchor, Set<Integer> core) {
        boolean keyInSkel = c.skeletonSet.contains(g.keyAtom);
        if (keyInSkel) {
            // 官能核心原子就在骨架上：其杂原子邻居都是核心
            for (int[] nb : m.neighbors(g.keyAtom)) {
                int o = nb[0];
                if (!c.skeletonSet.contains(o)) core.add(o);
            }
            // 胺/醇/酚/硫醇：keyAtom 是杂原子本身，锚点是碳
            if (g.type == GroupType.ALCOHOL || g.type == GroupType.PHENOL
                    || g.type == GroupType.THIOL || g.type == GroupType.SULFONIC_ACID
                    || g.type == GroupType.AMINE) {
                core.add(g.keyAtom);
            }
        } else {
            // 环外挂：keyAtom（官能碳）是骨架锚点的外侧原子，这条连接键本身是后缀
            core.add(g.keyAtom);
            // 胺/醇等锚点即碳、keyAtom 为杂原子的情形不会走到这里
        }
    }

    /** 环外挂后缀的连接键判定（锚点 sa 与外侧官能碳 o）。 */
    private static boolean isSuffixLink(FunctionalGroup g, Candidate c, int sa, int o) {
        if (c.skeletonSet.contains(g.keyAtom)) return false;
        return sa == suffixAnchor(g, c) && o == g.keyAtom;
    }

    // ---------------- 编号方案 ----------------

    private static void evaluateSchemes(Molecule m, Candidate c, List<List<Integer>> cycles) {
        if (c.naphthalene) {
            c.schemes.addAll(naphSchemes(m, c));
        } else if (c.ring) {
            int n = c.skeleton.size();
            for (int start = 0; start < n; start++) {
                for (int dir : new int[]{1, -1}) {
                    Map<Integer, Integer> pos = new LinkedHashMap<>();
                    for (int p = 1; p <= n; p++) {
                        int idx = ((start + (p - 1) * dir) % n + n) % n;
                        pos.put(c.skeleton.get(idx), p);
                    }
                    Scheme s = buildScheme(m, c, pos, "环编号 起点#" + c.skeleton.get(start)
                            + (dir == 1 ? " 顺时针" : " 逆时针"));
                    c.schemes.add(s);
                }
            }
        } else {
            int n = c.skeleton.size();
            Map<Integer, Integer> fwd = new LinkedHashMap<>();
            Map<Integer, Integer> rev = new LinkedHashMap<>();
            for (int i = 0; i < n; i++) {
                fwd.put(c.skeleton.get(i), i + 1);
                rev.put(c.skeleton.get(i), n - i);
            }
            c.schemes.add(buildScheme(m, c, fwd, "链编号 方向A（" + c.skeleton.get(0) + "→" + c.skeleton.get(n - 1) + "）"));
            c.schemes.add(buildScheme(m, c, rev, "链编号 方向B（" + c.skeleton.get(n - 1) + "→" + c.skeleton.get(0) + "）"));
        }
        c.schemes.sort(Planner::compareSchemeKeys);
        if (!c.schemes.isEmpty()) {
            c.best = c.schemes.get(0);
            c.best.chosen = true;
            // 将最优方案的位次回写到前缀条目（名称组装读取 PrefixItem.loc）
            c.best.locOf.forEach((pi, loc) -> pi.loc = loc);
            // 生成胜出说明
            if (c.schemes.size() > 1) {
                Scheme runner = c.schemes.get(1);
                c.best.decide = decideBetween(c.best, runner);
            } else {
                c.best.decide = "唯一编号方案";
            }
        }
        c.multiCount = 0; c.doubleCount = 0;
        for (int i = 0; i < c.skeleton.size(); i++) {
            int a = c.skeleton.get(i), b = c.skeleton.get((i + 1) % c.skeleton.size());
            if (!c.ring && i == c.skeleton.size() - 1) break; // 链没有闭合边
            Bond bd = m.bondBetween(a, b);
            if (bd != null && bd.order >= 2) {
                c.multiCount++;
                if (bd.order == 2) c.doubleCount++;
            }
        }
    }

    private static Scheme buildScheme(Molecule m, Candidate c, Map<Integer, Integer> pos, String label) {
        Scheme s = new Scheme();
        s.label = label;
        s.pos = pos;

        // 主基团位次
        for (FunctionalGroup g : c.hosted) {
            int anchor = suffixAnchor(g, c);
            Integer loc = pos.get(anchor);
            if (loc != null && loc > 0) s.pcgLocs.add(loc);
        }
        s.pcgLocs.sort(Integer::compareTo);

        // 骨架重键位次（取键两端较小编号）
        int n = c.skeleton.size();
        for (int i = 0; i < n; i++) {
            int a = c.skeleton.get(i), b = c.skeleton.get((i + 1) % n);
            if (!c.ring && i == n - 1) break;
            Bond bd = m.bondBetween(a, b);
            if (bd != null && bd.order >= 2) {
                int pa = pos.getOrDefault(a, 0), pb = pos.getOrDefault(b, 0);
                int loc = Math.min(pa, pb);
                if (loc > 0) {
                    s.multiLocs.add(loc);
                    if (bd.order == 2) s.doubleLocs.add(loc);
                }
            }
        }
        s.multiLocs.sort(Integer::compareTo);
        s.doubleLocs.sort(Integer::compareTo);

        // 取代基位次 + 字母 tie 数据
        List<PrefixItem> ties = new ArrayList<>();
        for (Attachment at : c.attachments) {
            if (at.suffixCore || at.prefix == null) continue;
            Integer loc = pos.get(at.skeletonAtom);
            if (loc == null || loc <= 0) continue;
            s.subLocs.add(loc);
            ties.add(at.prefix);
        }
        s.subLocs.sort(Integer::compareTo);
        ties.sort((x, y) -> x.alphaKey.compareTo(y.alphaKey));
        s.tieItems = ties;
        for (PrefixItem pi : ties) {
            Integer loc = null;
            // 找到该条目对应的附件位次（同一 PrefixItem 只属于一个附件）
            for (Attachment at : c.attachments) if (at.prefix == pi) { loc = pos.get(at.skeletonAtom); break; }
            int l = loc == null ? 0 : loc;
            s.alphaFlat.add(l);
            s.locOf.put(pi, l);
        }
        return s;
    }

    /** 编号方案键比较：pcg → multi → double → sub → alpha。返回负数表示 a 更优。 */
    static int compareSchemeKeys(Scheme a, Scheme b) {
        int c = cmpLists(a.pcgLocs, b.pcgLocs);
        if (c != 0) return c;
        c = cmpLists(a.multiLocs, b.multiLocs);
        if (c != 0) return c;
        c = cmpLists(a.doubleLocs, b.doubleLocs);
        if (c != 0) return c;
        c = cmpLists(a.subLocs, b.subLocs);
        if (c != 0) return c;
        c = cmpLists(a.alphaFlat, b.alphaFlat);
        return c;
    }

    private static String decideBetween(Scheme best, Scheme other) {
        String[][] names = {
                {"主特性基团位次组", best.pcgLocs.toString(), other.pcgLocs.toString()},
                {"重键位次组", best.multiLocs.toString(), other.multiLocs.toString()},
                {"双键位次组", best.doubleLocs.toString(), other.doubleLocs.toString()},
                {"取代基位次组（最低系列）", best.subLocs.toString(), other.subLocs.toString()},
                {"字母序前缀位次", best.alphaFlat.toString(), other.alphaFlat.toString()}};
        List<List<Integer>> bk = Arrays.asList(best.pcgLocs, best.multiLocs, best.doubleLocs, best.subLocs, best.alphaFlat);
        List<List<Integer>> ok = Arrays.asList(other.pcgLocs, other.multiLocs, other.doubleLocs, other.subLocs, other.alphaFlat);
        for (int i = 0; i < 5; i++) {
            if (cmpLists(bk.get(i), ok.get(i)) != 0) {
                return "按「" + names[i][0] + "」判定：方案 " + names[i][1] + " 优于 " + names[i][2];
            }
        }
        return "各位次组完全相同";
    }

    private static int cmpLists(List<Integer> a, List<Integer> b) {
        int n = Math.min(a.size(), b.size());
        for (int i = 0; i < n; i++) {
            int c = Integer.compare(a.get(i), b.get(i));
            if (c != 0) return c;
        }
        return Integer.compare(a.size(), b.size());
    }

    // ---------------- 候选母体排序 ----------------

    static int compareCandidates(Candidate a, Candidate b) {
        int c = Integer.compare(b.pcgCount, a.pcgCount); // 承载主基团多者优
        if (c != 0) return c;
        c = Integer.compare(b.skeleton.size(), a.skeleton.size()); // 骨架碳数多者优
        if (c != 0) return c;
        c = Integer.compare(a.ring ? 1 : 0, b.ring ? 1 : 0); // 等大时环优先（环链规则）
        if (c != 0) return -c; // ring=1 优先 => a.ring 大时应排前：返回 -(a-b)
        c = Integer.compare(b.multiCount, a.multiCount);
        if (c != 0) return c;
        c = Integer.compare(b.doubleCount, a.doubleCount);
        if (c != 0) return c;
        c = compareSchemeKeys(a.best, b.best);
        if (c != 0) return c;
        c = Integer.compare(b.prefixCount, a.prefixCount);
        if (c != 0) return c;
        return a.skeleton.toString().compareTo(b.skeleton.toString());
    }

    private static void summarize(Candidate c) {
        c.pcgCount = c.hosted.size();
    }

    // ---------------- 萘 ----------------

    private static Set<List<Integer>> detectNaphthaleneCycles(Molecule m, List<List<Integer>> cycles) {
        Set<List<Integer>> naph = new HashSet<>();
        for (List<Integer> outer : naphthaleneOuters(m, cycles, new HashSet<>())) {
            // 找出与 outer 同属一个萘系的两个 6 环
            Set<Integer> outerSet = new HashSet<>(outer);
            for (List<Integer> c6 : cycles) {
                if (c6.size() == 6 && outerSet.containsAll(c6)) naph.add(c6);
            }
            naph.add(outer);
        }
        return naph;
    }

    private static List<List<Integer>> naphthaleneOuters(Molecule m, List<List<Integer>> cycles, Set<List<Integer>> skip) {
        List<List<Integer>> out = new ArrayList<>();
        for (List<Integer> c : cycles) {
            if (c.size() != 10) continue;
            Set<Integer> set = new HashSet<>(c);
            // 两个稠合原子：碳图中度数为 3
            List<Integer> fusion = new ArrayList<>();
            for (int id : c) {
                int deg = 0;
                for (int[] nb : m.neighbors(id)) if (m.atom(nb[0]).carbon() && set.contains(nb[0])) deg++;
                if (deg >= 3) fusion.add(id);
            }
            if (fusion.size() == 2) out.add(c);
        }
        return out;
    }

    /** 萘的 4 种对称固定编号映射（标准编号 1..8，稠合位 4a/8a 记为 -1）。 */
    private static List<Scheme> naphSchemes(Molecule m, Candidate c) {
        List<Scheme> schemes = new ArrayList<>();
        List<Integer> cyc = c.skeleton;
        Set<Integer> set = new HashSet<>(cyc);
        List<Integer> fusion = new ArrayList<>();
        for (int id : cyc) {
            int deg = 0;
            for (int[] nb : m.neighbors(id)) if (m.atom(nb[0]).carbon() && set.contains(nb[0])) deg++;
            if (deg >= 3) fusion.add(id);
        }
        if (fusion.size() != 2) {
            // 退化：按通用环编号
            int n = cyc.size();
            for (int start = 0; start < n; start++) for (int dir : new int[]{1, -1}) {
                Map<Integer, Integer> pos = new LinkedHashMap<>();
                for (int p = 1; p <= n; p++) {
                    int idx = ((start + (p - 1) * dir) % n + n) % n;
                    pos.put(cyc.get(idx), p);
                }
                schemes.add(buildScheme(m, c, pos, "萘通用编号 " + start + "/" + dir));
            }
            return schemes;
        }
        for (int sf : fusion) {
            int startIdx = cyc.indexOf(sf);
            for (int dir : new int[]{1, -1}) {
                Map<Integer, Integer> pos = new LinkedHashMap<>();
                // 沿行走：sf = 4a（稠合，-1），随后 5,6,7,8，再 8a（-1），再 1,2,3,4
                int[] labels = {-1, 5, 6, 7, 8, -1, 1, 2, 3, 4};
                for (int step = 0; step < 10; step++) {
                    int idx = ((startIdx + step * dir) % 10 + 10) % 10;
                    pos.put(cyc.get(idx), labels[step]);
                }
                Scheme s = buildScheme(m, c, pos, "萘固定编号（稠合对称映射 sf=" + sf + " dir=" + dir + "）");
                schemes.add(s);
            }
        }
        schemes.sort(Planner::compareSchemeKeys);
        return schemes;
    }

    // ---------------- 推理轨迹 ----------------

    private static void buildTrace(Plan plan, Molecule m) {
        plan.trace.add("识别到 " + plan.groups.size() + " 个特性基团/结构特征");
        if (plan.pcg != null) {
            long n = plan.groups.stream().filter(g -> g.type == plan.pcg).count();
            plan.trace.add("按 CCS 官能团优先次序，最高优先主体基团为「" + plan.pcg.categoryCn
                    + "」（优先序 " + plan.pcg.priority + "），共 " + n + " 个实例，用作后缀「"
                    + plan.pcg.suffixCn + "」；其余基团作前缀");
        } else {
            plan.trace.add("分子不含可作后缀的特性基团，按母体氢化物（烷/烯/炔/环）命名");
        }
        plan.trace.add("枚举候选母体 " + plan.candidates.size() + " 个（非环碳链路径 + 碳环），按"
                + "「主基团数＞链长/环大＞重键＞双键＞主基团位次＞取代基数＞位次组＞字母序」逐级比较");
        Candidate w = plan.winner;
        if (w != null) {
            plan.trace.add("选定母体：" + w.kindLabel + "，含 " + w.skeleton.size() + " 个骨架碳；"
                    + "承载主基团 " + w.pcgCount + " 个、重键 " + w.multiCount + " 条（其中双键 " + w.doubleCount + "）、"
                    + "骨架取代附着 " + w.prefixCount + " 处");
            if (w.best != null) plan.trace.add("编号：" + w.best.label + "；" + w.best.decide);
        }
    }
}
