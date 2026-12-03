package org.ccfb.naming.naming;

import org.ccfb.naming.model.Atom;
import org.ccfb.naming.model.Bond;
import org.ccfb.naming.model.Element;
import org.ccfb.naming.model.Molecule;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 取代基命名（CCS-2017 推荐方案一：链状取代基总是把连接点（游离价键碳）编为 1 位）。
 * 同时产出中文系统名、英文系统名与字母序键；并负责把骨架上的杂原子附件解析为前缀。
 */
public final class SubstituentNamer {
    private SubstituentNamer() {}

    public static final class SubName {
        public String cn, en, alphaKey;
        public boolean complex;
        public SubName(String cn, String en, boolean complex) {
            this.cn = cn; this.en = en; this.complex = complex;
            this.alphaKey = en == null ? "" : en.toLowerCase().replaceAll("[0-9\\-]", "");
        }
    }

    /** 命名以 root 为连接点（直接连母体 blocked 原子）的碳取代基片段。 */
    public static SubName carbonFragment(Molecule m, int root, int blocked, List<List<Integer>> cycles) {
        Set<Integer> ringAtoms = new HashSet<>();
        for (List<Integer> c : cycles) ringAtoms.addAll(c);

        // 连接点本身在环上 → 环状取代基
        if (ringAtoms.contains(root)) {
            List<Integer> cyc = pickRingContaining(cycles, root, m);
            if (cyc != null) return ringSubstituent(m, cyc, root, cycles);
        }
        return acyclicFragment(m, root, blocked, ringAtoms, cycles);
    }

    private static List<Integer> pickRingContaining(List<List<Integer>> cycles, int root, Molecule m) {
        List<Integer> best = null;
        boolean bestArom = false;
        for (List<Integer> c : cycles) {
            if (!c.contains(root)) continue;
            boolean arom = GroupDetector.isBenzeneRing(m, c);
            if (best == null || (arom && !bestArom) || c.size() > best.size()) {
                best = c; bestArom = arom;
            }
        }
        return best;
    }

    /** 环状取代基：连接点固定为 1 位，另一方向按支链位次组最低选择。 */
    private static SubName ringSubstituent(Molecule m, List<Integer> cyc, int root, List<List<Integer>> cycles) {
        boolean aromatic = GroupDetector.isBenzeneRing(m, cyc);
        int size = cyc.size();
        int rootIdx = cyc.indexOf(root);

        // 两个方向的编号映射：位置 1..size -> 环原子
        int[] dir1 = new int[size], dir2 = new int[size];
        for (int i = 0; i < size; i++) {
            dir1[i] = cyc.get((rootIdx + i) % size);                 // 沿枚举方向
            dir2[i] = cyc.get((rootIdx - i + size * 2) % size);      // 反方向
        }
        List<PrefixItem> branches1 = ringBranches(m, dir1, cyc, cycles);
        List<PrefixItem> branches2 = ringBranches(m, dir2, cyc, cycles);
        int cmp = compareLocSets(branches1, branches2);
        List<PrefixItem> branches = cmp <= 0 ? branches1 : branches2;

        NameAssemblerAssemblerWrapper w = assemble(branches, "alpha", m);
        String baseCn = aromatic ? "苯" : "环" + Chinese.stemCn(size);
        String baseEn = aromatic ? "phenyl" : "cyclo" + Chinese.stemEn(size) + "yl";
        // 环状取代基后缀：中文加“基”，英文 cyclo... + yl（stemEn 已不含 yl）
        String cn = w.cnBlocks + baseCn + "基";
        String en;
        if (aromatic) {
            en = w.enBlocks.isEmpty() ? "phenyl" : w.enBlocks.trim() + "phenyl";
        } else {
            String coreEn = "cyclo" + Chinese.stemEn(size) + "yl";
            en = w.enBlocks.isEmpty() ? coreEn : w.enBlocks.trim() + coreEn;
        }
        boolean complex = !w.cnBlocks.isEmpty();
        // 无支链苯基/环己基等不是 complex；有支链时块内含位次
        return new SubName(cn, en, complex);
    }

