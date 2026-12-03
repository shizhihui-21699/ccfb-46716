package org.ccfb.naming;

import org.ccfb.naming.cip.Cip;
import org.ccfb.naming.model.Molecule;
import org.ccfb.naming.naming.Layout;
import org.ccfb.naming.naming.NameParser;
import org.ccfb.naming.naming.NamingEngine;
import org.ccfb.naming.util.Json;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 命名引擎自检：经典命名用例 + CIP 优先级 +（后续）名称反查往返。
 * 运行: ./selftest.sh
 */
public class SelfTest {
    static int passed = 0, failed = 0;
    static List<String> failures = new ArrayList<>();

    public static void main(String[] args) {
        NamingEngine engine = new NamingEngine();

        // 1. 2-甲基丁烷
        checkName(engine, """
            {"atoms":[{"id":0,"el":"C","x":0,"y":0},{"id":1,"el":"C","x":40,"y":0},
            {"id":2,"el":"C","x":80,"y":20},{"id":3,"el":"C","x":120,"y":0},
            {"id":4,"el":"C","x":40,"y":40}],
             "bonds":[{"id":0,"a":0,"b":1,"order":1},{"id":1,"a":1,"b":2,"order":1},
             {"id":2,"a":2,"b":3,"order":1},{"id":3,"a":1,"b":4,"order":1}]}
            """, "alpha-2017", "2-甲基丁烷");

        // 2. 3-乙基-2-甲基戊烷（字母序：乙基在前）
        checkName(engine, """
            {"atoms":[{"id":0,"el":"C","x":0,"y":0},{"id":1,"el":"C","x":40,"y":0},
            {"id":2,"el":"C","x":80,"y":0},{"id":3,"el":"C","x":120,"y":0},{"id":4,"el":"C","x":160,"y":0},
            {"id":5,"el":"C","x":40,"y":40},{"id":6,"el":"C","x":80,"y":40},{"id":7,"el":"C","x":80,"y":80}],
             "bonds":[{"id":0,"a":0,"b":1,"order":1},{"id":1,"a":1,"b":2,"order":1},
             {"id":2,"a":2,"b":3,"order":1},{"id":3,"a":3,"b":4,"order":1},
             {"id":4,"a":1,"b":5,"order":1},{"id":5,"a":2,"b":6,"order":1},{"id":6,"a":6,"b":7,"order":1}]}
            """, "alpha-2017", "3-乙基-2-甲基戊烷");

        // 2b. 同结构次序规则模式 => 甲基在前（names 映射中同时给出三种排列）
        checkName(engine, """
            {"atoms":[{"id":0,"el":"C","x":0,"y":0},{"id":1,"el":"C","x":40,"y":0},
            {"id":2,"el":"C","x":80,"y":0},{"id":3,"el":"C","x":120,"y":0},{"id":4,"el":"C","x":160,"y":0},
            {"id":5,"el":"C","x":40,"y":40},{"id":6,"el":"C","x":80,"y":40},{"id":7,"el":"C","x":80,"y":80}],
             "bonds":[{"id":0,"a":0,"b":1,"order":1},{"id":1,"a":1,"b":2,"order":1},
             {"id":2,"a":2,"b":3,"order":1},{"id":3,"a":3,"b":4,"order":1},
             {"id":4,"a":1,"b":5,"order":1},{"id":5,"a":2,"b":6,"order":1},{"id":6,"a":6,"b":7,"order":1}]}
            """, "sequence-2017", "2-甲基-3-乙基戊烷");

        // 3. 2,2,4-三甲基戊烷
        checkName(engine, """
            {"atoms":[{"id":0,"el":"C","x":0,"y":0},{"id":1,"el":"C","x":40,"y":0},
            {"id":2,"el":"C","x":80,"y":0},{"id":3,"el":"C","x":120,"y":0},{"id":4,"el":"C","x":160,"y":0},
            {"id":5,"el":"C","x":40,"y":40},{"id":6,"el":"C","x":40,"y":-40},
            {"id":7,"el":"C","x":120,"y":40}],
             "bonds":[{"id":0,"a":0,"b":1,"order":1},{"id":1,"a":1,"b":2,"order":1},
             {"id":2,"a":2,"b":3,"order":1},{"id":3,"a":3,"b":4,"order":1},
             {"id":4,"a":1,"b":5,"order":1},{"id":5,"a":1,"b":6,"order":1},{"id":6,"a":3,"b":7,"order":1}]}
            """, "alpha-2017", "2,2,4-三甲基戊烷");

        // 4. 乙醇
        checkName(engine, """
            {"atoms":[{"id":0,"el":"C","x":0,"y":0},{"id":1,"el":"C","x":40,"y":0},
            {"id":2,"el":"O","x":80,"y":0}],
             "bonds":[{"id":0,"a":0,"b":1,"order":1},{"id":1,"a":1,"b":2,"order":1}]}
            """, "alpha-2017", "乙醇");

        // 5. 乙酸
        checkName(engine, """
            {"atoms":[{"id":0,"el":"C","x":80,"y":0},{"id":1,"el":"C","x":40,"y":0},
            {"id":2,"el":"O","x":120,"y":-30},{"id":3,"el":"O","x":120,"y":30}],
             "bonds":[{"id":0,"a":0,"b":1,"order":1},{"id":1,"a":0,"b":2,"order":2},{"id":2,"a":0,"b":3,"order":1}]}
            """, "alpha-2017", "乙酸");

        // 6. (E)-2-丁烯（坐标：两个甲基在双键异侧）
        checkName(engine, """
            {"atoms":[{"id":0,"el":"C","x":260,"y":250},{"id":1,"el":"C","x":300,"y":300},
            {"id":2,"el":"C","x":380,"y":300},{"id":3,"el":"C","x":420,"y":350}],
             "bonds":[{"id":0,"a":0,"b":1,"order":1},{"id":1,"a":1,"b":2,"order":2},{"id":2,"a":2,"b":3,"order":1}]}
            """, "alpha-2017", "(2E)-丁-2-烯");
        checkName(engine, """
            {"atoms":[{"id":0,"el":"C","x":260,"y":250},{"id":1,"el":"C","x":300,"y":300},
            {"id":2,"el":"C","x":380,"y":300},{"id":3,"el":"C","x":420,"y":250}],
             "bonds":[{"id":0,"a":0,"b":1,"order":1},{"id":1,"a":1,"b":2,"order":2},{"id":2,"a":2,"b":3,"order":1}]}
            """, "alpha-2017", "(2Z)-丁-2-烯");

        // 7. 环己醇
        checkName(engine, cycleMol(false, "O", 0), "alpha-2017", "环己醇");

        // 8. 乙酸乙酯
        checkName(engine, """
            {"atoms":[{"id":0,"el":"C","x":80,"y":0},{"id":1,"el":"C","x":40,"y":0},
            {"id":2,"el":"O","x":120,"y":-30},{"id":3,"el":"O","x":120,"y":30},
            {"id":4,"el":"C","x":160,"y":30},{"id":5,"el":"C","x":200,"y":30}],
             "bonds":[{"id":0,"a":0,"b":1,"order":1},{"id":1,"a":0,"b":2,"order":2},
             {"id":2,"a":0,"b":3,"order":1},{"id":3,"a":3,"b":4,"order":1},{"id":4,"a":4,"b":5,"order":1}]}
            """, "alpha-2017", "乙酸乙酯");

        // 9. N-甲基乙酰胺
        checkName(engine, """
            {"atoms":[{"id":0,"el":"C","x":80,"y":0},{"id":1,"el":"C","x":40,"y":0},
            {"id":2,"el":"O","x":120,"y":-30},{"id":3,"el":"N","x":120,"y":30},
            {"id":4,"el":"C","x":160,"y":30}],
             "bonds":[{"id":0,"a":0,"b":1,"order":1},{"id":1,"a":0,"b":2,"order":2},
             {"id":2,"a":0,"b":3,"order":1},{"id":3,"a":3,"b":4,"order":1}]}
            """, "alpha-2017", "N-甲基乙酰胺");

        // 10. 乙基环己烷（环6 > 链2 → 环母体；单取代省略 1-）
        checkName(engine, ringChainMol(), "alpha-2017", "乙基环己烷");

        // 11. 硝基苯
        checkName(engine, nitroBenzene(), "alpha-2017", "硝基苯");

        // 12. 4-硝基苯酚
        checkName(engine, paraNitrophenol(), "alpha-2017", "4-硝基苯酚");

        // 13. (2R)-2-丁醇（OH 楔键，坐标见 SelfTest 注释）
        checkName(engine, r2butanol(), "alpha-2017", "(2R)-丁-2-醇");
        // 镜像（虚键）=> S
        checkName(engine, s2butanol(), "alpha-2017", "(2S)-丁-2-醇");

        // 14. 苯甲酸（环直接连 COOH）
        checkName(engine, benzoicAcid(), "alpha-2017", "苯甲酸");

        // 15. 2-甲基丙酸
        checkName(engine, """
            {"atoms":[{"id":0,"el":"C","x":120,"y":0},{"id":1,"el":"C","x":80,"y":0},
            {"id":2,"el":"C","x":40,"y":0},{"id":3,"el":"C","x":80,"y":40},
            {"id":4,"el":"O","x":160,"y":-30},{"id":5,"el":"O","x":160,"y":30}],
             "bonds":[{"id":0,"a":0,"b":1,"order":1},{"id":1,"a":1,"b":2,"order":1},
             {"id":2,"a":1,"b":3,"order":1},{"id":3,"a":0,"b":4,"order":2},{"id":4,"a":0,"b":5,"order":1}]}
            """, "alpha-2017", "2-甲基丙酸");

        // 16. 乙酰胺
        checkName(engine, """
            {"atoms":[{"id":0,"el":"C","x":80,"y":0},{"id":1,"el":"C","x":40,"y":0},
            {"id":2,"el":"O","x":120,"y":-30},{"id":3,"el":"N","x":120,"y":30}],
             "bonds":[{"id":0,"a":0,"b":1,"order":1},{"id":1,"a":0,"b":2,"order":2},{"id":2,"a":0,"b":3,"order":1}]}
            """, "alpha-2017", "乙酰胺");

        // 17. 乙腈
        checkName(engine, """
            {"atoms":[{"id":0,"el":"C","x":80,"y":0},{"id":1,"el":"C","x":40,"y":0},
            {"id":2,"el":"N","x":120,"y":0}],
             "bonds":[{"id":0,"a":0,"b":1,"order":1},{"id":1,"a":0,"b":2,"order":3}]}
            """, "alpha-2017", "乙腈");

        // 18. 丙酮
        checkName(engine, """
            {"atoms":[{"id":0,"el":"C","x":40,"y":0},{"id":1,"el":"C","x":80,"y":0},
            {"id":2,"el":"C","x":120,"y":0},{"id":3,"el":"O","x":80,"y":-40}],
             "bonds":[{"id":0,"a":0,"b":1,"order":1},{"id":1,"a":1,"b":2,"order":1},{"id":2,"a":1,"b":3,"order":2}]}
            """, "alpha-2017", "丙-2-酮");

        // 19. 2-氯丙酸
        checkName(engine, """
            {"atoms":[{"id":0,"el":"C","x":120,"y":0},{"id":1,"el":"C","x":80,"y":0},
            {"id":2,"el":"C","x":40,"y":0},{"id":3,"el":"Cl","x":80,"y":40},
            {"id":4,"el":"O","x":160,"y":-30},{"id":5,"el":"O","x":160,"y":30}],
             "bonds":[{"id":0,"a":0,"b":1,"order":1},{"id":1,"a":1,"b":2,"order":1},
             {"id":2,"a":1,"b":3,"order":1},{"id":3,"a":0,"b":4,"order":2},{"id":4,"a":0,"b":5,"order":1}]}
            """, "alpha-2017", "2-氯丙酸");

        // 20. CIP 优先级序列（论文示例）：tBu > secBu > nBu > nPr > Et > Me
        checkCipSeries();

        // 21. 名称 → 结构 → 名称 往返闭环（CCS-2017 规范名必须原样回算）
        checkRoundTrip("2-甲基丁烷", null);
        checkRoundTrip("3-乙基-2-甲基戊烷", null);
        checkRoundTrip("2,2,4-三甲基戊烷", null);
        checkRoundTrip("乙醇", null);
        checkRoundTrip("乙酸", null);
        checkRoundTrip("(2E)-丁-2-烯", null);
        checkRoundTrip("(2Z)-丁-2-烯", null);
        checkRoundTrip("环己醇", null);
        checkRoundTrip("乙酸乙酯", null);
        checkRoundTrip("N-甲基乙酰胺", null);
        checkRoundTrip("乙基环己烷", null);
        checkRoundTrip("硝基苯", null);
        checkRoundTrip("4-硝基苯酚", null);
        checkRoundTrip("(2R)-丁-2-醇", null);
        checkRoundTrip("(2S)-丁-2-醇", null);
        checkRoundTrip("(2E,4Z)-己-2,4-二烯", null);
        checkRoundTrip("(2E,4E)-己-2,4-二烯", null);
        checkRoundTrip("苯甲酸", null);
        checkRoundTrip("2-甲基丙酸", null);
        checkRoundTrip("乙酰胺", null);
        checkRoundTrip("乙腈", null);
        checkRoundTrip("丙-2-酮", null);
        checkRoundTrip("2-氯丙酸", null);
        checkRoundTrip("乙烷-1,2-二醇", null);
        checkRoundTrip("丙烷-1,2,3-三醇", null);
        checkRoundTrip("N,N-二甲基乙酰胺", null);
        checkRoundTrip("乙酸甲酯", null);
        checkRoundTrip("乙酰氯", null);
        checkRoundTrip("乙胺", null);
        checkRoundTrip("苯酚", null);
        checkRoundTrip("苯胺", null);
        checkRoundTrip("苯甲醛", null);
        checkRoundTrip("环己烷甲酸", null);
        // 教材/异序写法 → 规范名
        checkRoundTrip("2-甲基-3-乙基戊烷", "3-乙基-2-甲基戊烷");
        checkRoundTrip("(E)-2-丁烯", "(2E)-丁-2-烯");
        checkRoundTrip("(R)-2-丁醇", "(2R)-丁-2-醇");
        checkRoundTrip("(S)-2-丁醇", "(2S)-丁-2-醇");
        checkRoundTrip("2-丁酮", "丁-2-酮");
        checkRoundTrip("丙酮", "丙-2-酮");
        checkRoundTrip("1,2-乙二醇", "乙烷-1,2-二醇");
        checkRoundTrip("异丙基苯", "(1-甲基乙基)苯");
        checkRoundTrip("甲苯", "甲基苯");

        System.out.println("\n================ SelfTest ================");
        System.out.println("PASS=" + passed + "  FAIL=" + failed);
        if (!failures.isEmpty()) {
            System.out.println("---- 失败明细 ----");
            for (String f : failures) System.out.println(f);
            System.exit(1);
        }
    }

