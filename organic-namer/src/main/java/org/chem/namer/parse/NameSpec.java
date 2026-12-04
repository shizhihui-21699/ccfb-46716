package org.chem.namer.parse;

import java.util.ArrayList;
import java.util.List;

/** 名称解析的中间结构：骨架规格 + 取代基 + 官能团 + 立体描述符。 */
public final class NameSpec {

    public static final class SubSpec {
        public String name;          // 取代基标识：methyl/ethyl/chloro/hydroxy/phenyl...
        public int locant;           // 母体位次
        public int count = 1;        // 同名个数
        public List<Integer> locants = new ArrayList<>();
    }

    public static final class StereoSpec {
        public int locant;
        public String descriptor;    // R/S/E/Z
    }

    public boolean ring;
    public int parentCarbons;
    public boolean benzene;
    public String principal = "alkane";   // alkane/alkene/alkyne/alcohol/ketone/aldehyde/acid/...
    public List<Integer> eneLocs = new ArrayList<>();
    public List<Integer> yneLocs = new ArrayList<>();
    public List<Integer> principalLocs = new ArrayList<>();
    public List<SubSpec> substituents = new ArrayList<>();
    public List<StereoSpec> stereos = new ArrayList<>();
    /** 酯：醇部分碳数。 */
    public int esterAlcoholCarbons;
}
