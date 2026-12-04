package org.chem.namer;

import org.chem.namer.engine.NamingEngine;
import org.chem.namer.model.Bond;
import org.chem.namer.model.Molecule;

import java.util.ArrayList;
import java.util.List;

/** 命名引擎测试：覆盖主链选择、环链取舍、官能团优先、编号、立体化学等规则。 */
public final class NamingTests {

    private record Case(String label, Molecule mol, String expectCn, String expectEn) {}

    private static final List<Case> cases = new ArrayList<>();

    public static void main(String[] args) {
        buildCases();
        int pass = 0;
        for (Case c : cases) {
            NamingEngine.Result r;
            try {
                r = NamingEngine.name(c.mol);
            } catch (Exception e) {
                System.out.println("✗ " + c.label + "  抛异常: " + e);
                continue;
            }
            boolean okCn = r.cnTraditional.contains(c.expectCn) || r.cn2017.contains(c.expectCn);
            boolean okEn = r.english.toLowerCase().replace(" ", "")
                    .contains(c.expectEn.toLowerCase().replace(" ", ""));
            if (okCn && okEn) {
                pass++;
                System.out.println("✓ " + c.label + "  =>  " + r.cn2017 + " / " + r.english);
            } else {
                System.out.println("✗ " + c.label);
                System.out.println("    期望含: " + c.expectCn + "  |  " + c.expectEn);
                System.out.println("    实际  : " + r.cn2017 + "  |  " + r.english);
                if (!okCn) System.out.println("    (传统式: " + r.cnTraditional + ")");
            }
        }
        System.out.println("\n通过 " + pass + "/" + cases.size());
    }

