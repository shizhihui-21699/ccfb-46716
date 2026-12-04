package org.chem.namer.engine;

import org.chem.namer.chem.FunctionalGroup;
import org.chem.namer.chem.FunctionalOccurrence;
import org.chem.namer.graph.ChainSearch;
import org.chem.namer.graph.RingFinder;
import org.chem.namer.model.Molecule;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 母体骨架选择：
 * 1) 主官能团所在的环优先做母体（环上含主官能团）；
 * 2) 链上含主官能团而环不含时，链做母体，环为环烃基取代基；
 * 3) 都不含主官能团（烃/卤代烃等）时，环碳数 >= 链碳数则环为母体，否则最长链为母体；
 * 4) 主链必须包含尽可能多的主官能团碳，再取最长碳链，等长按侧链数决胜。
 */
public final class ParentSelector {

    public static final class Parent {
        public final boolean ring;
        public final List<Integer> skeleton; // 环：环上原子序；链：从一端到另一端的碳序
        public final RingFinder.Ring sourceRing;

        Parent(boolean ring, List<Integer> skeleton, RingFinder.Ring sourceRing) {
            this.ring = ring;
            this.skeleton = skeleton;
            this.sourceRing = sourceRing;
        }
    }

    private final Molecule mol;
    private final List<FunctionalOccurrence> occurrences;
    private final FunctionalGroup principal;

    public ParentSelector(Molecule mol, List<FunctionalOccurrence> occurrences, FunctionalGroup principal) {
        this.mol = mol;
        this.occurrences = occurrences;
        this.principal = principal;
    }

    public Parent select() {
        List<RingFinder.Ring> rings = RingFinder.findRings(mol);
        List<Integer> principalCarbons = principalSkeletonCarbons();
        Set<Integer> ringAtomIds = new HashSet<>();
        for (RingFinder.Ring r : rings) ringAtomIds.addAll(r.atoms);

        if (!rings.isEmpty()) {
            RingFinder.Ring ring = largestRing(rings);
            boolean ringHasPrincipal = containsAny(ring.atoms, principalCarbons);
            // 无环部分的最长碳链（链与环通过单键相连，链不得穿过环）
            List<Integer> bestAcyclic = bestChain(principalCarbons, ringAtomIds);
            boolean chainHasPrincipal = containsAny(bestAcyclic, principalCarbons);

            if (ringHasPrincipal) {
                return new Parent(true, new ArrayList<>(ring.atoms), ring);
            }
            if (chainHasPrincipal) {
                return new Parent(false, bestAcyclic, null);
            }
            // 均无主官能团：环碳数 >= 无环链碳数则环为母体
            if (ring.atoms.size() >= bestAcyclic.size()) {
                return new Parent(true, new ArrayList<>(ring.atoms), ring);
            }
            return new Parent(false, bestAcyclic, null);
        }
        return new Parent(false, bestChain(principalCarbons, Set.of()), null);
    }

    private List<Integer> principalSkeletonCarbons() {
        List<Integer> c = new ArrayList<>();
        for (FunctionalOccurrence occ : occurrences) {
            if (occ.group == principal) c.addAll(occ.skeletonCarbons);
        }
        return c;
    }

    private RingFinder.Ring largestRing(List<RingFinder.Ring> rings) {
        RingFinder.Ring best = rings.get(0);
        for (RingFinder.Ring r : rings) {
            if (r.atoms.size() > best.atoms.size()) best = r;
        }
        return best;
    }

    private boolean containsAny(List<Integer> seq, List<Integer> targets) {
        for (int t : targets) if (seq.contains(t)) return true;
        return false;
    }

    /**
     * 主链：必须覆盖尽可能多的主官能团碳；满足后取最长碳链；
     * 等长时取侧链（挂在链上的非链碳）最多者。exclude 中的原子（环原子）不进入链。
     */
    private List<Integer> bestChain(List<Integer> required, Set<Integer> exclude) {
        List<List<Integer>> paths = ChainSearch.enumerate(mol,
                id -> mol.atoms.get(id).isCarbon() && !exclude.contains(id), 200_000);
        List<Integer> best = null;
        int bestCover = -1;
        int bestBranches = -1;
        for (List<Integer> path : paths) {
            int cover = 0;
            for (int r : required) if (path.contains(r)) cover++;
            if (cover < bestCover) continue;
            int branches = countBranches(path);
            if (cover > bestCover || path.size() > (best == null ? -1 : best.size())
                    || (cover == bestCover && path.size() == (best == null ? -1 : best.size()) && branches > bestBranches)) {
                bestCover = cover;
                bestBranches = branches;
                best = path;
            }
        }
        if (best == null) {
            // 无碳路径（理论上不会发生），退化为单原子
            List<Integer> one = new ArrayList<>();
            for (int i = 0; i < mol.atoms.size(); i++) {
                if (mol.atoms.get(i).isCarbon()) { one.add(i); break; }
            }
            return one;
        }
        return best;
    }

    private int countBranches(List<Integer> chain) {
        int n = 0;
        for (int c : chain) {
            for (int[] e : mol.adj(c)) {
                int v = e[0];
                if (!chain.contains(v) && mol.atoms.get(v).isCarbon()) n++;
            }
        }
        return n;
    }
}
