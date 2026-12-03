/* 应用装配与结果渲染 */
(function () {
  'use strict';
  const $ = (sel) => document.querySelector(sel);
  const $$ = (sel) => Array.from(document.querySelectorAll(sel));

  let editor = null;
  let lastResult = null;
  let rulesData = null;
  let toastTimer = null;

  function esc(s) {
    return String(s == null ? '' : s).replace(/[&<>"']/g, c =>
      ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  }

  function toast(msg, kind) {
    const t = $('#toast');
    t.textContent = msg;
    t.className = 'toast show ' + (kind || '');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => { t.className = 'toast'; }, 3200);
  }

  function setStatus(msg) { $('#canvasStatus').textContent = msg; }

  // ---------------- 选项 UI 同步 ----------------
  function clearTemplateArmed() {
    $$('#templateGrid .tpl').forEach(x => x.classList.remove('armed'));
  }

  function chooseTool(tool) {
    $$('#toolGrid .tool').forEach(b => b.classList.remove('active'));
    editor.disarmTemplate();
    clearTemplateArmed();
    if (tool === 'select') {
      editor.setTool('select');
      $('[data-tool="select"]').classList.add('active');
    } else if (tool === 'atom') {
      editor.setElement(editor.element);
      $('[data-tool="atom"]').classList.add('active');
    } else if (tool === 'erase') {
      editor.setTool('erase');
      $('[data-tool="erase"]').classList.add('active');
    }
  }

  function chooseBond(kind) {
    $$('#toolGrid .tool').forEach(b => b.classList.remove('active'));
    editor.disarmTemplate();
    clearTemplateArmed();
    editor.setBondKind(kind);
    const btn = $(`#toolGrid .tool[data-bond="${kind}"]`);
    if (btn) btn.classList.add('active');
  }

  function setTab(name) {
    $$('.tab').forEach(t => t.classList.toggle('active', t.dataset.tab === name));
    $$('.tab-pane').forEach(p => p.classList.toggle('active', p.id === 'tab-' + name));
    if (location.hash !== '#tab-' + name) history.replaceState(null, '', '#tab-' + name);
    if (name === 'rules' && !rulesData) loadRules();
  }

  // ---------------- 命名 ----------------
  async function runName() {
    if (!editor) return;
    const doc = editor.getDoc();
    if (!doc.atoms.length) { toast('画布为空，请先绘制分子结构或选择示例', 'error'); return; }
    const btn = $('#btnName');
    btn.disabled = true; btn.textContent = '正在命名…';
    setStatus('正在按 CCS 规则分析…');
    const orderMode = $('#orderMode').value;
    const locantStyle = $('#locantStyle').value;
    const r = await API.post('/api/name/structure', { molecule: doc, orderMode, locantStyle });
    btn.disabled = false;
    btn.innerHTML = '<svg viewBox="0 0 24 24" width="18" height="18"><path d="M5 4h14v16l-7-4-7 4z" fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round"/></svg> 命名 / 分析结构';
    if (!r.ok) { toast(r.error || '命名失败', 'error'); setStatus('命名失败'); return; }
    lastResult = r;
    renderResult(r);
    editor.showMarks(r.marks || []);
    setTab('result');
    setStatus('命名完成：' + r.chineseName);
    toast('命名完成', 'success');
    if (window.innerWidth <= 1024) $('#resultPanel').scrollIntoView({ behavior: 'smooth', block: 'start' });
  }

  function renderNameCard() {
    if (!lastResult) return;
    const mode = $('#orderMode').value;
    const style = $('#locantStyle').value;
    const key = mode + '-' + style;
    const names = lastResult.names || {};
    $('#nameMain').textContent = names[key] || lastResult.chineseName;
    $('#nameAlt1').textContent = 'CCS-2017 规范式：' + (names['alpha-2017'] || '');
    $('#nameEn').textContent = 'English IUPAC：' + (lastResult.englishName || '');
    $('#chipFormula').textContent = lastResult.formula || '';
    const modeCn = { alpha: '英文字母序', sequence: '次序规则', pinyin: '拼音字母序' }[mode] || mode;
    $('#chipMode').textContent = modeCn + ' · ' + (style === '2017' ? '2017 位次写法' : '1980 教材写法');
  }

  function locList(arr) {
    if (!arr || !arr.length) return '—';
    return arr.map(x => Array.isArray(x) ? x.join(',') : x).join(', ');
  }

  function renderResult(r) {
    $('#resultEmpty').hidden = true;
    $('#resultBody').hidden = false;
    renderNameCard();

    const sec = $('#resultSections');
    let html = '';

    // 警告
    (r.warnings || []).forEach(w => { html += `<div class="warn-box">⚠ ${esc(w)}</div>`; });

    // 母体与编号
    const p = r.parent || {};
    html += `<div class="card">
      <h3><span class="num">1</span>母体选择与编号</h3>
      <div class="kv">
        母体类型：<b>${esc(p.kindLabel || p.kind)}</b>（${p.carbonCount || '?'} 个骨架碳）<br>
        编号方案：<b>${esc(p.schemeLabel || '')}</b>
      </div>
      <table class="scheme-table">
        <thead><tr><th>编号方向</th><th>主基团位次</th><th>重键</th><th>双键</th><th>取代基位次组</th><th>选定</th></tr></thead>
        <tbody>
        ${(r.numberingSchemes || []).map(s => `<tr class="${s.chosen ? 'chosen' : ''}">
          <td class="scheme-label">${esc(s.label)}</td>
          <td>${locList(s.pcgLocs)}</td><td>${locList(s.multiLocs)}</td>
          <td>${locList(s.doubleLocs)}</td><td>${locList(s.subLocs)}</td>
          <td>${s.chosen ? '✓' : ''}</td></tr>`).join('')}
        </tbody></table>
      <div class="scheme-decide">${esc(p.decide || '')}</div>
    </div>`;

    // 官能团
    const pg = r.principalGroup || {};
    html += `<div class="card">
      <h3><span class="num">2</span>官能团优先次序</h3>
      <div class="kv">最高优先主体基团：<b>${esc(pg.categoryCn || '母体氢化物')}</b>` +
      (pg.priority ? `（优先序 ${pg.priority}，作后缀「${esc(pg.suffixCn || '')}」）` : '') + `</div>
      <div class="group-list" style="margin-top:8px">
        ${(r.groups || []).map(g => `<div class="group-row ${g.hostedByWinner ? 'hosted' : ''}">
          <span class="badge-pri">${g.priority}</span>
          <span class="g-cat">${esc(g.categoryCn)}</span>
          <span>${esc(g.label)}</span>
        </div>`).join('')}
      </div>
    </div>`;

    // 取代基排序
    const pgs = r.prefixGroups || [];
    if (pgs.length) {
      html += `<div class="card">
        <h3><span class="num">3</span>取代基与排列</h3>
        <div class="prefix-chips">
          ${pgs.map(g => `<span class="prefix-chip">${esc(g.blockCn)}<span class="en">${esc(g.blockEn)}</span></span>`).join('')}
        </div>
        <p class="hint-text" style="margin-top:8px">排列方式：${esc(r.orderMode === 'alpha' ? '按取代基英文名称字母序（CCS-2017）' : r.orderMode === 'sequence' ? '按 CIP 次序规则（较优基团后列）' : '按汉语拼音字母序')}；可在顶栏切换后即时查看不同名称。</p>
      </div>`;
    }

    // 立体化学
    const stereo = r.stereo || {};
    const ez = stereo.doubleBonds || [], rs = stereo.chiralCenters || [];
    if (ez.length || rs.length) {
      html += `<div class="card">
        <h3><span class="num">4</span>立体化学判定（CIP）</h3>`;
      ez.forEach(d => {
        html += `<div class="stereo-row ez"><span class="stereo-tag ez">${esc(d.descriptor || '?')}</span>
          双键（${d.loc} 位，键 #${d.bondId}）：${esc(d.reason || '')}</div>`;
      });
      rs.forEach(d => {
        html += `<div class="stereo-row rs"><span class="stereo-tag rs">${esc(d.descriptor || '未指定')}</span>
          手性碳（${d.loc} 位，原子 #${d.atomId}）：${esc(d.reason || '')}
          ${d.rankTrace ? `<br>CIP 配体序：${esc(d.rankTrace)}` : ''}</div>`;
      });
      html += `</div>`;
    }

    // 推理轨迹
    html += `<div class="card">
      <h3><span class="num">5</span>命名推理轨迹</h3>
      <ul class="trace-list">${(r.trace || []).map(t => `<li>${esc(t)}</li>`).join('')}</ul>
    </div>`;

    sec.innerHTML = html;
    // 条件卡片可能缺失，序号按实际卡片顺序重排
    sec.querySelectorAll('.card h3 .num').forEach((n, i) => { n.textContent = String(i + 1); });
  }

  // ---------------- 名称反查 ----------------
  async function runParse() {
    const name = $('#nameInput').value.trim();
    const errBox = $('#parseError');
    errBox.hidden = true;
    if (!name) { toast('请输入名称', 'error'); return; }
    const btn = $('#btnParse');
    btn.disabled = true; btn.textContent = '解析中…';
    const r = await API.post('/api/name/parse', { name });
    btn.disabled = false; btn.textContent = '解析名称并画回结构';
    if (!r.ok) {
      errBox.textContent = r.error || '解析失败';
      errBox.hidden = false;
      return;
    }
    const result = r.result || {};
    (result.warnings = result.warnings || []).push(...(r.warnings || []));
    lastResult = result;
    editor.loadDoc(r.molecule);
    editor.showMarks(result.marks || []);
    renderResult(result);
    setTab('result');
    toast('已画回结构：' + result.chineseName, 'success');
    setStatus('反查完成：' + name + ' → ' + result.chineseName);
    if (window.innerWidth <= 1024) $('#canvasCard')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }

  // ---------------- 规则页 ----------------
  function loadRules() {
    API.get('/api/rules').then(d => { rulesData = d; renderRules(d); }).catch(() => {
      $('#rulesBody').innerHTML = '<p class="hint-text">规则数据加载失败，请确认后端服务已启动。</p>';
    });
  }

  function ruleList(arr) { return '<ul>' + (arr || []).map(x => `<li>${esc(x)}</li>`).join('') + '</ul>'; }

  function renderRules(d) {
    const priRows = (d.functionalGroupPriority || []).map(g => `<tr>
      <td class="rank">${g.rank}</td><td><b>${esc(g.category)}</b></td><td>${esc(g.group)}</td>
      <td>${esc(g.prefix || '—')}</td><td>${esc(g.suffix || '—')}</td><td>${esc(g.example)}</td></tr>`).join('');
    $('#rulesBody').innerHTML = `
      <h3>一、官能团（特性基团）优先次序</h3>
      <p class="hint-text" style="margin:0 0 8px">排在前面的优先作母体后缀，后面的作前缀；醚、卤、硝基只能作前缀。依据中国化学会《有机化合物命名原则 2017》表 4-1。</p>
      <table class="rules-table"><thead><tr><th>序</th><th>类别</th><th>基团</th><th>前缀名</th><th>后缀名</th><th>示例</th></tr></thead>
      <tbody>${priRows}</tbody></table>
      <h3>二、主链 / 母体选择级联</h3>${ruleList(d.parentChainCascade)}
      <h3>三、编号与最低位次组比较</h3>${ruleList(d.numberingCascade)}
      <h3>四、环与链并存时的母体</h3>${ruleList(d.ringChainRule)}
      <h3>五、取代基排列顺序</h3>${ruleList(d.substituentOrdering)}
      <h3>六、CIP 优先规则与 E/Z、R/S</h3>${ruleList(d.cipRules)}
      <h3>七、两种中文位次写法</h3>${ruleList(d.nameStyles)}
      <h3>八、工具支持范围</h3>${ruleList(d.coverage)}`;
  }

  // ---------------- 初始化 ----------------
  function init() {
    const svg = $('#canvas');
    editor = new MoleculeEditor(svg, {
      bond: $('#bondLayer'), atom: $('#atomLayer'), mark: $('#markLayer'), preview: $('#previewLayer')
    }, {
      onStatus: setStatus,
      onStructureChange: () => editor.clearMarks(),
      selectTool: () => chooseTool('select'),
      atomTool: () => chooseTool('atom'),
      eraseTool: () => chooseTool('erase'),
      bondKind: (k) => chooseBond(k)
    });
    window.__editor = editor; // 调试/自动化句柄
    editor._updateUndoRedo();

    // 工具按钮
    $$('#toolGrid .tool').forEach(btn => {
      btn.addEventListener('click', () => {
        if (btn.dataset.tool === 'bond') chooseBond(btn.dataset.bond);
        else chooseTool(btn.dataset.tool);
      });
    });
    // 元素调色板
    $$('#elementPalette .el').forEach(b => b.addEventListener('click', () => {
      $$('#elementPalette .el').forEach(x => x.classList.remove('active'));
      b.classList.add('active');
      editor.disarmTemplate();
      clearTemplateArmed();
      editor.setElement(b.dataset.el);
      $$('#toolGrid .tool').forEach(x => x.classList.remove('active'));
      $('[data-tool="atom"]').classList.add('active');
    }));
    // 模板
    $$('#templateGrid .tpl').forEach(b => b.addEventListener('click', () => {
      const key = b.dataset.tpl;
      const wasArmed = b.classList.contains('armed');
      $$('#templateGrid .tpl').forEach(x => x.classList.remove('armed'));
      $$('#toolGrid .tool').forEach(x => x.classList.remove('active'));
      if (wasArmed) { editor.disarmTemplate(); setStatus('已取消基团模板'); }
      else { b.classList.add('armed'); editor.armTemplate(key); setStatus('已选择「' + b.textContent + '」，请点击画布上的目标原子'); }
    }));
    // 示例
    const sel = $('#exampleSelect');
    EXAMPLES.forEach(ex => {
      const o = document.createElement('option'); o.value = ex.id; o.textContent = ex.label; sel.appendChild(o);
    });
    sel.addEventListener('change', () => {
      const ex = EXAMPLES.find(e => e.id === sel.value);
      if (ex) { editor.loadDoc(ex.doc); editor.clearMarks(); toast('已载入示例：' + ex.label); setStatus('已载入示例 ' + ex.label + '，点击「命名 / 分析结构」'); }
    });
    // 编辑动作
    $('#btnUndo').addEventListener('click', () => editor.undo());
    $('#btnRedo').addEventListener('click', () => editor.redo());
    $('#btnClear').addEventListener('click', () => { editor.clearDoc(); sel.value = ''; toast('画布已清空'); });
    $('#btnLayout').addEventListener('click', async () => {
      const r = await API.post('/api/layout', { molecule: editor.getDoc() });
      if (r.ok) { editor.loadDoc(r.molecule); toast('已自动布局'); }
      else toast(r.error || '布局失败', 'error');
    });
    $('#btnName').addEventListener('click', runName);
    $('#orderMode').addEventListener('change', renderNameCard);
    $('#locantStyle').addEventListener('change', renderNameCard);
    // Tabs
    $$('.tab').forEach(t => t.addEventListener('click', () => setTab(t.dataset.tab)));
    $('#btnRulesTop').addEventListener('click', () => setTab('rules'));
    // 反查
    $('#btnParse').addEventListener('click', runParse);
    $('#nameInput').addEventListener('keydown', (e) => { if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) runParse(); });
    const chips = $('#parseChips');
    PARSE_CHIPS.forEach(name => {
      const b = document.createElement('button'); b.type = 'button'; b.textContent = name;
      b.addEventListener('click', () => { $('#nameInput').value = name; runParse(); });
      chips.appendChild(b);
    });
    loadRules();

    // 哈希定位标签页（#tab-rules / #tab-parse）
    const hm = location.hash.match(/^#tab-(result|parse|rules)$/);
    const initialTab = hm ? hm[1] : 'result';
    if (hm) setTab(initialTab);

    // 默认载入 R-2-丁醇示例；在结果页进入时自动命名一次展示完整能力
    const def = EXAMPLES.find(e => e.id === 'r2butanol') || EXAMPLES[0];
    if (def) {
      editor.loadDoc(def.doc);
      setStatus('默认示例：' + def.label);
      if (initialTab === 'result') setTimeout(runName, 350);
    }
  }

  document.addEventListener('DOMContentLoaded', init);
})();
