package org.ccfb.naming.cip;

import org.ccfb.naming.model.Atom;
import org.ccfb.naming.model.Bond;
import org.ccfb.naming.model.Molecule;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * CIP 优先规则 + 立体构型判定。
 *
 * 排序要点（CCS-2017 引用 CIP）：
 * ① 原子序数大者优先，同位素 D&gt;H；
 * ② 第一层原子相同时逐层向外比较（球层原子序数多重集，降序逐位比较）；
 * ③ 双键/三键按复制原子处理：A=B 视为 A 连两个 B（一个真实一个复制），A≡B 视为三个 B；
 * ④ 环状配体按分叉链展开（带路径剪枝与深度上限，覆盖本科教学常见环配体）。
 *
 * 几何约定（与 SVG 绘制一致）：画布 x 向右、y 向下；计算时把 y 翻转成数学坐标（向上为 +y），
 * 楔键宽端 z=+1（朝向观察者），虚楔宽端 z=-1（远离）。
 * 经标准校准：以最低优先基团远离观察者、1→2→3 顺时针为 R，对应
 * D = det(v1-v4, v2-v4, v3-v4) &lt; 0 为 R，&gt; 0 为 S。
 */
public final class Cip {
    private Cip() {}

    public static final class Ligand {
        public final int atomId;   // 配体首原子 id；-1 表示隐式 H
        public final int z;
        public final boolean implicitH;
        public final List<int[]> signature;

        Ligand(int atomId, int z, boolean implicitH, List<int[]> signature) {
            this.atomId = atomId; this.z = z; this.implicitH = implicitH; this.signature = signature;
        }
    }

    public static final class EzResult {
        public boolean stereogenic;
        public String descriptor; // "E" / "Z" / null
        public int bondId;
        public int u, v;
        public int highAtU, highAtV; // 高优先配体首原子 id（可能为 -1? 不会，高优先不会是 H 当另一配体为原子）
        public String reason;
    }

    public static final class RsResult {
        public String descriptor; // "R" / "S" / null（未指定）
        public double determinant;
        public List<Ligand> ranked; // 优先级 1..4
        public String reason;
    }

    // ---------------- 配体比较 ----------------

    /**
     * 比较两个配体根。返回负数表示 A 优先（CIP 次序更靠前），正数表示 B 优先，0 表示无法区分（相同配体）。
     * blockedA/blockedB 为配体与立体源相连的原子（探索时不回走）。
     */
    public static int compareRoots(Molecule m, int rootA, int blockedA, int rootB, int blockedB) {
        return compareSignatures(sphereSignature(m, rootA, blockedA), sphereSignature(m, rootB, blockedB));
    }

    /** 跨分子比较两个配体（测试/独立片段用）。 */
    public static int compareRoots(Molecule mA, int rootA, int blockedA,
                                   Molecule mB, int rootB, int blockedB) {
        return compareSignatures(sphereSignature(mA, rootA, blockedA), sphereSignature(mB, rootB, blockedB));
    }

    static int compareSignatures(List<int[]> sa, List<int[]> sb) {
        int layers = Math.min(sa.size(), sb.size());
        for (int i = 0; i < layers; i++) {
            int c = compareDesc(sa.get(i), sb.get(i));
            if (c != 0) return c;
        }
        if (sa.size() != sb.size()) return sa.size() > sb.size() ? -1 : 1;
        return 0;
    }

    /** 两个配体是否 CIP 等价（用于判断手性/双键立体源是否成立）。 */
    public static boolean sameLigand(Molecule m, int rootA, int blockedA, int rootB, int blockedB) {
        return compareRoots(m, rootA, blockedA, rootB, blockedB) == 0;
    }

    private static int compareDesc(int[] a, int[] b) {
        int n = Math.min(a.length, b.length);
        for (int i = 0; i < n; i++) {
            if (a[i] != b[i]) return Integer.compare(b[i], a[i]); // A 位值大 => A 优先 => 返回负
        }
        return Integer.compare(b.length, a.length); // 同前缀：层条目多者优先 => A 长返回负
    }

    private static final class Entry {
        final int realId; // 真实原子 id；phantom 为 -1
        final int z;
        final boolean phantom;
        final Set<Integer> path;
        Entry(int realId, int z, Set<Integer> path) { this(realId, z, path, false); }
        Entry(int realId, int z, Set<Integer> path, boolean phantom) {
            this.realId = realId; this.z = z; this.path = path; this.phantom = phantom;
        }
        static Entry phantom(int z) { return new Entry(-1, z, Set.of(), true); }
    }

