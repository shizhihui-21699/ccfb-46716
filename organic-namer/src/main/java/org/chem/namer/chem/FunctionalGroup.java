package org.chem.namer.chem;

/**
 * 官能团（按中国化学会《有机化合物命名原则 2017》的官能团优先次序由高到低排列）。
 * 只列入本教学工具支持的基团。
 */
public enum FunctionalGroup {
    CARBOXYLIC_ACID("羧酸", "酸", "carboxylic acid", "羧基", "carboxy", 1),
    SULFONIC_ACID("磺酸", "磺酸", "sulfonic acid", "磺酸基", "sulfo", 2),
    ESTER("酯", "酯", "ester", "酯基", "alkoxycarbonyl", 3),
    ACYL_HALIDE("酰卤", "酰卤", "acyl halide", "卤甲酰基", "halocarbonyl", 4),
    AMIDE("酰胺", "酰胺", "amide", "氨基甲酰基", "carbamoyl", 5),
    NITRILE("腈", "腈", "nitrile", "氰基", "cyano", 6),
    ALDEHYDE("醛", "醛", "aldehyde", "甲酰基", "formyl", 7),
    KETONE("酮", "酮", "ketone", "氧代", "oxo", 8),
    ALCOHOL("醇", "醇", "ol", "羟基", "hydroxy", 9),
    AMINE("胺", "胺", "amine", "氨基", "amino", 10),
    ALKYNE("炔", "炔", "yne", null, null, 11),
    ALKENE("烯", "烯", "ene", null, null, 12),
    ALKANE("烷", "烷", "ane", null, null, 13);

    /** 中文类别名。 */
    public final String cnName;
    /** 中文后缀用词。 */
    public final String cnSuffix;
    /** 英文后缀用词。 */
    public final String enSuffix;
    /** 作取代基时的中文词头（null 表示不能降为取代基，如不饱和键）。 */
    public final String cnPrefix;
    /** 作取代基时的英文词头。 */
    public final String enPrefix;
    /** 优先次序，数字越小越优先。 */
    public final int rank;

    FunctionalGroup(String cnName, String cnSuffix, String enSuffix, String cnPrefix, String enPrefix, int rank) {
        this.cnName = cnName;
        this.cnSuffix = cnSuffix;
        this.enSuffix = enSuffix;
        this.cnPrefix = cnPrefix;
        this.enPrefix = enPrefix;
        this.rank = rank;
    }

    /** 该基团是否为“特征官能团”（可决定后缀，高于烃骨架）。 */
    public boolean isCharacteristic() {
        return rank <= ALKANE.rank;
    }

    /** 该基团是否占据后缀位置（含烯炔；烷为兜底）。 */
    public boolean usesSuffix() {
        return true;
    }
}
