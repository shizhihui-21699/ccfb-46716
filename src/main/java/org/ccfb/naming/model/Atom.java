package org.ccfb.naming.model;

/** 分子中的一个原子（画布节点）。坐标为 SVG 用户坐标（y 向下）。 */
public class Atom {
    public int id;
    public String el = "C";
    public double x, y;
    /** 强制指定的隐式氢数；null 表示按价态自动计算。 */
    public Integer h;
    /** 形式电荷（本工具主要用于硝基 N+/O-）。 */
    public int charge;

    public Atom() {}

    public Atom(int id, String el, double x, double y) {
        this.id = id; this.el = el; this.x = x; this.y = y;
    }

    public int z() { return Element.atomicNumber(el); }
    public boolean carbon() { return "C".equals(el); }
    public boolean hydrogen() { return "H".equals(el); }

    public Atom copy() {
        Atom a = new Atom(id, el, x, y);
        a.h = h; a.charge = charge;
        return a;
    }
}
