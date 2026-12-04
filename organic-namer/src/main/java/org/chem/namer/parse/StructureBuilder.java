package org.chem.namer.parse;

import org.chem.namer.model.Atom;
import org.chem.namer.model.Bond;
import org.chem.namer.model.Molecule;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** NameSpec → 带 2D 坐标的分子；R/S 用楔形键表达，E/Z 用顺反几何表达。 */
public final class StructureBuilder {

    private static final double DX = 60;
    private static final double DY = 60;

    public Molecule build(NameSpec spec) {
        Molecule mol = new Molecule();
        int n = Math.max(1, spec.parentCarbons);
        int[] parent = new int[n];

        if (spec.ring) {
            buildRing(mol, spec, parent);
        } else {
            buildChain(mol, spec, parent);
        }
        addUnsaturation(mol, spec, parent);
        addFunctionalGroups(mol, spec, parent);
        addSubstituents(mol, spec, parent);
        applyStereo(mol, spec, parent);
        return mol;
    }

    private void buildChain(Molecule mol, NameSpec spec, int[] parent) {
        for (int i = 0; i < parent.length; i++) {
            parent[i] = mol.addAtom(new Atom("C", i * DX, 0));
            if (i > 0) mol.addBond(new Bond(parent[i - 1], parent[i], Bond.SINGLE));
        }
    }

    private void buildRing(Molecule mol, NameSpec spec, int[] parent) {
        int n = parent.length;
        double r = 45 + n * 6;
        for (int i = 0; i < n; i++) {
            double ang = -Math.PI / 2 + i * 2 * Math.PI / n;
            parent[i] = mol.addAtom(new Atom("C", r * Math.cos(ang), r * Math.sin(ang)));
        }
        for (int i = 0; i < n; i++) {
            int order = (spec.benzene && i % 2 == 0) ? Bond.DOUBLE : Bond.SINGLE;
            mol.addBond(new Bond(parent[i], parent[(i + 1) % n], order));
        }
    }

    private void addUnsaturation(Molecule mol, NameSpec spec, int[] parent) {
        for (int loc : spec.eneLocs) setOrder(mol, parent, loc, Bond.DOUBLE);
        for (int loc : spec.yneLocs) setOrder(mol, parent, loc, Bond.TRIPLE);
    }

    private void setOrder(Molecule mol, int[] parent, int loc, int order) {
        if (loc < 1 || loc >= parent.length) return;
        int a = parent[loc - 1], b = parent[loc];
        Bond bd = mol.bondBetween(a, b);
        if (bd != null) bd.order = order;
    }

    private void addFunctionalGroups(Molecule mol, NameSpec spec, int[] parent) {
        switch (spec.principal) {
            case "alcohol" -> attachOh(mol, parent, locOr(spec.principalLocs, 1));
            case "ketone" -> attachCarbonyl(mol, parent, locOr(spec.principalLocs, 2));
            case "aldehyde" -> attachAldehyde(mol, parent, 1);
            case "acid" -> attachCarboxyl(mol, parent, 1);
            case "nitrile" -> attachNitrile(mol, parent, parent.length - 1);
            case "amine" -> attachAmine(mol, parent, locOr(spec.principalLocs, 1));
            case "ester" -> attachEster(mol, spec, parent);
            default -> { }
        }
    }

    private int locOr(List<Integer> locs, int dflt) {
        return locs.isEmpty() ? dflt : locs.get(0);
    }

    private int attachOh(Molecule mol, int[] parent, int loc) {
        int c = parent[loc - 1];
        int o = mol.addAtom(new Atom("O", mol.atoms.get(c).x, mol.atoms.get(c).y - DY));
        mol.addBond(new Bond(c, o, Bond.SINGLE));
        return o;
    }

    private int attachCarbonyl(Molecule mol, int[] parent, int loc) {
        int c = parent[loc - 1];
        int o = mol.addAtom(new Atom("O", mol.atoms.get(c).x, mol.atoms.get(c).y - DY));
        mol.addBond(new Bond(c, o, Bond.DOUBLE));
        return o;
    }

