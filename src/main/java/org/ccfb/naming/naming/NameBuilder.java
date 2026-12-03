package org.ccfb.naming.naming;

import org.ccfb.naming.model.Bond;
import org.ccfb.naming.model.Molecule;

import java.util.ArrayList;
import java.util.List;

/**
 * 由规划结果 + 前缀分组构建中文（CCS-2017 规范式 / CCS-1980 教材式）与英文系统名。
 */
public final class NameBuilder {
    private NameBuilder() {}

    public static final class StereoUnit {
        public String kind;   // EZ / RS
        public int refId;     // bondId 或 atomId
        public int loc;
        public String descriptor;
        public String reason;
        public StereoUnit(String kind, int refId, int loc, String descriptor, String reason) {
            this.kind = kind; this.refId = refId; this.loc = loc; this.descriptor = descriptor; this.reason = reason;
        }
        public String token() { return loc + descriptor; }
    }

    public static final class NameSet {
        public String chinese2017Alpha;
        public String chinese1980Alpha;
        public String chinese2017Sequence;
        public String chinese1980Sequence;
        public String chinese2017Pinyin;
        public String chinese1980Pinyin;
        public String english;
        public String stereoPrefixCn;
        public String stereoPrefixEn;
    }

    public static NameSet build(Molecule m, Planner.Plan plan, List<StereoUnit> stereo) {
        Planner.Candidate w = plan.winner;
        Planner.Scheme sch = w.best;
        NameSet ns = new NameSet();

        // 立体词头（按位次混合排序）
        List<StereoUnit> sorted = new ArrayList<>(stereo);
        sorted.sort((a, b) -> Integer.compare(a.loc, b.loc));
        StringBuilder sp = new StringBuilder();
        for (StereoUnit u : sorted) sp.append(u.token()).append(',');
        if (sp.length() > 0) {
            sp.setLength(sp.length() - 1);
            ns.stereoPrefixCn = "(" + sp + ")-";
            ns.stereoPrefixEn = "(" + sp + ")-";
        } else {
            ns.stereoPrefixCn = "";
            ns.stereoPrefixEn = "";
        }

        // 前缀条目 = 骨架附件前缀 + 后缀 N-取代
        List<PrefixItem> items = new ArrayList<>();
        for (Planner.Attachment at : w.attachments) {
            if (!at.suffixCore && at.prefix != null) items.add(at.prefix);
        }
        items.addAll(w.nItems);

        // 三种排列模式分别分组
        List<NameAssembler.Group> gAlpha = NameAssembler.groupAndSort(m, items, "alpha");
        List<NameAssembler.Group> gSeq = NameAssembler.groupAndSort(m, items, "sequence");
        List<NameAssembler.Group> gPy = NameAssembler.groupAndSort(m, items, "pinyin");
        NameAssembler.applyRingSingleOmission(gAlpha, w.ring);
        NameAssembler.applyRingSingleOmission(gSeq, w.ring);
        NameAssembler.applyRingSingleOmission(gPy, w.ring);

        ParentCore core = buildParentCore(m, plan, sch);

        ns.chinese2017Alpha = ns.stereoPrefixCn + NameAssembler.joinCn(gAlpha) + core.cn2017;
        ns.chinese1980Alpha = ns.stereoPrefixCn + NameAssembler.joinCn(gAlpha) + core.cn1980;
        ns.chinese2017Sequence = ns.stereoPrefixCn + NameAssembler.joinCn(gSeq) + core.cn2017;
        ns.chinese1980Sequence = ns.stereoPrefixCn + NameAssembler.joinCn(gSeq) + core.cn1980;
        ns.chinese2017Pinyin = ns.stereoPrefixCn + NameAssembler.joinCn(gPy) + core.cn2017;
        ns.chinese1980Pinyin = ns.stereoPrefixCn + NameAssembler.joinCn(gPy) + core.cn1980;
        ns.english = ns.stereoPrefixEn + NameAssembler.joinEn(gAlpha).trim()
                + (NameAssembler.joinEn(gAlpha).isEmpty() ? "" : " ") + core.en;
        return ns;
    }