    private static List<PrefixItem> ringBranches(Molecule m, int[] posToAtom, List<Integer> cyc, List<List<Integer>> cycles) {
        Set<Integer> ringSet = new HashSet<>(cyc);
        List<PrefixItem> items = new ArrayList<>();
        for (int pos = 1; pos <= cyc.size(); pos++) {
            int atom = posToAtom[pos - 1];
            for (int[] nb : m.neighbors(atom)) {
                int o = nb[0], bid = nb[1];
                Bond b = m.bonds.get(bid);
                if (ringSet.contains(o)) continue; // 环内键
                PrefixItem pi = resolveAttachment(m, atom, o, b, cycles);
                if (pi != null) { pi.loc = pos; items.add(pi); }
            }
        }
        return items;
    }

    /** 无环连接点的链状取代基（连接点 root 编为 1，取从 root 出发的最长非环碳链）。 */
    private static SubName acyclicFragment(Molecule m, int root, int blocked, Set<Integer> ringAtoms, List<List<Integer>> cycles) {
        // 最长路径（仅经过非环碳）
        List<Integer> chain = longestPathFrom(m, root, blocked, ringAtoms);
        int k = chain.size();

        List<PrefixItem> branches = new ArrayList<>();
        List<int[]> chainBonds = new ArrayList<>();
        for (int i = 0; i < k - 1; i++) {
            Bond b = m.bondBetween(chain.get(i), chain.get(i + 1));
            chainBonds.add(new int[]{i + 1, b == null ? 1 : b.order}); // 键位次=较小端位置
        }
        // 链上每个原子的外侧附件
        Set<Integer> chainSet = new HashSet<>(chain);
        for (int i = 0; i < k; i++) {
            int u = chain.get(i), pos = i + 1;
            for (int[] nb : m.neighbors(u)) {
                int o = nb[0], bid = nb[1];
                Bond b = m.bonds.get(bid);
                if (o == blocked) continue;
                if (chainSet.contains(o)) continue; // 链内
                PrefixItem pi;
                if (m.atom(o).carbon()) {
                    SubName sn = carbonFragment(m, o, u, cycles);
                    pi = new PrefixItem(sn.cn, sn.en, sn.alphaKey, sn.complex, o, u, "carbon-branch");
                } else {
                    pi = resolveAttachment(m, u, o, b, cycles);
                }
                if (pi != null) { pi.loc = pos; branches.add(pi); }
            }
        }

        // 单碳 + 单一常见分支 → 收缩名（羟甲基/氨甲基/氯甲基/苯甲基…）
        SubName contracted = tryContractOneCarbon(m, root, blocked, branches, cycles);
        if (contracted != null) return contracted;

        NameAssemblerAssemblerWrapper w = assemble(branches, "alpha", m);

        String coreCn = Chinese.stemCn(k);
        String coreEn = Chinese.stemEn(k);
        String unsatCn = "", unsatEn = "";
        boolean hasMulti = chainBonds.stream().anyMatch(x -> x[1] >= 2);
        if (hasMulti) {
            // 收集双键/三键位次
            List<Integer> dbl = new ArrayList<>(), trp = new ArrayList<>();
            for (int[] cb : chainBonds) {
                if (cb[1] == 2) dbl.add(cb[0]);
                if (cb[1] == 3) trp.add(cb[0]);
            }
            if (k == 2 && dbl.size() == 1 && dbl.get(0) == 1 && trp.isEmpty() && branches.isEmpty()) {
                return new SubName("乙烯基", "ethenyl", false);
            }
            if (k == 2 && trp.size() == 1 && trp.get(0) == 1 && dbl.isEmpty() && branches.isEmpty()) {
                return new SubName("乙炔基", "ethynyl", false);
            }
            StringBuilder uc = new StringBuilder();
            StringBuilder ue = new StringBuilder();
            if (!dbl.isEmpty()) {
                uc.append('-').append(Chinese.locantsCsv(dbl)).append(dbl.size() >= 2 ? Chinese.multiplier(dbl.size()) : "").append('烯');
                ue.append('-').append(Chinese.locantsCsv(dbl)).append(dbl.size() >= 2 ? "di" : "").append("en");
            }
            if (!trp.isEmpty()) {
                uc.append('-').append(Chinese.locantsCsv(trp)).append(trp.size() >= 2 ? Chinese.multiplier(trp.size()) : "").append('炔');
                ue.append('-').append(Chinese.locantsCsv(trp)).append(trp.size() >= 2 ? "tri" : "").append("yn");
            }
            unsatCn = uc.toString();
            unsatEn = ue.toString();
        }

        String cn = w.cnBlocks + coreCn + unsatCn + "基";
        String enCore;
        if (hasMulti) {
            enCore = coreEn + unsatEn + "yl";
        } else {
            enCore = coreEn + "yl"; // meth+yl=methyl, eth+yl=ethyl ...
        }
        String en = w.enBlocks.isEmpty() ? enCore : w.enBlocks.trim() + enCore;
        boolean complex = !w.cnBlocks.isEmpty() || hasMulti;
        return new SubName(cn, en, complex);
    }

