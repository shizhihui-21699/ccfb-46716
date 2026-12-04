package org.chem.namer;

import org.chem.namer.engine.NamingEngine;
import org.chem.namer.model.Atom;
import org.chem.namer.model.Bond;
import org.chem.namer.model.Molecule;

/** 手工构造分子的便捷建造器，坐标按 60 单位网格摆放。 */
public final class MolBuilder {
    private final Molecule mol = new Molecule();
    private int counter;

    public int c(double x, double y) {
        return add("C", x, y);
    }

    public int atom(String el, double x, double y) {
        return add(el, x, y);
    }

    public int add(String el, double x, double y) {
        return mol.addAtom(new Atom(el, x, y));
    }

    public void bond(int a, int b) {
        mol.addBond(new Bond(a, b, Bond.SINGLE));
    }

    public void bond(int a, int b, int order) {
        mol.addBond(new Bond(a, b, order));
    }

    public void bond(int a, int b, int order, Bond.Stereo stereo) {
        mol.addBond(new Bond(a, b, order, stereo));
    }

    public Molecule build() {
        return mol;
    }

    public NamingEngine.Result name() {
        return NamingEngine.name(mol);
    }

    /** 直链烷烃 n 个碳，横向排列。 */
    public static MolBuilder alkane(int n) {
        MolBuilder b = new MolBuilder();
        int prev = -1;
        for (int i = 0; i < n; i++) {
            int a = b.c(i * 60, 0);
            if (prev >= 0) b.bond(prev, a);
            prev = a;
        }
        return b;
    }
}