    // ---------------- 母体核心 ----------------

    static final class ParentCore {
        String cn2017, cn1980, en;
        String parentLabel; // 供 UI 展示
    }

    private static ParentCore buildParentCore(Molecule m, Planner.Plan plan, Planner.Scheme sch) {
        Planner.Candidate c = plan.winner;
        GroupType pcg = plan.pcg;
        ParentCore pc = new ParentCore();
        int n = c.skeleton.size();
        boolean ring = c.ring;
        boolean aromatic = ring && !c.naphthalene && GroupDetector.isBenzeneRing(m, c.skeleton);
        boolean naph = c.naphthalene;

        List<Integer> dbl = bondLocsOf(sch, c, m, 2);
        List<Integer> trp = bondLocsOf(sch, c, m, 3);

        // 环母体的中文根基
        String ringBaseCn; // 不含后缀的环名：苯 / 环X / 萘
        String ringHydrideCn; // 环烷氢化物名：苯? / 环X烷 / 萘
        String ringEnBase;
        if (naph) { ringBaseCn = "萘"; ringHydrideCn = "萘"; ringEnBase = "naphthalene"; }
        else if (aromatic) { ringBaseCn = "苯"; ringHydrideCn = "苯"; ringEnBase = "benzene"; }
        else if (ring) {
            String stem = Chinese.stemCn(n);
            ringBaseCn = "环" + stem;
            ringHydrideCn = "环" + stem + "烷";
            ringEnBase = "cyclo" + Chinese.stemEn(n) + "ane"; // cyclohexane
        } else {
            ringBaseCn = Chinese.stemCn(n);
            ringHydrideCn = Chinese.stemCn(n) + "烷";
            ringEnBase = Chinese.stemEn(n) + "ane";
        }

        if (pcg == null) {
            if (ring) {
                if (naph || aromatic) {
                    pc.cn2017 = ringBaseCn; pc.cn1980 = ringBaseCn;
                    pc.en = naph ? "naphthalene" : "benzene";
                    pc.parentLabel = naph ? "萘环系（稠合芳环，固定编号）" : "苯环（芳香母体）";
                } else {
                    // 饱和碳环 / 含重键碳环
                    if (dbl.isEmpty() && trp.isEmpty()) {
                        pc.cn2017 = ringHydrideCn; // 环己烷
                        pc.cn1980 = ringHydrideCn;
                        pc.en = ringEnBase;
                    } else if (dbl.size() == 1 && dbl.get(0) == 1 && trp.isEmpty()) {
                        pc.cn2017 = ringBaseCn + "烯";
                        pc.cn1980 = ringBaseCn + "烯";
                        pc.en = "cyclo" + Chinese.stemEn(n) + "ene";
                    } else if (trp.size() == 1 && trp.get(0) == 1 && dbl.isEmpty()) {
                        pc.cn2017 = ringBaseCn + "炔";
                        pc.cn1980 = ringBaseCn + "炔";
                        pc.en = "cyclo" + Chinese.stemEn(n) + "yne";
                    } else {
                        pc.cn2017 = ringBaseCn + unsatSeg2017(dbl, trp);
                        pc.cn1980 = unsatSeg1980Ring(dbl, trp, n);
                        pc.en = ringEnUnsaturatedEn(n, dbl, trp, true);
                    }
                    pc.parentLabel = "碳环母体（" + n + " 元环）";
                }
            } else {
                // 链状烷/烯/炔/烯炔
                if (dbl.isEmpty() && trp.isEmpty()) {
                    pc.cn2017 = ringHydrideCn;
                    pc.cn1980 = ringHydrideCn;
                    pc.en = ringEnBase;
                    pc.parentLabel = "最长碳链母体（" + n + " 碳）";
                } else {
                    pc.cn2017 = ringBaseCn + unsatSeg2017(dbl, trp);
                    pc.cn1980 = unsatSeg1980Chain(dbl, trp, Chinese.stemCn(n));
                    pc.en = chainUnsaturatedEn(n, dbl, trp);
                    pc.parentLabel = "含重键主链（" + n + " 碳，双键 " + dbl + " 三键 " + trp + "）";
                }
            }
            return pc;
        }

        // 带主后缀的情形
        List<FunctionalGroup> hosted = c.hosted;
        FunctionalGroup g0 = hosted.isEmpty() ? null : hosted.get(0);
        List<Integer> pcgLocs = new ArrayList<>(sch.pcgLocs);
        boolean appended = g0 != null && g0.ringAppended && ring;

        switch (pcg) {
            case CARBOXYLIC_ACID -> {
                if (appended || ring) {
                    String acidCn = aromatic ? "苯甲酸" : naph ? "萘-" + first(pcgLocs, 1) + "-甲酸"
                            : ringHydrideCn + "甲酸";
                    pc.cn2017 = acidCn; pc.cn1980 = acidCn;
                    pc.en = aromatic ? "benzoic acid" : naph ? "naphthalene-" + firstEn(pcgLocs, 1) + "-carboxylic acid"
                            : "cyclo" + Chinese.stemEn(n) + "anecarboxylic acid";
                    pc.parentLabel = "环母体 + 环上甲酸后缀（主基团直接连环，环作母体）";
                } else {
                    int k = hosted.size();
                    String cn = ringBaseCn + (k >= 2 ? Chinese.multiplier(k) + "酸" : "酸");
                    pc.cn2017 = cn; pc.cn1980 = cn;
                    pc.en = acidEn(n, k);
                    pc.parentLabel = "含羧基碳的主链（" + n + " 碳，羧酸为最高优先后缀）";
                }
            }
            case ESTER -> {
                SubstituentNamer.SubName alk = SubstituentNamer.carbonFragment(
                        m, g0.alkoxyRoot, g0.esterO, plan.cycles);
                String alkCnSimple = simpleAlkylStemCn(alk.cn);
                String alkCn = alkCnSimple != null ? alkCnSimple : "(" + alk.cn + ")";
                String acidCn, acidEnName;
                if (appended || ring) {
                    acidCn = aromatic ? "苯甲酸" : ringHydrideCn + "甲酸";
                    acidEnName = aromatic ? "benzoate" : "cyclo" + Chinese.stemEn(n) + "anecarboxylate";
                } else {
                    acidCn = ringBaseCn + "酸";
                    acidEnName = acidEnName(n);
                }
                pc.cn2017 = acidCn + alkCn + "酯";
                pc.cn1980 = pc.cn2017;
                pc.en = alk.en + " " + acidEnName;
                pc.parentLabel = "酯：酸侧骨架为母体，醇侧「" + alk.cn + "」成酯";
            }
            case ACYL_HALIDE -> {
                String xcn = ElementHalogen.cn(g0.halogenEl);
                String xen = ElementHalogen.en(g0.halogenEl);
                if (appended || ring) {
                    pc.cn2017 = (aromatic ? "苯甲酰" : ringHydrideCn + "甲酰") + xcn;
                    pc.cn1980 = pc.cn2017;
                    pc.en = (aromatic ? "benzoyl" : "cyclo" + Chinese.stemEn(n) + "anecarbonyl") + " " + xen;
                } else {
                    pc.cn2017 = ringBaseCn + "酰" + xcn;
                    pc.cn1980 = pc.cn2017;
                    pc.en = acylEn(n) + " " + xen;
                }
                pc.parentLabel = "酰卤（酰基 + " + g0.halogenEl + "）";
            }
            case AMIDE -> {
                if (appended || ring) {
                    pc.cn2017 = (aromatic ? "苯甲酰胺" : ringHydrideCn + "甲酰胺");
                    pc.cn1980 = pc.cn2017;
                    pc.en = aromatic ? "benzamide" : "cyclo" + Chinese.stemEn(n) + "anecarboxamide";
                } else {
                    pc.cn2017 = ringBaseCn + "酰胺";
                    pc.cn1980 = pc.cn2017;
                    pc.en = amideEn(n);
                }
                pc.parentLabel = "酰胺为最高优先后缀（N-取代以 N-前缀表示）";
            }
            case NITRILE -> {
                if (appended || ring) {
                    pc.cn2017 = (aromatic ? "苯甲腈" : ringHydrideCn + "甲腈");
                    pc.cn1980 = pc.cn2017;
                    pc.en = aromatic ? "benzonitrile" : "cyclo" + Chinese.stemEn(n) + "anecarbonitrile";
                } else {
                    pc.cn2017 = ringBaseCn + "腈";
                    pc.cn1980 = pc.cn2017;
                    pc.en = Chinese.stemEn(n) + "anenitrile";
                }
                pc.parentLabel = "腈基碳计入主链/环外挂，腈为后缀";
            }
            case ALDEHYDE -> {
                if (appended || ring) {
                    pc.cn2017 = (aromatic ? "苯甲醛" : ringHydrideCn + "甲醛");
                    pc.cn1980 = pc.cn2017;
                    pc.en = aromatic ? "benzaldehyde" : "cyclo" + Chinese.stemEn(n) + "anecarbaldehyde";
                } else {
                    pc.cn2017 = ringBaseCn + "醛";
                    pc.cn1980 = pc.cn2017;
                    pc.en = aldehydeEn(n);
                }
                pc.parentLabel = "醛基碳为链端 1 位，醛为后缀";
            }
            case KETONE -> {
                int loc = pcgLocs.isEmpty() ? 1 : pcgLocs.get(0);
                String unsat = unsatSeg2017(dbl, trp);
                if (ring) {
                    // 环酮：羰基碳是环成员，最优编号使其为 1
                    pc.cn2017 = ringBaseCn + (loc == 1 && dbl.isEmpty() && trp.isEmpty() ? "酮" : "-" + loc + "-酮");
                    pc.cn1980 = ringBaseCn + (loc == 1 ? "酮" : loc + "-" + ringBaseCn + "酮");
                    pc.en = ringEnKetone(n, loc);
                } else {
                    pc.cn2017 = ringBaseCn + unsat + "-" + loc + "-酮";
                    pc.cn1980 = ketone1980(dbl, trp, Chinese.stemCn(n), loc);
                    pc.en = chainKetoneEn(n, dbl, trp, loc);
                }
                pc.parentLabel = "酮羰基位次 " + loc + " 决定后缀定位";
            }
            case ALCOHOL, PHENOL, THIOL -> {
                boolean phenol = pcg == GroupType.PHENOL;
                boolean thiol = pcg == GroupType.THIOL;
                String suf = thiol ? "硫醇" : (phenol ? "酚" : "醇");
                int k = hosted.size();
                int loc = pcgLocs.isEmpty() ? 1 : pcgLocs.get(0);
                if (ring && (phenol || aromatic)) {
                    if (k == 1) {
                        pc.cn2017 = phenol ? "苯酚" : ringBaseCn + "醇";
                        pc.cn1980 = pc.cn2017;
                        pc.en = phenol ? "phenol" : "cyclo" + Chinese.stemEn(n) + "ol";
                    } else {
                        pc.cn2017 = ringBaseCn + "-" + Chinese.locantsCsv(pcgLocs) + "-"
                                + Chinese.multiplier(k) + suf;
                        pc.cn1980 = Chinese.locantsCsv(pcgLocs) + "-" + ringBaseCn
                                + Chinese.multiplier(k) + suf;
                        pc.en = "cyclo" + Chinese.stemEn(n) + "-" + Chinese.locantsCsvEn(pcgLocs)
                                + "-" + enMulti(k, "ol");
                    }
                    pc.parentLabel = (phenol ? "酚羟基直接连苯环，以酚为母体" : "羟基连环，以环醇为母体");
                } else if (ring) {
                    // 脂环醇/硫醇
                    String unsat = unsatSeg2017(dbl, trp);
                    if (k == 1 && loc == 1 && dbl.isEmpty() && trp.isEmpty()) {
                        pc.cn2017 = ringBaseCn + suf;
                        pc.cn1980 = ringBaseCn + suf;
                        pc.en = "cyclo" + Chinese.stemEn(n) + (thiol ? "thiol" : "ol");
                    } else if (k == 1) {
                        pc.cn2017 = ringBaseCn + unsat + "-" + loc + "-" + suf;
                        pc.cn1980 = alcohol1980Ring(dbl, trp, ringBaseCn, loc, suf);
                        pc.en = ringAlcoholEn(n, dbl, trp, loc, thiol);
                    } else {
                        pc.cn2017 = ringHydrideCn + "-" + Chinese.locantsCsv(pcgLocs) + "-"
                                + Chinese.multiplier(k) + suf;
                        pc.cn1980 = Chinese.locantsCsv(pcgLocs) + "-" + ringHydrideCn
                                + Chinese.multiplier(k) + suf;
                        pc.en = "cyclo" + Chinese.stemEn(n) + "-" + Chinese.locantsCsvEn(pcgLocs)
                                + "-" + enMulti(k, thiol ? "thiol" : "ol");
                    }
                    pc.parentLabel = "羟基/巯基连环，环为母体并以后缀定位";
                } else {
                    // 链醇/硫醇
                    String unsat2017 = unsatSeg2017(dbl, trp);
                    if (k == 1) {
                        if (loc == 1 && dbl.isEmpty() && trp.isEmpty() && n <= 2) {
                            pc.cn2017 = ringBaseCn + suf; // 甲醇/乙醇
                            pc.cn1980 = ringBaseCn + suf;
                            pc.en = (thiol ? hydrideEn(n) + "thiol" : alcoholEn(n, 1));
                        } else if (loc == 1 && dbl.isEmpty() && trp.isEmpty()) {
                            pc.cn2017 = ringBaseCn + "-1-" + suf;
                            pc.cn1980 = "1-" + ringBaseCn + suf;
                            pc.en = alcoholEn(n, 1);
                        } else {
                            pc.cn2017 = ringBaseCn + unsat2017 + "-" + loc + "-" + suf;
                            pc.cn1980 = alcohol1980Chain(dbl, trp, Chinese.stemCn(n), loc, suf);
                            pc.en = chainAlcoholEn(n, dbl, trp, loc, thiol);
                        }
                    } else {
                        pc.cn2017 = ringHydrideCn + "-" + Chinese.locantsCsv(pcgLocs) + "-"
                                + Chinese.multiplier(k) + suf;
                        pc.cn1980 = Chinese.locantsCsv(pcgLocs) + "-" + Chinese.stemCn(n)
                                + Chinese.multiplier(k) + suf;
                        String hydrideOrUnsat = (dbl.isEmpty() && trp.isEmpty())
                                ? hydrideEn(n) : chainUnsaturatedEn(n, dbl, trp);
                        pc.en = hydrideOrUnsat + "-" + Chinese.locantsCsvEn(pcgLocs)
                                + "-" + enMulti(k, thiol ? "thiol" : "ol");
                    }
                    pc.parentLabel = "含主官能团碳的主链（" + n + " 碳），" + suf + "为后缀";
                }
            }
            case AMINE -> {
                int loc = pcgLocs.isEmpty() ? 1 : pcgLocs.get(0);
                if (ring && aromatic) {
                    pc.cn2017 = hosted.size() == 1 ? "苯胺"
                            : "苯-" + Chinese.locantsCsv(pcgLocs) + "-" + Chinese.multiplier(hosted.size()) + "胺";
                    pc.cn1980 = pc.cn2017;
                    pc.en = hosted.size() == 1 ? "aniline"
                            : "benzene-" + Chinese.locantsCsvEn(pcgLocs) + "-" + enMulti(hosted.size(), "amine");
                    pc.parentLabel = "氨基直接连苯环，以苯胺为母体";
                } else if (ring) {
                    pc.cn2017 = ringBaseCn + (loc == 1 ? "胺" : "-" + loc + "-胺");
                    pc.cn1980 = ringBaseCn + (loc == 1 ? "胺" : loc + "-" + ringBaseCn + "胺");
                    pc.en = "cyclo" + Chinese.stemEn(n) + "amine";
                    pc.parentLabel = "氨基连环，环胺为母体";
                } else {
                    if (loc == 1 && dbl.isEmpty() && trp.isEmpty()) {
                        pc.cn2017 = ringBaseCn + "胺";
                        pc.cn1980 = ringBaseCn + "胺";
                        pc.en = amineEn(n, 1, dbl, trp);
                    } else {
                        pc.cn2017 = ringBaseCn + unsatSeg2017(dbl, trp) + "-" + loc + "-胺";
                        pc.cn1980 = (loc + "-" + Chinese.stemCn(n) + "胺");
                        pc.en = amineEn(n, loc, dbl, trp);
                    }
                    pc.parentLabel = "含氨基连接碳的最长链为母体，其余氮上烃基作 N-前缀";
                }
            }
            case SULFONIC_ACID -> {
                if (ring) {
                    pc.cn2017 = (aromatic ? "苯" : ringHydrideCn) + "磺酸";
                    pc.cn1980 = pc.cn2017;
                    pc.en = aromatic ? "benzenesulfonic acid" : "cyclo" + Chinese.stemEn(n) + "anesulfonic acid";
                } else {
                    pc.cn2017 = ringBaseCn + "磺酸";
                    pc.cn1980 = pc.cn2017;
                    pc.en = hydrideEn(n) + "sulfonic acid";
                }
                pc.parentLabel = "磺酸为最高优先后缀（优先序 2）";
            }
            default -> {
                pc.cn2017 = ringHydrideCn; pc.cn1980 = ringHydrideCn; pc.en = ringEnBase;
            }
        }
        return pc;
    }

