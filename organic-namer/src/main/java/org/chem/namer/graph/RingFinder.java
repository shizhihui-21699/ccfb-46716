package org.chem.namer.graph;

import org.chem.namer.model.Molecule;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 环结构检测：面向单环（含简单多环）教学分子。 */
public final class RingFinder {

    public static final class Ring {
        public final List<Integer> atoms; // 环上原子 id，按环顺序排列
        public final List<Integer> bonds; // 环上键 id，与 atoms 对齐（bonds[i] 连接 atoms[i] 与 atoms[(i+1)%n]）

        Ring(List<Integer> atoms, List<Integer> bonds) {
            this.atoms = atoms;
            this.bonds = bonds;
        }

        public int size() {
            return atoms.size();
        }
    }

    private final Molecule mol;
    private final List<Ring> rings = new ArrayList<>();

    private RingFinder(Molecule mol) {
        this.mol = mol;
    }

    public static List<Ring> findRings(Molecule mol) {
        RingFinder f = new RingFinder(mol);
        f.search();
        return f.rings;
    }

    /** 分子是否含环。 */
    public static boolean hasRing(Molecule mol) {
        return !findRings(mol).isEmpty();
    }

    private void search() {
        int n = mol.atoms.size();
        // 键数 - 原子数 + 连通分量 = 环的数量（这里只处理连通分子，分量按 1 估算后逐个 DFS 校正）
        boolean[] visited = new boolean[n];
        for (int start = 0; start < n; start++) {
            if (visited[start]) continue;
            dfsComponent(start, visited);
        }
    }

    private void dfsComponent(int start, boolean[] globalVisited) {
        int n = mol.atoms.size();
        boolean[] inStack = new boolean[n];
        int[] parent = new int[n];
        int[] parentBond = new int[n];
        java.util.Arrays.fill(parent, -1);
        java.util.Arrays.fill(parentBond, -1);
        List<int[]> stack = new ArrayList<>(); // {node, neighborCursor}
        globalVisited[start] = true;
        inStack[start] = true;
        stack.add(new int[]{start, 0});
        Set<Long> reported = new HashSet<>();

        while (!stack.isEmpty()) {
            int[] top = stack.get(stack.size() - 1);
            int u = top[0];
            List<int[]> adj = mol.adj(u);
            if (top[1] >= adj.size()) {
                inStack[u] = false;
                stack.remove(stack.size() - 1);
                continue;
            }
            int[] e = adj.get(top[1]++);
            int v = e[0];
            int bi = e[1];
            if (v == parent[u]) continue;
            if (!globalVisited[v]) {
                globalVisited[v] = true;
                inStack[v] = true;
                parent[v] = u;
                parentBond[v] = bi;
                stack.add(new int[]{v, 0});
            } else if (inStack[v]) {
                // 找到回边 u-v，回溯出环
                List<Integer> path = new ArrayList<>();
                List<Integer> pathBonds = new ArrayList<>();
                int cur = u;
                path.add(cur);
                while (cur != v) {
                    pathBonds.add(parentBond[cur]);
                    cur = parent[cur];
                    path.add(cur);
                }
                pathBonds.add(bi);
                long key = ringKey(path, reported);
                if (key >= 0) {
                    rings.add(new Ring(new ArrayList<>(path), new ArrayList<>(pathBonds)));
                }
            }
        }
    }

    /** 用环上原子集合去重；返回 -1 表示已报告过。 */
    private long ringKey(List<Integer> path, Set<Long> reported) {
        // 小图用位集编码（原子数 <= 63）；否则退化为不含去重
        if (mol.atoms.size() > 63) return System.identityHashCode(path);
        long bits = 0;
        for (int id : path) bits |= (1L << id);
        if (!reported.add(bits)) return -1;
        return bits;
    }
}
