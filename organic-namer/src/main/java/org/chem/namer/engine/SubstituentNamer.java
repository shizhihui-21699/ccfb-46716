package org.chem.namer.engine;

import org.chem.namer.chem.FunctionalDetector;
import org.chem.namer.chem.Nomenclature;
import org.chem.namer.graph.RingFinder;
import org.chem.namer.model.Bond;
import org.chem.namer.model.Molecule;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 取代基命名：烷基递归命名、常见基团词头（卤素、硝基、羟基、苯基等）。 */
public final class SubstituentNamer {

    /** 一个取代基实例。 */
    public static final class Sub {
        public final int rootAtom;       // 与母体相连的原子 id
        public int locant;               // 母体上的位次（由编号阶段填入，先放 -1）
        public final String cn;          // 中文名（不含位次与倍数）
        public final String en;          // 英文名（不含位次与倍数）
        public final boolean complex;    // 是否带括号的复杂取代基
        public final List<Sub> children = new ArrayList<>();

        Sub(int rootAtom, String cn, String en, boolean complex) {
            this.rootAtom = rootAtom;
            this.locant = -1;
            this.cn = cn;
            this.en = en;
            this.complex = complex;
        }
    }

    private final Molecule mol;
    /** 已被母体骨架或高级基团占用的原子（取代基内部识别时跳过）。 */
    private final boolean[] claimed;
    /** 高级官能团占用的杂原子（羟基等不再作为取代基重复出现）。 */
    private final boolean[] heteroClaimed;

    public SubstituentNamer(Molecule mol, boolean[] claimed, boolean[] heteroClaimed) {
        this.mol = mol;
        this.claimed = claimed;
        this.heteroClaimed = heteroClaimed;
    }

    /** 在母体原子 parent 上枚举所有外挂取代基（含杂原子基团），parent 方向不进入。 */
    public List<Sub> enumerate(int parent) {
        List<Sub> out = new ArrayList<>();
        for (int[] e : mol.adj(parent)) {
            int v = e[0];
            if (claimed[v] || heteroClaimed[v]) continue;
            Sub s = buildSub(parent, v);
            if (s != null) out.add(s);
        }
        return out;
    }

    /** 从与 parent 相连的原子 root 出发构造一个取代基。 */
    private Sub buildSub(int parent, int root) {
        String el = mol.atoms.get(root).element;
        if (mol.atoms.get(root).isCarbon()) {
            RingFinder.Ring ring = ringContaining(root);
            if (ring != null) return cyclicSub(parent, ring);
            return alkylSub(parent, root);
        }
        if (FunctionalDetector.isHalogen(el)) {
            claimed[root] = true;
            return new Sub(root, haloCn(el), haloEn(el), false);
        }
        if (el.equals("N") && isNitro(root)) {
            claimNitro(root);
            return new Sub(root, "硝基", "nitro", false);
        }
        if (el.equals("O")) {
            // 烷氧基 OR
            int alkylRoot = -1;
            for (int[] oe : mol.adj(root)) {
                if (oe[0] != parent && mol.atoms.get(oe[0]).isCarbon()) { alkylRoot = oe[0]; break; }
            }
            claimed[root] = true;
            if (alkylRoot >= 0) {
                Sub alk = alkylSub(root, alkylRoot);
                Sub wrap = new Sub(root, alk.cn + "氧基", alk.en + "oxy", alk.complex);
                wrap.children.add(alk);
                return wrap;
            }
            return new Sub(root, "羟基", "hydroxy", false);
        }
        if (el.equals("N")) {
            claimed[root] = true;
            return new Sub(root, "氨基", "amino", false);
        }
        // 兜底：按元素名做词头
        claimed[root] = true;
        return new Sub(root, el, el.toLowerCase(), false);
    }

    private boolean isNitro(int n) {
        int doubleO = 0;
        for (int[] e : mol.adj(n)) {
            if (mol.atoms.get(e[0]).element.equals("O")
                    && mol.bonds.get(e[1]).order == Bond.DOUBLE) doubleO++;
        }
        return doubleO >= 2 || (mol.atoms.get(n).charge == 1);
    }

    private void claimNitro(int n) {
        claimed[n] = true;
        for (int[] e : mol.adj(n)) {
            if (mol.atoms.get(e[0]).element.equals("O")) claimed[e[0]] = true;
        }
    }