    // ---------------- 位次片段 ----------------

    private static List<Integer> bondLocsOf(Planner.Scheme sch, Planner.Candidate c, Molecule m, int order) {
        List<Integer> out = new ArrayList<>();
        int n = c.skeleton.size();
        for (int i = 0; i < n; i++) {
            int a = c.skeleton.get(i), b = c.skeleton.get((i + 1) % n);
            if (!c.ring && i == n - 1) break;
            Bond bd = m.bondBetween(a, b);
            if (bd != null && bd.order == order) {
                int pa = sch.pos.getOrDefault(a, 0), pb = sch.pos.getOrDefault(b, 0);
                int loc = Math.min(pa, pb);
                if (loc > 0) out.add(loc);
            }
        }
        out.sort(Integer::compareTo);
        return out;
    }

    /** 2017 风格重键片段（位次紧贴烯/炔，两侧连字符），如 -2-烯 / -2,4-二烯 / -1-烯-4-炔。 */
    static String unsatSeg2017(List<Integer> dbl, List<Integer> trp) {
        StringBuilder sb = new StringBuilder();
        if (!dbl.isEmpty()) {
            sb.append('-').append(Chinese.locantsCsv(dbl)).append('-');
            if (dbl.size() >= 2) sb.append(Chinese.multiplier(dbl.size()));
            sb.append('烯');
        }
        if (!trp.isEmpty()) {
            sb.append('-').append(Chinese.locantsCsv(trp)).append('-');
            if (trp.size() >= 2) sb.append(Chinese.multiplier(trp.size()));
            sb.append('炔');
        }
        return sb.toString();
    }

