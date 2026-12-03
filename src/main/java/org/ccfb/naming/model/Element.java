package org.ccfb.naming.model;

import java.util.Map;

/** 元素信息与常用价态。 */
public final class Element {
    private Element() {}

    private static final Map<String, Integer> ATOMIC = Map.ofEntries(
            Map.entry("H", 1), Map.entry("C", 6), Map.entry("N", 7), Map.entry("O", 8),
            Map.entry("F", 9), Map.entry("P", 15), Map.entry("S", 16), Map.entry("Cl", 17),
            Map.entry("Br", 35), Map.entry("I", 53), Map.entry("B", 5), Map.entry("Si", 14));

    /** 中文元素名（用于名称/提示）。 */
    public static String cn(String el) {
        return switch (el) {
            case "H" -> "氢"; case "C" -> "碳"; case "N" -> "氮"; case "O" -> "氧";
            case "F" -> "氟"; case "P" -> "磷"; case "S" -> "硫"; case "Cl" -> "氯";
            case "Br" -> "溴"; case "I" -> "碘"; case "B" -> "硼"; case "Si" -> "硅";
            default -> el;
        };
    }

    public static int atomicNumber(String el) {
        Integer z = ATOMIC.get(el);
        return z == null ? 0 : z;
    }

    public static boolean isHalogen(String el) {
        return "F".equals(el) || "Cl".equals(el) || "Br".equals(el) || "I".equals(el);
    }

    /** 卤素在中文名称里的单字。 */
    public static String halogenCn(String el) {
        return switch (el) {
            case "F" -> "氟"; case "Cl" -> "氯"; case "Br" -> "溴"; case "I" -> "碘";
            default -> el;
        };
    }
}
