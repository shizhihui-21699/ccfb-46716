package org.ccfb.naming.naming;

import java.util.ArrayList;
import java.util.List;

/** 检测到的一个特性基团实例。 */
public class FunctionalGroup {
    public GroupType type;
    public int id;

    /** 基团核心原子：羰基碳 / 磺基硫 / 羟基氧 / 胺氮 / 硝基氮 / 卤素原子 等。 */
    public int keyAtom = -1;
    /** 与母体骨架相连的锚点原子（碳骨架上的位置由它确定位次）。 */
    public int anchor = -1;

    /** 酰基类：羰基氧。 */
    public int carbonylO = -1;
    /** 羧酸/磺酸的羟基氧。 */
    public int hydroxylO = -1;
    /** 酯的单键氧与醇侧碳根。 */
    public int esterO = -1;
    public int alkoxyRoot = -1;
    /** 酰卤的卤素原子。 */
    public int halogen = -1;
    public String halogenEl;
    /** 酰胺/胺的氮原子及其上的碳取代基根（N-取代）。 */
    public int nAtom = -1;
    public List<Integer> nCarbonSubs = new ArrayList<>();
    /** 醚/硫醚两侧碳根。 */
    public int sideRootA = -1, sideRootB = -1;

    /** 对连在环上的羧酸/醛/腈/酰衍生物：官能碳在环外，ringAnchor 为环上连接原子。 */
    public boolean ringAppended = false;
    public int ringAnchor = -1;

    public String labelCn() {
        return switch (type) {
            case CARBOXYLIC_ACID -> "羧基 –COOH";
            case SULFONIC_ACID -> "磺酸基 –SO₃H";
            case ESTER -> "酯基 –COOR";
            case ACYL_HALIDE -> "酰卤 –COX";
            case AMIDE -> "酰胺 –CONH₂";
            case NITRILE -> "氰基 –C≡N";
            case ALDEHYDE -> "醛基 –CHO";
            case KETONE -> "酮基 >C=O";
            case ALCOHOL -> "羟基 –OH（醇）";
            case PHENOL -> "羟基 –OH（酚）";
            case THIOL -> "巯基 –SH";
            case AMINE -> "氨基 –NH₂/–NHR/–NR₂";
            case ETHER -> "醚键 C–O–C";
            case THIOETHER -> "硫醚 C–S–C";
            case HALIDE -> "卤素 –" + halogenEl;
            case NITRO -> "硝基 –NO₂";
            case NITROSO -> "亚硝基 –NO";
            default -> type.categoryCn;
        };
    }
}