    /** 1980 链状：`5-己烯-1-炔` 式（首位次在词根前）。 */
    static String unsatSeg1980Chain(List<Integer> dbl, List<Integer> trp, String stemCn) {
        StringBuilder sb = new StringBuilder();
        if (!dbl.isEmpty()) {
            sb.append(Chinese.locantsCsv(dbl)).append('-');
            if (dbl.size() >= 2) sb.append(Chinese.multiplier(dbl.size()));
            sb.append(stemCn).append('烯');
        }
        if (!trp.isEmpty()) {
            if (!dbl.isEmpty()) sb.append('-');
            sb.append(Chinese.locantsCsv(trp)).append('-');
            if (trp.size() >= 2) sb.append(Chinese.multiplier(trp.size()));
            sb.append('炔');
        }
        if (dbl.isEmpty() && trp.isEmpty()) sb.append(stemCn).append('烷');
        return sb.toString();
    }

    /** 1980 环烯烃：`1,3-环己二烯` 式。 */
    static String unsatSeg1980Ring(List<Integer> dbl, List<Integer> trp, int n) {
        String stem = Chinese.stemCn(n);
        StringBuilder sb = new StringBuilder();
        if (!dbl.isEmpty()) {
            sb.append(Chinese.locantsCsv(dbl)).append('-');
            if (dbl.size() >= 2) sb.append(Chinese.multiplier(dbl.size()));
            sb.append("环").append(stem).append('烯');
        }
        if (!trp.isEmpty()) {
            sb.append(Chinese.locantsCsv(trp)).append('-');
            if (trp.size() >= 2) sb.append(Chinese.multiplier(trp.size()));
            sb.append("环").append(stem).append('炔');
        }
        return sb.toString();
    }

