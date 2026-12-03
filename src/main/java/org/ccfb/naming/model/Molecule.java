package org.ccfb.naming.model;

import org.ccfb.naming.util.Json;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 分子图：原子 + 键。提供 JSON 互转、隐式氢、邻接、碳骨架路径/环枚举、分子式等。
 */
public class Molecule {
    public List<Atom> atoms = new ArrayList<>();
    public List<Bond> bonds = new ArrayList<>();

    private transient Map<Integer, Atom> atomById;
    private transient Map<Long, Bond> bondPair;
    private transient List<List<int[]>> adj; // 每个原子的 [邻居id, 键id]

    // ---------------- 构建 / 索引 ----------------

    public Atom addAtom(String el, double x, double y) {
        Atom a = new Atom(atoms.size(), el, x, y);
        atoms.add(a);
        invalidate();
        return a;
    }

    public Bond addBond(int a, int b, int order) {
        Bond bd = new Bond(bonds.size(), a, b, order);
        bonds.add(bd);
        invalidate();
        return bd;
    }

    public void invalidate() {
        atomById = null; bondPair = null; adj = null;
    }

    public Map<Integer, Atom> atomMap() {
        if (atomById == null) {
            atomById = new HashMap<>();
            for (Atom a : atoms) atomById.put(a.id, a);
        }
        return atomById;
    }

    public Atom atom(int id) { return atomMap().get(id); }

    private long pairKey(int a, int b) {
        return ((long) Math.min(a, b) << 32) | (max(a, b) & 0xffffffffL);
    }

    private static int max(int a, int b) { return Math.max(a, b); }

    public Bond bondBetween(int a, int b) {
        if (bondPair == null) {
            bondPair = new HashMap<>();
            for (Bond bd : bonds) bondPair.put(pairKey(bd.a, bd.b), bd);
        }
        return bondPair.get(pairKey(a, b));
    }

    /** 邻接表：adj.get(atomId) = 若干 [neighborId, bondId]。 */
    public List<List<int[]>> adjacency() {
        if (adj == null) {
            adj = new ArrayList<>();
            for (Atom a : atoms) adj.add(new ArrayList<>());
            for (Bond bd : bonds) {
                adj.get(bd.a).add(new int[]{bd.b, bd.id});
                adj.get(bd.b).add(new int[]{bd.a, bd.id});
            }
        }
        return adj;
    }

    public List<int[]> neighbors(int atomId) { return adjacency().get(atomId); }

    public int bondOrderSum(int atomId) {
        int s = 0;
        for (int[] nb : neighbors(atomId)) s += bonds.get(nb[1]).order;
        return s;
    }

    /** 隐式氢数（按常见价态；Atom.h 可强制覆盖；形式电荷特殊处理）。 */
    public int implicitH(Atom a) {
        if (a.h != null) return Math.max(0, a.h);
        int s = bondOrderSum(a.id);
        switch (a.el) {
            case "C": return Math.max(0, 4 - s);
            case "H": return 0;
            case "N": return a.charge != 0 ? 0 : Math.max(0, 3 - s);
            case "O": return a.charge != 0 ? 0 : Math.max(0, 2 - s);
            case "S": return Math.max(0, 2 - s); // 硫醇/硫醚价态；高价硫键级和已≥2
            case "P": return Math.max(0, 3 - s);
            case "F": case "Cl": case "Br": case "I": return Math.max(0, 1 - s);
            case "B": return Math.max(0, 3 - s);
            case "Si": return Math.max(0, 4 - s);
            default: return 0;
        }
    }

    public int implicitH(int atomId) { return implicitH(atom(atomId)); }

    /** 分子式（Hill 排序：C、H 在前，其余元素符号字母序）。 */
    public String formula() {
        Map<String, Integer> cnt = new LinkedHashMap<>();
        for (Atom a : atoms) cnt.merge(a.el, 1, Integer::sum);
        for (Atom a : atoms) cnt.merge("H", implicitH(a), Integer::sum);
        StringBuilder sb = new StringBuilder();
        if (cnt.containsKey("C")) {
            sb.append("C").append(num(cnt.get("C")));
            if (cnt.containsKey("H")) sb.append("H").append(num(cnt.get("H")));
            cnt.remove("C"); cnt.remove("H");
        }
        cnt.keySet().stream().sorted().forEach(el -> sb.append(el).append(num(cnt.get(el))));
        return sb.toString();
    }

    private static String num(int n) { return n > 1 ? String.valueOf(n) : ""; }

    public Molecule copy() {
        Molecule m = new Molecule();
        for (Atom a : atoms) m.atoms.add(a.copy());
        for (Bond b : bonds) m.bonds.add(b.copy());
        return m;
    }

    // ---------------- JSON ----------------

