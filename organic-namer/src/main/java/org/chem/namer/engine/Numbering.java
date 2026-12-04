package org.chem.namer.engine;

import org.chem.namer.chem.FunctionalGroup;
import org.chem.namer.chem.FunctionalOccurrence;
import org.chem.namer.model.Bond;
import org.chem.namer.model.Molecule;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 编号规则（中国化学会 2017 / 教材“最低系列原则”）：
 * 1) 主官能团位次最低；2) 多重键位次最低（烯在炔前决胜）；3) 全部取代基位次组最低；
 * 4) 按取代基列出顺序（中文 CIP 优先次序、英文字母序）让先列出者位次更低。
 * 环骨架在方向等价时取顺时针起点的确定性方向。
 */
public final class Numbering {

    /** 一套编号方案：skeleton 顺序位置 -> 原子 id。 */
    public static final class Scheme {
        public final List<Integer> order;
        public final boolean ring;

        Scheme(List<Integer> order, boolean ring) {
            this.order = order;
            this.ring = ring;
        }

        public int locantOf(int atomId) {
            int i = order.indexOf(atomId);
            return i < 0 ? -1 : i + 1;
        }
    }

    private final Molecule mol;
    private final List<FunctionalOccurrence> occurrences;
    private final FunctionalGroup principal;

    public Numbering(Molecule mol, List<FunctionalOccurrence> occurrences, FunctionalGroup principal) {
        this.mol = mol;
        this.occurrences = occurrences;
        this.principal = principal;
    }

    /** 从候选骨架顺序中选出最佳编号。ring=true 时每个环顺序自动生成两个方向。 */
    public Scheme best(List<Integer> skeleton, boolean ring) {
        List<Scheme> candidates = new ArrayList<>();
        if (ring) {
            int n = skeleton.size();
            for (int start = 0; start < n; start++) {
                List<Integer> cw = new ArrayList<>();
                for (int k = 0; k < n; k++) cw.add(skeleton.get((start + k) % n));
                candidates.add(new Scheme(cw, true));
                List<Integer> ccw = new ArrayList<>();
                for (int k = 0; k < n; k++) ccw.add(skeleton.get((start - k + n) % n));
                candidates.add(new Scheme(ccw, true));
            }
        } else {
            List<Integer> rev = new ArrayList<>(skeleton);
            Collections.reverse(rev);
            candidates.add(new Scheme(new ArrayList<>(skeleton), false));
            candidates.add(new Scheme(rev, false));
        }
        Scheme best = null;
        List<Integer> bestKey = null;
        for (Scheme s : candidates) {
            List<Integer> key = rankingKey(s);
            if (bestKey == null || compareKey(key, bestKey) < 0) {
                bestKey = key;
                best = s;
            }
        }
        return best;
    }

    /** 编号优劣键：按规则层级依次排列的整数序列，字典序越小越优。 */
    private List<Integer> rankingKey(Scheme s) {
        List<Integer> key = new ArrayList<>();
        // 层 1：主官能团锚点位次（升序）
        List<Integer> pLoc = new ArrayList<>();
        for (FunctionalOccurrence occ : occurrences) {
            if (occ.group != principal) continue;
            int loc = s.locantOf(occ.anchor);
            if (loc > 0) pLoc.add(loc);
        }
        Collections.sort(pLoc);
        key.add(pLoc.isEmpty() ? 999 : pLoc.get(0));
        key.addAll(pad(pLoc));

        // 层 2：双键、三键位次（双键排在三键之前决胜）
        List<Integer> ene = new ArrayList<>();
        List<Integer> yne = new ArrayList<>();
        for (FunctionalOccurrence occ : occurrences) {
            if (occ.bondId < 0) continue;
            Bond bd = mol.bonds.get(occ.bondId);
            int l1 = s.locantOf(bd.a);
            int l2 = s.locantOf(bd.b);
            int loc = Math.min(l1 < 0 ? Integer.MAX_VALUE : l1, l2 < 0 ? Integer.MAX_VALUE : l2);
            if (occ.group == FunctionalGroup.ALKENE) ene.add(loc);
            else yne.add(loc);
        }
        Collections.sort(ene);
        Collections.sort(yne);
        key.addAll(pad(ene));
        key.addAll(pad(yne));

        // 层 3：所有取代基位次组（升序后逐项比较——最低系列原则）
        List<Integer> subLocs = new ArrayList<>();
        for (int atomId : s.order) {
            for (int[] e : mol.adj(atomId)) {
                int v = e[0];
                if (s.order.contains(v)) continue;
                subLocs.add(s.locantOf(atomId)); // 每个外挂原子各计一次
            }
        }
        Collections.sort(subLocs);
        key.addAll(pad(subLocs));
        return key;
    }

    private List<Integer> pad(List<Integer> locs) {
        List<Integer> r = new ArrayList<>(locs);
        r.add(0); // 先比数量：位次少（无该特征）的方案以数量结束标记区分
        return r;
    }

    private int compareKey(List<Integer> a, List<Integer> b) {
        int n = Math.min(a.size(), b.size());
        for (int i = 0; i < n; i++) {
            int c = Integer.compare(a.get(i), b.get(i));
            if (c != 0) return c;
        }
        return Integer.compare(a.size(), b.size());
    }
}