    private static void buildCases() {
        // 1. 丁烷
        cases.add(new Case("丁烷", MolBuilder.alkane(4).build(), "丁烷", "butane"));
        // 2. 2-甲基丙烷（异丁烷）
        {
            MolBuilder b = new MolBuilder();
            int c0 = b.c(0, 0), c1 = b.c(60, 0), c2 = b.c(120, 0), c3 = b.c(60, 60);
            b.bond(c0, c1); b.bond(c1, c2); b.bond(c1, c3);
            cases.add(new Case("2-甲基丙烷", b.build(), "2-甲基丙烷", "2-methylpropane"));
        }
        // 3. 2,3-二甲基丁烷
        {
            MolBuilder b = new MolBuilder();
            int c0 = b.c(0, 0), c1 = b.c(60, 0), c2 = b.c(120, 0), c3 = b.c(180, 0);
            int m1 = b.c(60, 60), m2 = b.c(120, 60);
            b.bond(c0, c1); b.bond(c1, c2); b.bond(c2, c3); b.bond(c1, m1); b.bond(c2, m2);
            cases.add(new Case("2,3-二甲基丁烷", b.build(), "2,3-二甲基丁烷", "2,3-dimethylbutane"));
        }
        // 4. 乙醇
        {
            MolBuilder b = new MolBuilder();
            int c1 = b.c(0, 0), c2 = b.c(60, 0), o = b.atom("O", 120, 0);
            b.bond(c1, c2); b.bond(c2, o);
            cases.add(new Case("乙醇", b.build(), "乙醇", "ethanol"));
        }
        // 5. 2-丁醇
        {
            MolBuilder b = new MolBuilder();
            int c1 = b.c(0, 0), c2 = b.c(60, 0), c3 = b.c(120, 0), c4 = b.c(180, 0);
            int o = b.atom("O", 60, 60);
            b.bond(c1, c2); b.bond(c2, c3); b.bond(c3, c4); b.bond(c2, o);
            cases.add(new Case("2-丁醇", b.build(), "丁", "butan-2-ol"));
        }
        // 6. 乙酸
        {
            MolBuilder b = new MolBuilder();
            int methyl = b.c(0, 0), co = b.c(60, 0), od = b.atom("O", 120, -40), oh = b.atom("O", 120, 40);
            b.bond(methyl, co); b.bond(co, od, Bond.DOUBLE); b.bond(co, oh);
            cases.add(new Case("乙酸", b.build(), "乙酸", "ethanoic acid"));
        }
        // 7. 丙醛
        {
            MolBuilder b = new MolBuilder();
            int c1 = b.c(0, 0), c2 = b.c(60, 0), c3 = b.c(120, 0), o = b.atom("O", 180, -40);
            b.bond(c1, c2); b.bond(c2, c3); b.bond(c3, o, Bond.DOUBLE);
            cases.add(new Case("丙醛", b.build(), "丙醛", "propanal"));
        }
        // 8. 2-丁酮
        {
            MolBuilder b = new MolBuilder();
            int c1 = b.c(0, 0), c2 = b.c(60, 0), c3 = b.c(120, 0), c4 = b.c(180, 0), o = b.atom("O", 120, 60);
            b.bond(c1, c2); b.bond(c2, c3); b.bond(c3, c4); b.bond(c3, o, Bond.DOUBLE);
            cases.add(new Case("2-丁酮", b.build(), "丁", "butan-2-one"));
        }
        // 9. 1-丁烯
        {
            MolBuilder b = new MolBuilder();
            int c1 = b.c(0, 0), c2 = b.c(60, 0), c3 = b.c(120, 0), c4 = b.c(180, 0);
            b.bond(c1, c2, Bond.DOUBLE); b.bond(c2, c3); b.bond(c3, c4);
            cases.add(new Case("1-丁烯", b.build(), "丁", "but-1-ene"));
        }
        // 10. 2-丁炔
        {
            MolBuilder b = new MolBuilder();
            int c1 = b.c(0, 0), c2 = b.c(60, 0), c3 = b.c(120, 0), c4 = b.c(180, 0);
            b.bond(c1, c2); b.bond(c2, c3, Bond.TRIPLE); b.bond(c3, c4);
            cases.add(new Case("2-丁炔", b.build(), "丁", "but-2-yne"));
        }
        // 11. 氯乙烷
        {
            MolBuilder b = new MolBuilder();
            int c1 = b.c(0, 0), c2 = b.c(60, 0), cl = b.atom("Cl", 120, 0);
            b.bond(c1, c2); b.bond(c2, cl);
            cases.add(new Case("氯乙烷", b.build(), "氯乙烷", "chloroethane"));
        }
        // 12. 环己烷（六元环）
        {
            MolBuilder b = new MolBuilder();
            int[] ring = new int[6];
            for (int i = 0; i < 6; i++) ring[i] = b.c(Math.cos(i * Math.PI / 3) * 80, Math.sin(i * Math.PI / 3) * 80);
            for (int i = 0; i < 6; i++) b.bond(ring[i], ring[(i + 1) % 6]);
            cases.add(new Case("环己烷", b.build(), "环己烷", "cyclohexane"));
        }
        // 13. 甲基环己烷（环 6 碳 > 链 1 碳，环为母体）
        {
            MolBuilder b = new MolBuilder();
            int[] ring = new int[6];
            for (int i = 0; i < 6; i++) ring[i] = b.c(100 + Math.cos(i * Math.PI / 3) * 80, Math.sin(i * Math.PI / 3) * 80);
            for (int i = 0; i < 6; i++) b.bond(ring[i], ring[(i + 1) % 6]);
            int m = b.c(100, -120);
            b.bond(ring[0], m);
            cases.add(new Case("甲基环己烷", b.build(), "甲基环己烷", "methylcyclohexane"));        }
        // 14. 环丙基己烷（链 6 碳 > 环 3 碳，链为母体）
        {
            MolBuilder b = new MolBuilder();
            int[] ring = new int[3];
            for (int i = 0; i < 3; i++) ring[i] = b.c(Math.cos(i * 2 * Math.PI / 3) * 50 - 100, Math.sin(i * 2 * Math.PI / 3) * 50);
            for (int i = 0; i < 3; i++) b.bond(ring[i], ring[(i + 1) % 3]);
            int prev = ring[0];
            for (int i = 0; i < 6; i++) {
                int c = b.c(i * 50, 100);
                b.bond(prev, c);
                prev = c;
            }
            cases.add(new Case("环丙基己烷", b.build(), "环丙基己烷", "cyclopropylhexane"));
        }
        // 15. 苯
        {
            MolBuilder b = new MolBuilder();
            int[] ring = new int[6];
            for (int i = 0; i < 6; i++) ring[i] = b.c(Math.cos(i * Math.PI / 3) * 80, Math.sin(i * Math.PI / 3) * 80);
            for (int i = 0; i < 6; i++) b.bond(ring[i], ring[(i + 1) % 6], i % 2 == 0 ? Bond.DOUBLE : Bond.SINGLE);
            cases.add(new Case("苯", b.build(), "苯", "benzene"));
        }
        // 16. 乙苯（苯为母体）
        {
            MolBuilder b = new MolBuilder();
            int[] ring = new int[6];
            for (int i = 0; i < 6; i++) ring[i] = b.c(100 + Math.cos(i * Math.PI / 3) * 80, Math.sin(i * Math.PI / 3) * 80);
            for (int i = 0; i < 6; i++) b.bond(ring[i], ring[(i + 1) % 6], i % 2 == 0 ? Bond.DOUBLE : Bond.SINGLE);
            int e1 = b.c(100, -120), e2 = b.c(100, -180);
            b.bond(ring[0], e1); b.bond(e1, e2);
            cases.add(new Case("乙苯", b.build(), "乙基苯", "ethylbenzene"));
        }
        // 17. 3-苯基丙酸（官能团在链上，链为母体，苯为取代基）
        {
            MolBuilder b = new MolBuilder();
            int co = b.c(0, 0), c2 = b.c(60, 0), c3 = b.c(120, 0);
            int od = b.atom("O", -40, -40), oh = b.atom("O", -40, 40);
            b.bond(co, od, Bond.DOUBLE); b.bond(co, oh);
            b.bond(co, c2); b.bond(c2, c3);
            int[] ring = new int[6];
            for (int i = 0; i < 6; i++) ring[i] = b.c(200 + Math.cos(i * Math.PI / 3) * 60, Math.sin(i * Math.PI / 3) * 60);
            for (int i = 0; i < 6; i++) b.bond(ring[i], ring[(i + 1) % 6], i % 2 == 0 ? Bond.DOUBLE : Bond.SINGLE);
            b.bond(c3, ring[0]);
            cases.add(new Case("3-苯基丙酸", b.build(), "苯基丙酸", "phenylpropanoic acid"));
        }
        // 18. 2-氯-3-甲基丁烷（最低系列 + 字母序）
        {
            MolBuilder b = new MolBuilder();
            int c1 = b.c(0, 0), c2 = b.c(60, 0), c3 = b.c(120, 0), c4 = b.c(180, 0);
            int cl = b.atom("Cl", 60, 60), m = b.c(120, 60);
            b.bond(c1, c2); b.bond(c2, c3); b.bond(c3, c4); b.bond(c2, cl); b.bond(c3, m);
            cases.add(new Case("2-氯-3-甲基丁烷", b.build(), "氯", "2-chloro-3-methylbutane"));
        }
        // 19. 乙酸乙酯
        {
            MolBuilder b = new MolBuilder();
            int em = b.c(0, 0), co = b.c(60, 0), od = b.atom("O", 120, -40), os = b.atom("O", 120, 40);
            int a1 = b.c(180, 40), a2 = b.c(240, 40);
            b.bond(em, co); b.bond(co, od, Bond.DOUBLE); b.bond(co, os); b.bond(os, a1); b.bond(a1, a2);
            cases.add(new Case("乙酸乙酯", b.build(), "乙酸乙酯", "ethyl ethanoate"));        }
        // 20. 丙腈
        {
            MolBuilder b = new MolBuilder();
            int c1 = b.c(0, 0), c2 = b.c(60, 0), c3 = b.c(120, 0), n = b.atom("N", 180, 0);
            b.bond(c1, c2); b.bond(c2, c3); b.bond(c3, n, Bond.TRIPLE);
            cases.add(new Case("丙腈", b.build(), "丙腈", "propanenitrile"));
        }
        // 21. 丙酮
        {
            MolBuilder b = new MolBuilder();
            int m1 = b.c(0, 0), co = b.c(60, 0), m2 = b.c(120, 0), o = b.atom("O", 60, 60);
            b.bond(m1, co); b.bond(co, m2); b.bond(co, o, Bond.DOUBLE);
            cases.add(new Case("丙酮", b.build(), "丙", "propan-2-one"));        }
        // 22. 2-氨基丁烷（丁-2-胺）
        {
            MolBuilder b = new MolBuilder();
            int c1 = b.c(0, 0), c2 = b.c(60, 0), c3 = b.c(120, 0), c4 = b.c(180, 0), n = b.atom("N", 60, 60);
            b.bond(c1, c2); b.bond(c2, c3); b.bond(c3, c4); b.bond(c2, n);
            cases.add(new Case("丁-2-胺", b.build(), "丁", "butan-2-amine"));
        }
        // 23. 2-丁烯 E 构型（反式：两侧甲基在双键两侧）
        {
            MolBuilder b = new MolBuilder();
            int c1 = b.c(0, -60), c2 = b.c(60, 0), c3 = b.c(120, 0), c4 = b.c(180, 60);
            b.bond(c1, c2); b.bond(c2, c3, Bond.DOUBLE); b.bond(c3, c4);
            cases.add(new Case("(2E)-2-丁烯", b.build(), "E", "2e"));
        }
        // 24. 2-丁烯 Z 构型（顺式：甲基同侧）
        {
            MolBuilder b = new MolBuilder();
            int c1 = b.c(0, 60), c2 = b.c(60, 0), c3 = b.c(120, 0), c4 = b.c(180, 60);
            b.bond(c1, c2); b.bond(c2, c3, Bond.DOUBLE); b.bond(c3, c4);
            cases.add(new Case("(2Z)-2-丁烯", b.build(), "Z", "2z"));
        }
        // 25. 手性 2-溴丁烷（楔形键给出立体信息，应判出 R 或 S）
        {
            MolBuilder b = new MolBuilder();
            int c1 = b.c(0, 0), c2 = b.c(60, 0), c3 = b.c(120, 0), c4 = b.c(180, 0);
            int br = b.atom("Br", 60, -70);
            b.bond(c1, c2); b.bond(c2, c3); b.bond(c3, c4);
            b.bond(c2, br, Bond.SINGLE, Bond.Stereo.WEDGE);
            NamingEngine.Result r = NamingEngine.name(b.build());
            boolean ok = r.cn2017.contains("(2R)") || r.cn2017.contains("(2S)");
            System.out.println((ok ? "✓" : "✗") + " 手性2-溴丁烷 => " + r.cn2017 + " / " + r.english);
        }
    }
}
