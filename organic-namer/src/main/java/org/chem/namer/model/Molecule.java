package org.chem.namer.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 分子：原子表 + 键表，附带邻接索引。 */
public final class Molecule {
    public List<Atom> atoms = new ArrayList<>();
    public List<Bond> bonds = new ArrayList<>();

    private transient List<List<int[]>> adj; // 每项 {neighborAtomId, bondIndex}

    public int addAtom(Atom a) {
        atoms.add(a);
        adj = null;
        return atoms.size() - 1;
    }

    public int addBond(Bond b) {
        bonds.add(b);
        adj = null;
        return bonds.size() - 1;
    }

    public Bond bondBetween(int a, int b) {
        for (int[] e : adj(a)) {
            if (e[0] == b) return bonds.get(e[1]);
        }
        return null;
    }

    public int bondOrder(int a, int b) {
        Bond bd = bondBetween(a, b);
        return bd == null ? 0 : bd.order;
    }

    /** 邻接表：每项为 {邻居原子id, 键id}。 */
    public List<int[]> adj(int atomId) {
        if (adj == null) rebuildAdj();
        return adj.get(atomId);
    }

    private void rebuildAdj() {
        adj = new ArrayList<>();
        for (int i = 0; i < atoms.size(); i++) adj.add(new ArrayList<>());
        for (int i = 0; i < bonds.size(); i++) {
            Bond b = bonds.get(i);
            adj.get(b.a).add(new int[]{b.b, i});
            adj.get(b.b).add(new int[]{b.a, i});
        }
    }

    /** 原子总价键数（键级求和，氢不计入）。 */
    public int heavyValence(int atomId) {
        int v = 0;
        for (int[] e : adj(atomId)) v += bonds.get(e[1]).order;
        return v;
    }

    /** 常见中性价态，返回该元素标准价；未知返回 -1。 */
    private static int standardValence(String el, int charge) {
        if (charge != 0) return -1;
        return switch (el) {
            case "C", "Si" -> 4;
            case "N", "P" -> 3;
            case "O", "S", "Se" -> 2;
            case "F", "Cl", "Br", "I" -> 1;
            case "H" -> 1;
            default -> -1;
        };
    }

    /** 该原子连接的氢数：显式优先，否则按标准价推断。 */
    public int hydrogenCount(int atomId) {
        Atom a = atoms.get(atomId);
        if (a.h >= 0) return a.h;
        int std = standardValence(a.element, a.charge);
        if (std < 0) return 0;
        int hyd = std - heavyValence(atomId);
        return Math.max(hyd, 0);
    }

    public Molecule copy() {
        Molecule m = new Molecule();
        for (Atom a : atoms) {
            Atom c = new Atom(a.element, a.x, a.y);
            c.z = a.z;
            c.h = a.h;
            c.charge = a.charge;
            m.addAtom(c);
        }
        for (Bond b : bonds) {
            m.addBond(new Bond(b.a, b.b, b.order, b.stereo));
        }
        return m;
    }

    /** 按给定 id 映射生成副本（idMap 长度需等于本分子原子数，值为新 id，-1 表示丢弃）。 */
    public Molecule remap(int[] idMap) {
        Molecule m = new Molecule();
        for (int i = 0; i < atoms.size(); i++) {
            if (idMap[i] < 0) continue;
            Atom a = atoms.get(i);
            Atom c = new Atom(a.element, a.x, a.y);
            c.z = a.z;
            c.h = a.h;
            c.charge = a.charge;
            while (m.atoms.size() <= idMap[i]) m.addAtom(new Atom("X", 0, 0));
            m.atoms.set(idMap[i], c);
        }
        for (Bond b : bonds) {
            if (idMap[b.a] < 0 || idMap[b.b] < 0) continue;
            m.addBond(new Bond(idMap[b.a], idMap[b.b], b.order, b.stereo));
        }
        return m;
    }

    public Map<Integer, Integer> degreeMap() {
        Map<Integer, Integer> d = new HashMap<>();
        for (int i = 0; i < atoms.size(); i++) d.put(i, adj(i).size());
        return d;
    }
}
