package org.ccfb.naming.naming;

import org.ccfb.naming.model.Atom;
import org.ccfb.naming.model.Bond;
import org.ccfb.naming.model.Element;
import org.ccfb.naming.model.Molecule;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 官能团（特性基团）模式识别。输出基团实例列表；环/链归属与母体选择由 ParentSelector 完成。
 */
public final class GroupDetector {
    private GroupDetector() {}

    public static List<FunctionalGroup> detect(Molecule m, List<List<Integer>> cycles) {
        List<FunctionalGroup> groups = new ArrayList<>();
        Set<Integer> used = new HashSet<>(); // 已被高阶基团核心占用的杂原子

        // 1) 羰基类：羧酸 / 酯 / 酰卤 / 酰胺 / 醛 / 酮
        for (Atom c : m.atoms) {
            if (!c.carbon()) continue;
            Bond doubleO = null;
            for (int[] nb : m.neighbors(c.id)) {
                Atom n = m.atom(nb[0]);
                Bond b = m.bonds.get(nb[1]);
                if ("O".equals(n.el) && b.order == 2) { doubleO = b; break; }
            }
            if (doubleO == null) continue;
            int oDouble = -1;
            for (int[] nb : m.neighbors(c.id)) {
                Bond b = m.bonds.get(nb[1]);
                if (b == doubleO) oDouble = nb[0];
            }

            // 单键邻接分类
            Integer ohO = null; Integer esterO = null; Integer esterCRoot = null;
            Integer halogenAtom = null; String halogenEl = null;
            Integer nAtom = null;
            List<Integer> carbonNeighbors = new ArrayList<>();

            for (int[] nb : m.neighbors(c.id)) {
                int nid = nb[0];
                Bond b = m.bonds.get(nb[1]);
                if (b.order == 2 && nid == oDouble) continue;
                Atom n = m.atom(nid);
                if ("O".equals(n.el) && b.order == 1) {
                    // 该 O 的其他连接
                    List<int[]> on = m.neighbors(nid);
                    int otherC = -1;
                    boolean hasOtherHeavy = false;
                    for (int[] ob : on) {
                        if (ob[0] == c.id) continue;
                        hasOtherHeavy = true;
                        if (m.atom(ob[0]).carbon()) otherC = ob[0];
                    }
                    int h = m.implicitH(n);
                    if (hasOtherHeavy && otherC >= 0 && h == 0) {
                        esterO = nid; esterCRoot = otherC;
                    } else {
                        ohO = nid; // 羧酸羟基 O（可能带 H）
                    }
                } else if (Element.isHalogen(n.el) && b.order == 1) {
                    halogenAtom = nid; halogenEl = n.el;
                } else if ("N".equals(n.el) && b.order == 1) {
                    nAtom = nid;
                } else if (n.carbon()) {
                    carbonNeighbors.add(nid);
                }
            }

            FunctionalGroup g = new FunctionalGroup();
            g.id = groups.size();
            g.keyAtom = c.id; g.carbonylO = oDouble; g.anchor = c.id;

            if (ohO != null) {
                g.type = GroupType.CARBOXYLIC_ACID;
                g.hydroxylO = ohO;
                groups.add(g);
                used.add(oDouble); used.add(ohO);
            } else if (esterO != null) {
                g.type = GroupType.ESTER;
                g.esterO = esterO; g.alkoxyRoot = esterCRoot;
                groups.add(g);
                used.add(oDouble); used.add(esterO);
            } else if (halogenAtom != null) {
                g.type = GroupType.ACYL_HALIDE;
                g.halogen = halogenAtom; g.halogenEl = halogenEl;
                groups.add(g);
                used.add(oDouble); used.add(halogenAtom);
            } else if (nAtom != null) {
                g.type = GroupType.AMIDE;
                g.nAtom = nAtom;
                for (int[] nb : m.neighbors(nAtom)) {
                    if (nb[0] == c.id) continue;
                    if (m.atom(nb[0]).carbon()) g.nCarbonSubs.add(nb[0]);
                }
                groups.add(g);
                used.add(oDouble); used.add(nAtom);
            } else if (carbonNeighbors.size() == 1 && m.implicitH(c) >= 1) {
                g.type = GroupType.ALDEHYDE;
                groups.add(g);
                used.add(oDouble);
            } else if (carbonNeighbors.size() >= 2) {
                g.type = GroupType.KETONE;
                groups.add(g);
                used.add(oDouble);
            }
            // 羰基碳本身不加入 used（它是骨架候选的一部分）
        }

        // 2) 腈 C≡N
        for (Atom c : m.atoms) {
            if (!c.carbon()) continue;
            for (int[] nb : m.neighbors(c.id)) {
                Atom n = m.atom(nb[0]);
                Bond b = m.bonds.get(nb[1]);
                if ("N".equals(n.el) && b.order == 3) {
                    FunctionalGroup g = new FunctionalGroup();
                    g.type = GroupType.NITRILE; g.id = groups.size();
                    g.keyAtom = c.id; g.anchor = c.id; g.nAtom = n.id;
                    groups.add(g);
                    used.add(n.id);
                    break;
                }
            }
        }

        // 3) 磺酸 S(=O)2(OH)-C
        for (Atom s : m.atoms) {
            if (!"S".equals(s.el)) continue;
            int doubleO = 0, ohO = -1, cRoot = -1;
            for (int[] nb : m.neighbors(s.id)) {
                Atom n = m.atom(nb[0]);
                Bond b = m.bonds.get(nb[1]);
                if ("O".equals(n.el) && b.order == 2) doubleO++;
                if ("O".equals(n.el) && b.order == 1 && m.implicitH(n) >= 1) ohO = n.id;
                if (n.carbon() && b.order == 1) cRoot = n.id;
            }
            if (doubleO >= 2 && ohO >= 0 && cRoot >= 0) {
                FunctionalGroup g = new FunctionalGroup();
                g.type = GroupType.SULFONIC_ACID; g.id = groups.size();
                g.keyAtom = s.id; g.anchor = cRoot; g.hydroxylO = ohO;
                groups.add(g);
                used.add(s.id); used.add(ohO);
            }
        }

        // 4) 硝基 / 亚硝基（N 连 O 与 C）
        for (Atom n : m.atoms) {
            if (!"N".equals(n.el)) continue;
            int oCount = 0; int cRoot = -1; int doubleO = -1;
            for (int[] nb : m.neighbors(n.id)) {
                Atom a = m.atom(nb[0]);
                Bond b = m.bonds.get(nb[1]);
                if ("O".equals(a.el)) { oCount++; if (b.order == 2) doubleO = nb[0]; }
                if (a.carbon()) cRoot = nb[0];
            }
            if (cRoot >= 0 && oCount >= 2) {
                FunctionalGroup g = new FunctionalGroup();
                g.type = GroupType.NITRO; g.id = groups.size();
                g.keyAtom = n.id; g.anchor = cRoot; g.carbonylO = doubleO;
                groups.add(g);
                used.add(n.id);
            } else if (cRoot >= 0 && oCount == 1) {
                FunctionalGroup g = new FunctionalGroup();
                g.type = GroupType.NITROSO; g.id = groups.size();
                g.keyAtom = n.id; g.anchor = cRoot;
                groups.add(g);
                used.add(n.id);
            }
        }

        // 5) 醇 / 酚（未被高阶基团占用的羟基 O）
        for (Atom o : m.atoms) {
            if (!"O".equals(o.el) || used.contains(o.id)) continue;
            List<int[]> ns = m.neighbors(o.id);
            if (ns.size() != 1) continue;
            int cid = ns.get(0)[0];
            Bond b = m.bonds.get(ns.get(0)[1]);
            if (!m.atom(cid).carbon() || b.order != 1 || m.implicitH(o) < 1) continue;
            boolean aromatic = isAromaticCarbon(m, cid, cycles);
            FunctionalGroup g = new FunctionalGroup();
            g.type = aromatic ? GroupType.PHENOL : GroupType.ALCOHOL;
            g.id = groups.size();
            g.keyAtom = o.id; g.anchor = cid; g.hydroxylO = o.id;
            groups.add(g);
            used.add(o.id);
        }

        // 6) 硫醇
        for (Atom s : m.atoms) {
            if (!"S".equals(s.el) || used.contains(s.id)) continue;
            List<int[]> ns = m.neighbors(s.id);
            if (ns.size() == 1 && m.atom(ns.get(0)[0]).carbon() && m.implicitH(s) >= 1) {
                FunctionalGroup g = new FunctionalGroup();
                g.type = GroupType.THIOL; g.id = groups.size();
                g.keyAtom = s.id; g.anchor = ns.get(0)[0];
                groups.add(g);
                used.add(s.id);
            }
        }

        // 7) 胺（未被酰胺/腈/硝基占用的 N）
        for (Atom n : m.atoms) {
            if (!"N".equals(n.el) || used.contains(n.id)) continue;
            List<Integer> cs = new ArrayList<>();
            for (int[] nb : m.neighbors(n.id)) if (m.atom(nb[0]).carbon()) cs.add(nb[0]);
            if (!cs.isEmpty()) {
                FunctionalGroup g = new FunctionalGroup();
                g.type = GroupType.AMINE; g.id = groups.size();
                g.keyAtom = n.id; g.nAtom = n.id; g.anchor = cs.get(0);
                g.nCarbonSubs = cs;
                groups.add(g);
                used.add(n.id);
            }
        }

        // 8) 醚 C–O–C / 硫醚 C–S–C
        for (Atom o : m.atoms) {
            if (used.contains(o.id)) continue;
            if (("O".equals(o.el) || "S".equals(o.el)) && m.neighbors(o.id).size() == 2) {
                int a = -1, b = -1; boolean ok = true;
                for (int[] nb : m.neighbors(o.id)) {
                    Bond bd = m.bonds.get(nb[1]);
                    if (bd.order != 1 || !m.atom(nb[0]).carbon()) { ok = false; break; }
                    if (a < 0) a = nb[0]; else b = nb[0];
                }
                if (ok && b >= 0) {
                    FunctionalGroup g = new FunctionalGroup();
                    g.type = "O".equals(o.el) ? GroupType.ETHER : GroupType.THIOETHER;
                    g.id = groups.size(); g.keyAtom = o.id;
                    g.sideRootA = a; g.sideRootB = b; g.anchor = a;
                    groups.add(g);
                    used.add(o.id);
                }
            }
        }

        // 9) 卤素
        for (Atom x : m.atoms) {
            if (!Element.isHalogen(x.el)) continue;
            for (int[] nb : m.neighbors(x.id)) {
                if (m.atom(nb[0]).carbon()) {
                    FunctionalGroup g = new FunctionalGroup();
                    g.type = GroupType.HALIDE; g.id = groups.size();
                    g.keyAtom = x.id; g.anchor = nb[0]; g.halogen = x.id; g.halogenEl = x.el;
                    groups.add(g);
                    break;
                }
            }
        }

        return groups;
    }

    /** 碳是否属于苯型芳香环（六元碳环且含 3 个双键，Kekulé 表示）。 */
    public static boolean isAromaticCarbon(Molecule m, int carbonId, List<List<Integer>> cycles) {
        for (List<Integer> cyc : cycles) {
            if (cyc.size() != 6 || !cyc.contains(carbonId)) continue;
            int doubles = 0;
            for (int i = 0; i < 6; i++) {
                int a = cyc.get(i), b = cyc.get((i + 1) % 6);
                Bond bd = m.bondBetween(a, b);
                if (bd != null && bd.order == 2) doubles++;
            }
            if (doubles == 3) return true;
        }
        return false;
    }

    /** 环是否为苯型芳香环。 */
    public static boolean isBenzeneRing(Molecule m, List<Integer> cyc) {
        if (cyc.size() != 6) return false;
        int doubles = 0;
        for (int i = 0; i < 6; i++) {
            Bond bd = m.bondBetween(cyc.get(i), cyc.get((i + 1) % 6));
            if (bd != null && bd.order == 2) doubles++;
        }
        return doubles == 3;
    }
}
