package org.chem.namer.chem;

import org.chem.namer.model.Bond;
import org.chem.namer.model.Molecule;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 官能团识别（环境模式匹配）。高优先基团检出后，其杂原子被标记占用，避免重复计数。 */
public final class FunctionalDetector {

    private final Molecule mol;
    private final Set<Integer> usedHetero = new HashSet<>();
    private final Set<Integer> usedCarbonyl = new HashSet<>();

    private FunctionalDetector(Molecule mol) {
        this.mol = mol;
    }

    public static List<FunctionalOccurrence> detect(Molecule mol) {
        return new FunctionalDetector(mol).run();
    }

    private List<FunctionalOccurrence> run() {
        List<FunctionalOccurrence> out = new ArrayList<>();
        for (FunctionalGroup g : FunctionalGroup.values()) {
            if (g == FunctionalGroup.ALKANE) continue;
            switch (g) {
                case CARBOXYLIC_ACID -> detectCarboxylicAcid(out);
                case SULFONIC_ACID -> detectSulfonicAcid(out);
                case ESTER -> detectEster(out);
                case ACYL_HALIDE -> detectAcylHalide(out);
                case AMIDE -> detectAmide(out);
                case NITRILE -> detectNitrile(out);
                case ALDEHYDE -> detectAldehyde(out);
                case KETONE -> detectKetone(out);
                case ALCOHOL -> detectAlcohol(out);
                case AMINE -> detectAmine(out);
                case ALKYNE, ALKENE -> detectUnsaturation(out, g);
                default -> { }
            }
        }
        return out;
    }

    private boolean hasNeighbor(int atom, String element) {
        for (int[] e : mol.adj(atom)) {
            if (mol.atoms.get(e[0]).element.equals(element)) return true;
        }
        return false;
    }

    private int neighborOfElement(int atom, String element) {
        for (int[] e : mol.adj(atom)) {
            if (mol.atoms.get(e[0]).element.equals(element)) return e[0];
        }
        return -1;
    }

    private List<Integer> neighborsOfElement(int atom, String element) {
        List<Integer> r = new ArrayList<>();
        for (int[] e : mol.adj(atom)) {
            if (mol.atoms.get(e[0]).element.equals(element)) r.add(e[0]);
        }
        return r;
    }

    /** 羧酸：C(=O)O，且该 O 上带氢（显式氢>0 或只连一个重原子）。 */
    private void detectCarboxylicAcid(List<FunctionalOccurrence> out) {
        for (int c = 0; c < mol.atoms.size(); c++) {
            if (!mol.atoms.get(c).isCarbon() || usedCarbonyl.contains(c)) continue;
            int oDouble = findDoubleNeighbor(c, "O");
            if (oDouble < 0) continue;
            int oSingle = -1;
            for (int[] e : mol.adj(c)) {
                int v = e[0];
                if (v == oDouble || !mol.atoms.get(v).element.equals("O")) continue;
                if (mol.bonds.get(e[1]).order == Bond.SINGLE && isOhOxygen(v)) {
                    oSingle = v;
                    break;
                }
            }
            if (oSingle < 0 || usedHetero.contains(oDouble) || usedHetero.contains(oSingle)) continue;
            FunctionalOccurrence occ = new FunctionalOccurrence(FunctionalGroup.CARBOXYLIC_ACID, c);
            occ.skeletonCarbons.add(c);
            occ.heteroAtoms.add(oDouble);
            occ.heteroAtoms.add(oSingle);
            out.add(occ);
            usedCarbonyl.add(c);
            usedHetero.add(oDouble);
            usedHetero.add(oSingle);
        }
    }

    private boolean isOhOxygen(int o) {
        if (mol.atoms.get(o).h > 0) return true;
        return mol.adj(o).size() == 1; // 只连一个重原子，另一个价由氢补足
    }

    private int findDoubleNeighbor(int atom, String element) {
        for (int[] e : mol.adj(atom)) {
            int v = e[0];
            if (mol.atoms.get(v).element.equals(element) && mol.bonds.get(e[1]).order == Bond.DOUBLE) return v;
        }
        return -1;
    }

    /** 磺酸：S(=O)2-OH（S 与碳相连）。 */
    private void detectSulfonicAcid(List<FunctionalOccurrence> out) {
        for (int s = 0; s < mol.atoms.size(); s++) {
            if (!mol.atoms.get(s).element.equals("S") || usedHetero.contains(s)) continue;
            int doubleO = 0, oh = -1, carbonLink = -1;
            for (int[] e : mol.adj(s)) {
                int v = e[0];
                Bond bd = mol.bonds.get(e[1]);
                if (mol.atoms.get(v).element.equals("O") && bd.order == Bond.DOUBLE) doubleO++;
                else if (mol.atoms.get(v).element.equals("O") && bd.order == Bond.SINGLE && isOhOxygen(v)) oh = v;
                else if (mol.atoms.get(v).isCarbon()) carbonLink = v;
            }
            if (doubleO >= 2 && oh >= 0 && carbonLink >= 0) {
                FunctionalOccurrence occ = new FunctionalOccurrence(FunctionalGroup.SULFONIC_ACID, carbonLink);
                occ.heteroAtoms.add(s);
                for (int[] e : mol.adj(s)) {
                    if (mol.atoms.get(e[0]).element.equals("O")) occ.heteroAtoms.add(e[0]);
                }
                out.add(occ);
                usedHetero.add(s);
                for (int h : occ.heteroAtoms) usedHetero.add(h);
            }
        }
    }

