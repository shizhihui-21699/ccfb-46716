package org.ccfb.naming.naming;

import org.ccfb.naming.cip.Cip;
import org.ccfb.naming.model.Atom;
import org.ccfb.naming.model.Bond;
import org.ccfb.naming.model.Molecule;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * 二维布局：
 *  - {@link #forceLayout}：通用 Fruchterman–Reingold 力导向（固定种子，结果确定），供编辑器“自动布局”；
 *  - {@link #layoutFromName}：名称反查专用——先对母体骨架做立体感知的示意布局
 *    （链上 E/Z 约束通过走链角度满足；环用正多边形），再让支链在骨架固定下做力导向松弛，
 *    最后对残余不符的 E/Z 做槽位校正、对 R/S 用楔/虚键编码并回算验证。
 */
public final class Layout {
    private Layout() {}

    public static final class EzHint {
        public final int bondId;
        public final String descriptor; // E / Z
        public EzHint(int bondId, String descriptor) { this.bondId = bondId; this.descriptor = descriptor; }
    }

    // ---------------- 通用力导向 ----------------

    public static void forceLayout(Molecule m) {
        int n = m.atoms.size();
        if (n == 0) return;
        boolean allZero = true;
        for (Atom a : m.atoms) if (Math.abs(a.x) > 1e-6 || Math.abs(a.y) > 1e-6) { allZero = false; break; }
        Random rnd = new Random(20240517L);
        if (allZero) seedCircle(m, rnd, 500, 380, 150);
        frIterate(m, null, rnd, 320);
    }

    private static void seedCircle(Molecule m, Random rnd, double cx, double cy, double r) {
        for (Atom a : m.atoms) {
            double ang = rnd.nextDouble() * Math.PI * 2;
            double rr = r * (0.6 + rnd.nextDouble() * 0.6);
            a.x = cx + rr * Math.cos(ang);
            a.y = cy + rr * Math.sin(ang);
        }
    }

    /** FR 迭代；fixed 集合中的原子只作锚点不移动。 */
    private static void frIterate(Molecule m, Set<Integer> fixed, Random rnd, int iterations) {
        int n = m.atoms.size();
        double W = 1000, H = 760;
        double k = Math.sqrt((W * H) / Math.max(1, n)) * 0.9;
        double temp = 120;
        double cooling = 0.965;
        Map<Integer, double[]> disp = new HashMap<>();
        for (int iter = 0; iter < iterations; iter++) {
            for (Atom a : m.atoms) disp.put(a.id, new double[]{0, 0});
            for (int i = 0; i < n; i++) {
                Atom a = m.atoms.get(i);
                for (int j = i + 1; j < n; j++) {
                    Atom b = m.atoms.get(j);
                    double dx = a.x - b.x, dy = a.y - b.y;
                    double d = Math.hypot(dx, dy);
                    if (d < 0.01) { dx = rnd.nextDouble() - 0.5; dy = rnd.nextDouble() - 0.5; d = Math.hypot(dx, dy) + 0.01; }
                    double f = k * k / d;
                    double ux = dx / d, uy = dy / d;
                    disp.get(a.id)[0] += ux * f; disp.get(a.id)[1] += uy * f;
                    disp.get(b.id)[0] -= ux * f; disp.get(b.id)[1] -= uy * f;
                }
            }
            for (Bond bd : m.bonds) {
                Atom a = m.atom(bd.a), b = m.atom(bd.b);
                if (a == null || b == null) continue;
                double dx = a.x - b.x, dy = a.y - b.y;
                double d = Math.hypot(dx, dy);
                if (d < 0.01) d = 0.01;
                double f = d * d / k;
                double ux = dx / d, uy = dy / d;
                disp.get(a.id)[0] -= ux * f; disp.get(a.id)[1] -= uy * f;
                disp.get(b.id)[0] += ux * f; disp.get(b.id)[1] += uy * f;
            }
            for (Atom a : m.atoms) {
                disp.get(a.id)[0] += (500 - a.x) * 0.015;
                disp.get(a.id)[1] += (380 - a.y) * 0.015;
            }
            for (Atom a : m.atoms) {
                if (fixed != null && fixed.contains(a.id)) continue;
                double[] d = disp.get(a.id);
                double len = Math.hypot(d[0], d[1]);
                if (len > 0.01) {
                    double step = Math.min(len, temp);
                    a.x += d[0] / len * step;
                    a.y += d[1] / len * step;
                }
                a.x = clamp(a.x, 30, W - 30);
                a.y = clamp(a.y, 30, H - 30);
            }
            temp *= cooling;
        }
    }

    private static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }
    private static double rad(double deg) { return Math.toRadians(deg); }

    // ---------------- 名称反查布局 ----------------

    /** 兼容旧调用：无骨架顺序时走力导向 + 槽位校正。 */
    public static void layoutFromName(Molecule m, List<EzHint> ezHints, Map<Integer, String> rsHints) {
        layoutFromName(m, ezHints, rsHints, null, false);
    }

    /**
     * @param skeletonOrder 解析器给出的母体骨架原子顺序（链为位次 1..n，环为环序）；null 时退化为通用布局
     * @param skeletonRing  骨架是否为环
     */
    public static void layoutFromName(Molecule m, List<EzHint> ezHints, Map<Integer, String> rsHints,
                                      List<Integer> skeletonOrder, boolean skeletonRing) {
        Set<Integer> fixed = new HashSet<>();
        boolean schematic = skeletonOrder != null && skeletonOrder.size() >= 2;
        if (schematic) {
            if (skeletonRing) placeRingSchematic(m, skeletonOrder);
            else placeChainSchematic(m, skeletonOrder, ezHints);
            for (int id : skeletonOrder) fixed.add(id);
            // 非骨架原子（支链/官能团，解析时坐标为 0）在中心附近随机初始化，再由锚定松弛排布
            Random rnd = new Random(777L);
            for (Atom a : m.atoms) {
                if (fixed.contains(a.id)) continue;
                double ang = rnd.nextDouble() * Math.PI * 2;
                double rr = 120 + rnd.nextDouble() * 120;
                a.x = 500 + rr * Math.cos(ang);
                a.y = 380 + rr * Math.sin(ang);
            }
            frIterate(m, fixed, rnd, 220);
        } else {
            forceLayout(m);
        }
        // E/Z 兜底校正（示意图已满足链上高优先配体的常见情形；此处处理分支高优先等残余）
        if (ezHints != null) for (EzHint h : ezHints) {
            Bond b = bondById(m, h.bondId);
            if (b == null) continue;
            Cip.EzResult cur = Cip.evaluateDoubleBond(m, b);
            if (!h.descriptor.equals(cur.descriptor)) applyEzSlot(m, h);
        }
        // R/S 楔键编码
        if (rsHints != null) for (Map.Entry<Integer, String> e : rsHints.entrySet()) applyRs(m, e.getKey(), e.getValue());
    }

    private static Bond bondById(Molecule m, int id) {
        for (Bond b : m.bonds) if (b.id == id) return b;
        return null;
    }

    /** 链骨架立体感知走链：按 E/Z 指令安排每个 stereo 双键两侧链键的角度。 */
    private static void placeChainSchematic(Molecule m, List<Integer> order, List<EzHint> ezHints) {
        int n = order.size();
        Map<Integer, String> want = new HashMap<>();
        if (ezHints != null) for (EzHint h : ezHints) want.put(h.bondId, h.descriptor);
        double L = 58;
        double[] px = new double[n], py = new double[n];
        px[0] = 0; py[0] = 0;
        Double forcedAngle = null;
        double prevAlpha = -28;
        int turn = 1;
        for (int i = 0; i < n - 1; i++) {
            int a = order.get(i), b = order.get(i + 1);
            Bond bd = m.bondBetween(a, b);
            String desc = bd == null ? null : want.get(bd.id);
            Cip.EzResult ez = (desc != null && bd != null && bd.order == 2) ? Cip.evaluateDoubleBond(m, bd) : null;
            boolean stereo = ez != null && ez.stereogenic && desc != null;

            double alpha;
            if (forcedAngle != null) {
                alpha = forcedAngle;
                forcedAngle = null;
            } else if (stereo && i > 0 && isHighLigand(m, a, b, order.get(i - 1))) {
                double betaL = prevAlpha + 180;                 // 左配体（回前一原子）方向
                alpha = betaL - 120;                            // 取使左侧为 + 侧的槽位
            } else if (i == 0) {
                alpha = -28;
            } else {
                alpha = prevAlpha + turn * 58;                // 普通锯齿
                turn = -turn;
            }
            px[i + 1] = px[i] + L * Math.cos(rad(alpha));
            py[i + 1] = py[i] + L * Math.sin(rad(alpha));

            if (stereo) {
                double betaL = i > 0 ? prevAlpha + 180 : alpha + 120;
                double sL = Math.signum(Math.sin(rad(betaL - alpha)));
                boolean rightChainHigh = i + 2 < n && ez.highAtV == order.get(i + 2);
                if (rightChainHigh) {
                    double needSR = "Z".equals(desc) ? sL : -sL;
                    forcedAngle = needSR > 0 ? alpha + 120 : alpha - 120;
                } else {
                    forcedAngle = alpha + 120;                 // 右高优先在支链，交给兜底校正
                }
            }
            prevAlpha = alpha;
        }
        centerAndAssign(m, order, px, py, 500, 380);
    }

    private static boolean isHighLigand(Molecule m, int center, int partner, int candidate) {
        List<Cip.Ligand> ranked = Cip.rankAtCenter(m, center, partner);
        return !ranked.isEmpty() && !ranked.get(0).implicitH && ranked.get(0).atomId == candidate;
    }

    /** 环骨架正多边形布局（起点在顶部，顺时针）。 */
    private static void placeRingSchematic(Molecule m, List<Integer> order) {
        int n = order.size();
        double L = 56;
        double R = L / (2 * Math.sin(Math.PI / n));
        double[] px = new double[n], py = new double[n];
        for (int i = 0; i < n; i++) {
            double ang = rad(-90 + 360.0 * i / n);
            px[i] = R * Math.cos(ang);
            py[i] = R * Math.sin(ang);
        }
        centerAndAssign(m, order, px, py, 500, 380);
    }

    private static void centerAndAssign(Molecule m, List<Integer> order, double[] px, double[] py,
                                        double cx, double cy) {
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (double v : px) { minX = Math.min(minX, v); maxX = Math.max(maxX, v); }
        for (double v : py) { minY = Math.min(minY, v); maxY = Math.max(maxY, v); }
        double ox = cx - (minX + maxX) / 2, oy = cy - (minY + maxY) / 2;
        for (int i = 0; i < order.size(); i++) {
            Atom a = m.atom(order.get(i));
            a.x = px[i] + ox;
            a.y = py[i] + oy;
        }
    }

    // ---------------- E/Z 槽位校正（兜底） ----------------

    private static void applyEzSlot(Molecule m, EzHint hint) {
        Bond b = bondById(m, hint.bondId);
        if (b == null || b.order != 2) return;
        Cip.EzResult ez = Cip.evaluateDoubleBond(m, b);
        if (!ez.stereogenic || ez.highAtU < 0 || ez.highAtV < 0) return;
        Atom u = m.atom(b.a), v = m.atom(b.b);
        Atom hu = m.atom(ez.highAtU), hv = m.atom(ez.highAtV);
        if (hu == null || hv == null) return;
        double theta = Math.atan2(v.y - u.y, v.x - u.x);
        double su = 1, sv = "Z".equals(hint.descriptor) ? 1 : -1;
        moveLigandSlot(m, b.a, ez.highAtU, theta, su);
        moveLigandSlot(m, b.b, ez.highAtV, theta, sv);
    }

    /** 把端点 end 上的配体 lig（及其外侧片段）移动到相对双键轴 theta 的指定侧槽位。 */
    private static void moveLigandSlot(Molecule m, int end, int lig, double axisTheta, double side) {
        Atom e = m.atom(end), l = m.atom(lig);
        Bond lb = m.bondBetween(end, lig);
        double L = lb == null ? 48 : Math.max(34, Math.hypot(l.x - e.x, l.y - e.y));
        double phi = axisTheta + (side > 0 ? rad(120) : rad(-120));
        double tx = e.x + L * Math.cos(phi);
        double ty = e.y + L * Math.sin(phi);
        double dx = tx - l.x, dy = ty - l.y;
        for (int id : componentBeyond(m, lig, end)) {
            Atom a = m.atom(id);
            a.x += dx; a.y += dy;
        }
    }

    private static Set<Integer> componentBeyond(Molecule m, int root, int blocked) {
        Set<Integer> seen = new HashSet<>();
        List<Integer> stack = new ArrayList<>();
        seen.add(root); stack.add(root);
        while (!stack.isEmpty()) {
            int u = stack.remove(stack.size() - 1);
            for (int[] nb : m.neighbors(u)) {
                int v = nb[0];
                if (v == blocked || seen.contains(v)) continue;
                seen.add(v); stack.add(v);
            }
        }
        return seen;
    }

    // ---------------- R/S 楔键编码 ----------------

    /** 按 R/S 指令为手性碳选择楔/虚键，并用 CIP 回算验证。 */
    private static void applyRs(Molecule m, int centerId, String target) {
        Atom c = m.atom(centerId);
        if (c == null) return;
        List<int[]> nbs = new ArrayList<>(m.neighbors(centerId));
        nbs.sort((x, y) -> {
            Atom ax = m.atom(x[0]), ay = m.atom(y[0]);
            int sx = ("C".equals(ax.el) || "H".equals(ax.el)) ? 1 : 0;
            int sy = ("C".equals(ay.el) || "H".equals(ay.el)) ? 1 : 0;
            return Integer.compare(sx, sy);
        });
        for (int[] nb : nbs) {
            int nid = nb[0], bid = nb[1];
            Bond bd = m.bonds.get(bid);
            if (bd.order != 1) continue;
            bd.stereo = Bond.WEDGE; bd.wideEnd = nid;
            Cip.RsResult r1 = Cip.evaluateRs(m, centerId);
            if (target.equals(r1.descriptor)) return;
            bd.stereo = Bond.HASH; bd.wideEnd = nid;
            Cip.RsResult r2 = Cip.evaluateRs(m, centerId);
            if (target.equals(r2.descriptor)) return;
            bd.stereo = Bond.NONE; bd.wideEnd = -1;
        }
    }
}
