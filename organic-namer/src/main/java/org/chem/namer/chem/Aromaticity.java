package org.chem.namer.chem;

import org.chem.namer.graph.RingFinder;
import org.chem.namer.model.Bond;
import org.chem.namer.model.Molecule;

import java.util.HashSet;
import java.util.Set;

/** 芳香性判定（教学范围）：全碳六元环且环内恰有三个交替双键视为苯环。 */
public final class Aromaticity {

    private Aromaticity() {}

    public static Set<Integer> aromaticBondIds(Molecule mol) {
        Set<Integer> found = new HashSet<>();
        for (RingFinder.Ring ring : RingFinder.findRings(mol)) {
            if (ring.atoms.size() != 6) continue;
            boolean allCarbon = ring.atoms.stream().allMatch(id -> mol.atoms.get(id).isCarbon());
            if (!allCarbon) continue;
            int dbl = 0;
            boolean alternating = true;
            for (int bi : ring.bonds) {
                if (mol.bonds.get(bi).order == Bond.DOUBLE) dbl++;
            }
            for (int k = 0; k < ring.bonds.size(); k++) {
                Bond b1 = mol.bonds.get(ring.bonds.get(k));
                Bond b2 = mol.bonds.get(ring.bonds.get((k + 1) % ring.bonds.size()));
                if (b1.order == Bond.DOUBLE && b2.order == Bond.DOUBLE) alternating = false;
            }
            if (dbl == 3 && alternating) found.addAll(ring.bonds);
        }
        return found;
    }

    public static boolean isAromaticBond(Molecule mol, Bond bond) {
        return aromaticBondIds(mol).contains(mol.bonds.indexOf(bond));
    }
}