    /** 烷基（可带支链）：以 root 为 1 号碳，递归编号命名。 */
    private Sub alkylSub(int parent, int root) {
        // 连通分量（从 root 出发、避开 claimed、只走碳链；杂原子作为末端取代基处理）
        List<Integer> carbons = new ArrayList<>();
        collectCarbons(parent, root, carbons);
        int n = carbons.size();

        // 无支链的简单烷基
        boolean branched = false;
        for (int c : carbons) {
            int heavy = 0;
            for (int[] e : mol.adj(c)) {
                int v = e[0];
                if (v == parent) continue;
                if (mol.atoms.get(v).isCarbon() && !isOutside(v, carbons)) heavy++;
            }
            if (heavy > 2 || (c != root && heavy > 2)) branched = branched || heavy > 2;
        }

        // 常见小烷基保留名
        Sub common = commonAlkylName(parent, root, n);
        if (common != null) {
            for (int c : carbons) claimed[c] = true;
            return common;
        }

        // 系统命名：root 固定为 1 号，找从 root 出发的最长碳链作为烷基主链
        List<Integer> chain = longestFromRoot(parent, root);
        for (int c : chain) claimed[c] = true;

        // 链上支链
        List<Sub> branchSubs = new ArrayList<>();
        for (int idx = 0; idx < chain.size(); idx++) {
            int c = chain.get(idx);
            for (int[] e : mol.adj(c)) {
                int v = e[0];
                if (v == parent || claimed[v] || !mol.atoms.get(v).isCarbon()) continue;
                if (chain.contains(v)) continue;
                Sub br = alkylSub(c, v);
                br.locant = idx + 1;
                branchSubs.add(br);
            }
            // 杂原子支链
            for (int[] e : mol.adj(c)) {
                int v = e[0];
                if (v == parent || claimed[v] || mol.atoms.get(v).isCarbon()) continue;
                Sub br = buildSub(c, v);
                if (br != null) {
                    br.locant = idx + 1;
                    branchSubs.add(br);
                }
            }
        }

        int stem = chain.size();
        String cnBranches = assembleCnBranches(branchSubs);
        String enBranches = assembleEnBranches(branchSubs);
        String cn = cnBranches + Nomenclature.chineseStem(stem) + "基";
        String en = enBranches + Nomenclature.englishStem(stem) + "yl";
        boolean complex = !branchSubs.isEmpty();
        Sub s = new Sub(root, cn, en, complex);
        s.children.addAll(branchSubs);
        return s;
    }