    public Map<String, Object> toJson() {
        Map<String, Object> root = Json.obj();
        List<Object> as = new ArrayList<>();
        for (Atom a : atoms) {
            Map<String, Object> m = Json.obj();
            m.put("id", a.id); m.put("el", a.el);
            m.put("x", round(a.x)); m.put("y", round(a.y));
            if (a.h != null) m.put("h", a.h);
            if (a.charge != 0) m.put("charge", a.charge);
            as.add(m);
        }
        List<Object> bs = new ArrayList<>();
        for (Bond b : bonds) {
            Map<String, Object> m = Json.obj();
            m.put("id", b.id); m.put("a", b.a); m.put("b", b.b); m.put("order", b.order);
            if (!Bond.NONE.equals(b.stereo)) { m.put("stereo", b.stereo); m.put("wideEnd", b.wideEnd); }
            bs.add(m);
        }
        root.put("atoms", as);
        root.put("bonds", bs);
        return root;
    }

    private static double round(double d) { return Math.round(d * 100.0) / 100.0; }

    @SuppressWarnings("unchecked")
    public static Molecule fromJson(Map<String, Object> root) {
        Molecule m = new Molecule();
        Map<Integer, Atom> byOldId = new HashMap<>();
        for (Object o : Json.asArr(root.get("atoms"))) {
            Map<String, Object> am = (Map<String, Object>) o;
            int oldId = Json.integer(am, "id", byOldId.size());
            Atom a = new Atom(oldId, Json.str(am, "el", "C"), Json.num(am, "x", 0), Json.num(am, "y", 0));
            if (am.containsKey("h") && am.get("h") != null) a.h = Json.integer(am, "h", 0);
            a.charge = Json.integer(am, "charge", 0);
            byOldId.put(oldId, a);
        }
        // 按旧 id 排序后重新连续编号，并建立 旧id -> 新id 映射
        List<Integer> oldIds = new ArrayList<>(byOldId.keySet());
        java.util.Collections.sort(oldIds);
        Map<Integer, Integer> remap = new HashMap<>();
        for (int newId = 0; newId < oldIds.size(); newId++) {
            int oldId = oldIds.get(newId);
            Atom a = byOldId.get(oldId);
            remap.put(oldId, newId);
            a.id = newId;
            m.atoms.add(a);
        }
        for (Object o : Json.asArr(root.get("bonds"))) {
            Map<String, Object> bm = (Map<String, Object>) o;
            int oa = Json.integer(bm, "a", 0), ob = Json.integer(bm, "b", 0);
            Bond b = new Bond(m.bonds.size(),
                    remap.getOrDefault(oa, oa), remap.getOrDefault(ob, ob), Json.integer(bm, "order", 1));
            b.stereo = Json.str(bm, "stereo", Bond.NONE);
            b.wideEnd = Json.integer(bm, "wideEnd", -1);
            if (b.wideEnd >= 0) b.wideEnd = remap.getOrDefault(b.wideEnd, b.wideEnd);
            if (b.wideEnd < 0) b.wideEnd = -1;
            m.bonds.add(b);
        }
        m.invalidate();
        return m;
    }

    // ---------------- 碳骨架路径 / 环 ----------------

    /** 仅碳原子之间的邻接（用于主链/环枚举）。 */
    public List<List<Integer>> carbonNeighbors() {
        List<List<Integer>> cn = new ArrayList<>();
        for (Atom a : atoms) cn.add(new ArrayList<>());
        for (Bond b : bonds) {
            if (atom(b.a).carbon() && atom(b.b).carbon()) {
                cn.get(b.a).add(b.b);
                cn.get(b.b).add(b.a);
            }
        }
        return cn;
    }

    /**
     * 枚举碳骨架中所有简单路径（任意起点 DFS，记录每个前缀；每条无向路径按
     * “正序/反序取字典序较小者”规范化去重）。编号阶段会再尝试两个方向。
     * 上限保护：最多 maxPaths 条。
     */
    public List<List<Integer>> allCarbonPaths(int maxLen, int maxPaths) {
        List<List<Integer>> cn = carbonNeighbors();
        List<List<Integer>> raw = new ArrayList<>();
        int n = atoms.size();
        outer:
        for (int s = 0; s < n; s++) {
            if (!atom(s).carbon()) continue;
            List<Integer> cur = new ArrayList<>();
            Set<Integer> vis = new HashSet<>();
            cur.add(s); vis.add(s);
            dfsAllPaths(s, maxLen, cn, vis, cur, raw, maxPaths);
            if (raw.size() >= maxPaths) break outer;
        }
        List<List<Integer>> paths = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (List<Integer> p : raw) {
            List<Integer> rev = new ArrayList<>(p);
            java.util.Collections.reverse(rev);
            List<Integer> canon = lexLess(p, rev) ? p : rev;
            String key = canon.toString();
            if (seen.add(key)) paths.add(canon);
        }
        return paths;
    }