    /** 酯：C(=O)-O-C（单键 O 连的是碳）。 */
    private void detectEster(List<FunctionalOccurrence> out) {
        for (int c = 0; c < mol.atoms.size(); c++) {
            if (!mol.atoms.get(c).isCarbon() || usedCarbonyl.contains(c)) continue;
            int oDouble = findDoubleNeighbor(c, "O");
            if (oDouble < 0) continue;
            for (int[] e : mol.adj(c)) {
                int o = e[0];
                if (o == oDouble || !mol.atoms.get(o).element.equals("O")
                        || mol.bonds.get(e[1]).order != Bond.SINGLE || usedHetero.contains(o)) continue;
                int alkylRoot = -1;
                for (int[] oe : mol.adj(o)) {
                    if (oe[0] != c && mol.atoms.get(oe[0]).isCarbon()) { alkylRoot = oe[0]; break; }
                }
                if (alkylRoot < 0) continue;
                FunctionalOccurrence occ = new FunctionalOccurrence(FunctionalGroup.ESTER, c);
                occ.skeletonCarbons.add(c);
                occ.heteroAtoms.add(oDouble);
                occ.heteroAtoms.add(o);
                occ.sideRoots.add(alkylRoot);
                out.add(occ);
                usedCarbonyl.add(c);
                usedHetero.add(oDouble);
                usedHetero.add(o);
                break;
            }
        }
    }

    /** 酰卤：C(=O)-X，X = F/Cl/Br/I。 */
    private void detectAcylHalide(List<FunctionalOccurrence> out) {
        for (int c = 0; c < mol.atoms.size(); c++) {
            if (!mol.atoms.get(c).isCarbon() || usedCarbonyl.contains(c)) continue;
            int oDouble = findDoubleNeighbor(c, "O");
            if (oDouble < 0) continue;
            for (int[] e : mol.adj(c)) {
                int v = e[0];
                String el = mol.atoms.get(v).element;
                if (isHalogen(el) && !usedHetero.contains(v)) {
                    FunctionalOccurrence occ = new FunctionalOccurrence(FunctionalGroup.ACYL_HALIDE, c);
                    occ.skeletonCarbons.add(c);
                    occ.heteroAtoms.add(oDouble);
                    occ.heteroAtoms.add(v);
                    out.add(occ);
                    usedCarbonyl.add(c);
                    usedHetero.add(oDouble);
                    usedHetero.add(v);
                    break;
                }
            }
        }
    }

    /** 酰胺：C(=O)-N；N 上的额外碳记入 N-取代。 */
    private void detectAmide(List<FunctionalOccurrence> out) {
        for (int c = 0; c < mol.atoms.size(); c++) {
            if (!mol.atoms.get(c).isCarbon() || usedCarbonyl.contains(c)) continue;
            int oDouble = findDoubleNeighbor(c, "O");
            if (oDouble < 0) continue;
            int n = -1;
            for (int[] e : mol.adj(c)) {
                if (mol.atoms.get(e[0]).element.equals("N") && !usedHetero.contains(e[0])) { n = e[0]; break; }
            }
            if (n < 0) continue;
            FunctionalOccurrence occ = new FunctionalOccurrence(FunctionalGroup.AMIDE, c);
            occ.skeletonCarbons.add(c);
            occ.heteroAtoms.add(oDouble);
            occ.heteroAtoms.add(n);
            for (int[] ne : mol.adj(n)) {
                if (ne[0] != c && mol.atoms.get(ne[0]).isCarbon()) occ.sideRoots.add(ne[0]);
            }
            out.add(occ);
            usedCarbonyl.add(c);
            usedHetero.add(oDouble);
            usedHetero.add(n);
        }
    }

    /** 腈：C≡N，三键的碳是腈碳（计入母体碳数）。 */
    private void detectNitrile(List<FunctionalOccurrence> out) {
        for (int i = 0; i < mol.bonds.size(); i++) {
            Bond bd = mol.bonds.get(i);
            if (bd.order != Bond.TRIPLE) continue;
            int c = -1, n = -1;
            if (mol.atoms.get(bd.a).isCarbon() && mol.atoms.get(bd.b).element.equals("N")) { c = bd.a; n = bd.b; }
            else if (mol.atoms.get(bd.b).isCarbon() && mol.atoms.get(bd.a).element.equals("N")) { c = bd.b; n = bd.a; }
            if (c < 0 || usedHetero.contains(n)) continue;
            FunctionalOccurrence occ = new FunctionalOccurrence(FunctionalGroup.NITRILE, c);
            occ.skeletonCarbons.add(c);
            occ.heteroAtoms.add(n);
            out.add(occ);
            usedHetero.add(n);
        }
    }

