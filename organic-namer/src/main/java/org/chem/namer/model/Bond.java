package org.chem.namer.model;

/** 化学键。order 为键级；stereo 仅对单键有效，表示楔形立体信息。 */
public final class Bond {
    public static final int SINGLE = 1;
    public static final int DOUBLE = 2;
    public static final int TRIPLE = 3;

    public enum Stereo { NONE, WEDGE, DASH }

    public int a;
    public int b;
    public int order;
    public Stereo stereo = Stereo.NONE;

    public Bond() {}

    public Bond(int a, int b, int order) {
        this.a = a;
        this.b = b;
        this.order = order;
    }

    public Bond(int a, int b, int order, Stereo stereo) {
        this(a, b, order);
        this.stereo = stereo;
    }

    public int other(int atomId) {
        return atomId == a ? b : a;
    }
}
