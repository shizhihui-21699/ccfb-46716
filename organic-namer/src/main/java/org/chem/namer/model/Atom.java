package org.chem.namer.model;

/** 原子。element 用元素符号；h 为显式给出的氢数（-1 表示由价态自动推断）。 */
public final class Atom {
    public String element;
    /** 画布坐标，同时用于 E/Z 与 R/S 构型判定。 */
    public double x;
    public double y;
    /** 楔形键的三维符号由 bond.stereo 给出；此字段保留显式 z（一般不用）。 */
    public double z;
    /** 显式氢数；-1 = 自动。 */
    public int h = -1;
    public int charge = 0;

    public Atom() {}

    public Atom(String element, double x, double y) {
        this.element = element;
        this.x = x;
        this.y = y;
    }

    public boolean isCarbon() {
        return "C".equals(element);
    }
}
