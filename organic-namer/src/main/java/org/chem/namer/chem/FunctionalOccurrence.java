package org.chem.namer.chem;

import java.util.ArrayList;
import java.util.List;

/** 一次官能团检出：锚点原子、属于该基团的杂原子/碳原子，以及特殊侧链（酯的烷氧基、胺的 N-烷基）。 */
public final class FunctionalOccurrence {
    public FunctionalGroup group;
    /** 主锚点：羰基碳 / 羟基所连碳 / 氰基碳 / 烯炔键的较低编号端（检测期先存一端）。 */
    public int anchor;
    /** 该基团中必须纳入母体骨架的碳。 */
    public List<Integer> skeletonCarbons = new ArrayList<>();
    /** 该基团包含的杂原子（命名母体时不作为取代基处理）。 */
    public List<Integer> heteroAtoms = new ArrayList<>();
    /** 烯/炔键 id（仅 ALKENE/ALKYNE 用）。 */
    public int bondId = -1;
    /** 酯：烷氧基所连烷基的根碳；酰胺/胺：N 上取代碳列表。 */
    public List<Integer> sideRoots = new ArrayList<>();

    public FunctionalOccurrence(FunctionalGroup group, int anchor) {
        this.group = group;
        this.anchor = anchor;
    }
}
