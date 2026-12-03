package org.ccfb.naming.naming;

import org.ccfb.naming.model.Bond;
import org.ccfb.naming.model.Molecule;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 中文系统名称 → 分子图（名称反查）。
 *
 * 支持本工具命名器产出的 CCS-2017 规范写法（位次紧贴官能团，如 (2E)-丁-2-烯、(2R)-丁-2-醇）
 * 以及 CCS-1980/教材写法（2-丁烯、2-丁醇）、N-取代、酯/酰卤/酰胺/腈/醛/酸、环与苯母体、
 * 常见取代基系统名与少数保留俗名（异丙基、叔丁基、苄基等）。
 *
 * 解析后调用 {@link Layout#layoutFromName} 生成坐标并编码立体键，再由 {@link NamingEngine} 回算名称，
 * 形成“名称↔结构”往返闭环。
 */
public final class NameParser {
    private NameParser() {}

    public static class ParseException extends RuntimeException {
        public ParseException(String msg) { super(msg); }
    }

    public static class Parsed {
        public Molecule molecule;
        public List<Layout.EzHint> ezHints = new ArrayList<>();
        public Map<Integer, String> rsHints = new LinkedHashMap<>();
        public List<String> warnings = new ArrayList<>();
        /** 母体骨架原子顺序（位次 1..n 或环序），供立体感知布局。 */
        public List<Integer> skeletonOrder = new ArrayList<>();
        public boolean skeletonRing;
    }

    // ---------------- 词法 ----------------

    enum TType { NUM, WORD, HYPHEN, COMMA, LP, RP, N }

    static final class T {
        final TType t; final String s;
        T(TType t, String s) { this.t = t; this.s = s; }
        public String toString() { return t + ":" + s; }
    }

    private static final String[] WORDS = buildWords();

    private static String[] buildWords() {
        List<String> w = new ArrayList<>();
        // 母体/后缀相关
        w.addAll(Arrays.asList("甲烷","乙烷","丙烷","丁烷","戊烷","己烷","庚烷","辛烷","壬烷","癸烷",
                "十一烷","十二烷","十三烷","十四烷","十五烷"));
        w.addAll(Arrays.asList("甲","乙","丙","丁","戊","己","庚","辛","壬","癸",
                "一","二","三","四","五","六","七","八","九","十","十一","十二"));
        w.addAll(Arrays.asList("烷","烯","炔","醇","酚","胺","醛","酮","酸","腈","酯","基",
                "环","苯","萘","硫醇","硫酚","烯基","炔基","磺酸"));
        w.addAll(Arrays.asList("甲酸","乙酸","丙酸","丁酸","戊酸","己酸","庚酸","辛酸","壬酸","癸酸",
                "苯甲酸","苯磺酸","甲磺酸"));
        w.addAll(Arrays.asList("甲酰氯","乙酰氯","丙酰氯","丁酰氯","苯甲酰氯",
                "甲酰胺","乙酰胺","丙酰胺","苯甲酰胺","环己烷甲酰胺",
                "甲腈","乙腈","丙腈","苯甲腈","环己烷甲腈",
                "甲醛","乙醛","丙醛","丁醛","苯甲醛","环己烷甲醛",
                "环己烷甲酸","环己烷甲酰氯"));
        // 取代基
        w.addAll(Arrays.asList("甲基","乙基","丙基","丁基","戊基","己基","庚基","辛基","壬基","癸基",
                "异丙基","异丁基","仲丁基","叔丁基","新戊基","烯丙基","苄基","苯甲基",
                "乙烯基","乙炔基","苯基","萘基",
                "环丙基","环丁基","环戊基","环己基","环庚基","环辛基",
                "羟基","氨基","二甲氨基","甲氨基","乙氨基","二乙氨基","硝基","亚硝基","巯基","氧亚基","硫氧亚基",
                "氟","氯","溴","碘",
                "甲氧基","乙氧基","丙氧基","丁氧基","戊氧基","异丙氧基","叔丁氧基","苯氧基",
                "甲硫基","乙硫基",
                "羟甲基","氨甲基","氯甲基","溴甲基","氟甲基","碘甲基",
                "羧基","磺酸基","甲酰基","氰基",
                "甲苯","乙苯","丙苯"));
        // 按长度降序，保证最长匹配
        w.sort((a, b) -> Integer.compare(b.length(), a.length()));
        return w.toArray(new String[0]);
    }

    static List<T> lex(String s) {
        List<T> toks = new ArrayList<>();
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c)) { i++; continue; }
            if (Character.isDigit(c)) {
                int j = i;
                while (j < s.length() && Character.isDigit(s.charAt(j))) j++;
                toks.add(new T(TType.NUM, s.substring(i, j)));
                i = j; continue;
            }
            if (c == '-') { toks.add(new T(TType.HYPHEN, "-")); i++; continue; }
            if (c == ',') { toks.add(new T(TType.COMMA, ",")); i++; continue; }
            if (c == '(') { toks.add(new T(TType.LP, "(")); i++; continue; }
            if (c == ')') { toks.add(new T(TType.RP, ")")); i++; continue; }
            if (c == 'N') { toks.add(new T(TType.N, "N")); i++; continue; }
            if (c == 'E' || c == 'Z' || c == 'R' || c == 'S') {
                // 立体词头已在预处理剥离；残留则作为词
                toks.add(new T(TType.WORD, String.valueOf(c))); i++; continue;
            }
            // 中文/其他：词典最长匹配
            String hit = null;
            for (String word : WORDS) {
                if (s.startsWith(word, i)) { hit = word; break; }
            }
            if (hit != null) { toks.add(new T(TType.WORD, hit)); i += hit.length(); }
            else { toks.add(new T(TType.WORD, String.valueOf(c))); i++; }
        }
        return toks;
    }

    // ---------------- 入口 ----------------

    public static Parsed parse(String rawName) {
        if (rawName == null || rawName.trim().isEmpty()) throw new ParseException("请输入名称");
        String s = rawName.trim();
        s = s.replace('（', '(').replace('）', ')').replace('，', ',')
             .replace('－', '-').replace('—', '-').replace('–', '-').replace('　', ' ');
        s = s.replaceAll("\\s+", "");

        Parsed out = new Parsed();
        List<Directive> dirs = extractStereo(s);
        // 去掉立体前缀组（可能连续多个）
        s = s.replaceAll("^\\([0-9EZRS,]+\\)", "");
        s = s.replaceAll("^\\([0-9EZRS,]+\\)", "");

        List<T> toks = lex(s);
        Parser p = new Parser(toks, out);
        p.parseName();
        out.skeletonOrder.addAll(p.posAtom.values());
        out.skeletonRing = p.parentRing;
        p.resolveDirectives(dirs);
        return out;
    }

    static final class Directive { int loc = -1; char desc; }

    private static final Pattern STEREO_GROUP = Pattern.compile("^\\(([0-9EZRS,]+)\\)");

    private static List<Directive> extractStereo(String s) {
        List<Directive> dirs = new ArrayList<>();
        while (true) {
            Matcher m = STEREO_GROUP.matcher(s);
            if (!m.find()) break;
            for (String item : m.group(1).split(",")) {
                Matcher im = Pattern.compile("([0-9]*)([EZRS])").matcher(item);
                if (im.matches()) {
                    Directive d = new Directive();
                    d.loc = im.group(1).isEmpty() ? -1 : Integer.parseInt(im.group(1));
                    d.desc = im.group(2).charAt(0);
                    dirs.add(d);
                }
            }
            s = s.substring(m.end());
        }
        return dirs;
    }

    // ---------------- 递归下降 ----------------

    static final class PrefixSpec {
        List<String> locs = new ArrayList<>(); // 数字或 "N"
        boolean nLocant;
        WordRef phrase;
        List<T> parenTokens;
        boolean complexParen;
    }

    static final class WordRef { final String word; WordRef(String w) { word = w; } }

    static final class Parser {
        final List<T> t;
        int idx = 0;
        final Parsed out;
        final Molecule mol = new Molecule();
        final Map<Integer, Integer> posAtom = new LinkedHashMap<>(); // 母体位次 -> 原子 id
        int suffixN = -1;            // 酰胺/胺后缀氮
        int suffixAnchor = -1;       // 后缀在骨架上的锚点原子
        final Map<Integer, Integer> dblBondByLoc = new LinkedHashMap<>();
        final Map<Integer, Integer> trpBondByLoc = new LinkedHashMap<>();
        Integer singleSuffixLoc;
        final List<Integer> suffixLocs = new ArrayList<>();
        boolean parentRing;

        Parser(List<T> t, Parsed out) { this.t = t; this.out = out; }

        T peek() { return idx < t.size() ? t.get(idx) : null; }
        T peek(int k) { return idx + k < t.size() ? t.get(idx + k) : null; }
        T next() { return t.get(idx++); }
        boolean atEnd() { return idx >= t.size(); }

        void parseName() {
            List<PrefixSpec> prefixes = new ArrayList<>();
            while (!atEnd()) {
                if (peek().t == TType.HYPHEN) next(); // 块间分隔
                if (atEnd()) break;
                if (isParentStart()) break;
                PrefixSpec ps = parsePrefixBlock();
                if (ps.locs.isEmpty() && !ps.nLocant) ps.locs.add("1"); // 如“异丙基苯”省略的 1 位
                prefixes.add(ps);
            }
            parseParent();
            attachPrefixes(prefixes);
        }

        // ---- 前缀块：位次表 '-' 短语 ----
        PrefixSpec parsePrefixBlock() {
            PrefixSpec ps = new PrefixSpec();
            parseLocantListInto(ps);
            if (peek() != null && peek().t == TType.HYPHEN) next();
            parsePhraseInto(ps);
            return ps;
        }

        void parseLocantListInto(PrefixSpec ps) {
            while (true) {
                T c = peek();
                if (c == null) break;
                if (c.t == TType.N) { ps.locs.add("N"); ps.nLocant = true; next(); }
                else if (c.t == TType.NUM) { ps.locs.add(c.s); next(); }
                else break;
                if (peek() != null && peek().t == TType.COMMA) { next(); continue; }
                break;
            }
        }

        void parsePhraseInto(PrefixSpec ps) {
            T c = peek();
            if (c != null && c.t == TType.LP) {
                next();
                List<T> inner = new ArrayList<>();
                int depth = 1;
                while (!atEnd() && depth > 0) {
                    T x = next();
                    if (x.t == TType.LP) depth++;
                    if (x.t == TType.RP) { depth--; if (depth == 0) break; }
                    inner.add(x);
                }
                ps.complexParen = true;
                ps.parenTokens = inner;
            } else if (c != null && c.t == TType.WORD) {
                // 跳过外层倍数词（二/三…），它不影响建图（位次数已决定实例数）
                if (isMultiplier(c.s) && peek(1) != null && peek(1).t == TType.WORD) next();
                ps.phrase = new WordRef(next().s);
            } else {
                throw new ParseException("无法解析取代基片段（位置 " + idx + "）");
            }
        }

        static boolean isMultiplier(String w) {
            return w.equals("二") || w.equals("三") || w.equals("四") || w.equals("五")
                    || w.equals("六") || w.equals("七") || w.equals("八") || w.equals("九") || w.equals("十");
        }

        /** 当前位置是否为母体核心起点（用于区分前缀块与母体）。 */
        boolean isParentStart() {
            T c = peek();
            if (c == null) return true;
            if (c.t == TType.WORD) {
                return PARENT_HEADS.contains(c.s) || PARENT_WORDS.contains(c.s);
            }
            if (c.t == TType.NUM) {
                // 试探解析 “位次表 '-'”，再看后面是否母体构词（区分 1980 母体前导位次与前缀块）
                int save = idx;
                try {
                    if (peek() == null || peek().t != TType.NUM) return false;
                    next(); // 第一个 NUM
                    while (peek() != null && peek().t == TType.COMMA) {
                        next(); // ,
                        if (peek() == null || peek().t != TType.NUM) return false;
                        next();
                    }
                    if (peek() == null || peek().t != TType.HYPHEN) return false;
                    next(); // -
                    T after = peek();
                    if (after == null || after.t != TType.WORD) return false;
                    String w = after.s;
                    if (PARENT_HEADS.contains(w) || PARENT_WORDS.contains(w) || STEM_CHARS.contains(w)) return true;
                    // “二/三 + 词根/后缀” 不会出现在连字符后紧跟（倍数在前缀短语中位于取代基词前）
                    return false;
                } finally { idx = save; }
            }
            return false;
        }

        static final java.util.Set<String> PARENT_HEADS = new java.util.HashSet<>(Arrays.asList(
                "环", "苯", "萘", "甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸",
                "甲烷","乙烷","丙烷","丁烷","戊烷","己烷","庚烷","辛烷","壬烷","癸烷",
                "甲酸","乙酸","丙酸","丁酸","戊酸","己酸","庚酸","辛酸","壬酸","癸酸","苯甲酸",
                "甲酰胺","乙酰胺","丙酰胺","苯甲酰胺","环己烷甲酰胺",
                "甲腈","乙腈","丙腈","苯甲腈","环己烷甲腈",
                "甲醛","乙醛","丙醛","丁醛","苯甲醛","环己烷甲醛",
                "甲酰氯","乙酰氯","丙酰氯","丁酰氯","苯甲酰氯","环己烷甲酰氯",
                "环己烷甲酸","苯磺酸","甲磺酸","磺酸",
                "甲苯","乙苯","丙苯"));
        static final java.util.Set<String> PARENT_WORDS = new java.util.HashSet<>(Arrays.asList(
                "烷","烯","炔","醇","酚","胺","醛","酮","酸","腈","酯","硫醇","硫酚","磺酸"));
        static final java.util.Set<String> STEM_CHARS = new java.util.HashSet<>(Arrays.asList(
                "甲","乙","丙","丁","戊","己","庚","辛","壬","癸","十一","十二"));
        static final java.util.Set<String> SUFFIX_WORDS = new java.util.HashSet<>(Arrays.asList(
                "烷","烯","炔","醇","酚","胺","醛","酮","酸","腈","酯","硫醇","硫酚","磺酸","烯基","炔基","基"));

        // ---- 母体构建 ----
        void parseParent() {
            // 保留名：甲苯 / 乙苯 / 丙苯（单取代苯，取代基在 1 位）
            if (peek() != null && peek().t == TType.WORD
                    && (peek().s.equals("甲苯") || peek().s.equals("乙苯") || peek().s.equals("丙苯"))) {
                String w = next().s;
                Map<Integer, Integer> ring = buildRing(6, true);
                int root = FragmentBuilder.build(mol, w.equals("甲苯") ? "甲基" : w.equals("乙苯") ? "乙基" : "丙基");
                mol.addBond(ring.get(1), root, 1);
                suffixAnchor = ring.get(1);
                idx = t.size();
                return;
            }
            // 1980 前导位次（如 2-丁醇 / 2,4-己二烯）
            List<Integer> leadLocs = tryLeadingLocants();

            boolean ring = false, benzene = false, naph = false;
            if (peek() != null && peek().t == TType.WORD && "环".equals(peek().s)) { next(); ring = true; }
            else if (peek() != null && peek().t == TType.WORD && "苯".equals(peek().s)) { next(); ring = true; benzene = true; }
            else if (peek() != null && peek().t == TType.WORD && "萘".equals(peek().s)) { next(); ring = true; naph = true; }

            // 完整母体词（乙酸/乙酰胺/…）或词根
            String head = null;
            if (peek() != null && peek().t == TType.WORD) {
                String w = peek().s;
                if (PARENT_HEADS.contains(w) && (w.endsWith("酸") || w.endsWith("酰胺") || w.endsWith("腈")
                        || w.endsWith("醛") || w.endsWith("酰氯") || w.endsWith("磺酸")
                        || w.endsWith("烷") || w.equals("苯") || w.equals("萘"))) {
                    head = next().s;
                } else if (STEM_CHARS.contains(w)) {
                    head = next().s;
                    // 可能紧跟“烷”
                    if (peek() != null && peek().t == TType.WORD && "烷".equals(peek().s)) next();
                } else if (PARENT_WORDS.contains(w)) {
                    head = next().s; // 罕见：直接后缀
                } else {
                    // 可能是 “环己烷” 已在前面消费环后剩 “己烷”？环已单独消费，这里处理 “己烷”
                    if (w.length() == 2 && STEM_CHARS.contains(w.substring(0, 1)) && w.endsWith("烷")) {
                        head = next().s;
                    } else throw new ParseException("无法识别母体词根：" + w);
                }
            }

            // 完整母体词中携带的环信息（苯甲酸 / 环己烷甲酸 / 苯甲酰胺 等）
            if (head != null) {
                if (head.contains("苯")) { benzene = true; ring = true; }
                if (head.contains("萘")) { naph = true; ring = true; }
                if (head.contains("环己") || head.startsWith("环")) { ring = true; }
            }
            this.parentRing = ring;

            // 依据剩余 token + 已消费 head 决定后缀类型并构建
            String rest = joinRemaining();
            String all = (head == null ? "" : head) + rest;
            // 酯：以 酯 结尾
            if (all.endsWith("酯")) { parseEster(head, leadLocs, ring, benzene, naph); return; }
            if (all.contains("酰氯") || all.endsWith("酰氯")) { parseAcylHalide(head, leadLocs, ring, benzene, naph); return; }
            if (all.endsWith("酰胺")) { parseAmide(head, leadLocs, ring, benzene, naph); return; }
            if (all.endsWith("腈")) { parseNitrile(head, leadLocs, ring, benzene, naph); return; }
            if (all.endsWith("醛")) { parseAldehyde(head, leadLocs, ring, benzene, naph); return; }
            if (all.endsWith("酮")) { parseKetone(head, leadLocs, ring, benzene, naph); return; }
            if (all.endsWith("硫醇") || all.endsWith("硫酚")) { parseAlcohol(head, leadLocs, ring, benzene, naph, true); return; }
            if (all.endsWith("醇") || all.endsWith("酚")) { parseAlcohol(head, leadLocs, ring, benzene, naph, false); return; }
            if (all.endsWith("胺")) { parseAmine(head, leadLocs, ring, benzene, naph); return; }
            if (all.endsWith("酸")) { parseAcid(head, leadLocs, ring, benzene, naph); return; }
            // 纯母体氢化物（烷/烯/炔/环/苯/萘）
            parseHydride(head, leadLocs, ring, benzene, naph);
        }

        /** 消费 “NUM(,NUM)* -” 前导位次，返回位次列表（没有则空）。 */
        List<Integer> tryLeadingLocants() {
            List<Integer> locs = new ArrayList<>();
            int save = idx;
            if (peek() != null && peek().t == TType.NUM) {
                while (true) {
                    T c = next();
                    locs.add(Integer.parseInt(c.s));
                    if (peek() != null && peek().t == TType.COMMA) { next(); continue; }
                    break;
                }
                if (peek() != null && peek().t == TType.HYPHEN) { next(); return locs; }
                idx = save;
                return new ArrayList<>();
            }
            return locs;
        }

        String joinRemaining() {
            StringBuilder sb = new StringBuilder();
            for (int i = idx; i < t.size(); i++) sb.append(t.get(i).s);
            return sb.toString();
        }

        // ---- 骨架构建 ----

        int stemCarbonCount(String head) {
            if (head == null) return 0;
            if (head.equals("苯")) return 6;
            if (head.equals("萘")) return 10;
            String h = head.startsWith("环") ? head.substring(1) : head; // 环己烷甲酸 → 己…
            for (int i = 0; i < Chinese.STEM.length; i++) if (h.startsWith(Chinese.STEM[i])) return i + 1;
            if (h.startsWith("十一")) return 11;
            if (h.startsWith("十二")) return 12;
            return 0;
        }

        /** 构建链骨架（位置 1..n 依次为原子），返回位置->原子映射（写入 posAtom）。 */
        Map<Integer, Integer> buildChain(int n) {
            Map<Integer, Integer> m2 = new LinkedHashMap<>();
            int prev = -1;
            for (int pos = 1; pos <= n; pos++) {
                int a = mol.addAtom("C", 0, 0).id;
                m2.put(pos, a);
                if (prev >= 0) mol.addBond(prev, a, 1);
                prev = a;
            }
            posAtom.putAll(m2);
            return m2;
        }

        /** 构建碳环骨架；aromatic=true 用 Kekulé 交替双键。返回位置->原子（位置按环顺序，1 为起点）。 */
        Map<Integer, Integer> buildRing(int size, boolean aromatic) {
            Map<Integer, Integer> m2 = new LinkedHashMap<>();
            List<Integer> ids = new ArrayList<>();
            for (int pos = 1; pos <= size; pos++) {
                int a = mol.addAtom("C", 0, 0).id;
                m2.put(pos, a); ids.add(a);
            }
            for (int pos = 1; pos <= size; pos++) {
                int a = ids.get(pos - 1), b = ids.get(pos % size);
                int order = aromatic && (pos % 2 == 1) ? 2 : 1; // 1-2,3-4,5-6 双键
                Bond bd = mol.addBond(a, b, order);
                if (order == 2) dblBondByLoc.put(Math.min(pos, (pos % size) + 1), bd.id);
            }
            posAtom.putAll(m2);
            return m2;
        }

        Map<Integer, Integer> buildNaph() {
            // 萘：两个稠合六环，10 碳 11 键（Kekulé 简化）。位置按标准编号 1..8 + 稠合位用 9,10。
            Map<Integer, Integer> m2 = new LinkedHashMap<>();
            List<Integer> ids = new ArrayList<>();
            for (int i = 0; i < 10; i++) { int a = mol.addAtom("C", 0, 0).id; m2.put(i + 1, a); ids.add(a); }
            // 外环顺序（按解析器自由编号即可，布局/命名会重新识别）：0..9 周长
            int[][] edges = {
                    {0,1,2},{1,2,1},{2,3,2},{3,4,1},{4,5,2},{5,6,1},{6,7,2},{7,8,1},{8,9,2},{9,0,1},
                    {4,9,2}}; // 稠合边
            for (int[] e : edges) {
                Bond bd = mol.addBond(ids.get(e[0]), ids.get(e[1]), e[2]);
                if (e[2] == 2) dblBondByLoc.put(Math.min(e[0] + 1, e[1] + 1), bd.id);
            }
            posAtom.putAll(m2);
            return m2;
        }

        /** 解析母体中穿插的位次片段（2017 式 -locs- 与倍数+烯/炔/后缀），为链/环设置重键。 */
        void applyUnsaturationSegments(List<Integer> leadLocs, boolean ring) {
            // 消耗剩余 token 中的 “- NUM(,NUM)* - [multi] 烯/炔” 片段
            while (!atEnd()) {
                if (peek().t == TType.HYPHEN) next();
                if (atEnd()) break;
                if (peek().t == TType.NUM) {
                    List<Integer> locs = new ArrayList<>();
                    while (peek() != null && peek().t == TType.NUM) {
                        locs.add(Integer.parseInt(next().s));
                        if (peek() != null && peek().t == TType.COMMA) next(); else break;
                    }
                    if (peek() != null && peek().t == TType.HYPHEN) next();
                    String mor = "";
                    if (peek() != null && peek().t == TType.WORD) {
                        String w = peek().s;
                        if (isMultiplier(w)) { next(); w = peek().s; }
                        if (w.equals("烯") || w.equals("炔") || w.equals("烯基") || w.equals("炔基")) {
                            next();
                            for (int loc : locs) {
                                Integer pa = posAtom.get(loc), pb = posAtom.get(loc + 1);
                                if (pa != null && pb != null) {
                                    Bond bd = mol.bondBetween(pa, pb);
                                    if (bd != null) { bd.order = w.contains("烯") ? 2 : 3;
                                        if (w.contains("烯")) dblBondByLoc.put(loc, bd.id);
                                        else trpBondByLoc.put(loc, bd.id); }
                                }
                            }
                            continue;
                        } else {
                            // 位次属于后缀（醇/酮/胺…），记录全部后缀位次
                            suffixLocs.addAll(locs);
                            singleSuffixLoc = locs.get(0);
                            // 不消费该 WORD，交回后缀处理
                            continue;
                        }
                    }
                } else if (peek().t == TType.WORD) {
                    String w = next().s;
                    if (w.equals("烯") || w.equals("炔")) {
                        // 无前导位次的环内双键（环己烯）：设 1-2 为双键
                        Integer a = posAtom.get(1), b = posAtom.get(2);
                        if (a != null && b != null) {
                            Bond bd = mol.bondBetween(a, b);
                            if (bd != null) { bd.order = w.equals("烯") ? 2 : 3;
                                if (w.equals("烯")) dblBondByLoc.put(1, bd.id); else trpBondByLoc.put(1, bd.id); }
                        }
                    }
                    // 其他后缀词由各 parse* 方法自行处理（正常不会走到，因为分支已按尾部识别）
                } else break;
            }
        }

        // ---- 各后缀母体 ----

        void parseHydride(String head, List<Integer> lead, boolean ring, boolean benzene, boolean naph) {
            if (naph) { buildNaph(); return; }
            if (benzene) { buildRing(6, true); return; }
            if (ring) {
                int n = stemCarbonCount(head) > 0 ? stemCarbonCount(head) : 0;
                if (n <= 0) n = findStemInRemaining();
                buildRing(n, false);
                if (!lead.isEmpty()) applyLeadDoubleLocs(lead);
                else applyUnsaturationSegments(lead, true);
                consumeTrailingHydrideWords();
            } else {
                int n = stemCarbonCount(head);
                if (n <= 0) n = findStemInRemaining();
                buildChain(n);
                if (!lead.isEmpty()) applyLeadHydrideBonds(lead);
                else applyUnsaturationSegments(lead, false);
                consumeTrailingHydrideWords();
            }
        }

        /** 1980 式前导位次（2-丁烯 / 2,4-己二烯）：按尾部烯/炔词在对应位次建重键。 */
        void applyLeadHydrideBonds(List<Integer> locs) {
            boolean hasEne = remainingContainsWord("烯");
            boolean hasYne = remainingContainsWord("炔");
            for (int loc : locs) {
                Integer a = posAtom.get(loc), b = posAtom.get(loc + 1);
                if (a == null || b == null) continue;
                Bond bd = mol.bondBetween(a, b);
                if (bd == null) continue;
                if (hasYne && !hasEne) { bd.order = 3; trpBondByLoc.put(loc, bd.id); }
                else { bd.order = 2; dblBondByLoc.put(loc, bd.id); }
            }
        }

        boolean remainingContainsWord(String sub) {
            for (int i = idx; i < t.size(); i++)
                if (t.get(i).t == TType.WORD && t.get(i).s.contains(sub)) return true;
            return false;
        }

        /** 消费母体尾部剩余词（键级已由前导位次或位次片段逻辑设置）。 */
        void consumeTrailingHydrideWords() {
            while (!atEnd()) next();
        }

        int findStemInRemaining() {
            for (int i = idx; i < t.size(); i++) {
                if (t.get(i).t == TType.WORD && STEM_CHARS.contains(t.get(i).s)) return stemCarbonCount(t.get(i).s);
            }
            return 0;
        }

        void applyLeadChainBonds(List<Integer> locs) {
            for (int loc : locs) {
                // 前导位次后通常紧跟 烯/炔 词；由 applyUnsaturation/consume 处理词，这里仅占位
            }
        }
        void applyLeadDoubleLocs(List<Integer> locs) {
            for (int loc : locs) {
                Integer a = posAtom.get(loc), b = posAtom.get(loc + 1);
                if (a == null) { // 环：loc 与 loc+1（模 n）
                    int n = posAtom.size();
                    a = posAtom.get(loc); b = posAtom.get(loc == n ? 1 : loc + 1);
                }
                if (a != null && b != null) { Bond bd = mol.bondBetween(a, b); if (bd != null) { bd.order = 2; dblBondByLoc.put(loc, bd.id); } }
            }
        }

        void parseAlcohol(String head, List<Integer> lead, boolean ring, boolean benzene, boolean naph, boolean thiol) {
            boolean phenol = !thiol && remainingEndsWith("酚");
            if (benzene || phenol) {
                buildRing(6, true);
                int loc = lead.isEmpty() ? 1 : lead.get(0);
                int c = posAtom.get(loc);
                int o = mol.addAtom(thiol ? "S" : "O", 0, 0).id;
                mol.addBond(c, o, 1); suffixAnchor = c; suffixN = -1; singleSuffixLoc = loc;
                consumeRemainingSuffixWords();
                return;
            }
            int n;
            if (ring) {
                n = stemCarbonCount(head); if (n <= 0) n = findStemInRemaining();
                buildRing(n, false);
                applyLeadDoubleLocs(lead);
                applyUnsaturationSegments(lead, true);
            } else {
                n = stemCarbonCount(head); if (n <= 0) n = findStemInRemaining();
                buildChain(n);
                applyLeadChainBonds(lead);
                applyUnsaturationSegments(lead, false);
            }
            // 后缀位次：2017 片段记录的 suffixLocs 优先；否则用 1980 前导位次；否则 1 位
            List<Integer> locsToAttach = !suffixLocs.isEmpty() ? suffixLocs
                    : (!lead.isEmpty() ? lead : List.of(1));
            int firstC = -1;
            for (int loc : locsToAttach) {
                Integer cid = posAtom.get(loc);
                if (cid == null) continue;
                int het = mol.addAtom(thiol ? "S" : "O", 0, 0).id;
                mol.addBond(cid, het, 1);
                if (firstC < 0) firstC = cid;
            }
            suffixAnchor = firstC >= 0 ? firstC : posAtom.get(1);
            singleSuffixLoc = locsToAttach.get(0);
            consumeRemainingSuffixWords();
        }

        boolean remainingEndsWith(String w) {
            for (int i = t.size() - 1; i >= idx; i--) if (t.get(i).t == TType.WORD) return t.get(i).s.endsWith(w) || t.get(i).s.equals(w);
            return false;
        }

        /** 消费后缀尾部词（醇/酚/硫醇 及倍数、位次片段已处理部分）。 */
        void consumeRemainingSuffixWords() {
            while (!atEnd()) next();
        }

        void parseAmine(String head, List<Integer> lead, boolean ring, boolean benzene, boolean naph) {
            if (benzene) {
                buildRing(6, true);
                int c = posAtom.get(1);
                int n = mol.addAtom("N", 0, 0).id;
                mol.addBond(c, n, 1); suffixN = n; suffixAnchor = c; singleSuffixLoc = 1;
                consumeRemainingSuffixWords();
                return;
            }
            if (ring) {
                int n = stemCarbonCount(head); if (n <= 0) n = findStemInRemaining();
                buildRing(n, false);
                applyUnsaturationSegments(lead, true);
                int loc = singleSuffixLoc != null ? singleSuffixLoc : (lead.isEmpty() ? 1 : lead.get(0));
                int c = posAtom.get(loc);
                int nAtom = mol.addAtom("N", 0, 0).id;
                mol.addBond(c, nAtom, 1); suffixN = nAtom; suffixAnchor = c; singleSuffixLoc = loc;
                consumeRemainingSuffixWords();
            } else {
                int n = stemCarbonCount(head); if (n <= 0) n = findStemInRemaining();
                buildChain(n);
                applyUnsaturationSegments(lead, false);
                int loc = singleSuffixLoc != null ? singleSuffixLoc : (lead.isEmpty() ? 1 : lead.get(lead.size() - 1));
                int c = posAtom.get(loc);
                int nAtom = mol.addAtom("N", 0, 0).id;
                mol.addBond(c, nAtom, 1); suffixN = nAtom; suffixAnchor = c; singleSuffixLoc = loc;
                consumeRemainingSuffixWords();
            }
        }

        void parseAcid(String head, List<Integer> lead, boolean ring, boolean benzene, boolean naph) {
            // 环外挂酸：苯 已消费为 benzene；head 可能是 “苯甲酸” 整体? 我们在 parseParent 已把完整词 head 消费
            if (benzene) {
                buildRing(6, true);
                int c = posAtom.get(1);
                int cc = mol.addAtom("C", 0, 0).id; // 羧基碳
                mol.addBond(c, cc, 1);
                int o1 = mol.addAtom("O", 0, 0).id; mol.addBond(cc, o1, 2);
                int o2 = mol.addAtom("O", 0, 0).id; mol.addBond(cc, o2, 1);
                suffixAnchor = c;
                consumeRemainingSuffixWords();
                return;
            }
            if (ring) {
                int n = naph ? 10 : stemCarbonCount(head);
                if (n <= 0) n = findStemInRemaining();
                if (naph) buildNaph(); else buildRing(n, false);
                int loc = lead.isEmpty() ? 1 : lead.get(0);
                int c = posAtom.get(loc);
                int cc = mol.addAtom("C", 0, 0).id;
                mol.addBond(c, cc, 1);
                int o1 = mol.addAtom("O", 0, 0).id; mol.addBond(cc, o1, 2);
                int o2 = mol.addAtom("O", 0, 0).id; mol.addBond(cc, o2, 1);
                suffixAnchor = c; singleSuffixLoc = loc;
                consumeRemainingSuffixWords();
                return;
            }
            // 链酸：head 如 乙酸（n=2，含羧基碳）或 乙（已消费词根，后面剩 酸）
            int n = stemCarbonCount(head);
            if (n <= 0) n = findStemInRemaining();
            buildChain(n);
            int cc = posAtom.get(1); // 羧基碳为 1 位
            int o1 = mol.addAtom("O", 0, 0).id; mol.addBond(cc, o1, 2);
            int o2 = mol.addAtom("O", 0, 0).id; mol.addBond(cc, o2, 1);
            suffixAnchor = cc; singleSuffixLoc = 1;
            consumeRemainingSuffixWords();
        }

        void parseEster(String head, List<Integer> lead, boolean ring, boolean benzene, boolean naph) {
            // 找到末尾 “酯”，其前一个词是醇侧烷基词根（甲/乙/… 或 异丙…）或括号片段
            // 简化：先建酸侧骨架与羰基，再处理醇侧。
            // 回退索引到酯之前解析醇侧：这里基于 token 流，idx 已在 head 之后；直接扫描剩余 token。
            List<T> rem = new ArrayList<>(t.subList(idx, t.size()));
            // 醇侧 = 最后一个 WORD（词根）或 LP...RP
            String alcoholStem = null;
            List<T> alcoholParen = null;
            int esterIdxInRem = -1;
            for (int i = 0; i < rem.size(); i++) if (rem.get(i).t == TType.WORD && "酯".equals(rem.get(i).s)) esterIdxInRem = i;
            // 酯前的醇部分
            int before = esterIdxInRem - 1;
            // 跳过醇侧可能的倍数? 不会
            if (before >= 0 && rem.get(before).t == TType.WORD) alcoholStem = rem.get(before).s;
            else if (before >= 0 && rem.get(before).t == TType.RP) {
                // 找匹配 LP
                int depth = 0, start = before;
                for (int i = before; i >= 0; i--) {
                    if (rem.get(i).t == TType.RP) depth++;
                    if (rem.get(i).t == TType.LP) { depth--; if (depth == 0) { start = i; break; } }
                }
                alcoholParen = new ArrayList<>(rem.subList(start + 1, before));
            }
            // 酸侧骨架：苯/环/链（head 可能是 “乙酸”/“苯甲酸” 已被消费为 head）
            int n;
            int acidCarbonyl;
            if (benzene) {
                buildRing(6, true);
                int ringC = posAtom.get(1);
                acidCarbonyl = mol.addAtom("C", 0, 0).id;
                mol.addBond(ringC, acidCarbonyl, 1);
            } else if (ring) {
                n = naph ? 10 : stemCarbonCount(head); if (n <= 0) n = findStemInRemaining();
                if (naph) buildNaph(); else buildRing(n, false);
                int ringC = posAtom.get(1);
                acidCarbonyl = mol.addAtom("C", 0, 0).id;
                mol.addBond(ringC, acidCarbonyl, 1);
            } else {
                n = stemCarbonCount(head); if (n <= 0) n = findStemInRemaining();
                buildChain(n);
                acidCarbonyl = posAtom.get(1); // 酸羰基碳即链 1 位
            }
            int oDouble = mol.addAtom("O", 0, 0).id; mol.addBond(acidCarbonyl, oDouble, 2);
            int esterO = mol.addAtom("O", 0, 0).id; mol.addBond(acidCarbonyl, esterO, 1);
            // 醇侧片段
            int alkRoot;
            if (alcoholParen != null) {
                alkRoot = buildSubPhrase(alcoholParen);
            } else {
                String word = alcoholStem == null ? "甲" : alcoholStem + "基";
                alkRoot = buildWordFragment(word);
            }
            mol.addBond(esterO, alkRoot, 1);
            suffixAnchor = acidCarbonyl;
            idx = t.size();
        }

        void parseAcylHalide(String head, List<Integer> lead, boolean ring, boolean benzene, boolean naph) {
            String xEl = "Cl";
            for (int i = idx; i < t.size(); i++) {
                if (t.get(i).t == TType.WORD) {
                    if (t.get(i).s.contains("氯")) xEl = "Cl";
                    else if (t.get(i).s.contains("溴")) xEl = "Br";
                    else if (t.get(i).s.contains("氟")) xEl = "F";
                    else if (t.get(i).s.contains("碘")) xEl = "I";
                }
            }
            if (benzene) {
                buildRing(6, true);
                int c = posAtom.get(1);
                int cc = mol.addAtom("C", 0, 0).id; mol.addBond(c, cc, 1);
                int o = mol.addAtom("O", 0, 0).id; mol.addBond(cc, o, 2);
                int x = mol.addAtom(xEl, 0, 0).id; mol.addBond(cc, x, 1);
                suffixAnchor = c;
            } else if (ring) {
                int n = naph ? 10 : stemCarbonCount(head); if (n <= 0) n = findStemInRemaining();
                if (naph) buildNaph(); else buildRing(n, false);
                int c = posAtom.get(1);
                int cc = mol.addAtom("C", 0, 0).id; mol.addBond(c, cc, 1);
                int o = mol.addAtom("O", 0, 0).id; mol.addBond(cc, o, 2);
                int x = mol.addAtom(xEl, 0, 0).id; mol.addBond(cc, x, 1);
                suffixAnchor = c;
            } else {
                int n = stemCarbonCount(head); if (n <= 0) n = findStemInRemaining();
                buildChain(n);
                int cc = posAtom.get(1);
                int o = mol.addAtom("O", 0, 0).id; mol.addBond(cc, o, 2);
                int x = mol.addAtom(xEl, 0, 0).id; mol.addBond(cc, x, 1);
                suffixAnchor = cc;
            }
            idx = t.size();
        }

        void parseAmide(String head, List<Integer> lead, boolean ring, boolean benzene, boolean naph) {
            int carbonyl;
            if (benzene) {
                buildRing(6, true);
                carbonyl = mol.addAtom("C", 0, 0).id;
                mol.addBond(posAtom.get(1), carbonyl, 1);
            } else if (ring) {
                int n = naph ? 10 : stemCarbonCount(head); if (n <= 0) n = findStemInRemaining();
                if (naph) buildNaph(); else buildRing(n, false);
                carbonyl = mol.addAtom("C", 0, 0).id;
                mol.addBond(posAtom.get(1), carbonyl, 1);
            } else {
                int n = stemCarbonCount(head); if (n <= 0) n = findStemInRemaining();
                buildChain(n);
                carbonyl = posAtom.get(1);
            }
            int o = mol.addAtom("O", 0, 0).id; mol.addBond(carbonyl, o, 2);
            int nAtom = mol.addAtom("N", 0, 0).id; mol.addBond(carbonyl, nAtom, 1);
            suffixN = nAtom; suffixAnchor = carbonyl;
            idx = t.size();
        }

        void parseNitrile(String head, List<Integer> lead, boolean ring, boolean benzene, boolean naph) {
            if (benzene) {
                buildRing(6, true);
                int c = posAtom.get(1);
                int cc = mol.addAtom("C", 0, 0).id; mol.addBond(c, cc, 1);
                int nAtom = mol.addAtom("N", 0, 0).id; mol.addBond(cc, nAtom, 3);
                suffixAnchor = c;
            } else if (ring) {
                int nc = naph ? 10 : stemCarbonCount(head); if (nc <= 0) nc = findStemInRemaining();
                if (naph) buildNaph(); else buildRing(nc, false);
                int c = posAtom.get(1);
                int cc = mol.addAtom("C", 0, 0).id; mol.addBond(c, cc, 1);
                int nAtom = mol.addAtom("N", 0, 0).id; mol.addBond(cc, nAtom, 3);
                suffixAnchor = c;
            } else {
                int nc = stemCarbonCount(head); if (nc <= 0) nc = findStemInRemaining();
                buildChain(nc);
                int cc = posAtom.get(1);
                int nAtom = mol.addAtom("N", 0, 0).id; mol.addBond(cc, nAtom, 3);
                suffixAnchor = cc;
            }
            idx = t.size();
        }

        void parseAldehyde(String head, List<Integer> lead, boolean ring, boolean benzene, boolean naph) {
            if (benzene) {
                buildRing(6, true);
                int c = posAtom.get(1);
                int cc = mol.addAtom("C", 0, 0).id; mol.addBond(c, cc, 1);
                int o = mol.addAtom("O", 0, 0).id; mol.addBond(cc, o, 2);
                suffixAnchor = c;
            } else if (ring) {
                int n = naph ? 10 : stemCarbonCount(head); if (n <= 0) n = findStemInRemaining();
                if (naph) buildNaph(); else buildRing(n, false);
                int c = posAtom.get(1);
                int cc = mol.addAtom("C", 0, 0).id; mol.addBond(c, cc, 1);
                int o = mol.addAtom("O", 0, 0).id; mol.addBond(cc, o, 2);
                suffixAnchor = c;
            } else {
                int n = stemCarbonCount(head); if (n <= 0) n = findStemInRemaining();
                buildChain(n);
                int cc = posAtom.get(1);
                int o = mol.addAtom("O", 0, 0).id; mol.addBond(cc, o, 2);
                suffixAnchor = cc;
            }
            idx = t.size();
        }

        void parseKetone(String head, List<Integer> lead, boolean ring, boolean benzene, boolean naph) {
            int loc = singleSuffixLoc != null ? singleSuffixLoc
                    : (lead.isEmpty() ? 2 : lead.get(0));
            if (ring) {
                int n = stemCarbonCount(head); if (n <= 0) n = findStemInRemaining();
                buildRing(n, false);
                applyUnsaturationSegments(lead, true);
                int c = posAtom.get(1); // 环酮羰基固定 1
                int o = mol.addAtom("O", 0, 0).id; mol.addBond(c, o, 2);
                suffixAnchor = c; singleSuffixLoc = 1;
            } else {
                int n = stemCarbonCount(head); if (n <= 0) n = findStemInRemaining();
                buildChain(n);
                applyUnsaturationSegments(lead, false);
                int l = singleSuffixLoc != null ? singleSuffixLoc : loc;
                int c = posAtom.get(l);
                int o = mol.addAtom("O", 0, 0).id; mol.addBond(c, o, 2);
                suffixAnchor = c; singleSuffixLoc = l;
            }
            idx = t.size();
        }

        // ---- 前缀挂载 ----

        void attachPrefixes(List<PrefixSpec> prefixes) {
            for (PrefixSpec ps : prefixes) {
                for (String loc : ps.locs) {
                    int root;
                    int attachOrder = 1;
                    if (ps.complexParen) {
                        root = buildSubPhrase(ps.parenTokens);
                    } else {
                        String w = ps.phrase.word;
                        root = buildWordFragment(w);
                        if ("氧亚基".equals(w) || "硫氧亚基".equals(w)) attachOrder = 2;
                    }
                    if ("N".equals(loc)) {
                        if (suffixN < 0) throw new ParseException("N-取代但名称中没有酰胺/胺母体氮");
                        mol.addBond(suffixN, root, 1);
                    } else {
                        int pos = Integer.parseInt(loc);
                        Integer parentAtom = posAtom.get(pos);
                        if (parentAtom == null) throw new ParseException("位次 " + pos + " 超出母体范围");
                        mol.addBond(parentAtom, root, attachOrder);
                    }
                }
            }
            out.molecule = mol;
        }

        // ---- 括号内复杂取代基短语（方案一：连接点为链 1 位） ----

        int buildSubPhrase(List<T> toks) {
            SubParser sp = new SubParser(toks, mol);
            return sp.parse();
        }

        /** 简单取代基词 → 片段根原子 id（根即与母体连接的原子）。 */
        int buildWordFragment(String w) {
            return FragmentBuilder.build(mol, w);
        }

        void resolveDirectives(List<Directive> dirs) {
            for (Directive d : dirs) {
                char c = d.desc;
                if (c == 'E' || c == 'Z') {
                    Integer bondId = null;
                    if (d.loc > 0) bondId = dblBondByLoc.get(d.loc);
                    if (bondId == null && d.loc < 0 && dblBondByLoc.size() == 1)
                        bondId = dblBondByLoc.values().iterator().next();
                    if (bondId == null) {
                        // 退而求其次：找分子中第一个双键
                        for (Bond b : mol.bonds) if (b.order == 2) { bondId = b.id; break; }
                    }
                    if (bondId != null) out.ezHints.add(new Layout.EzHint(bondId, String.valueOf(c)));
                    else out.warnings.add("名称中的 E/Z 指令未能定位双键");
                } else {
                    Integer atom = d.loc > 0 ? posAtom.get(d.loc) : (suffixAnchor >= 0 ? suffixAnchor : null);
                    if (atom == null && d.loc > 0) atom = posAtom.get(d.loc);
                    if (atom != null) out.rsHints.put(atom, String.valueOf(c));
                    else out.warnings.add("名称中的 R/S 指令未能定位手性碳");
                }
            }
        }
    }

    // ---------------- 括号短语解析器 ----------------

    static final class SubParser {
        final List<T> t; int idx = 0; final Molecule mol;
        final Map<Integer, Integer> posAtom = new LinkedHashMap<>();

        SubParser(List<T> t, Molecule mol) { this.t = t; this.mol = mol; }
        T peek() { return idx < t.size() ? t.get(idx) : null; }
        T next() { return t.get(idx++); }

        int parse() {
            List<Branch> branches = new ArrayList<>();
            // 分支块：位次表 '-' 短语（短语可能是简单词；倍数词跳过）
            while (peek() != null && peek().t == TType.NUM) {
                List<Integer> locs = new ArrayList<>();
                while (peek() != null && peek().t == TType.NUM) {
                    locs.add(Integer.parseInt(next().s));
                    if (peek() != null && peek().t == TType.COMMA) next(); else break;
                }
                if (peek() != null && peek().t == TType.HYPHEN) next();
                String word = null;
                if (peek() != null && peek().t == TType.WORD) {
                    if (Parser.isMultiplier(peek().s)) next();
                    if (peek() != null && peek().t == TType.WORD) word = next().s;
                }
                branches.add(new Branch(locs, word));
            }
            // 核心：词根 + 可选 -locs- 烯/炔 + 基
            int n = 0;
            List<Integer> dbl = new ArrayList<>(), trp = new ArrayList<>();
            String coreWord = null;
            if (peek() != null && peek().t == TType.WORD) {
                coreWord = next().s;
                for (int i = 0; i < Chinese.STEM.length; i++) if (coreWord.startsWith(Chinese.STEM[i])) n = i + 1;
                if (coreWord.startsWith("十一")) n = 11;
            }
            // 可能有 -2-烯基 片段
            while (peek() != null && peek().t == TType.HYPHEN) {
                next();
                if (peek() != null && peek().t == TType.NUM) {
                    List<Integer> locs = new ArrayList<>();
                    while (peek() != null && peek().t == TType.NUM) {
                        locs.add(Integer.parseInt(next().s));
                        if (peek() != null && peek().t == TType.COMMA) next(); else break;
                    }
                    if (peek() != null && peek().t == TType.HYPHEN) next();
                    if (peek() != null && peek().t == TType.WORD) {
                        String w = next().s;
                        if (w.contains("烯")) dbl.addAll(locs);
                        if (w.contains("炔")) trp.addAll(locs);
                    }
                } else break;
            }
            // 末尾可能剩 “基” 或 “烯基” 已消费
            if (n <= 0) throw new ParseException("无法解析取代基核心");
            // 建链：位置 1 = 连接点（根）
            List<Integer> ids = new ArrayList<>();
            for (int pos = 1; pos <= n; pos++) { int a = mol.addAtom("C", 0, 0).id; posAtom.put(pos, a); ids.add(a); }
            for (int pos = 1; pos < n; pos++) mol.addBond(ids.get(pos - 1), ids.get(pos), 1);
            for (int loc : dbl) {
                Integer a = posAtom.get(loc), b = posAtom.get(loc + 1);
                if (a != null && b != null) { Bond bd = mol.bondBetween(a, b); if (bd != null) bd.order = 2; }
            }
            for (int loc : trp) {
                Integer a = posAtom.get(loc), b = posAtom.get(loc + 1);
                if (a != null && b != null) { Bond bd = mol.bondBetween(a, b); if (bd != null) bd.order = 3; }
            }
            // 挂载分支
            for (Branch br : branches) {
                int root = FragmentBuilder.build(mol, br.word);
                for (int loc : br.locs) {
                    Integer ca = posAtom.get(loc);
                    if (ca == null) throw new ParseException("取代基支链位次越界: " + loc);
                    mol.addBond(ca, root, 1);
                }
            }
            return posAtom.get(1); // 连接点
        }

        static final class Branch { List<Integer> locs; String word; Branch(List<Integer> l, String w) { locs = l; word = w; } }
    }

    // ---------------- 简单词片段构建 ----------------

    static final class FragmentBuilder {
        static int build(Molecule m, String w) {
            if (w == null) throw new ParseException("空取代基");
            // 烷基直链
            Integer k = alkylStemCount(w);
            if (k != null) return chain(m, k);
            switch (w) {
                case "异丙基" -> {
                    int r = c(m); int a = c(m), b = c(m); m.addBond(r, a, 1); m.addBond(r, b, 1); return r;
                }
                case "异丁基" -> {
                    int r = c(m), x = c(m), m1 = c(m), m2 = c(m);
                    m.addBond(r, x, 1); m.addBond(x, m1, 1); m.addBond(x, m2, 1); return r;
                }
                case "仲丁基" -> {
                    int r = c(m), m1 = c(m), ch2 = c(m), m2 = c(m);
                    m.addBond(r, m1, 1); m.addBond(r, ch2, 1); m.addBond(ch2, m2, 1); return r;
                }
                case "叔丁基" -> {
                    int r = c(m); for (int i = 0; i < 3; i++) { int x = c(m); m.addBond(r, x, 1); } return r;
                }
                case "新戊基" -> {
                    int r = c(m), q = c(m); m.addBond(r, q, 1);
                    for (int i = 0; i < 3; i++) { int x = c(m); m.addBond(q, x, 1); } return r;
                }
                case "烯丙基" -> {
                    int r = c(m), x = c(m), y = c(m); m.addBond(r, x, 1); m.addBond(x, y, 2); return r;
                }
                case "乙烯基" -> { int r = c(m), x = c(m); m.addBond(r, x, 2); return r; }
                case "乙炔基" -> { int r = c(m), x = c(m); m.addBond(r, x, 3); return r; }
                case "苄基", "苯甲基" -> {
                    int ringRoot = benzene(m); int ch2 = c(m); m.addBond(ch2, ringRoot, 1); return ch2;
                }
                case "苯基" -> { return benzene(m); }
                case "萘基" -> { return naph(m); }
                case "环丙基" -> { return ring(m, 3, false); }
                case "环丁基" -> { return ring(m, 4, false); }
                case "环戊基" -> { return ring(m, 5, false); }
                case "环己基" -> { return ring(m, 6, false); }
                case "环庚基" -> { return ring(m, 7, false); }
                case "环辛基" -> { return ring(m, 8, false); }
                case "羟基" -> { return hetero(m, "O"); }
                case "巯基" -> { return hetero(m, "S"); }
                case "氨基" -> { return hetero(m, "N"); }
                case "亚硝基" -> { int n = hetero(m, "N"); int o = cO(m); m.addBond(n, o, 2); return n; }
                case "硝基" -> {
                    int nid = hetero(m, "N");
                    m.atom(nid).charge = 1;
                    int o1 = cO(m); m.addBond(nid, o1, 2);
                    int o2 = cO(m); m.addBond(nid, o2, 1);
                    m.atom(o2).charge = -1; m.atom(o2).h = 0;
                    return nid;
                }
                case "二甲氨基" -> { int n = hetero(m, "N"); for (int i = 0; i < 2; i++) { int x = c(m); m.addBond(n, x, 1); } return n; }
                case "甲氨基" -> { int n = hetero(m, "N"); int x = c(m); m.addBond(n, x, 1); return n; }
                case "乙氨基" -> { int n = hetero(m, "N"); int r = chain(m, 2); m.addBond(n, r, 1); return n; }
                case "二乙氨基" -> { int n = hetero(m, "N"); for (int i = 0; i < 2; i++) { int r = chain(m, 2); m.addBond(n, r, 1); } return n; }
                case "氟" -> { return hetero(m, "F"); }
                case "氯" -> { return hetero(m, "Cl"); }
                case "溴" -> { return hetero(m, "Br"); }
                case "碘" -> { return hetero(m, "I"); }
                case "氧亚基", "硫氧亚基" -> { return hetero(m, w.equals("氧亚基") ? "O" : "S"); }
                case "甲氧基" -> { int o = hetero(m, "O"); int x = c(m); m.addBond(o, x, 1); return o; }
                case "乙氧基" -> { int o = hetero(m, "O"); int r = chain(m, 2); m.addBond(o, r, 1); return o; }
                case "丙氧基" -> { int o = hetero(m, "O"); int r = chain(m, 3); m.addBond(o, r, 1); return o; }
                case "丁氧基" -> { int o = hetero(m, "O"); int r = chain(m, 4); m.addBond(o, r, 1); return o; }
                case "戊氧基" -> { int o = hetero(m, "O"); int r = chain(m, 5); m.addBond(o, r, 1); return o; }
                case "异丙氧基" -> { int o = hetero(m, "O"); int r = FragmentBuilder.build(m, "异丙基"); m.addBond(o, r, 1); return o; }
                case "叔丁氧基" -> { int o = hetero(m, "O"); int r = FragmentBuilder.build(m, "叔丁基"); m.addBond(o, r, 1); return o; }
                case "苯氧基" -> { int o = hetero(m, "O"); int r = benzene(m); m.addBond(o, r, 1); return o; }
                case "甲硫基" -> { int s = hetero(m, "S"); int x = c(m); m.addBond(s, x, 1); return s; }
                case "乙硫基" -> { int s = hetero(m, "S"); int r = chain(m, 2); m.addBond(s, r, 1); return s; }
                case "羟甲基" -> { int r = c(m); int o = hetero(m, "O"); m.addBond(r, o, 1); return r; }
                case "氨甲基" -> { int r = c(m); int n = hetero(m, "N"); m.addBond(r, n, 1); return r; }
                case "氯甲基" -> { int r = c(m); int x = hetero(m, "Cl"); m.addBond(r, x, 1); return r; }
                case "溴甲基" -> { int r = c(m); int x = hetero(m, "Br"); m.addBond(r, x, 1); return r; }
                case "氟甲基" -> { int r = c(m); int x = hetero(m, "F"); m.addBond(r, x, 1); return r; }
                case "碘甲基" -> { int r = c(m); int x = hetero(m, "I"); m.addBond(r, x, 1); return r; }
                case "羧基" -> { int cc = c(m); int o1 = cO(m); m.addBond(cc, o1, 2); int o2 = cO(m); m.addBond(cc, o2, 1); return cc; }
                case "磺酸基" -> {
                    int s = hetero(m, "S");
                    int o1 = cO(m); m.addBond(s, o1, 2);
                    int o2 = cO(m); m.addBond(s, o2, 2);
                    int o3 = cO(m); m.addBond(s, o3, 1);
                    return s;
                }
                case "氰基" -> { int cc = c(m); int n = hetero(m, "N"); m.addBond(cc, n, 3); return cc; }
                case "甲酰基" -> { int cc = c(m); int o = cO(m); m.addBond(cc, o, 2); return cc; }
                case "甲苯" -> { int r = benzene(m); int x = c(m); m.addBond(r, x, 1); return r; }
                case "乙苯" -> { int r = benzene(m); int ch2 = c(m), ch3 = c(m); m.addBond(r, ch2, 1); m.addBond(ch2, ch3, 1); return r; }
                default -> throw new ParseException("暂不支持的取代基名称：" + w);
            }
        }

        static Integer alkylStemCount(String w) {
            for (int i = 0; i < Chinese.STEM.length; i++) if ((Chinese.STEM[i] + "基").equals(w)) return i + 1;
            return null;
        }

        static int c(Molecule m) { return m.addAtom("C", 0, 0).id; }
        static int cO(Molecule m) { return m.addAtom("O", 0, 0).id; }
        static int hetero(Molecule m, String el) { return m.addAtom(el, 0, 0).id; }

        static int chain(Molecule m, int n) {
            int root = c(m);
            int prev = root;
            for (int i = 1; i < n; i++) { int a = c(m); m.addBond(prev, a, 1); prev = a; }
            return root;
        }

        static int ring(Molecule m, int size, boolean aromatic) {
            List<Integer> ids = new ArrayList<>();
            for (int i = 0; i < size; i++) ids.add(c(m));
            for (int i = 0; i < size; i++) m.addBond(ids.get(i), ids.get((i + 1) % size), aromatic && i % 2 == 0 ? 2 : 1);
            return ids.get(0);
        }

        static int benzene(Molecule m) { return ring(m, 6, true); }

        static int naph(Molecule m) {
            List<Integer> ids = new ArrayList<>();
            for (int i = 0; i < 10; i++) ids.add(c(m));
            int[][] edges = {{0,1,2},{1,2,1},{2,3,2},{3,4,1},{4,5,2},{5,6,1},{6,7,2},{7,8,1},{8,9,2},{9,0,1},{4,9,2}};
            for (int[] e : edges) m.addBond(ids.get(e[0]), ids.get(e[1]), e[2]);
            return ids.get(0);
        }
    }
}