    /** 醛：末端母体碳即醛碳，在其上加 =O（并保留一个隐氢）。 */
    private void attachAldehyde(Molecule mol, int[] parent, int loc) {
        int c = parent[loc - 1];
        Atom ca = mol.atoms.get(c);
        int o = mol.addAtom(new Atom("O", ca.x, ca.y - DY));
        mol.addBond(new Bond(c, o, Bond.DOUBLE));
    }

    /** 羧酸：末端母体碳即羧基碳，加 =O 与 -OH。 */
    private void attachCarboxyl(Molecule mol, int[] parent, int loc) {
        int c = parent[loc - 1];
        Atom ca = mol.atoms.get(c);
        int oDouble = mol.addAtom(new Atom("O", ca.x, ca.y - DY));
        int oh = mol.addAtom(new Atom("O", ca.x - DX * 0.7, ca.y + DY * 0.8));
        mol.addBond(new Bond(c, oDouble, Bond.DOUBLE));
        mol.addBond(new Bond(c, oh, Bond.SINGLE));
    }

    /** 腈：末端母体碳即腈碳，直接在其外侧连 N 并成三键（腈碳已计入母体碳数）。 */
    private void attachNitrile(Molecule mol, int[] parent, int endIdx) {
        int c = parent[endIdx];
        Atom ca = mol.atoms.get(c);
        int n = mol.addAtom(new Atom("N", ca.x + DX, ca.y));
        mol.addBond(new Bond(c, n, Bond.TRIPLE));
    }

    private void attachAmine(Molecule mol, int[] parent, int loc) {
        int c = parent[loc - 1];
        int n = mol.addAtom(new Atom("N", mol.atoms.get(c).x, mol.atoms.get(c).y - DY));
        mol.addBond(new Bond(c, n, Bond.SINGLE));
    }

    /** 酯：末端母体碳为羰基碳，加 =O 与 -O-烷基（醇部分）。 */
    private void attachEster(Molecule mol, NameSpec spec, int[] parent) {
        int c = parent[0];
        Atom ca = mol.atoms.get(c);
        int oDouble = mol.addAtom(new Atom("O", ca.x, ca.y - DY));
        int oSingle = mol.addAtom(new Atom("O", ca.x - DX, ca.y + DY * 0.7));
        mol.addBond(new Bond(c, oDouble, Bond.DOUBLE));
        mol.addBond(new Bond(c, oSingle, Bond.SINGLE));
        int prev = oSingle;
        for (int i = 0; i < Math.max(1, spec.esterAlcoholCarbons); i++) {
            double x = mol.atoms.get(oSingle).x - DX * (i + 1);
            int alkyl = mol.addAtom(new Atom("C", x, ca.y + DY * 0.7));
            mol.addBond(new Bond(prev, alkyl, Bond.SINGLE));
            prev = alkyl;
        }
    }

    private void addSubstituents(Molecule mol, NameSpec spec, int[] parent) {
        for (NameSpec.SubSpec sub : spec.substituents) {
            for (int loc : sub.locants) {
                placeSubstituent(mol, sub.name, parent, loc);
            }
        }
    }

    private void placeSubstituent(Molecule mol, String name, int[] parent, int loc) {
        if (loc < 1 || loc > parent.length) return;
        int c = parent[loc - 1];
        double cx = mol.atoms.get(c).x, cy = mol.atoms.get(c).y;
        switch (name) {
            case "methyl" -> alkylBranch(mol, c, 1, cx, cy + DY);
            case "ethyl" -> alkylBranch(mol, c, 2, cx, cy + DY);
            case "propyl" -> alkylBranch(mol, c, 3, cx, cy + DY);
            case "butyl" -> alkylBranch(mol, c, 4, cx, cy + DY);
            case "phenyl" -> phenylBranch(mol, c, cx, cy + DY);
            case "hydroxy" -> {
                int o = mol.addAtom(new Atom("O", cx, cy + DY));
                mol.addBond(new Bond(c, o, Bond.SINGLE));
            }
            case "amino" -> {
                int n = mol.addAtom(new Atom("N", cx, cy + DY));
                mol.addBond(new Bond(c, n, Bond.SINGLE));
            }
            case "nitro" -> {
                int n = mol.addAtom(new Atom("N", cx, cy + DY));
                int o1 = mol.addAtom(new Atom("O", cx - 20, cy + DY * 2));
                int o2 = mol.addAtom(new Atom("O", cx + 20, cy + DY * 2));
                mol.addBond(new Bond(c, n, Bond.SINGLE));
                mol.addBond(new Bond(n, o1, Bond.DOUBLE));
                mol.addBond(new Bond(n, o2, Bond.SINGLE));
            }
            case "fluoro", "chloro", "bromo", "iodo" -> {
                String el = EnglishNameParser.elementOfHalo(name);
                int x = mol.addAtom(new Atom(el, cx, cy + DY));
                mol.addBond(new Bond(c, x, Bond.SINGLE));
            }
            default -> { }
        }
    }