    /** 醛：羰基 C 上有一个 H（且不是羧基等已占用羰基）。 */
    private void detectAldehyde(List<FunctionalOccurrence> out) {
        for (int c = 0; c < mol.atoms.size(); c++) {
            if (!mol.atoms.get(c).isCarbon() || usedCarbonyl.contains(c)) continue;
            int oDouble = findDoubleNeighbor(c, "O");
            if (oDouble < 0 || usedHetero.contains(oDouble)) continue;
            if (mol.hydrogenCount(c) >= 1) {
                FunctionalOccurrence occ = new FunctionalOccurrence(FunctionalGroup.ALDEHYDE, c);
                occ.skeletonCarbons.add(c);
                occ.heteroAtoms.add(oDouble);
                out.add(occ);
                usedCarbonyl.add(c);
                usedHetero.add(oDouble);
            }
        }
    }

    /** 酮：C(=O) 两侧都连碳。 */
    private void detectKetone(List<FunctionalOccurrence> out) {
        for (int c = 0; c < mol.atoms.size(); c++) {
            if (!mol.atoms.get(c).isCarbon() || usedCarbonyl.contains(c)) continue;
            int oDouble = findDoubleNeighbor(c, "O");
            if (oDouble < 0 || usedHetero.contains(oDouble)) continue;
            int carbonLinks = 0;
            for (int[] e : mol.adj(c)) {
                if (e[0] != oDouble && mol.atoms.get(e[0]).isCarbon()) carbonLinks++;
            }
            if (carbonLinks >= 2) {
                FunctionalOccurrence occ = new FunctionalOccurrence(FunctionalGroup.KETONE, c);
                occ.skeletonCarbons.add(c);
                occ.heteroAtoms.add(oDouble);
                out.add(occ);
                usedCarbonyl.add(c);
                usedHetero.add(oDouble);
            }
        }
    }

    /** 醇：O-H 连碳；酚在此处同样识别，后续按芳环保留名处理。 */
    private void detectAlcohol(List<FunctionalOccurrence> out) {
        for (int o = 0; o < mol.atoms.size(); o++) {
            if (!mol.atoms.get(o).element.equals("O") || usedHetero.contains(o)) continue;
            if (!isOhOxygen(o)) continue;
            int c = -1;
            for (int[] e : mol.adj(o)) {
                if (mol.atoms.get(e[0]).isCarbon()) { c = e[0]; break; }
            }
            if (c < 0) continue;
            FunctionalOccurrence occ = new FunctionalOccurrence(FunctionalGroup.ALCOHOL, c);
            occ.heteroAtoms.add(o);
            out.add(occ);
            usedHetero.add(o);
        }
    }

    /** 胺：N 连碳（非酰胺 N）。一个 N 产生一个检出，侧碳记为 N-取代。 */
    private void detectAmine(List<FunctionalOccurrence> out) {
        for (int n = 0; n < mol.atoms.size(); n++) {
            if (!mol.atoms.get(n).element.equals("N") || usedHetero.contains(n)) continue;
            List<Integer> carbons = neighborsOfElement(n, "C");
            if (carbons.isEmpty()) continue;
            FunctionalOccurrence occ = new FunctionalOccurrence(FunctionalGroup.AMINE, carbons.get(0));
            occ.heteroAtoms.add(n);
            for (int i = 1; i < carbons.size(); i++) occ.sideRoots.add(carbons.get(i));
            out.add(occ);
            usedHetero.add(n);
        }
    }

    private void detectUnsaturation(List<FunctionalOccurrence> out, FunctionalGroup g) {
        int want = g == FunctionalGroup.ALKYNE ? Bond.TRIPLE : Bond.DOUBLE;
        for (int i = 0; i < mol.bonds.size(); i++) {
            Bond bd = mol.bonds.get(i);
            if (bd.order != want) continue;
            if (want == Bond.DOUBLE && Aromaticity.isAromaticBond(mol, bd)) continue;
            if (!mol.atoms.get(bd.a).isCarbon() || !mol.atoms.get(bd.b).isCarbon()) continue;
            FunctionalOccurrence occ = new FunctionalOccurrence(g, Math.min(bd.a, bd.b));
            occ.bondId = i;
            occ.skeletonCarbons.add(bd.a);
            occ.skeletonCarbons.add(bd.b);
            out.add(occ);
        }
    }

    public static boolean isHalogen(String el) {
        return el.equals("F") || el.equals("Cl") || el.equals("Br") || el.equals("I");
    }
}