    /** 单碳取代基的常见收缩命名。 */
    private static SubName tryContractOneCarbon(Molecule m, int root, int blocked,
                                                List<PrefixItem> branches, List<List<Integer>> cycles) {
        if (branches.size() != 1) return null;
        PrefixItem p = branches.get(0);
        if ("羟基".equals(p.cn)) return new SubName("羟甲基", "hydroxymethyl", false);
        if ("氨基".equals(p.cn)) return new SubName("氨甲基", "aminomethyl", false);
        if (p.cn.equals("氟") || p.cn.equals("氯") || p.cn.equals("溴") || p.cn.equals("碘")) {
            String en = switch (p.cn) {
                case "氟" -> "fluoromethyl";
                case "氯" -> "chloromethyl";
                case "溴" -> "bromomethyl";
                default -> "iodomethyl";
            };
            return new SubName(p.cn + "甲基", en, false);
        }
        if ("苯基".equals(p.cn)) return new SubName("苯甲基", "phenylmethyl", false);
        return null;
    }

    /** 两个附件列表的位次组字典序比较（位次多重集升序，逐位比较；小者优）。 */
    static int compareLocSets(List<PrefixItem> a, List<PrefixItem> b) {
        List<Integer> la = new ArrayList<>(), lb = new ArrayList<>();
        for (PrefixItem p : a) la.add(p.loc);
        for (PrefixItem p : b) lb.add(p.loc);
        la.sort(Integer::compareTo); lb.sort(Integer::compareTo);
        int n = Math.min(la.size(), lb.size());
        for (int i = 0; i < n; i++) if (!la.get(i).equals(lb.get(i))) return Integer.compare(la.get(i), lb.get(i));
        return Integer.compare(la.size(), lb.size());
    }

    /** 从 root 出发、不经过 blocked 与环原子的最长简单碳路径（root 为首）。 */
    private static List<Integer> longestPathFrom(Molecule m, int root, int blocked, Set<Integer> ringAtoms) {
        List<List<Integer>> cn = m.carbonNeighbors();
        List<Integer> best = new ArrayList<>();
        List<Integer> cur = new ArrayList<>();
        Set<Integer> vis = new HashSet<>();
        cur.add(root); vis.add(root);
        dfsLongest(root, blocked, ringAtoms, cn, vis, cur, best);
        return best;
    }

    private static void dfsLongest(int u, int blocked, Set<Integer> ringAtoms, List<List<Integer>> cn,
                                   Set<Integer> vis, List<Integer> cur, List<Integer> best) {
        if (cur.size() > best.size()) { best.clear(); best.addAll(cur); }
        for (int v : cn.get(u)) {
            if (v == blocked || vis.contains(v) || ringAtoms.contains(v)) continue;
            vis.add(v); cur.add(v);
            dfsLongest(v, blocked, ringAtoms, cn, vis, cur, best);
            cur.remove(cur.size() - 1); vis.remove(v);
        }
    }

    // ---------------- 杂原子附件 → 前缀 ----------------