    private void alkylBranch(Molecule mol, int attach, int carbons, double startX, double startY) {
        int prev = attach;
        for (int i = 0; i < carbons; i++) {
            int c = mol.addAtom(new Atom("C", startX + i * DX * 0.7, startY + (i % 2 == 0 ? 0 : DY * 0.6)));
            mol.addBond(new Bond(prev, c, Bond.SINGLE));
            prev = c;
        }
    }

    private void phenylBranch(Molecule mol, int attach, double cx, double cy) {
        int n = 6;
        int[] ring = new int[n];
        double r = 45;
        for (int i = 0; i < n; i++) {
            double ang = -Math.PI / 2 + i * 2 * Math.PI / n;
            ring[i] = mol.addAtom(new Atom("C", cx + r * Math.cos(ang), cy + DY + r * Math.sin(ang)));
        }
        for (int i = 0; i < n; i++) {
            mol.addBond(new Bond(ring[i], ring[(i + 1) % n], i % 2 == 0 ? Bond.DOUBLE : Bond.SINGLE));
        }
        mol.addBond(new Bond(attach, ring[0], Bond.SINGLE));
    }

    /** E/Z：调整双键端取代基的上下位置；R/S：在指定碳加楔形键。 */
    private void applyStereo(Molecule mol, NameSpec spec, int[] parent) {
        for (NameSpec.StereoSpec ss : spec.stereos) {
            if (ss.descriptor.equals("E") || ss.descriptor.equals("Z")) {
                arrangeDoubleBondGeometry(mol, parent, ss.locant, ss.descriptor);
            } else if (ss.descriptor.equals("R") || ss.descriptor.equals("S")) {
                markChiralWedge(mol, parent, ss.locant, ss.descriptor);
            }
        }
    }

    private void arrangeDoubleBondGeometry(Molecule mol, int[] parent, int loc, String geo) {
        if (loc < 1 || loc >= parent.length) return;
        int a = parent[loc - 1], b = parent[loc];
        // 找两端的非双键外挂原子，按 E（异侧）/Z（同侧）摆放 y
        Integer sideA = firstSideAtom(mol, a, b);
        Integer sideB = firstSideAtom(mol, b, a);
        if (sideA == null || sideB == null) return;
        double ay = mol.atoms.get(a).y;
        mol.atoms.get(sideA).y = ay - DY;
        mol.atoms.get(sideB).y = geo.equals("Z") ? ay - DY : ay + DY;
    }

    private Integer firstSideAtom(Molecule mol, int atom, int doubledOther) {
        for (int[] e : mol.adj(atom)) {
            if (e[0] == doubledOther) continue;
            return e[0];
        }
        return null;
    }

    private void markChiralWedge(Molecule mol, int[] parent, int loc, String rOrS) {
        if (loc < 1 || loc > parent.length) return;
        int c = parent[loc - 1];
        // 选一个外挂单键（优先取代基，其次末端方向）加楔形；R 用 WEDGE，S 用 DASH 的简化约定
        for (int[] e : mol.adj(c)) {
            Bond bd = mol.bonds.get(e[1]);
            if (bd.order != Bond.SINGLE) continue;
            int v = e[0];
            // 只给真正的支链/杂原子加楔，主链内键不加
            if (isMainchain(parent, v)) continue;
            bd.stereo = rOrS.equals("R") ? Bond.Stereo.WEDGE : Bond.Stereo.DASH;
            return;
        }
    }

    private boolean isMainchain(int[] parent, int atom) {
        for (int p : parent) if (p == atom) return true;
        return false;
    }
}
