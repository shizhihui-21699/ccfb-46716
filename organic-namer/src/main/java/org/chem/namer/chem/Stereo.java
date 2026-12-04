package org.chem.namer.chem;

import org.chem.namer.model.Bond;
import org.chem.namer.model.Molecule;

import java.util.ArrayList;
import java.util.List;

/**
 * 立体化学判定：
 * 双键几何（E/Z）由画布 2D 坐标按 CIP 高优先基团的相对侧判定；
 * 手性中心（R/S）由楔形/虚线键给出的三维信息与 CIP 次序判定。
 */
public final class Stereo {

    public static final class ChiralCenter {
        public final int atom;
        public final String descriptor; // R / S
        ChiralCenter(int atom, String descriptor) {
            this.atom = atom;
            this.descriptor = descriptor;
        }
    }

    public static final class DoubleBondGeo {
        public final int bondId;
        public final String descriptor; // E / Z
        DoubleBondGeo(int bondId, String descriptor) {
            this.bondId = bondId;
            this.descriptor = descriptor;
        }
    }

    private final Molecule mol;
    private final CIP cip;

    private Stereo(Molecule mol) {
        this.mol = mol;
        this.cip = CIP.of(mol);
    }

    public static List<ChiralCenter> findChiralCenters(Molecule mol) {
        return new Stereo(mol).chiralCenters();
    }

    public static List<DoubleBondGeo> findDoubleBondGeometries(Molecule mol) {
        return new Stereo(mol).doubleBondGeometries();
    }

    // ---------------- E / Z ----------------

    private List<DoubleBondGeo> doubleBondGeometries() {
        List<DoubleBondGeo> out = new ArrayList<>();
        for (Bond bd : mol.bonds) {
            if (bd.order != Bond.DOUBLE) continue;
            if (Aromaticity.isAromaticBond(mol, bd)) continue;
            if (!mol.atoms.get(bd.a).isCarbon() || !mol.atoms.get(bd.b).isCarbon()) continue;
            Integer hiA = highestSideGroup(bd.a, bd.b);
            Integer hiB = highestSideGroup(bd.b, bd.a);
            if (hiA == null || hiB == null) continue;
            // 任一端两个基团相同（如两个 H）则无 E/Z
            if (!stereogenic(bd.a, bd.b) || !stereogenic(bd.b, bd.a)) continue;
            // 以双键轴为参考，两侧高优先基团位于轴的同一边 => Z，两边 => E
            double cross = crossSide(bd.a, bd.b, hiA) * crossSide(bd.a, bd.b, hiB);
            out.add(new DoubleBondGeo(mol.bonds.indexOf(bd), cross > 0 ? "Z" : "E"));
        }
        return out;
    }

    /** 双键一端是否具有两个可区分的配体（否则该双键无 E/Z）。 */
    private boolean stereogenic(int atom, int other) {
        List<Integer> ligands = new ArrayList<>();
        for (int[] e : mol.adj(atom)) {
            if (e[0] == other) continue;
            ligands.add(e[0]);
        }
        if (mol.hydrogenCount(atom) > 0) ligands.add(-1);
        if (ligands.size() < 2) return false;
        return cip.compareLigands(atom, ligands.get(0), ligands.get(1)) != 0;
    }

    /** 双键碳 atom（双键对端为 other）上，除去双键对端后 CIP 优先的邻居；隐氢参与时返回 -1。 */
    private Integer highestSideGroup(int atom, int other) {
        List<Integer> ligands = new ArrayList<>();
        for (int[] e : mol.adj(atom)) {
            if (e[0] == other) continue;
            ligands.add(e[0]);
        }
        if (mol.hydrogenCount(atom) > 0 && ligands.isEmpty()) return -1;
        if (mol.hydrogenCount(atom) > 0) ligands.add(-1);
        if (ligands.isEmpty()) return null;
        return cip.rankLigands(atom, ligands).get(0);
    }

    /** 点 p 相对有向直线 a->b 的侧别（叉积符号）。p=-1 表示隐氢，按 a 处几何补位。 */
    private double crossSide(int a, int b, int p) {
        double ax = mol.atoms.get(a).x, ay = mol.atoms.get(a).y;
        double bx = mol.atoms.get(b).x, by = mol.atoms.get(b).y;
        double px, py;
        if (p < 0) {
            // 隐氢：取 a 处另一显式邻居的反方向近似
            double sx = 0, sy = 0;
            for (int[] e : mol.adj(a)) {
                if (e[0] == b) continue;
                sx += mol.atoms.get(e[0]).x - ax;
                sy += mol.atoms.get(e[0]).y - ay;
            }
            px = ax - sx;
            py = ay - sy;
        } else {
            px = mol.atoms.get(p).x;
            py = mol.atoms.get(p).y;
        }
        return (bx - ax) * (py - ay) - (by - ay) * (px - ax);
    }

    // ---------------- R / S ----------------