    private static boolean lexLess(List<Integer> a, List<Integer> b) {
        int n = Math.min(a.size(), b.size());
        for (int i = 0; i < n; i++) {
            int c = Integer.compare(a.get(i), b.get(i));
            if (c != 0) return c < 0;
        }
        return a.size() < b.size();
    }

    private void dfsAllPaths(int u, int maxLen, List<List<Integer>> cn,
                             Set<Integer> vis, List<Integer> cur, List<List<Integer>> out, int maxPaths) {
        if (out.size() >= maxPaths) return;
        out.add(new ArrayList<>(cur)); // 每个前缀都是一条候选链
        if (cur.size() >= maxLen) return;
        for (int v : cn.get(u)) {
            if (vis.contains(v)) continue;
            vis.add(v); cur.add(v);
            dfsAllPaths(v, maxLen, cn, vis, cur, out, maxPaths);
            cur.remove(cur.size() - 1); vis.remove(v);
            if (out.size() >= maxPaths) return;
        }
    }

    /**
     * 枚举所有简单碳环（每个环以最小 id 原子为起点，返回环上有序原子列表，闭合边为末-首）。
     */
    public List<List<Integer>> carbonCycles(int maxSize, int maxCycles) {
        List<List<Integer>> cn = carbonNeighbors();
        List<List<Integer>> cycles = new ArrayList<>();
        int n = atoms.size();
        for (int s = 0; s < n && cycles.size() < maxCycles; s++) {
            if (!atom(s).carbon()) continue;
            List<Integer> cur = new ArrayList<>();
            Set<Integer> vis = new HashSet<>();
            cur.add(s); vis.add(s);
            dfsCycles(s, s, maxSize, cn, vis, cur, cycles, maxCycles);
        }
        // 去重（同一环可能因不同起点剪枝已保证唯一；再按规范化去重保险）
        List<List<Integer>> uniq = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (List<Integer> c : cycles) {
            String key = cycleKey(c);
            if (seen.add(key)) uniq.add(c);
        }
        return uniq;
    }

    private void dfsCycles(int start, int u, int maxSize, List<List<Integer>> cn,
                           Set<Integer> vis, List<Integer> cur, List<List<Integer>> cycles, int maxCycles) {
        for (int v : cn.get(u)) {
            if (v == start && cur.size() >= 3) {
                cycles.add(new ArrayList<>(cur));
                if (cycles.size() >= maxCycles) return;
                continue;
            }
            if (vis.contains(v) || v < start) continue;
            if (cur.size() >= maxSize) continue;
            vis.add(v); cur.add(v);
            dfsCycles(start, v, maxSize, cn, vis, cur, cycles, maxCycles);
            cur.remove(cur.size() - 1); vis.remove(v);
            if (cycles.size() >= maxCycles) return;
        }
    }

    private String cycleKey(List<Integer> c) {
        // 规范化：两种方向 + 旋转，取最小字符串
        int n = c.size();
        String best = null;
        for (int dir = 0; dir < 2; dir++) {
            for (int r = 0; r < n; r++) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < n; i++) {
                    int idx = dir == 0 ? (r + i) % n : (r - i + n) % n;
                    sb.append(c.get(idx)).append(',');
                }
                String k = sb.toString();
                if (best == null || k.compareTo(best) < 0) best = k;
            }
        }
        return best;
    }

    /** 判断原子 id 是否属于某个环。 */
    public boolean inRing(int atomId, List<List<Integer>> cycles) {
        for (List<Integer> c : cycles) if (c.contains(atomId)) return true;
        return false;
    }

    /** 从 root 出发、不经过 blocked 原子集合，沿碳键可达的碳片段（用于取代基提取）。 */
    public Set<Integer> carbonComponent(int root, Set<Integer> blocked) {
        Set<Integer> seen = new HashSet<>();
        List<Integer> stack = new ArrayList<>();
        if (atom(root) != null && atom(root).carbon() && !blocked.contains(root)) {
            seen.add(root); stack.add(root);
        }
        List<List<Integer>> cn = carbonNeighbors();
        while (!stack.isEmpty()) {
            int u = stack.remove(stack.size() - 1);
            for (int v : cn.get(u)) {
                if (blocked.contains(v) || seen.contains(v)) continue;
                seen.add(v); stack.add(v);
            }
        }
        return seen;
    }

    public List<Integer> intList(Object o) {
        List<Integer> r = new ArrayList<>();
        if (o instanceof List<?> l) for (Object x : l) r.add(((Number) x).intValue());
        return r;
    }

    public static List<Integer> ids(int... is) {
        List<Integer> l = new ArrayList<>();
        Arrays.stream(is).forEach(l::add);
        return l;
    }
}