    private static String alcohol1980Chain(List<Integer> dbl, List<Integer> trp, String stemCn, int loc, String suf) {
        String base = unsatSeg1980Chain(dbl, trp, stemCn);
        // 无重键时 base=stemCn+烷（如“丁烷”），教材式为 loc-stem+suf（2-丁醇）；
        // 有重键时 base 形如 “5-己烯-1-炔”，后缀段为 -loc-suf。
        if (dbl.isEmpty() && trp.isEmpty()) return loc + "-" + stemCn + suf;
        return base + "-" + loc + "-" + suf;
    }

    private static String alcohol1980Ring(List<Integer> dbl, List<Integer> trp, String ringBaseCn, int loc, String suf) {
        if (dbl.isEmpty() && trp.isEmpty()) return ringBaseCn + suf;
        return ringBaseCn + unsatSeg2017(dbl, trp) + "-" + loc + "-" + suf;
    }

    private static String ketone1980(List<Integer> dbl, List<Integer> trp, String stemCn, int loc) {
        if (dbl.isEmpty() && trp.isEmpty()) return loc + "-" + stemCn + "酮";
        return unsatSeg1980Chain(dbl, trp, stemCn) + "-" + loc + "-酮";
    }

    // ---------------- 英文构词 ----------------

    static String hydrideEn(int n) { return Chinese.stemEn(n) + "ane"; }