    /** 球层签名：每层为该球层所有原子（含复制原子）原子序数降序数组。 */
    public static List<int[]> sphereSignature(Molecule m, int root, int blocked) {
        List<int[]> layers = new ArrayList<>();
        Atom r = m.atom(root);
        if (r == null) return layers;
        List<Entry> cur = new ArrayList<>();
        cur.add(new Entry(root, r.z(), new HashSet<>(Set.of(root))));
        layers.add(sortedZ(cur));
        int totalEntries = 1;
        for (int depth = 1; depth <= 10; depth++) {
            List<Entry> next = new ArrayList<>();
            for (Entry e : cur) {
                if (e.phantom) continue;
                for (int[] nb : m.neighbors(e.realId)) {
                    int v = nb[0], bid = nb[1];
                    if (v == blocked || e.path.contains(v)) continue;
                    Bond b = m.bonds.get(bid);
                    Atom va = m.atom(v);
                    Set<Integer> np = new HashSet<>(e.path);
                    np.add(v);
                    next.add(new Entry(v, va.z(), np));
                    for (int q = 1; q < b.order; q++) next.add(Entry.phantom(va.z()));
                    totalEntries += b.order;
                    if (totalEntries > 30000) return layers; // 保护
                }
            }
            if (next.isEmpty()) break;
            layers.add(sortedZ(next));
            cur = next;
        }
        return layers;
    }

    private static int[] sortedZ(List<Entry> entries) {
        int[] z = new int[entries.size()];
        for (int i = 0; i < z.length; i++) z[i] = entries.get(i).z;
        Arrays.sort(z);
        // 降序
        for (int i = 0, j = z.length - 1; i < j; i++, j--) { int t = z[i]; z[i] = z[j]; z[j] = t; }
        return z;
    }

    // ---------------- 立体源配体收集 ----------------

    /** 收集某原子上的全部配体（显式邻居 + 隐式 H，每个 H 一个配体）。 */
    public static List<Ligand> ligandsAt(Molecule m, int centerId, int excludeBondPartner) {
        List<Ligand> ls = new ArrayList<>();
        for (int[] nb : m.neighbors(centerId)) {
            int nid = nb[0];
            Bond b = m.bonds.get(nb[1]);
            if (excludeBondPartner >= 0 && ((b.a == centerId && b.b == excludeBondPartner)
                    || (b.b == centerId && b.a == excludeBondPartner))) continue;
            Atom na = m.atom(nid);
            ls.add(new Ligand(nid, na.z(), false, sphereSignature(m, nid, centerId)));
        }
        int h = m.implicitH(centerId);
        for (int i = 0; i < h; i++) {
            ls.add(new Ligand(-1, 1, true, List.of(new int[]{1})));
        }
        return ls;
    }

    /** 针对立体中心排序（正确传入 blocked=centerId）。 */
    public static List<Ligand> rankAtCenter(Molecule m, int centerId, int excludePartner) {
        List<Ligand> ls = ligandsAt(m, centerId, excludePartner);
        ls.sort((x, y) -> {
            if (x.implicitH && y.implicitH) return 0;
            if (x.implicitH) return 1;
            if (y.implicitH) return -1;
            return compareRoots(m, x.atomId, centerId, y.atomId, centerId);
        });
        return ls;
    }

    /** 四个配体是否两两可区分（手性碳成立条件）。 */
    public static boolean allDistinct(Molecule m, List<Ligand> ranked, int centerId) {
        for (int i = 0; i < ranked.size(); i++)
            for (int j = i + 1; j < ranked.size(); j++) {
                Ligand a = ranked.get(i), b = ranked.get(j);
                if (a.implicitH || b.implicitH) {
                    if (a.implicitH && b.implicitH) return false;
                    continue;
                }
                if (compareRoots(m, a.atomId, centerId, b.atomId, centerId) == 0) return false;
            }
        return true;
    }

    // ---------------- E/Z ----------------

    /** 判定双键立体化学。坐标缺失或共线时 descriptor=null。 */
    public static EzResult evaluateDoubleBond(Molecule m, Bond b) {
        EzResult r = new EzResult();
        r.bondId = b.id; r.u = b.a; r.v = b.b;
        Atom u = m.atom(b.a), v = m.atom(b.b);
        if (u == null || v == null || b.order != 2) { r.stereogenic = false; return r; }

        List<Ligand> lu = rankAtCenter(m, b.a, b.b);
        List<Ligand> lv = rankAtCenter(m, b.b, b.a);
        // 每个双键碳应有 2 个配体位置（含 H）；若同端两个配体等价则无 E/Z
        if (lu.size() < 2 || lv.size() < 2) { r.stereogenic = false; r.reason = "双键碳配体数不足"; return r; }
        if (!allDistinct(m, lu.subList(0, 2), b.a) || !allDistinct(m, lv.subList(0, 2), b.b)) {
            r.stereogenic = false;
            r.reason = "双键一端连有相同基团，不能区分 E/Z";
            return r;
        }
        Ligand hu = lu.get(0), hv = lv.get(0); // 已按优先度降序
        r.highAtU = hu.atomId; r.highAtV = hv.atomId;
        r.stereogenic = true;

        if (hu.implicitH || hv.implicitH) {
            r.descriptor = null;
            r.reason = "高优先配体为隐式氢，缺少坐标，无法按绘制方向判定";
            return r;
        }
        Atom pu = m.atom(hu.atomId), pv = m.atom(hv.atomId);
        double dx = v.x - u.x, dy = v.y - u.y;
        double su = Math.signum(cross(dx, dy, pu.x - u.x, pu.y - u.y));
        double sv = Math.signum(cross(dx, dy, pv.x - v.x, pv.y - v.y));
        if (su == 0 || sv == 0) {
            r.descriptor = null;
            r.reason = "双键与取代键近乎共线，无法判定顺反";
            return r;
        }
        r.descriptor = (su == sv) ? "Z" : "E";
        r.reason = "按 CIP 比较两端高优先基团：" + (su == sv
                ? "位于双键同侧 → Z（zusammen）" : "位于双键异侧 → E（entgegen）");
        return r;
    }

