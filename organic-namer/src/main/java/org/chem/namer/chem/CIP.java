package org.chem.namer.chem;

import org.chem.namer.model.Bond;
import org.chem.namer.model.Molecule;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * CIP 序列规则（中国化学会 2017 规则采用的优先次序法）。
 * 实现规则 1a（原子序数）与逐层原子序列比较，含多重键的重复原子展开、环闭合幻影终止。
 * 同位素规则 1b、规则 2/4/5（轴手性、假手性等）不在本教学工具范围内。
 */
public final class CIP {

    private final Molecule mol;

    private CIP(Molecule mol) {
        this.mol = mol;
    }

    public static CIP of(Molecule mol) {
        return new CIP(mol);
    }

    /** 比较从同一中心出发的两个直接配体。返回正数表示 a 优先于 b。-1 表示隐氢。 */
    public int compareLigands(int center, int a, int b) {
        if (a < 0 && b < 0) return 0;
        if (a < 0) return -1; // 氢原子序数最小，永远居后
        if (b < 0) return 1;
        Set<Long> guard = new HashSet<>();
        return compareNodes(center, a, Set.of(center), center, b, Set.of(center), guard, 0);
    }

    /**
     * 两条探索分支 pa->a 与 pb->b 的逐层比较。
     * pathA/pathB 记录各自分支已访问的真实原子，用于环闭合终止。
     */
    private int compareNodes(int pa, int a, Set<Integer> pathA,
                             int pb, int b, Set<Integer> pathB,
                             Set<Long> guard, int depth) {
        int za = atomicNumber(mol.atoms.get(a).element);
        int zb = atomicNumber(mol.atoms.get(b).element);
        if (za != zb) return Integer.compare(za, zb);
        if (depth > 14) return Integer.compare(a, b);

        long key = ((long) pa << 20) ^ ((long) a << 10) ^ pb;
        if (guard.contains(key)) return 0;
        guard.add(key);

        List<int[]> nextA = expand(pa, a, pathA);
        List<int[]> nextB = expand(pb, b, pathB);
        sortSphere(nextA);
        sortSphere(nextB);

        int result = 0;
        int k = Math.max(nextA.size(), nextB.size());
        for (int i = 0; i < k; i++) {
            if (i >= nextA.size()) { result = -1; break; }
            if (i >= nextB.size()) { result = 1; break; }
            int[] ea = nextA.get(i);
            int[] eb = nextB.get(i);
            if (ea[1] != eb[1]) { result = Integer.compare(ea[1], eb[1]); break; }
            if (ea[2] == 0 || eb[2] == 0) {
                // 幻影节点（多重键展开或环闭合）：只比原子序数，序数相同则该层打平
                if (ea[1] == eb[1]) continue;
                result = Integer.compare(ea[1], eb[1]);
                break;
            }
            Set<Integer> na = new HashSet<>(pathA);
            na.add(ea[0]);
            Set<Integer> nb = new HashSet<>(pathB);
            nb.add(eb[0]);
            int sub = compareNodes(a, ea[0], na, b, eb[0], nb, guard, depth + 1);
            if (sub != 0) { result = sub; break; }
        }
        return result;
    }

    /**
     * 展开下一层。每项 {原子id(幻影为-1), 原子序数, 1=真实 0=幻影}。
     * 多重键：真实原子 + (order-1) 个幻影；环闭合：用幻影终止该分支。
     */
    private List<int[]> expand(int prev, int atom, Set<Integer> path) {
        List<int[]> out = new ArrayList<>();
        for (int[] e : mol.adj(atom)) {
            int v = e[0];
            Bond bd = mol.bonds.get(e[1]);
            if (v == prev) continue;
            int z = atomicNumber(mol.atoms.get(v).element);
            boolean ringClosed = path.contains(v);
            if (bd.order == Bond.SINGLE) {
                out.add(ringClosed ? new int[]{-1, z, 0} : new int[]{v, z, 1});
            } else {
                out.add(ringClosed ? new int[]{-1, z, 0} : new int[]{v, z, 1});
                for (int d = 1; d < bd.order; d++) {
                    out.add(new int[]{-1, z, 0});
                }
            }
        }
        return out;
    }

    private void sortSphere(List<int[]> sphere) {
        sphere.sort(Comparator.comparingInt((int[] e) -> e[1]).reversed());
    }

    public static int atomicNumber(String element) {
        return switch (element) {
            case "H" -> 1;
            case "B" -> 5;
            case "C" -> 6;
            case "N" -> 7;
            case "O" -> 8;
            case "F" -> 9;
            case "Si" -> 14;
            case "P" -> 15;
            case "S" -> 16;
            case "Cl" -> 17;
            case "Br" -> 35;
            case "I" -> 53;
            default -> 0;
        };
    }

    /** 配体排序（最高优先在前）。-1 表示隐氢。 */
    public List<Integer> rankLigands(int center, List<Integer> ligands) {
        List<Integer> sorted = new ArrayList<>(ligands);
        sorted.sort((x, y) -> {
            if (x < 0 || y < 0) {
                if (x < 0 && y < 0) return 0;
                return x < 0 ? 1 : -1; // 氢永远最后
            }
            return -compareLigands(center, x, y);
        });
        return sorted;
    }
}