    private List<ChiralCenter> chiralCenters() {
        List<ChiralCenter> out = new ArrayList<>();
        for (int c = 0; c < mol.atoms.size(); c++) {
            if (!mol.atoms.get(c).isCarbon()) continue;
            List<Integer> ligands = new ArrayList<>();
            int wedgeCount = 0;
            for (int[] e : mol.adj(c)) {
                ligands.add(e[0]);
                Bond bd = mol.bonds.get(e[1]);
                if (bd.stereo == Bond.Stereo.WEDGE || bd.stereo == Bond.Stereo.DASH) wedgeCount++;
            }
            int hyd = mol.hydrogenCount(c);
            for (int i = 0; i < hyd; i++) ligands.add(-1);
            if (ligands.size() != 4) continue;
            // 四个配体必须互不相同（CIP 可区分），否则非手性
            if (!allLigandsDistinct(c, ligands)) continue;
            if (wedgeCount == 0) continue; // 平面画法未给立体信息，不指定构型
            String desc = assignRS(c, ligands);
            if (desc != null) out.add(new ChiralCenter(c, desc));
        }
        return out;
    }

    private boolean allLigandsDistinct(int center, List<Integer> ligands) {
        for (int i = 0; i < ligands.size(); i++) {
            for (int j = i + 1; j < ligands.size(); j++) {
                int a = ligands.get(i), b = ligands.get(j);
                if (a < 0 || b < 0) {
                    if (a == b) return false;
                    continue;
                }
                if (cip.compareLigands(center, a, b) == 0) return false;
            }
        }
        return true;
    }

    /**
     * R/S 判定。
     * 楔形键（WEDGE）表示配体朝向观察者（z=+1），虚线键（DASH）表示远离（z=-1）；
     * 隐氢在唯一楔形键情况下置于相反方向。
     * 取 CIP 次序 1->2->3，从最低优先（4）的对面观察：顺时针 R，逆时针 S。
     */
    private String assignRS(int center, List<Integer> ligands) {
        List<Integer> ranked = cip.rankLigands(center, ligands); // 高优先在前，末位为最低优先
        double[][] pos = new double[4][3];
        for (int i = 0; i < 4; i++) {
            int lig = ranked.get(i);
            pos[i] = ligandPosition(center, lig);
        }
        // 把最低优先配体放到 -z 方向（远离观察者），再看 1->2->3 的转向
        double[] v4 = pos[3];
        double[][] basis = viewingBasis(v4);
        double[] p1 = project(pos[0], basis);
        double[] p2 = project(pos[1], basis);
        double[] p3 = project(pos[2], basis);
        double cross = (p2[0] - p1[0]) * (p3[1] - p1[1]) - (p2[1] - p1[1]) * (p3[0] - p1[0]);
        return cross > 0 ? "R" : "S";
    }

    /** 配体的三维坐标：显式原子按画布 xy + 楔形 z；隐氢按相反方向补位。 */
    private double[] ligandPosition(int center, int lig) {
        double cx = mol.atoms.get(center).x;
        double cy = mol.atoms.get(center).y;
        if (lig < 0) {
            double z = 0, sx = 0, sy = 0;
            int n = 0;
            for (int[] e : mol.adj(center)) {
                Bond bd = mol.bonds.get(e[1]);
                if (bd.stereo == Bond.Stereo.WEDGE) z = -1;
                if (bd.stereo == Bond.Stereo.DASH) z = 1;
                sx += mol.atoms.get(e[0]).x - cx;
                sy += mol.atoms.get(e[0]).y - cy;
                n++;
            }
            return new double[]{cx - sx / Math.max(n, 1), cy - sy / Math.max(n, 1), z};
        }
        Bond bd = mol.bondBetween(center, lig);
        double z = 0;
        if (bd != null) {
            z = switch (bd.stereo) {
                case WEDGE -> 1;
                case DASH -> -1;
                default -> 0;
            };
        }
        return new double[]{mol.atoms.get(lig).x, mol.atoms.get(lig).y, z};
    }

    /** 构造以 -v4 为观察方向（视线看向中心，最低优先在远端）的屏幕基。 */
    private double[][] viewingBasis(double[] v4) {
        double len = Math.sqrt(v4[0] * v4[0] + v4[1] * v4[1] + v4[2] * v4[2]);
        double[] away = {v4[0] / len, v4[1] / len, v4[2] / len}; // 最低优先方向
        double[] view = {-away[0], -away[1], -away[2]};          // 观察方向
        double[] ref = Math.abs(view[2]) > 0.9 ? new double[]{1, 0, 0} : new double[]{0, 0, 1};
        double[] right = normalize(cross(view, ref));
        double[] up = cross(right, view);
        return new double[][]{right, up, view};
    }

    private double[] project(double[] p, double[][] basis) {
        return new double[]{dot(p, basis[0]), dot(p, basis[1])};
    }

    private static double[] cross(double[] a, double[] b) {
        return new double[]{
                a[1] * b[2] - a[2] * b[1],
                a[2] * b[0] - a[0] * b[2],
                a[0] * b[1] - a[1] * b[0]};
    }

    private static double dot(double[] a, double[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static double[] normalize(double[] v) {
        double l = Math.sqrt(dot(v, v));
        return new double[]{v[0] / l, v[1] / l, v[2] / l};
    }
}
