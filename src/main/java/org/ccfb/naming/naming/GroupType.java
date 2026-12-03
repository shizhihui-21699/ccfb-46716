package org.ccfb.naming.naming;

/**
 * 特性基团（官能团）类型与 CCS 优先次序（数字越小越优先作后缀/母体）。
 * 依据中国化学会《有机化合物命名原则 2017》表 4-1 及教学解读整理。
 */
public enum GroupType {
    CARBOXYLIC_ACID(1, "羧酸", "羧基", "酸", "carboxylic acid", "carboxy"),
    SULFONIC_ACID(2, "磺酸", "磺酸基", "磺酸", "sulfonic acid", "sulfo"),
    ANHYDRIDE(3, "酸酐", null, "酸酐", "anhydride", null),
    ESTER(4, "酯", "(烃)氧羰基", "酯", "ester", "alkoxycarbonyl"),
    ACYL_HALIDE(5, "酰卤", "卤羰基", "酰卤", "acyl halide", "halocarbonyl"),
    AMIDE(6, "酰胺", "氨基羰基", "酰胺", "amide", "carbamoyl"),
    NITRILE(7, "腈", "氰基", "腈", "nitrile", "cyano"),
    ALDEHYDE(8, "醛", "甲酰基", "醛", "aldehyde", "formyl"),
    KETONE(9, "酮", "氧亚基", "酮", "ketone", "oxo"),
    ALCOHOL(10, "醇", "羟基", "醇", "alcohol", "hydroxy"),
    PHENOL(11, "酚", "羟基", "酚", "phenol", "hydroxy"),
    THIOL(12, "硫醇/硫酚", "巯基", "硫醇", "thiol", "sulfanyl"),
    AMINE(13, "胺", "氨基", "胺", "amine", "amino"),
    ETHER(14, "醚", "烃氧基", null, "ether", "alkoxy"),
    THIOETHER(15, "硫醚", "烃硫基", null, "thioether", "alkylsulfanyl"),
    HALIDE(16, "卤化物", "卤素", null, "halide", "halo"),
    NITRO(17, "硝基化合物", "硝基", null, "nitro compound", "nitro"),
    NITROSO(18, "亚硝基化合物", "亚硝基", null, "nitroso compound", "nitroso");

    public final int priority;
    public final String categoryCn;
    public final String prefixCn;   // 作前缀时的类别名（具体前缀名由命名器细化）
    public final String suffixCn;   // 作后缀时的类别词
    public final String categoryEn;
    public final String prefixEn;

    GroupType(int priority, String categoryCn, String prefixCn, String suffixCn,
              String categoryEn, String prefixEn) {
        this.priority = priority;
        this.categoryCn = categoryCn;
        this.prefixCn = prefixCn;
        this.suffixCn = suffixCn;
        this.categoryEn = categoryEn;
        this.prefixEn = prefixEn;
    }

    /** 能作为后缀的类型（醚/硫醚/卤/硝基/亚硝基只能作前缀）。 */
    public boolean canBeSuffix() { return suffixCn != null; }
}