    static String acidEn(int n, int k) {
        if (k >= 2) return hydrideEn(n) + "dioic acid";
        String h = hydrideEn(n);
        if (h.endsWith("e")) h = h.substring(0, h.length() - 1);
        return h + "oic acid";
    }

    static String acidEnName(int n) {
        String h = hydrideEn(n);
        if (h.endsWith("e")) h = h.substring(0, h.length() - 1);
        return h + "oate";
    }

    static String acylEn(int n) {
        String h = hydrideEn(n);
        if (h.endsWith("e")) h = h.substring(0, h.length() - 1);
        return h + "oyl";
    }

    static String amideEn(int n) {
        String h = hydrideEn(n);
        if (h.endsWith("e")) h = h.substring(0, h.length() - 1);
        return h + "amide";
    }

    static String aldehydeEn(int n) {
        String h = hydrideEn(n);
        if (h.endsWith("e")) h = h.substring(0, h.length() - 1);
        return h + "al";
    }

    static String alcoholEn(int n, int loc) {
        String h = hydrideEn(n);
        if (h.endsWith("e")) h = h.substring(0, h.length() - 1);
        return n <= 2 && loc == 1 ? h + "ol" : h + "-" + loc + "-ol";
    }

    static String chainUnsaturatedEn(int n, List<Integer> dbl, List<Integer> trp) {
        String stem = Chinese.stemEn(n);
        StringBuilder sb = new StringBuilder(stem);
        if (!dbl.isEmpty()) {
            if (dbl.size() >= 2) sb.append('a');
            sb.append('-').append(Chinese.locantsCsvEn(dbl)).append('-');
            if (dbl.size() >= 2) sb.append("di");
            sb.append("ene");
        }
        if (!trp.isEmpty()) {
            if (trp.size() >= 2) sb.append('a');
            sb.append('-').append(Chinese.locantsCsvEn(trp)).append('-');
            if (trp.size() >= 2) sb.append("tri");
            sb.append("yne");
        }
        if (dbl.isEmpty() && trp.isEmpty()) sb.append("ane");
        return sb.toString();
    }