    /**
     * 解析骨架原子 skeletonAtom 上、经键 b 连接的外侧原子 o 所构成的前缀。
     * 用于母体命名与取代基内部命名。
     */
    public static PrefixItem resolveAttachment(Molecule m, int skeletonAtom, int o, Bond b, List<List<Integer>> cycles) {
        Atom oa = m.atom(o);
        if (oa == null) return null;
        int cipRoot = o;
        int cipBlocked = skeletonAtom;

        if (oa.carbon()) {
            SubName sn = carbonFragment(m, o, skeletonAtom, cycles);
            return new PrefixItem(sn.cn, sn.en, sn.alphaKey, sn.complex, cipRoot, cipBlocked, "alkyl");
        }

        switch (oa.el) {
            case "O": {
                if (b.order == 2) {
                    return new PrefixItem("氧亚基", "oxo", "oxo", false, cipRoot, cipBlocked, "oxo");
                }
                // 单键 O：羟基 或 烃氧基
                List<int[]> ons = m.neighbors(o);
                int otherC = -1;
                for (int[] nb : ons) {
                    if (nb[0] == skeletonAtom) continue;
                    if (m.atom(nb[0]).carbon()) otherC = nb[0];
                }
                if (otherC >= 0) {
                    SubName alkyl = carbonFragment(m, otherC, o, cycles);
                    String cn = alkyl.cn.endsWith("基") ? alkyl.cn.substring(0, alkyl.cn.length() - 1) + "氧基"
                            : alkyl.cn + "氧基";
                    String en = alkoxyEn(alkyl.en);
                    return new PrefixItem(cn, en, alkyl.alphaKey + "oxy", alkyl.complex || cn.contains("-"),
                            cipRoot, cipBlocked, "alkoxy");
                }
                return new PrefixItem("羟基", "hydroxy", "hydroxy", false, cipRoot, cipBlocked, "hydroxy");
            }
            case "N": {
                // 硝基/亚硝基
                int oCount = 0;
                for (int[] nb : m.neighbors(o)) if ("O".equals(m.atom(nb[0]).el)) oCount++;
                if (oCount >= 2) return new PrefixItem("硝基", "nitro", "nitro", false, cipRoot, cipBlocked, "nitro");
                if (oCount == 1) return new PrefixItem("亚硝基", "nitroso", "nitroso", false, cipRoot, cipBlocked, "nitroso");
                // 氨基及其 N-烃基取代
                List<Integer> csubs = new ArrayList<>();
                for (int[] nb : m.neighbors(o)) {
                    if (nb[0] == skeletonAtom) continue;
                    if (m.atom(nb[0]).carbon()) csubs.add(nb[0]);
                }
                if (csubs.isEmpty()) return new PrefixItem("氨基", "amino", "amino", false, cipRoot, cipBlocked, "amino");
                if (csubs.size() == 1) {
                    SubName r = carbonFragment(m, csubs.get(0), o, cycles);
                    String stem = r.cn.endsWith("基") ? r.cn.substring(0, r.cn.length() - 1) : r.cn;
                    String cn = stem + "氨基";
                    String en = r.en + "amino";
                    return new PrefixItem(cn, en, r.alphaKey + "amino", r.complex || cn.contains("-"),
                            cipRoot, cipBlocked, "amino-sub");
                }
                // 多个 N-碳取代（如二甲氨基）：按相同简单基合并的常见情形
                // 通用处理：把每个 N-取代作为独立 N? 不——此处是骨架上的一个 –NR2 前缀，
                // 名称用合并形式（仅支持相同烷基；不同则拼接）。
                return mixedAmino(m, o, skeletonAtom, csubs, cycles, cipRoot, cipBlocked);
            }
            case "S": {
                if (b.order == 2) return new PrefixItem("硫氧亚基", "thioxo", "thioxo", false, cipRoot, cipBlocked, "thioxo");
                List<int[]> sns = m.neighbors(o);
                int otherC = -1;
                for (int[] nb : sns) {
                    if (nb[0] == skeletonAtom) continue;
                    if (m.atom(nb[0]).carbon()) otherC = nb[0];
                }
                if (otherC >= 0) {
                    SubName alkyl = carbonFragment(m, otherC, o, cycles);
                    String cn = alkyl.cn.endsWith("基") ? alkyl.cn.substring(0, alkyl.cn.length() - 1) + "硫基"
                            : alkyl.cn + "硫基";
                    return new PrefixItem(cn, alkyl.en + "sulfanyl", alkyl.alphaKey + "sulfanyl",
                            alkyl.complex || cn.contains("-"), cipRoot, cipBlocked, "thio");
                }
                return new PrefixItem("巯基", "sulfanyl", "sulfanyl", false, cipRoot, cipBlocked, "thiol");
            }
            case "F": return new PrefixItem("氟", "fluoro", "fluoro", false, cipRoot, cipBlocked, "halo");
            case "Cl": return new PrefixItem("氯", "chloro", "chloro", false, cipRoot, cipBlocked, "halo");
            case "Br": return new PrefixItem("溴", "bromo", "bromo", false, cipRoot, cipBlocked, "halo");
            case "I": return new PrefixItem("碘", "iodo", "iodo", false, cipRoot, cipBlocked, "halo");
            default:
                return new PrefixItem(Element.cn(oa.el) + "基", oa.el.toLowerCase() + "yl",
                        oa.el.toLowerCase() + "yl", false, cipRoot, cipBlocked, "other");
        }
    }