    // ---------------- 辅助 ----------------

    static void checkName(NamingEngine engine, String json, String key, String expect) {
        checkNameMode(engine, json, "alpha", key, expect);
    }

    static void checkNameMode(NamingEngine engine, String json, String mode, String key, String expect) {
        try {
            Molecule m = Molecule.fromJson(Json.parseObj(json));
            Map<String, Object> r = engine.name(m, mode, "2017");
            if (!Boolean.TRUE.equals(r.get("ok"))) {
                fail("名称用例", expect, "引擎返回错误: " + r.get("error"));
                return;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> names = (Map<String, Object>) r.get("names");
            String actual = String.valueOf(names.get(key));
            if (expect.equals(actual)) { passed++; System.out.println("  ✓ " + expect); }
            else fail("名称用例", expect, "实际[" + key + "]=" + actual + "  | 全部=" + names);
        } catch (Throwable t) {
            fail("名称用例", expect, "异常 " + t);
            t.printStackTrace();
        }
    }

    static void checkRoundTrip(String name, String expectCanonical) {
        try {
            NameParser.Parsed p = NameParser.parse(name);
            Layout.layoutFromName(p.molecule, p.ezHints, p.rsHints, p.skeletonOrder, p.skeletonRing);
            Map<String, Object> r = new NamingEngine().name(p.molecule, "alpha", "2017");
            if (!Boolean.TRUE.equals(r.get("ok"))) {
                fail("往返", name, "命名失败: " + r.get("error"));
                return;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> names = (Map<String, Object>) r.get("names");
            String canon = String.valueOf(names.get("alpha-2017"));
            String expect = expectCanonical == null ? name : expectCanonical;
            if (expect.equals(canon)) { passed++; System.out.println("  ✓ 往返 《" + name + "》 → " + canon); }
            else fail("往返", name, "期望《" + expect + "》实际《" + canon + "》 warnings=" + r.get("warnings"));
        } catch (Throwable t) {
            fail("往返", name, "解析/布局异常: " + t);
        }
    }

    static void checkCipSeries() {
        // 构造一个中心碳，连接 6 个配体根（用独立分子片段比较两两）
        // 直接用多个小分子测 compareRoots：以“配体根 + 其延伸”建图，blocked 设为不存在的中心 -1 不行，
        // 这里构造带虚拟中心 id=0 的分子。
        // tBu: center0-C1(连 C2,C3,C4)
        // secBu: center5-C6(连 C7(methyl), C8(CH2)-C9)
        // nBu: center10-C11-C12-C13-C14
        // nPr: center15-C16-C17-C18
        // Et: center19-C20-C21
        // Me: center22-C23
        Molecule m = new Molecule();
        int[] centers = {0, 5, 10, 15, 19, 22};
        // 简化：逐个建独立配体分子（root 为首个碳，blocked=-1，签名不回走问题：根的邻居不含中心即可）
        Molecule tBu = ligand("C", new int[][]{{1, 2}, {1, 3}, {1, 4}},
                new String[]{"C", "C", "C", "C"}); // 0 root? 见下
        // 用 DSL 更直观：
        Molecule tbu = buildLigand(new String[]{"C", "C", "C", "C"}, new int[][]{{0, 1}, {0, 2}, {0, 3}});
        Molecule secbu = buildLigand(new String[]{"C", "C", "C", "C"}, new int[][]{{0, 1}, {0, 2}, {2, 3}});
        Molecule nbu = buildLigand(new String[]{"C", "C", "C", "C"}, new int[][]{{0, 1}, {1, 2}, {2, 3}});
        Molecule npr = buildLigand(new String[]{"C", "C", "C"}, new int[][]{{0, 1}, {1, 2}});
        Molecule et = buildLigand(new String[]{"C", "C"}, new int[][]{{0, 1}});
        Molecule me = buildLigand(new String[]{"C"}, new int[][]{});
        Molecule[] series = {tbu, secbu, nbu, npr, et, me};
        String[] labels = {"tBu", "secBu", "nBu", "nPr", "Et", "Me"};
        boolean ok = true;
        for (int i = 0; i < series.length - 1; i++) {
            int c = Cip.compareRoots(series[i], 0, -1, series[i + 1], 0, -1);
            if (c >= 0) { ok = false; System.out.println("  ✗ CIP " + labels[i] + " 应优于 " + labels[i + 1] + " (cmp=" + c + ")"); }
        }
        // 论文其他对：–C≡CH > –CH=CH2；–CH=CHCH3 > –CH(CH3)2；–CHO > –CH2OH
        Molecule ethynyl = buildLigand(new String[]{"C", "C"}, new int[][]{}, new int[][]{{0, 1, 3}});
        Molecule vinyl = buildLigand(new String[]{"C", "C"}, new int[][]{}, new int[][]{{0, 1, 2}});
        Molecule propenyl = buildLigand(new String[]{"C", "C", "C"}, new int[][]{{1, 2}}, new int[][]{{0, 1, 2}});
        Molecule ipr = buildLigand(new String[]{"C", "C", "C"}, new int[][]{{0, 1}, {0, 2}});
        Molecule cho = buildLigand(new String[]{"C", "O", "O"}, new int[][]{{0, 1}}, new int[][]{{0, 2, 2}});
        Molecule ch2oh = buildLigand(new String[]{"C", "O"}, new int[][]{{0, 1}});
        if (Cip.compareRoots(ethynyl, 0, -1, vinyl, 0, -1) >= 0) { ok = false; System.out.println("  ✗ CIP C≡CH 应 > CH=CH2"); }
        if (Cip.compareRoots(propenyl, 0, -1, ipr, 0, -1) >= 0) { ok = false; System.out.println("  ✗ CIP CH=CHCH3 应 > CH(CH3)2"); }
        if (Cip.compareRoots(cho, 0, -1, ch2oh, 0, -1) >= 0) { ok = false; System.out.println("  ✗ CIP CHO 应 > CH2OH"); }
        if (ok) { passed++; System.out.println("  ✓ CIP 优先级序列全部符合"); }
        else fail("CIP 序列", "论文示例次序", "见上");
    }

    /** 建配体分子：元素数组 + 单键边 [a,b] + 多重边 [a,b,order]。root 固定 id=0。 */
    static Molecule buildLigand(String[] els, int[][] single, int[][] multi) {
        Molecule m = new Molecule();
        for (int i = 0; i < els.length; i++) m.addAtom(els[i], i * 50, 0);
        for (int[] e : single) m.addBond(e[0], e[1], 1);
        if (multi != null) for (int[] e : multi) m.addBond(e[0], e[1], e.length > 2 ? e[2] : 1);
        return m;
    }

    static Molecule buildLigand(String[] els, int[][] single) { return buildLigand(els, single, null); }

    static Molecule ligand(String rootEl, int[][] edges, String[] els) { return null; }

    // ---------------- 分子夹具 ----------------

    static String cycleMol(boolean benzene, String extraEl, int attachRingAtom) {
        StringBuilder sb = new StringBuilder("{\"atoms\":[");
        for (int i = 0; i < 6; i++) {
            double ang = Math.toRadians(60 * i - 90);
            double x = 300 + 70 * Math.cos(ang), y = 300 + 70 * Math.sin(ang);
            if (i > 0) sb.append(',');
            sb.append("{\"id\":").append(i).append(",\"el\":\"C\",\"x\":").append((int) x).append(",\"y\":").append((int) y).append('}');
        }
        sb.append(",{\"id\":6,\"el\":\"").append(extraEl).append("\",\"x\":300,\"y\":200}]");
        sb.append(",\"bonds\":[");
        for (int i = 0; i < 6; i++) {
            if (i > 0) sb.append(',');
            int order = benzene && i % 2 == 0 ? 2 : 1;
            sb.append("{\"id\":").append(i).append(",\"a\":").append(i).append(",\"b\":").append((i + 1) % 6)
              .append(",\"order\":").append(order).append('}');
        }
        sb.append(",{\"id\":6,\"a\":").append(attachRingAtom).append(",\"b\":6,\"order\":1}]}");
        return sb.toString();
    }

    static String ringChainMol() {
        // 环己烷 + 乙基（环原子0 连 6(CH2)-7(CH3)）
        StringBuilder sb = new StringBuilder("{\"atoms\":[");
        for (int i = 0; i < 6; i++) {
            double ang = Math.toRadians(60 * i - 90);
            double x = 300 + 70 * Math.cos(ang), y = 300 + 70 * Math.sin(ang);
            if (i > 0) sb.append(',');
            sb.append("{\"id\":").append(i).append(",\"el\":\"C\",\"x\":").append((int) x).append(",\"y\":").append((int) y).append('}');
        }
        sb.append(",{\"id\":6,\"el\":\"C\",\"x\":300,\"y\":180},{\"id\":7,\"el\":\"C\",\"x\":340,\"y\":140}]");
        sb.append(",\"bonds\":[");
        for (int i = 0; i < 6; i++) {
            if (i > 0) sb.append(',');
            sb.append("{\"id\":").append(i).append(",\"a\":").append(i).append(",\"b\":").append((i + 1) % 6).append(",\"order\":1}");
        }
        sb.append(",{\"id\":6,\"a\":0,\"b\":6,\"order\":1},{\"id\":7,\"a\":6,\"b\":7,\"order\":1}]}");
        return sb.toString();
    }

    static String nitroBenzene() {
        // 苯环 + 硝基 N(7) 连 O8(双) O9(单)；原子行约定 {元素,id,x,y}
        return cycleWithSubstituents(new String[][]{
                {"", "6", "N", "300", "190"},
                {"", "7", "O", "250", "150"},
                {"", "8", "O", "350", "150"}},
                new int[][]{{0, 6, 1}, {6, 7, 2}, {6, 8, 1}});
    }

    static String paraNitrophenol() {
        // OH 在环原子0（O6），硝基在环原子3（N7-O8,O9）
        return """
            {"atoms":[
            {"id":0,"el":"C","x":300,"y":230},{"id":1,"el":"C","x":361,"y":265},
            {"id":2,"el":"C","x":361,"y":335},{"id":3,"el":"C","x":300,"y":370},
            {"id":4,"el":"C","x":239,"y":335},{"id":5,"el":"C","x":239,"y":265},
            {"id":6,"el":"O","x":300,"y":170},
            {"id":7,"el":"N","x":300,"y":430},{"id":8,"el":"O","x":250,"y":470},
            {"id":9,"el":"O","x":350,"y":470}],
             "bonds":[
             {"id":0,"a":0,"b":1,"order":2},{"id":1,"a":1,"b":2,"order":1},
             {"id":2,"a":2,"b":3,"order":2},{"id":3,"a":3,"b":4,"order":1},
             {"id":4,"a":4,"b":5,"order":2},{"id":5,"a":5,"b":0,"order":1},
             {"id":6,"a":0,"b":6,"order":1},
             {"id":7,"a":3,"b":7,"order":1},{"id":8,"a":7,"b":8,"order":2},
             {"id":9,"a":7,"b":9,"order":1}]}
            """;
    }

    static String benzoicAcid() {
        // 苯环原子0 直接连羧基 C6(=O7)-O8
        return """
            {"atoms":[
            {"id":0,"el":"C","x":300,"y":230},{"id":1,"el":"C","x":361,"y":265},
            {"id":2,"el":"C","x":361,"y":335},{"id":3,"el":"C","x":300,"y":370},
            {"id":4,"el":"C","x":239,"y":335},{"id":5,"el":"C","x":239,"y":265},
            {"id":6,"el":"C","x":300,"y":150},{"id":7,"el":"O","x":250,"y":110},
            {"id":8,"el":"O","x":350,"y":110}],
             "bonds":[
             {"id":0,"a":0,"b":1,"order":2},{"id":1,"a":1,"b":2,"order":1},
             {"id":2,"a":2,"b":3,"order":2},{"id":3,"a":3,"b":4,"order":1},
             {"id":4,"a":4,"b":5,"order":2},{"id":5,"a":5,"b":0,"order":1},
             {"id":6,"a":0,"b":6,"order":1},{"id":7,"a":6,"b":7,"order":2},
             {"id":8,"a":6,"b":8,"order":1}]}
            """;
    }

    static String r2butanol() {
        // C0-C1*(OH wedge)-C2-C3；OH 在 C1 上方，楔键宽端 O4
        return """
            {"atoms":[
            {"id":0,"el":"C","x":120,"y":300},{"id":1,"el":"C","x":200,"y":300},
            {"id":2,"el":"C","x":280,"y":260},{"id":3,"el":"C","x":360,"y":300},
            {"id":4,"el":"O","x":200,"y":180}],
             "bonds":[
             {"id":0,"a":0,"b":1,"order":1},{"id":1,"a":1,"b":2,"order":1},
             {"id":2,"a":2,"b":3,"order":1},
             {"id":3,"a":1,"b":4,"order":1,"stereo":"wedge","wideEnd":4}]}
            """;
    }

    static String s2butanol() {
        return r2butanol().replace("\"stereo\":\"wedge\",\"wideEnd\":4", "\"stereo\":\"hash\",\"wideEnd\":4");
    }

    /** 苯环（Kekulé）+ 额外原子与边（仅用于硝基苯等）。 */
    static String cycleWithSubstituents(String[][] atoms, int[][] extraBonds) {
        StringBuilder sb = new StringBuilder("{\"atoms\":[");
        for (int i = 0; i < 6; i++) {
            double ang = Math.toRadians(60 * i - 90);
            double x = 300 + 70 * Math.cos(ang), y = 300 + 70 * Math.sin(ang);
            if (i > 0) sb.append(',');
            sb.append("{\"id\":").append(i).append(",\"el\":\"C\",\"x\":").append((int) x).append(",\"y\":").append((int) y).append('}');
        }
        for (String[] a : atoms) {
            sb.append(",{\"id\":").append(a[1]).append(",\"el\":\"").append(a[2])
              .append("\",\"x\":").append(a[3]).append(",\"y\":").append(a[4]).append('}');
        }
        sb.append("],\"bonds\":[");
        int bid = 0;
        for (int i = 0; i < 6; i++) {
            if (bid > 0) sb.append(',');
            int order = i % 2 == 0 ? 2 : 1;
            sb.append("{\"id\":").append(bid++).append(",\"a\":").append(i).append(",\"b\":").append((i + 1) % 6)
              .append(",\"order\":").append(order).append('}');
        }
        for (int[] e : extraBonds) {
            sb.append(",{\"id\":").append(bid++).append(",\"a\":").append(e[0]).append(",\"b\":").append(e[1])
              .append(",\"order\":").append(e[2]).append('}');
        }
        sb.append("]}");
        return sb.toString();
    }

    static void fail(String suite, String expect, String detail) {
        failed++;
        String f = "[FAIL] " + suite + " 期望《" + expect + "》: " + detail;
        failures.add(f);
        System.out.println("  ✗ " + f);
    }
}