    static String ringEnUnsaturatedEn(int n, List<Integer> dbl, List<Integer> trp, boolean ring) {
        String stem = "cyclo" + Chinese.stemEn(n);
        if (dbl.size() == 1 && dbl.get(0) == 1 && trp.isEmpty()) return stem + "ene";
        if (trp.size() == 1 && trp.get(0) == 1 && dbl.isEmpty()) return stem + "yne";
        StringBuilder sb = new StringBuilder(stem);
        if (!dbl.isEmpty()) {
            if (dbl.size() >= 2) sb.append('a');
            sb.append('-').append(Chinese.locantsCsvEn(dbl)).append('-');
            if (dbl.size() >= 2) sb.append("di");
            sb.append("ene");
        }
        if (!trp.isEmpty()) {
            if (trp.size() >= 2) sb.append('a');
            sb.append('-').append(Chinese.locantsCsvEn(trp)).append('-');
            if (trp.size() >= 2) sb.append("tri");
            sb.append("yne");
        }
        return sb.toString();
    }

    static String chainAlcoholEn(int n, List<Integer> dbl, List<Integer> trp, int loc, boolean thiol) {
        String base = chainUnsaturatedEn(n, dbl, trp);
        // base 如 but-2-ene；醇后缀：把词尾 e 处理为 ...
        String suf = thiol ? "thiol" : "ol";
        if (dbl.isEmpty() && trp.isEmpty()) {
            String h = hydrideEn(n);
            if (h.endsWith("e")) h = h.substring(0, h.length() - 1);
            return loc == 1 ? h + suf : h + "-" + loc + "-" + suf;
        }
        // 含重键：英文用 ...-en-? -ol 形式简化处理
        return base + "-" + loc + "-" + suf;
    }

