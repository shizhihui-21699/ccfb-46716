package org.chem.namer.graph;

import org.chem.namer.model.Molecule;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** 简单路径枚举：用于最长碳链（主链）搜索与环上距离计算。 */
public final class ChainSearch {

    private final Molecule mol;
    private final Predicate<Integer> eligible;
    private final int cap;
    private final List<List<Integer>> paths = new ArrayList<>();
    private final boolean[] onPath;

    private ChainSearch(Molecule mol, Predicate<Integer> eligible, int cap) {
        this.mol = mol;
        this.eligible = eligible;
        this.cap = cap;
        this.onPath = new boolean[mol.atoms.size()];
    }

    /**
     * 枚举合格原子构成的所有简单路径（无向路径去重：只记录起点 id 小于终点 id 的方向）。
     * 达到 cap 后停止（教学分子规模下不会触及）。
     */
    public static List<List<Integer>> enumerate(Molecule mol, Predicate<Integer> eligible, int cap) {
        ChainSearch cs = new ChainSearch(mol, eligible, cap);
        cs.run();
        return cs.paths;
    }

    private void run() {
        for (int s = 0; s < mol.atoms.size(); s++) {
            if (!eligible.test(s)) continue;
            List<Integer> path = new ArrayList<>();
            path.add(s);
            onPath[s] = true;
            dfs(s, path, s);
            onPath[s] = false;
            if (paths.size() >= cap) break;
        }
    }

    private void dfs(int u, List<Integer> path, int start) {
        if (paths.size() >= cap) return;
        if (path.size() >= 2 && start < path.get(path.size() - 1)) {
            paths.add(new ArrayList<>(path));
        }
        for (int[] e : mol.adj(u)) {
            int v = e[0];
            if (onPath[v] || !eligible.test(v)) continue;
            onPath[v] = true;
            path.add(v);
            dfs(v, path, start);
            path.remove(path.size() - 1);
            onPath[v] = false;
            if (paths.size() >= cap) return;
        }
    }

    /** BFS 最短距离（跳数），不可达返回 -1。限定在 allowed 原子集合内（null 表示不限）。 */
    public static int distance(Molecule mol, int from, int to, boolean[] allowed) {
        if (from == to) return 0;
        int n = mol.atoms.size();
        int[] dist = new int[n];
        java.util.Arrays.fill(dist, -1);
        dist[from] = 0;
        int[] queue = new int[n];
        int head = 0, tail = 0;
        queue[tail++] = from;
        while (head < tail) {
            int u = queue[head++];
            for (int[] e : mol.adj(u)) {
                int v = e[0];
                if (dist[v] >= 0) continue;
                if (allowed != null && !allowed[v]) continue;
                dist[v] = dist[u] + 1;
                if (v == to) return dist[v];
                queue[tail++] = v;
            }
        }
        return -1;
    }
}
