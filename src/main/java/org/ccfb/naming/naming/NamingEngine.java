package org.ccfb.naming.naming;

import org.ccfb.naming.cip.Cip;
import org.ccfb.naming.model.Atom;
import org.ccfb.naming.model.Bond;
import org.ccfb.naming.model.Molecule;
import org.ccfb.naming.util.Json;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 命名引擎门面：结构 → 完整命名结果（含规则推理轨迹、编号方案比较、立体标记）。
 */
public final class NamingEngine {

    public Map<String, Object> name(Molecule m, String orderMode, String locantStyle) {
        Map<String, Object> res = Json.obj();
        List<String> warnings = new ArrayList<>();

        List<List<Integer>> cycles = m.carbonCycles(12, 600);
        List<FunctionalGroup> groups = GroupDetector.detect(m, cycles);
        Planner.Plan plan = Planner.plan(m, groups, cycles);

        if (plan.winner == null) {
            res.put("ok", false);
            res.put("error", "未能从分子图中选出母体骨架（请至少绘制碳原子连接）");
            return res;
        }
        Planner.Candidate w = plan.winner;
        Planner.Scheme sch = w.best;

        // ---------------- 立体化学判定（仅对入选骨架上的立体源） ----------------
        List<NameBuilder.StereoUnit> units = new ArrayList<>();
        List<Object> ezDetails = new ArrayList<>();
        List<Object> rsDetails = new ArrayList<>();
        List<Object> marks = new ArrayList<>();

        // E/Z：链骨架上的双键（环内双键顺式默认，不标注）
        if (!w.ring) {
            for (Bond b : m.bonds) {
                if (b.order != 2) continue;
                if (!w.skeletonSet.contains(b.a) || !w.skeletonSet.contains(b.b)) continue;
                Cip.EzResult ez = Cip.evaluateDoubleBond(m, b);
                if (!ez.stereogenic) continue;
                int pa = sch.pos.getOrDefault(b.a, 0), pb = sch.pos.getOrDefault(b.b, 0);
                int loc = Math.min(pa, pb);
                Map<String, Object> d = Json.obj();
                d.put("bondId", b.id); d.put("loc", loc);
                d.put("descriptor", ez.descriptor); d.put("reason", ez.reason);
                d.put("highAtU", ez.highAtU); d.put("highAtV", ez.highAtV);
                ezDetails.add(d);
                if (ez.descriptor != null && loc > 0) {
                    units.add(new NameBuilder.StereoUnit("EZ", b.id, loc, ez.descriptor, ez.reason));
                    Map<String, Object> mk = Json.obj();
                    mk.put("kind", "ez"); mk.put("refId", b.id); mk.put("text", ez.descriptor); mk.put("loc", loc);
                    marks.add(mk);
                } else if (ez.descriptor == null) {
                    warnings.add("双键 #" + b.id + " 无法按当前绘制方向判定 E/Z（可能共线或缺少坐标）");
                }
            }
        }

        // R/S：骨架上的 sp3 手性碳
        for (int cid : w.skeleton) {
            Atom a = m.atom(cid);
            if (a == null || !a.carbon()) continue;
            boolean sp3 = true;
            for (int[] nb : m.neighbors(cid)) if (m.bonds.get(nb[1]).order != 1) { sp3 = false; break; }
            if (!sp3) continue;
            Cip.RsResult rs = Cip.evaluateRs(m, cid);
            Integer loc = sch.pos.get(cid);
            // 只收录真正的立体源：已判定 R/S，或具备手性潜力但未画楔/虚键（提示构型未指定）
            boolean chiralPotential = rs.reason != null && rs.reason.contains("未绘制");
            if (rs.descriptor == null && !chiralPotential) continue;
            Map<String, Object> d = Json.obj();
            d.put("atomId", cid); d.put("loc", loc);
            d.put("descriptor", rs.descriptor); d.put("reason", rs.reason);
            d.put("rankTrace", Cip.rankTrace(rs.ranked));
            rsDetails.add(d);
            if (rs.descriptor != null && loc != null && loc > 0) {
                units.add(new NameBuilder.StereoUnit("RS", cid, loc, rs.descriptor, rs.reason));
                Map<String, Object> mk = Json.obj();
                mk.put("kind", "rs"); mk.put("refId", cid); mk.put("text", rs.descriptor); mk.put("loc", loc);
                marks.add(mk);
            } else if (chiralPotential) {
                warnings.add("骨架 " + loc + " 位碳为手性碳，但未使用楔键/虚键表示构型，名称中不标注 R/S");
            }
        }

        NameBuilder.NameSet ns = NameBuilder.build(m, plan, units);

        // ---------------- 主名称（按请求选项） ----------------
        String mode = orderMode == null ? "alpha" : orderMode;
        String style = locantStyle == null ? "2017" : locantStyle;
        String primary;
        if ("sequence".equals(mode)) primary = "1980".equals(style) ? ns.chinese1980Sequence : ns.chinese2017Sequence;
        else if ("pinyin".equals(mode)) primary = "1980".equals(style) ? ns.chinese1980Pinyin : ns.chinese2017Pinyin;
        else primary = "1980".equals(style) ? ns.chinese1980Alpha : ns.chinese2017Alpha;

        Map<String, Object> names = Json.obj();
        names.put("alpha-2017", ns.chinese2017Alpha);
        names.put("alpha-1980", ns.chinese1980Alpha);
        names.put("sequence-2017", ns.chinese2017Sequence);
        names.put("sequence-1980", ns.chinese1980Sequence);
        names.put("pinyin-2017", ns.chinese2017Pinyin);
        names.put("pinyin-1980", ns.chinese1980Pinyin);

        // ---------------- 前缀分组明细 ----------------
        List<PrefixItem> allItems = new ArrayList<>();
        for (Planner.Attachment at : w.attachments)
            if (!at.suffixCore && at.prefix != null) allItems.add(at.prefix);
        allItems.addAll(w.nItems);
        List<NameAssembler.Group> groupsSorted = NameAssembler.groupAndSort(m, allItems, "alpha");
        NameAssembler.applyRingSingleOmission(groupsSorted, w.ring);
        List<Object> prefixJson = new ArrayList<>();
        for (NameAssembler.Group g : groupsSorted) {
            Map<String, Object> gm = Json.obj();
            gm.put("cn", g.template.cn);
            gm.put("en", g.template.en);
            gm.put("alphaKey", g.template.alphaKey);
            gm.put("locs", g.nLocant ? nLocList(g.count) : sortedLocs(g.locs));
            gm.put("count", g.count);
            gm.put("nLocant", g.nLocant);
            gm.put("blockCn", g.cnBlock());
            gm.put("blockEn", g.enBlock());
            prefixJson.add(gm);
        }

        // ---------------- 编号方案比较表 ----------------
        List<Object> schemeJson = new ArrayList<>();
        for (Planner.Scheme s : w.schemes) {
            Map<String, Object> sm = Json.obj();
            sm.put("label", s.label);
            sm.put("pcgLocs", s.pcgLocs);
            sm.put("multiLocs", s.multiLocs);
            sm.put("doubleLocs", s.doubleLocs);
            sm.put("subLocs", s.subLocs);
            sm.put("alphaFlat", s.alphaFlat);
            sm.put("chosen", s.chosen);
            sm.put("decide", s.decide);
            schemeJson.add(sm);
        }

        // ---------------- 基团清单 ----------------
        List<Object> groupJson = new ArrayList<>();
        for (FunctionalGroup g : groups) {
            Map<String, Object> gm = Json.obj();
            gm.put("type", g.type.name());
            gm.put("categoryCn", g.type.categoryCn);
            gm.put("priority", g.type.priority);
            gm.put("prefixCn", g.type.prefixCn);
            gm.put("suffixCn", g.type.suffixCn);
            gm.put("label", g.labelCn());
            gm.put("hostedByWinner", w.hosted.contains(g));
            groupJson.add(gm);
        }

        // ---------------- 候选母体概览 ----------------
        List<Object> candJson = new ArrayList<>();
        for (Planner.Candidate c : plan.candidates) {
            Map<String, Object> cm = Json.obj();
            cm.put("kind", c.ring ? "ring" : "chain");
            cm.put("naphthalene", c.naphthalene);
            cm.put("kindLabel", c.kindLabel);
            cm.put("carbonCount", c.skeleton.size());
            cm.put("skeletonAtomIds", c.skeleton);
            cm.put("pcgCount", c.pcgCount);
            cm.put("multiCount", c.multiCount);
            cm.put("doubleCount", c.doubleCount);
            cm.put("prefixCount", c.prefixCount);
            cm.put("chosen", c == w);
            if (c.best != null) {
                cm.put("pcgLocs", c.best.pcgLocs);
                cm.put("subLocs", c.best.subLocs);
            }
            candJson.add(cm);
        }

        // ---------------- 推理轨迹 ----------------
        List<String> trace = new ArrayList<>(plan.trace);
        if (!units.isEmpty()) {
            List<String> ut = new ArrayList<>();
            for (NameBuilder.StereoUnit u : units) ut.add(u.token() + "（" + (u.kind.equals("EZ") ? "双键" : "手性碳") + "）");
            trace.add("立体化学判定：" + String.join("、", ut) + "，按 CIP 优先规则由绘制几何/楔键确定");
        }
        trace.add("取代基排列：当前采用「" + ("alpha".equals(mode)
                ? "CCS-2017 英文字母序（di/tri 等外层倍数不计）"
                : "sequence".equals(mode) ? "传统次序规则（CIP 较优基团后列）" : "汉语拼音字母序") + "」");

        Map<String, Object> parent = Json.obj();
        parent.put("kind", w.ring ? "ring" : "chain");
        parent.put("naphthalene", w.naphthalene);
        parent.put("kindLabel", w.kindLabel);
        parent.put("carbonCount", w.skeleton.size());
        parent.put("atomIds", w.skeleton);
        parent.put("schemeLabel", sch.label);
        parent.put("decide", sch.decide);

        Map<String, Object> pcgInfo = Json.obj();
        if (plan.pcg != null) {
            pcgInfo.put("type", plan.pcg.name());
            pcgInfo.put("categoryCn", plan.pcg.categoryCn);
            pcgInfo.put("priority", plan.pcg.priority);
            pcgInfo.put("suffixCn", plan.pcg.suffixCn);
            pcgInfo.put("prefixCn", plan.pcg.prefixCn);
            pcgInfo.put("instanceCount", w.hosted.size());
        } else {
            pcgInfo.put("type", "PARENT_HYDRIDE");
            pcgInfo.put("categoryCn", "母体氢化物（烷/烯/炔/环）");
        }

        res.put("ok", true);
        res.put("chineseName", primary);
        res.put("names", names);
        res.put("englishName", ns.english);
        res.put("formula", m.formula());
        res.put("orderMode", mode);
        res.put("locantStyle", style);
        res.put("parent", parent);
        res.put("principalGroup", pcgInfo);
        res.put("groups", groupJson);
        res.put("prefixGroups", prefixJson);
        res.put("numberingSchemes", schemeJson);
        res.put("candidates", candJson);
        res.put("stereo", Map.of("doubleBonds", ezDetails, "chiralCenters", rsDetails));
        res.put("marks", marks);
        res.put("trace", trace);
        res.put("warnings", warnings);
        return res;
    }

    private static List<Integer> sortedLocs(List<Integer> locs) {
        List<Integer> l = new ArrayList<>(locs);
        l.sort(Integer::compareTo);
        return l;
    }

    private static List<Integer> nLocList(int count) {
        List<Integer> l = new ArrayList<>();
        for (int i = 0; i < count; i++) l.add(-1);
        return l;
    }
}
