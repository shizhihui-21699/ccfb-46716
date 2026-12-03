package org.ccfb.naming.naming;

/** 一个前缀（取代基）条目：名称、排序键、所连母体位次（N-取代用 nLocant）。 */
public class PrefixItem {
    public int loc = -1;          // 母体碳骨架位次；N-取代时为 -1
    public boolean nLocant;       // 是否为后缀杂原子（N）上的取代基
    public String cn;             // 中文名称（不含位次前缀），如 乙基 / 1-甲基乙基 / 氯 / 甲氧基
    public String en;             // 英文基础名，如 ethyl / 1-methylethyl / chloro / methoxy
    public String alphaKey;       // 英文字母序排序键（去位次数字，保留内部 di/tri）
    public String pinyinKey;      // 拼音排序键
    public boolean complex;       // 名称内部含位次/连字符，组装时需加括号
    public int cipRoot = -1;      // 次序规则排序用配体首原子
    public int cipBlocked = -1;   // 排序时不回走的原子（母体连接原子）
    public String sourceType;     // 来源类型（调试/推理展示）

    public PrefixItem() {}

    public PrefixItem(String cn, String en, String alphaKey, boolean complex, int cipRoot, int cipBlocked, String sourceType) {
        this.cn = cn;
        this.en = en;
        this.alphaKey = alphaKey == null ? en.toLowerCase().replaceAll("[0-9\\-]", "") : alphaKey;
        this.pinyinKey = Chinese.pinyinKey(cn);
        this.complex = complex;
        this.cipRoot = cipRoot;
        this.cipBlocked = cipBlocked;
        this.sourceType = sourceType;
    }

    /** 组装成名称中的一个块（不含分组倍数），如 "3-乙基" / "3-(1-甲基乙基)" / "N-甲基" / "N,N-二甲基"。 */
    public String blockCn(String locText, int multiplier) {
        String mult = Chinese.multiplier(multiplier);
        String name = complex ? "(" + cn + ")" : cn;
        return locText + "-" + mult + name;
    }
}
