package org.chem.namer.web;

import org.chem.namer.json.JsonParser;
import org.chem.namer.json.JsonWriter;
import org.chem.namer.model.Atom;
import org.chem.namer.model.Bond;
import org.chem.namer.model.Molecule;

import java.util.List;
import java.util.Map;

/** 前端分子 JSON 与内部 Molecule 互转。 */
public final class MolCodec {

    private MolCodec() {}

    @SuppressWarnings("unchecked")
    public static Molecule fromJson(String json) {
        Map<String, Object> root;
        try {
            root = (Map<String, Object>) JsonParser.parse(json);
        } catch (Exception e) {
            throw new IllegalArgumentException("分子 JSON 格式不正确：" + e.getMessage());
        }
        Object atomsObj = root.get("atoms");
        if (!(atomsObj instanceof List)) {
            throw new IllegalArgumentException("缺少 atoms 数组");
        }
        Molecule mol = new Molecule();
        List<Map<String, Object>> atoms = (List<Map<String, Object>>) atomsObj;
        for (Map<String, Object> a : atoms) {
            Object el = a.get("element");
            if (el == null) throw new IllegalArgumentException("原子缺少 element 字段");
            Atom atom = new Atom(
                    String.valueOf(el),
                    num(a.get("x")), num(a.get("y")));
            atom.h = a.containsKey("h") ? (int) num(a.get("h")) : -1;
            atom.charge = a.containsKey("charge") ? (int) num(a.get("charge")) : 0;
            mol.addAtom(atom);
        }
        Object bondsObj = root.get("bonds");
        if (bondsObj instanceof List<?> rawBonds) {
            for (Object bo : rawBonds) {
                Map<String, Object> b = (Map<String, Object>) bo;
                Object ao = b.get("a"), bo2 = b.get("b");
                if (ao == null || bo2 == null) throw new IllegalArgumentException("键缺少 a/b 原子下标");
                int ai = (int) num(ao);
                int bi = (int) num(bo2);
                if (ai < 0 || bi < 0 || ai >= mol.atoms.size() || bi >= mol.atoms.size()) {
                    throw new IllegalArgumentException("键的原子下标越界：" + ai + "-" + bi);
                }
                int order = b.containsKey("order") ? (int) num(b.get("order")) : 1;
                Bond.Stereo stereo = Bond.Stereo.NONE;
                if (b.containsKey("stereo")) {
                    String st = String.valueOf(b.get("stereo"));
                    if ("wedge".equalsIgnoreCase(st)) stereo = Bond.Stereo.WEDGE;
                    else if ("dash".equalsIgnoreCase(st)) stereo = Bond.Stereo.DASH;
                }
                mol.addBond(new Bond(ai, bi, order, stereo));
            }
        }
        return mol;
    }

    public static String toJson(Molecule mol) {
        var atomList = new java.util.ArrayList<Object>();
        for (Atom a : mol.atoms) {
            atomList.add(JsonWriter.obj(
                    "element", a.element,
                    "x", round(a.x), "y", round(a.y),
                    "h", a.h, "charge", a.charge));
        }
        var bondList = new java.util.ArrayList<Object>();
        for (Bond b : mol.bonds) {
            var m = JsonWriter.obj("a", b.a, "b", b.b, "order", b.order);
            if (b.stereo != Bond.Stereo.NONE) {
                m.put("stereo", b.stereo == Bond.Stereo.WEDGE ? "wedge" : "dash");
            }
            bondList.add(m);
        }
        return JsonWriter.write(JsonWriter.obj("atoms", atomList, "bonds", bondList));
    }

    private static double num(Object o) {
        return o instanceof Number n ? n.doubleValue() : 0;
    }

    private static Object round(double d) {
        double r = Math.round(d * 100.0) / 100.0;
        return r == Math.rint(r) ? (Object) (long) r : r;
    }
}