    private static double cross(double ax, double ay, double bx, double by) {
        return ax * by - ay * bx;
    }

    // ---------------- R/S ----------------

    /**
     * 判定手性中心构型。没有任何楔/虚键信息时返回 descriptor=null（构型未指定）。
     */
    public static RsResult evaluateRs(Molecule m, int centerId) {
        RsResult res = new RsResult();
        List<Ligand> ranked = rankAtCenter(m, centerId, -1);
        res.ranked = ranked;
        Atom c = m.atom(centerId);
        if (c == null || !c.carbon()) { res.descriptor = null; res.reason = "非碳原子"; return res; }
        if (ranked.size() != 4 || !allDistinct(m, ranked, centerId)) {
            res.descriptor = null;
            res.reason = "该碳连有相同基团或配体数不为 4，不是手性碳";
            return res;
        }
        boolean hasStereoBond = false;
        double zSumExplicit = 0;
        double[][] vec = new double[4][3]; // 按 CIP 名次 0..3
        int rankIdx = 0;
        for (Ligand l : ranked) {
            if (l.implicitH) {
                // 隐式 H：xy 取 0，z 由立体键镜像约定给出（见下）
                vec[rankIdx][0] = 0; vec[rankIdx][1] = 0;
                vec[rankIdx][2] = -zSumExplicit;
            } else {
                Atom n = m.atom(l.atomId);
                Bond cb = m.bondBetween(centerId, l.atomId);
                double z = stereoZ(cb, centerId, l.atomId);
                if (cb != null && !Bond.NONE.equals(cb.stereo)) hasStereoBond = true;
                zSumExplicit += z;
                vec[rankIdx][0] = n.x - c.x;
                vec[rankIdx][1] = -(n.y - c.y); // 画布 y 向下 → 数学 y 向上
                vec[rankIdx][2] = z;
            }
            rankIdx++;
        }
        if (!hasStereoBond) {
            res.descriptor = null;
            res.reason = "未绘制楔键/虚键，立体构型未指定（无法判定 R/S）";
            return res;
        }
        double[] u1 = sub(vec[0], vec[3]), u2 = sub(vec[1], vec[3]), u3 = sub(vec[2], vec[3]);
        double D = dot(u1, cross3(u2, u3));
        res.determinant = D;
        if (Math.abs(D) < 1e-6) {
            res.descriptor = null;
            res.reason = "几何退化（行列式≈0），无法判定 R/S";
            return res;
        }
        res.descriptor = D < 0 ? "R" : "S";
        res.reason = "CIP 优先级 1>2>3>4；最低基团朝向后方时 1→2→3 "
                + (D < 0 ? "顺时针 → R（rectus）" : "逆时针 → S（sinister）");
        return res;
    }

    /** 键 cb 中邻居 nid 相对于中心 centerId 的 z 方向（楔宽端朝向 +z）。 */
    public static double stereoZ(Bond cb, int centerId, int nid) {
        if (cb == null || Bond.NONE.equals(cb.stereo)) return 0;
        double s = Bond.WEDGE.equals(cb.stereo) ? 1.0 : -1.0;
        if (cb.wideEnd == nid) return s;
        if (cb.wideEnd == centerId) return -s;
        return s; // 未记录宽端时默认宽端在邻居一侧
    }

    private static double[] sub(double[] a, double[] b) {
        return new double[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]};
    }

    private static double dot(double[] a, double[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static double[] cross3(double[] a, double[] b) {
        return new double[]{
                a[1] * b[2] - a[2] * b[1],
                a[2] * b[0] - a[0] * b[2],
                a[0] * b[1] - a[1] * b[0]};
    }

    /** 供 UI/测试使用：把配体优先级列表格式化为原子序序列。 */
    public static String rankTrace(List<Ligand> ranked) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ranked.size(); i++) {
            Ligand l = ranked.get(i);
            if (i > 0) sb.append(" > ");
            sb.append(l.implicitH ? "H" : (l.z + "#" + l.atomId));
        }
        return sb.toString();
    }
}
