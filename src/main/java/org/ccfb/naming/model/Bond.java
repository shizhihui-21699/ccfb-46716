package org.ccfb.naming.model;

/**
 * 化学键。order=1/2/3 对应单/双/三键。
 * stereo: none | wedge（实楔，宽端朝向观察者）| hash（虚楔，宽端远离观察者）。
 * wideEnd: 楔键宽端（立体指向端）的原子 id；-1 表示无。
 */
public class Bond {
    public static final String NONE = "none";
    public static final String WEDGE = "wedge";
    public static final String HASH = "hash";

    public int id;
    public int a, b;
    public int order = 1;
    public String stereo = NONE;
    public int wideEnd = -1;

    public Bond() {}

    public Bond(int id, int a, int b, int order) {
        this.id = id; this.a = a; this.b = b; this.order = order;
    }

    public boolean connects(int atomId) { return a == atomId || b == atomId; }

    public int other(int atomId) { return a == atomId ? b : a; }

    /** 键的两个端点中，除 atomId 外的另一端。 */
    public int otherOf(int atomId) { return a == atomId ? b : a; }

    public Bond copy() {
        Bond cp = new Bond(id, a, b, order);
        cp.stereo = stereo; cp.wideEnd = wideEnd;
        return cp;
    }
}