    private static PrefixItem mixedAmino(Molecule m, int n, int skeletonAtom, List<Integer> csubs,
                                          List<List<Integer>> cycles, int cipRoot, int cipBlocked) {
        // 统计各烃基
        List<SubName> names = new ArrayList<>();
        boolean allMethyl = true, allSame = true;
        String firstCn = null;
        for (int c : csubs) {
            SubName sn = carbonFragment(m, c, n, cycles);
            names.add(sn);
            if (!"甲基".equals(sn.cn)) allMethyl = false;
            if (firstCn == null) firstCn = sn.cn;
            else if (!firstCn.equals(sn.cn)) allSame = false;
        }
        if (allMethyl && csubs.size() == 2) {
            return new PrefixItem("二甲氨基", "dimethylamino", "dimethylamino", false, cipRoot, cipBlocked, "amino2");
        }
        if (allSame && csubs.size() >= 2) {
            SubName r = names.get(0);
            String stem = r.cn.endsWith("基") ? r.cn.substring(0, r.cn.length() - 1) : r.cn;
            String cn = Chinese.multiplier(csubs.size()) + stem + "氨基";
            return new PrefixItem(cn, NameAssembler.enMultiplier(csubs.size(), r.en) + r.en + "amino",
                    (NameAssembler.enMultiplier(csubs.size(), r.en) + r.en + "amino").toLowerCase().replaceAll("[0-9\\-]", ""),
                    cn.contains("-"), cipRoot, cipBlocked, "amino-multi");
        }
        // 不同烃基：拼合（罕见），如 甲乙氨基
        StringBuilder cn = new StringBuilder();
        StringBuilder en = new StringBuilder();
        for (SubName sn : names) {
            String stem = sn.cn.endsWith("基") ? sn.cn.substring(0, sn.cn.length() - 1) : sn.cn;
            cn.append(stem);
            en.append(sn.en).append('-');
        }
        cn.append("氨基");
        return new PrefixItem(cn.toString(), en + "amino", en.toString().replace("-", "").toLowerCase() + "amino",
                true, cipRoot, cipBlocked, "amino-mixed");
    }

    private static String alkoxyEn(String alkylEn) {
        return switch (alkylEn) {
            case "methyl" -> "methoxy";
            case "ethyl" -> "ethoxy";
            case "propyl" -> "propoxy";
            case "butyl" -> "butoxy";
            case "pentyl" -> "pentoxy";
            case "hexyl" -> "hexoxy";
            default -> alkylEn + "oxy";
        };
    }

    /** 小包装：组装分支块（固定 alpha 序；取代基内部命名按字母序与 CCS2017 一致）。 */
    private static NameAssemblerAssemblerWrapper assemble(List<PrefixItem> items, String mode, Molecule m) {
        List<NameAssembler.Group> groups = NameAssembler.groupAndSort(m, items, mode);
        NameAssemblerAssemblerWrapper w = new NameAssemblerAssemblerWrapper();
        w.cnBlocks = NameAssembler.joinCn(groups);
        w.enBlocks = NameAssembler.joinEn(groups);
        w.groups = groups;
        return w;
    }

    static final class NameAssemblerAssemblerWrapper {
        String cnBlocks = "";
        String enBlocks = "";
        List<NameAssembler.Group> groups = new ArrayList<>();
    }
}