    static String ringAlcoholEn(int n, List<Integer> dbl, List<Integer> trp, int loc, boolean thiol) {
        String base = ringEnUnsaturatedEn(n, dbl, trp, true);
        return base + "-" + loc + (thiol ? "-thiol" : "-ol");
    }

    static String chainKetoneEn(int n, List<Integer> dbl, List<Integer> trp, int loc) {
        if (dbl.isEmpty() && trp.isEmpty()) {
            String h = hydrideEn(n);
            if (h.endsWith("e")) h = h.substring(0, h.length() - 1);
            return h + "-" + loc + "-one";
        }
        return chainUnsaturatedEn(n, dbl, trp) + "-" + loc + "-one";
    }

    static String ringEnKetone(int n, int loc) {
        return "cyclo" + Chinese.stemEn(n) + (loc == 1 ? "anone" : "-" + loc + "-one");
    }

    static String amineEn(int n, int loc, List<Integer> dbl, List<Integer> trp) {
        if (dbl.isEmpty() && trp.isEmpty()) {
            String h = hydrideEn(n);
            if (h.endsWith("e")) h = h.substring(0, h.length() - 1);
            return loc == 1 ? h + "amine" : h + "-" + loc + "-amine";
        }
        return chainUnsaturatedEn(n, dbl, trp) + "-" + loc + "-amine";
    }

    static String enMulti(int count, String suffix) {
        if (count <= 1) return suffix;
        String m = switch (count) { case 2 -> "di"; case 3 -> "tri"; case 4 -> "tetra"; default -> String.valueOf(count); };
        return m + suffix;
    }

    private static String simpleAlkylStemCn(String cn) {
        for (int i = 0; i < Chinese.STEM.length; i++) {
            if ((Chinese.STEM[i] + "基").equals(cn)) return Chinese.STEM[i];
        }
        return null;
    }

    private static int first(List<Integer> locs, int def) { return locs.isEmpty() ? def : locs.get(0); }
    private static String firstEn(List<Integer> locs, int def) { return String.valueOf(first(locs, def)); }

    /** 卤素中英文单字映射小工具。 */
    static final class ElementHalogen {
        static String cn(String el) {
            return switch (el) { case "F" -> "氟"; case "Cl" -> "氯"; case "Br" -> "溴"; default -> "碘"; };
        }
        static String en(String el) {
            return switch (el) { case "F" -> "fluoride"; case "Cl" -> "chloride";
                case "Br" -> "bromide"; default -> "iodide"; };
        }
    }
}