    private String assembleCnBranches(List<Sub> subs) {
        if (subs.isEmpty()) return "";
        Map<String, List<Integer>> groups = groupByName(subs, true);
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, List<Integer>> en : groups.entrySet()) {
            List<Integer> locs = en.getValue();
            b.append(Nomenclature.locants(locs)).append('-');
            if (locs.size() > 1) b.append(Nomenclature.chineseMultiplier(locs.size()));
            b.append(en.getKey());
        }
        return b.toString();
    }

    private String assembleEnBranches(List<Sub> subs) {
        if (subs.isEmpty()) return "";
        Map<String, List<Integer>> groups = groupByName(subs, false);
        List<String> keys = new ArrayList<>(groups.keySet());
        keys.sort(String::compareTo);
        StringBuilder b = new StringBuilder();
        for (String name : keys) {
            List<Integer> locs = groups.get(name);
            b.append(Nomenclature.locants(locs)).append('-');
            boolean complex = subs.stream().anyMatch(s -> s.en.equals(name) && s.complex);
            if (locs.size() > 1) b.append(Nomenclature.englishMultiplier(locs.size(), complex));
            b.append(name).append('-');
        }
        return b.toString();
    }

    private Map<String, List<Integer>> groupByName(List<Sub> subs, boolean chinese) {
        Map<String, List<Integer>> m = new LinkedHashMap<>();
        for (Sub s : subs) {
            String key = chinese ? s.cn : s.en;
            m.computeIfAbsent(key, k -> new ArrayList<>()).add(s.locant);
        }
        for (List<Integer> locs : m.values()) locs.sort(Integer::compareTo);
        return m;
    }

    private Sub commonAlkylName(int parent, int root, int n) {
        // 仅对无支链小烷基使用保留名
        if (n == 1) return new Sub(root, "甲基", "methyl", false);
        if (n == 2 && isStraight(parent, root)) return new Sub(root, "乙基", "ethyl", false);
        if (n == 3 && isStraight(parent, root)) return new Sub(root, "丙基", "propyl", false);
        // 异丙基：root 连两个甲基
        if (n == 3) {
            List<Integer> kids = carbonKids(parent, root);
            if (kids.size() == 2 && carbonKids(root, kids.get(0)).isEmpty()
                    && carbonKids(root, kids.get(1)).isEmpty()) {
                Sub s = new Sub(root, "异丙基", "propan-2-yl", true);
                for (int c : kids) claimed[c] = true;
                return s;
            }
        }
        if (n == 4 && isStraight(parent, root)) return new Sub(root, "丁基", "butyl", false);
        return null;
    }

    private boolean isStraight(int parent, int root) {
        int cur = root, prev = parent;
        while (true) {
            List<Integer> kids = new ArrayList<>();
            for (int[] e : mol.adj(cur)) {
                int v = e[0];
                if (v != prev && mol.atoms.get(v).isCarbon() && !claimed[v]) kids.add(v);
            }
            if (kids.isEmpty()) return true;
            if (kids.size() > 1) return false;
            prev = cur;
            cur = kids.get(0);
        }
    }

    private List<Integer> carbonKids(int parent, int root) {
        List<Integer> kids = new ArrayList<>();
        for (int[] e : mol.adj(root)) {
            int v = e[0];
            if (v != parent && mol.atoms.get(v).isCarbon() && !claimed[v]) kids.add(v);
        }
        return kids;
    }

    private void collectCarbons(int parent, int root, List<Integer> out) {
        if (!mol.atoms.get(root).isCarbon() || claimed[root] || out.contains(root)) return;
        out.add(root);
        for (int[] e : mol.adj(root)) {
            if (e[0] != parent) collectCarbons(root, e[0], out);
        }
    }

    private boolean isOutside(int v, List<Integer> carbons) {
        return !carbons.contains(v);
    }

    /** 从 root 出发（不能回 parent、不进入 claimed）的最长碳路径。 */
    private List<Integer> longestFromRoot(int parent, int root) {
        List<List<Integer>> all = new ArrayList<>();
        dfsLongest(parent, root, new ArrayList<>(List.of(root)), all);
        List<Integer> best = List.of(root);
        for (List<Integer> p : all) {
            if (p.size() > best.size()) best = p;
        }
        return best;
    }

    private void dfsLongest(int parent, int cur, List<Integer> path, List<List<Integer>> all) {
        all.add(new ArrayList<>(path));
        for (int[] e : mol.adj(cur)) {
            int v = e[0];
            if (v == parent || claimed[v] || !mol.atoms.get(v).isCarbon()) continue;
            if (path.contains(v)) continue;
            path.add(v);
            dfsLongest(cur, v, path, all);
            path.remove(path.size() - 1);
        }
    }

    private RingFinder.Ring ringContaining(int atom) {
        for (RingFinder.Ring r : RingFinder.findRings(mol)) {
            if (r.atoms.contains(atom)) return r;
        }
        return null;
    }

    /** 环烃基取代基：环上全部原子 claim，外挂支链递归命名，连接点为 1 位。 */
    private Sub cyclicSub(int parent, RingFinder.Ring ring) {
        for (int c : ring.atoms) claimed[c] = true;
        int size = ring.atoms.size();
        int dbl = 0;
        for (int bi : ring.bonds) if (mol.bonds.get(bi).order == Bond.DOUBLE) dbl++;
        boolean benzene = size == 6 && dbl == 3;
        String baseCn = benzene ? "苯" : "环" + Nomenclature.chineseStem(size) + (dbl > 0 ? "烯" : "烷");
        String baseEn = benzene ? "phenyl"
                : "cyclo" + Nomenclature.englishStem(size) + (dbl > 0 ? "enyl" : "yl");

        List<Sub> side = new ArrayList<>();
        for (int idx = 0; idx < ring.atoms.size(); idx++) {
            int c = ring.atoms.get(idx);
            for (int[] e : mol.adj(c)) {
                int v = e[0];
                if (claimed[v] || ring.atoms.contains(v) || v == parent) continue;
                Sub s = buildSub(c, v);
                if (s != null) {
                    s.locant = idx + 1;
                    side.add(s);
                }
            }
        }
        if (side.isEmpty()) {
            // 饱和环烃基：环丙基、环己基（去掉“烷”加“基”）；苯环为苯基
            String cn = benzene ? "苯基" : "环" + Nomenclature.chineseStem(size) + "基";
            return new Sub(ring.atoms.get(0), cn, baseEn, false);
        }
        String cn = assembleCnBranches(side) + baseCn + "基";
        String en = assembleEnBranches(side) + baseEn;
        Sub s = new Sub(ring.atoms.get(0), cn, en, true);
        s.children.addAll(side);
        return s;
    }

    public static String haloCn(String el) {
        return switch (el) {
            case "F" -> "氟";
            case "Cl" -> "氯";
            case "Br" -> "溴";
            case "I" -> "碘";
            default -> el;
        };
    }

    public static String haloEn(String el) {
        return switch (el) {
            case "F" -> "fluoro";
            case "Cl" -> "chloro";
            case "Br" -> "bromo";
            case "I" -> "iodo";
            default -> el.toLowerCase();
        };
    }
}
