/* 原生 SVG 分子结构编辑器（无依赖） */
(function () {
  'use strict';
  const SVG_NS = 'http://www.w3.org/2000/svg';
  const VIEW_W = 1000, VIEW_H = 720;
  const HIT_R = 20;

  function svgEl(name, attrs) {
    const e = document.createElementNS(SVG_NS, name);
    if (attrs) for (const k in attrs) e.setAttribute(k, attrs[k]);
    return e;
  }

  class MoleculeEditor {
    constructor(svg, layers, hooks) {
      this.svg = svg;
      this.bondLayer = layers.bond;
      this.atomLayer = layers.atom;
      this.markLayer = layers.mark;
      this.previewLayer = layers.preview;
      this.hooks = hooks || {};
      this.doc = { atoms: [], bonds: [] };
      this.atomSeq = 1; this.bondSeq = 1;
      this.tool = 'select';
      this.bondKind = 1;          // 1|2|3|'wedge'|'hash'
      this.element = 'O';
      this.sel = null;            // {type:'atom'|'bond', id}
      this.marks = [];
      this.history = []; this.hIdx = -1;
      this.drag = null;
      this._bind();
      this.resetHistory();
      this.render();
    }

    // ---------- 文档 ----------
    loadDoc(doc) {
      this.doc = JSON.parse(JSON.stringify(doc || { atoms: [], bonds: [] }));
      this.atomSeq = this.doc.atoms.reduce((m, a) => Math.max(m, a.id + 1), 1);
      this.bondSeq = this.doc.bonds.reduce((m, b) => Math.max(m, b.id + 1), 1);
      this.sel = null; this.marks = [];
      this.resetHistory();
      this.render();
    }
    getDoc() { return JSON.parse(JSON.stringify(this.doc)); }
    clearDoc() { this.doc = { atoms: [], bonds: [] }; this.atomSeq = 1; this.bondSeq = 1; this.sel = null; this.marks = []; this.resetHistory(); this.render(); }

    resetHistory() { this.history = [this._snap()]; this.hIdx = 0; }
    _snap() { return JSON.stringify(this.doc); }
    pushHistory() {
      this.history = this.history.slice(0, this.hIdx + 1);
      this.history.push(this._snap());
      if (this.history.length > 80) this.history.shift();
      this.hIdx = this.history.length - 1;
      this._updateUndoRedo();
    }
    undo() {
      if (this.hIdx > 0) { this.hIdx--; this.doc = JSON.parse(this.history[this.hIdx]); this._afterHistory(); }
    }
    redo() {
      if (this.hIdx < this.history.length - 1) { this.hIdx++; this.doc = JSON.parse(this.history[this.hIdx]); this._afterHistory(); }
    }
    _afterHistory() {
      this.atomSeq = this.doc.atoms.reduce((m, a) => Math.max(m, a.id + 1), this.atomSeq);
      this.bondSeq = this.doc.bonds.reduce((m, b) => Math.max(m, b.id + 1), this.bondSeq);
      this.sel = null; this.marks = []; this.render(); this._updateUndoRedo();
      this.hooks.onStructureChange && this.hooks.onStructureChange();
    }
    _updateUndoRedo() {
      const u = document.getElementById('btnUndo'), r = document.getElementById('btnRedo');
      if (u) u.disabled = this.hIdx <= 0;
      if (r) r.disabled = this.hIdx >= this.history.length - 1;
    }

    setTool(t) { this.tool = t; this.svg.setAttribute('class', 'tool-' + t); }
    setBondKind(k) {
      // 工具栏 data-bond 传入字符串 "1"/"2"/"3"，统一转为数字
      if (k === '1' || k === '2' || k === '3') k = Number(k);
      this.bondKind = k;
      this.setTool('bond');
    }
    setElement(el) { this.element = el; this.setTool('atom'); }

    showMarks(marks) { this.marks = marks || []; this.renderMarks(); }
    clearMarks() { this.marks = []; this.renderMarks(); }

    // ---------- 坐标 ----------
    toSVGPoint(evt) {
      const pt = new DOMPoint(evt.clientX, evt.clientY);
      const ctm = this.svg.getScreenCTM();
      if (ctm) { const p = pt.matrixTransform(ctm.inverse()); return { x: p.x, y: p.y }; }
      const r = this.svg.getBoundingClientRect();
      return { x: (evt.clientX - r.left) / r.width * VIEW_W, y: (evt.clientY - r.top) / r.height * VIEW_H };
    }
    atomById(id) { return this.doc.atoms.find(a => a.id === id); }
    bondById(id) { return this.doc.bonds.find(b => b.id === id); }
    hitAtom(p) {
      let best = null, bd = HIT_R;
      for (const a of this.doc.atoms) {
        const d = Math.hypot(a.x - p.x, a.y - p.y);
        if (d < bd) { bd = d; best = a; }
      }
      return best;
    }
    hitBond(p) {
      let best = null, bd = 13;
      for (const b of this.doc.bonds) {
        const a = this.atomById(b.a), c = this.atomById(b.b);
        if (!a || !c) continue;
        const d = distToSegment(p, { x: a.x, y: a.y }, { x: c.x, y: c.y });
        if (d < bd) { bd = d; best = b; }
      }
      return best;
    }

    addAtom(el, x, y, extra) {
      const a = Object.assign({ id: this.atomSeq++, el: el || 'C', x: Math.round(x), y: Math.round(y) }, extra || {});
      this.doc.atoms.push(a);
      return a;
    }
    addBond(a, b, order, stereo, wideEnd) {
      const bd = { id: this.bondSeq++, a, b, order: order || 1, stereo: stereo || 'none', wideEnd: wideEnd == null ? -1 : wideEnd };
      this.doc.bonds.push(bd);
      return bd;
    }
    removeAtom(id) {
      this.doc.atoms = this.doc.atoms.filter(a => a.id !== id);
      this.doc.bonds = this.doc.bonds.filter(b => b.a !== id && b.b !== id);
      if (this.sel && this.sel.type === 'atom' && this.sel.id === id) this.sel = null;
    }
    removeBond(id) {
      this.doc.bonds = this.doc.bonds.filter(b => b.id !== id);
      if (this.sel && this.sel.type === 'bond' && this.sel.id === id) this.sel = null;
    }

    // ---------- 事件 ----------
    _bind() {
      this.svg.addEventListener('pointerdown', (e) => this.onDown(e));
      this.svg.addEventListener('pointermove', (e) => this.onMove(e));
      window.addEventListener('pointerup', (e) => this.onUp(e));
      this.svg.addEventListener('dblclick', (e) => this.onDblClick(e));
      window.addEventListener('keydown', (e) => this.onKey(e));
    }

    onKey(e) {
      const tag = (e.target && e.target.tagName || '').toLowerCase();
      if (tag === 'input' || tag === 'textarea' || tag === 'select') return;
      const mod = e.ctrlKey || e.metaKey;
      if (mod && e.key.toLowerCase() === 'z') { e.preventDefault(); e.shiftKey ? this.redo() : this.undo(); return; }
      if (mod && e.key.toLowerCase() === 'y') { e.preventDefault(); this.redo(); return; }
      if (e.key === 'Delete' || e.key === 'Backspace') {
        if (this.sel) { this.deleteSelection(); e.preventDefault(); }
        return;
      }
      if (mod) return;
      const k = e.key.toLowerCase();
      if (k === 'v') this.hooks.selectTool && this.hooks.selectTool();
      else if (k === 'a') this.hooks.atomTool && this.hooks.atomTool();
      else if (k === 'e') this.hooks.eraseTool && this.hooks.eraseTool();
      else if (k === '1') this.hooks.bondKind && this.hooks.bondKind(1);
      else if (k === '2') this.hooks.bondKind && this.hooks.bondKind(2);
      else if (k === '3') this.hooks.bondKind && this.hooks.bondKind(3);
      else if (k === 'w') this.hooks.bondKind && this.hooks.bondKind('wedge');
      else if (k === 'h') this.hooks.bondKind && this.hooks.bondKind('hash');
      else if (e.key === 'Escape') { this.sel = null; this.render(); }
    }

    deleteSelection() {
      if (!this.sel) return;
      if (this.sel.type === 'atom') this.removeAtom(this.sel.id);
      else this.removeBond(this.sel.id);
      this.pushHistory(); this.render();
      this.hooks.onStructureChange && this.hooks.onStructureChange();
      this.hooks.onStatus && this.hooks.onStatus('已删除选中对象');
    }

    onDblClick(e) {
      const p = this.toSVGPoint(e);
      const b = this.hitBond(p);
      if (b && (b.stereo === 'wedge' || b.stereo === 'hash')) {
        b.stereo = b.stereo === 'wedge' ? 'hash' : 'wedge';
        this.pushHistory(); this.render();
        this.hooks.onStructureChange && this.hooks.onStructureChange();
        this.hooks.onStatus && this.hooks.onStatus('已翻转楔键方向');
      }
    }

    onDown(e) {
      if (e.button !== 0) return;
      e.preventDefault();
      const p = this.toSVGPoint(e);
      try { this.svg.setPointerCapture && this.svg.setPointerCapture(e.pointerId); } catch (_) {}

      if (this.tool === 'select') {
        const a = this.hitAtom(p);
        if (a) {
          this.sel = { type: 'atom', id: a.id };
          this.drag = { mode: 'atom', id: a.id, sx: p.x, sy: p.y, ox: a.x, oy: a.y, moved: false };
          this.render();
        } else {
          const b = this.hitBond(p);
          this.sel = b ? { type: 'bond', id: b.id } : null;
          this.render();
          if (b && this.hooks.onStatus) this.hooks.onStatus('已选中键（双击楔/虚键可翻转方向，Delete 删除）');
        }
        return;
      }
      if (this.tool === 'erase') {
        const a = this.hitAtom(p);
        if (a) { this.removeAtom(a.id); this.pushHistory(); this.render(); this.hooks.onStructureChange && this.hooks.onStructureChange(); }
        else { const b = this.hitBond(p); if (b) { this.removeBond(b.id); this.pushHistory(); this.render(); this.hooks.onStructureChange && this.hooks.onStructureChange(); } }
        return;
      }
      if (this.tool === 'atom') {
        const a = this.addAtom(this.element, p.x, p.y);
        this.pushHistory(); this.render();
        this.hooks.onStructureChange && this.hooks.onStructureChange();
        this.hooks.onStatus && this.hooks.onStatus('已放置 ' + this.element + ' 原子');
        this.drag = { mode: 'none' };
        return;
      }
      if (this.tool === 'bond') {
        const startAtom = this.hitAtom(p);
        this.drag = {
          mode: 'bond', sx: p.x, sy: p.y, moved: false,
          startAtom: startAtom ? startAtom.id : null,
          previewEnd: p
        };
        this.drawPreview(p, p, startAtom ? startAtom.id : null);
      }
      if (this.tool === 'template' && this.pendingTemplate) {
        const a = this.hitAtom(p);
        if (a) { this.attachTemplate(this.pendingTemplate, a.id); }
        else this.hooks.onStatus && this.hooks.onStatus('请点击一个已有原子以连接基团');
        this.drag = { mode: 'none' };
      }
    }

    onMove(e) {
      const p = this.toSVGPoint(e);
      if (this.drag && this.drag.mode === 'atom') {
        const a = this.atomById(this.drag.id);
        if (a) {
          const dx = p.x - this.drag.sx, dy = p.y - this.drag.sy;
          if (Math.abs(dx) + Math.abs(dy) > 2) this.drag.moved = true;
          a.x = Math.max(20, Math.min(VIEW_W - 20, this.drag.ox + dx));
          a.y = Math.max(20, Math.min(VIEW_H - 20, this.drag.oy + dy));
          this.render();
        }
        return;
      }
      if (this.drag && this.drag.mode === 'bond') {
        if (Math.hypot(p.x - this.drag.sx, p.y - this.drag.sy) > 6) this.drag.moved = true;
        const target = this.hitAtom(p);
        this.drawPreview(this.drag.sx ? { x: this.drag.sx, y: this.drag.sy } : p, p,
          this.drag.startAtom, target ? target.id : null);
      }
    }

    onUp(e) {
      if (!this.drag) return;
      const d = this.drag;
      this.drag = null;
      this.previewLayer.innerHTML = '';
      const p = this.toSVGPoint(e);

      if (d.mode === 'atom') {
        if (d.moved) { this.pushHistory(); this.hooks.onStructureChange && this.hooks.onStructureChange(); }
        return;
      }
      if (d.mode === 'bond') {
        const click = !d.moved;
        if (click) {
          // 单击空白：放置一个碳原子；单击原子：不操作
          if (d.startAtom == null) {
            this.addAtom('C', d.sx, d.sy);
            this.pushHistory(); this.render();
            this.hooks.onStructureChange && this.hooks.onStructureChange();
          }
          return;
        }
        // 拖键：起点
        let aId = d.startAtom;
        if (aId == null) { const a = this.addAtom('C', d.sx, d.sy); aId = a.id; }
        // 终点
        const endHit = this.hitAtom(p);
        let bId = endHit && endHit.id !== aId ? endHit.id : null;
        if (bId == null) { const b = this.addAtom('C', p.x, p.y); bId = b.id; }
        if (aId === bId) { this.render(); return; }
        // 已存在键则改键级/立体
        const existing = this.doc.bonds.find(b =>
          (b.a === aId && b.b === bId) || (b.a === bId && b.b === aId));
        const kind = this.bondKind;
        if (existing) {
          if (kind === 'wedge' || kind === 'hash') { existing.stereo = kind; existing.wideEnd = bId; existing.order = 1; }
          else { existing.order = kind; existing.stereo = 'none'; existing.wideEnd = -1; }
        } else {
          if (kind === 'wedge' || kind === 'hash') this.addBond(aId, bId, 1, kind, bId);
          else this.addBond(aId, bId, kind, 'none', -1);
        }
        this.pushHistory(); this.render();
        this.hooks.onStructureChange && this.hooks.onStructureChange();
        this.hooks.onStatus && this.hooks.onStatus('已添加键');
      }
    }

    // ---------- 基团模板 ----------
    armTemplate(key) { this.pendingTemplate = key; this.tool = 'template'; this.svg.setAttribute('class', 'tool-template'); }
    disarmTemplate() { this.pendingTemplate = null; if (this.tool === 'template') this.setTool('select'); }

    attachTemplate(key, targetId) {
      const target = this.atomById(targetId);
      if (!target) return;
      // 选择向外方向：沿已有邻居方向的反方向，否则向上
      let ang = -90;
      const nbs = this.doc.bonds.filter(b => b.a === targetId || b.b === targetId);
      if (nbs.length) {
        let vx = 0, vy = 0;
        for (const b of nbs) {
          const oid = b.a === targetId ? b.b : b.a;
          const o = this.atomById(oid);
          if (o) { vx += target.x - o.x; vy += target.y - o.y; }
        }
        if (Math.hypot(vx, vy) > 1) ang = Math.atan2(vy, vx) * 180 / Math.PI;
      }
      const tpl = TEMPLATES[key];
      if (!tpl) return;
      const cos = Math.cos(ang * Math.PI / 180), sin = Math.sin(ang * Math.PI / 180);
      const mapId = new Map();
      // 模板原子坐标以根（rootLocal）为原点、沿 +x 展开；旋转后放到 target 外 64 处
      const rootLocal = tpl.root;
      const rootWorldX = target.x + 66 * cos, rootWorldY = target.y + 66 * sin;
      for (const a of tpl.atoms) {
        const lx = a.x - tpl.atoms[rootLocal].x, ly = a.y - tpl.atoms[rootLocal].y;
        const wx = rootWorldX + lx * cos - ly * sin;
        const wy = rootWorldY + lx * sin + ly * cos;
        const na = this.addAtom(a.el, wx, wy, a.extra || null);
        mapId.set(a.idx, na.id);
      }
      // 连接 target → 模板根
      const rootNewId = mapId.get(rootLocal);
      this.addBond(targetId, rootNewId, tpl.linkOrder || 1, 'none', -1);
      for (const b of tpl.bonds) {
        this.addBond(mapId.get(b.a), mapId.get(b.b), b.order, 'none', -1);
      }
      this.pushHistory(); this.render();
      this.hooks.onStructureChange && this.hooks.onStructureChange();
      this.hooks.onStatus && this.hooks.onStatus('已附加基团模板：' + key);
    }

    // ---------- 预览 ----------
    drawPreview(start, end, startId, endId) {
      this.previewLayer.innerHTML = '';
      const a0 = startId != null ? this.atomById(startId) : { x: start.x, y: start.y };
      const x1 = a0 ? a0.x : start.x, y1 = a0 ? a0.y : start.y;
      const target = endId != null ? this.atomById(endId) : null;
      const x2 = target ? target.x : end.x, y2 = target ? target.y : end.y;
      const line = svgEl('line', { x1, y1, x2, y2, class: 'preview-line' });
      this.previewLayer.appendChild(line);
      if (this.bondKind === 'wedge' || this.bondKind === 'hash') {
        // 预览楔形
        const g = svgEl('g');
        const dx = x2 - x1, dy = y2 - y1, len = Math.hypot(dx, dy) || 1;
        const px = -dy / len, py = dx / len, w = 9;
        if (this.bondKind === 'wedge') {
          g.appendChild(svgEl('polygon', { points: `${x1},${y1} ${x2 + px * w},${y2 + py * w} ${x2 - px * w},${y2 - py * w}`, class: 'wedge-solid', opacity: '.55' }));
        } else {
          for (let t = 0.2; t <= 0.95; t += 0.12) {
            const cx = x1 + dx * t, cy = y1 + dy * t, hl = 2 + 8 * t;
            g.appendChild(svgEl('line', { x1: cx - px * hl, y1: cy - py * hl, x2: cx + px * hl, y2: cy + py * hl, class: 'hash-tick', 'stroke-width': 2, opacity: '.6' }));
          }
        }
        this.previewLayer.appendChild(g);
      }
    }

    // ---------- 渲染 ----------
    render() {
      this.renderBonds();
      this.renderAtoms();
      this.renderMarks();
      this._updateStats();
    }

    renderBonds() {
      const layer = this.bondLayer;
      layer.innerHTML = '';
      for (const b of this.doc.bonds) {
        const a = this.atomById(b.a), c = this.atomById(b.b);
        if (!a || !c) continue;
        const g = svgEl('g', { 'data-bond-id': b.id });
        if (this.sel && this.sel.type === 'bond' && this.sel.id === b.id) {
          g.setAttribute('class', 'bond-sel');
          g.appendChild(svgEl('line', { x1: a.x, y1: a.y, x2: c.x, y2: c.y, stroke: 'var(--brand)', 'stroke-width': 12, opacity: .18, 'stroke-linecap': 'round' }));
        }
        const dx = c.x - a.x, dy = c.y - a.y, len = Math.hypot(dx, dy) || 1;
        const px = -dy / len, py = dx / len;
        if (b.stereo === 'wedge' || b.stereo === 'hash') {
          const wide = this.atomById(b.wideEnd) || c;
          const thin = wide.id === b.a ? c : a;
          const W = { x: wide.x, y: wide.y }, T = { x: thin.x, y: thin.y };
          const ddx = W.x - T.x, ddy = W.y - T.y, ll = Math.hypot(ddx, ddy) || 1;
          const qx = -ddy / ll, qy = ddx / ll;
          const w = Math.max(8, Math.min(13, ll * 0.12));
          if (b.stereo === 'wedge') {
            g.appendChild(svgEl('polygon', {
              points: `${T.x},${T.y} ${W.x + qx * w},${W.y + qy * w} ${W.x - qx * w},${W.y - qy * w}`,
              class: 'wedge-solid'
            }));
          } else {
            for (let t = 0.18; t <= 0.96; t += 0.11) {
              const cx = T.x + ddx * t, cy = T.y + ddy * t, hl = 2.5 + 9 * t;
              g.appendChild(svgEl('line', {
                x1: cx - qx * hl, y1: cy - qy * hl, x2: cx + qx * hl, y2: cy + qy * hl,
                class: 'hash-tick', 'stroke-width': 2.1
              }));
            }
          }
        } else if (b.order === 1) {
          g.appendChild(svgEl('line', { x1: a.x, y1: a.y, x2: c.x, y2: c.y, class: 'bond-line', 'stroke-width': 2.6 }));
        } else if (b.order === 2) {
          const off = 4.6;
          g.appendChild(svgEl('line', { x1: a.x + px * off, y1: a.y + py * off, x2: c.x + px * off, y2: c.y + py * off, class: 'bond-line', 'stroke-width': 2.2 }));
          g.appendChild(svgEl('line', { x1: a.x - px * off, y1: a.y - py * off, x2: c.x - px * off, y2: c.y - py * off, class: 'bond-line', 'stroke-width': 2.2 }));
        } else {
          const offs = [-5.2, 0, 5.2];
          for (const o of offs) g.appendChild(svgEl('line', {
            x1: a.x + px * o, y1: a.y + py * o, x2: c.x + px * o, y2: c.y + py * o,
            class: 'bond-line', 'stroke-width': o === 0 ? 2.4 : 1.9
          }));
        }
        // 命中区
        g.appendChild(svgEl('line', { x1: a.x, y1: a.y, x2: c.x, y2: c.y, class: 'bond-hit' }));
        layer.appendChild(g);
      }
    }

    renderAtoms() {
      const layer = this.atomLayer;
      layer.innerHTML = '';
      for (const a of this.doc.atoms) {
        if (this.sel && this.sel.type === 'atom' && this.sel.id === a.id) {
          layer.appendChild(svgEl('circle', { cx: a.x, cy: a.y, r: 21, class: 'atom-sel-ring' }));
        }
        if (a.el !== 'C') {
          const t = svgEl('text', { x: a.x, y: a.y, class: 'atom-label atom-element-' + a.el, 'font-size': a.el.length > 1 ? 19 : 22 });
          t.textContent = a.el;
          layer.appendChild(t);
        }
        layer.appendChild(svgEl('circle', { cx: a.x, cy: a.y, r: HIT_R, class: 'atom-hit', 'data-atom-id': a.id }));
      }
    }

    renderMarks() {
      const layer = this.markLayer;
      layer.innerHTML = '';
      for (const mk of this.marks) {
        let x, y;
        if (mk.kind === 'ez') {
          const b = this.bondById(mk.refId);
          if (!b) continue;
          const a = this.atomById(b.a), c = this.atomById(b.b);
          x = (a.x + c.x) / 2; y = (a.y + c.y) / 2 - 22;
        } else {
          const a = this.atomById(mk.refId);
          if (!a) continue;
          x = a.x + 26; y = a.y - 24;
        }
        const g = svgEl('g', { class: 'stereo-badge ' + mk.kind, transform: `translate(${x},${y})` });
        g.appendChild(svgEl('circle', { r: 13 }));
        const tx = svgEl('text', { y: 1 }); tx.textContent = mk.text;
        g.appendChild(tx);
        layer.appendChild(g);
      }
    }

    _updateStats() {
      const el = document.getElementById('docStats');
      if (el) el.textContent = this.doc.atoms.length + ' 原子 · ' + this.doc.bonds.length + ' 键';
    }
  }

  function distToSegment(p, a, b) {
    const dx = b.x - a.x, dy = b.y - a.y;
    const l2 = dx * dx + dy * dy;
    if (l2 === 0) return Math.hypot(p.x - a.x, p.y - a.y);
    let t = ((p.x - a.x) * dx + (p.y - a.y) * dy) / l2;
    t = Math.max(0, Math.min(1, t));
    return Math.hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy));
  }

  /* 基团模板定义：局部坐标根原子在 (0,0)，片段沿 +x 展开 */
  const TEMPLATES = {
    oh: { root: 0, linkOrder: 1, atoms: [{ idx: 0, el: 'O', x: 0, y: 0 }], bonds: [] },
    sh: { root: 0, linkOrder: 1, atoms: [{ idx: 0, el: 'S', x: 0, y: 0 }], bonds: [] },
    nh2: { root: 0, linkOrder: 1, atoms: [{ idx: 0, el: 'N', x: 0, y: 0 }], bonds: [] },
    cho: {
      root: 0, linkOrder: 1,
      atoms: [{ idx: 0, el: 'C', x: 0, y: 0 }, { idx: 1, el: 'O', x: 54, y: -32 }],
      bonds: [{ a: 0, b: 1, order: 2 }]
    },
    co: { root: 0, linkOrder: 2, atoms: [{ idx: 0, el: 'O', x: 0, y: 0 }], bonds: [] },
    cooh: {
      root: 0, linkOrder: 1,
      atoms: [
        { idx: 0, el: 'C', x: 0, y: 0 },
        { idx: 1, el: 'O', x: 54, y: -34 },
        { idx: 2, el: 'O', x: 54, y: 34 }
      ],
      bonds: [{ a: 0, b: 1, order: 2 }, { a: 0, b: 2, order: 1 }]
    },
    no2: {
      root: 0, linkOrder: 1,
      atoms: [
        { idx: 0, el: 'N', x: 0, y: 0, extra: { charge: 1 } },
        { idx: 1, el: 'O', x: 54, y: -34 },
        { idx: 2, el: 'O', x: 54, y: 34, extra: { charge: -1, h: 0 } }
      ],
      bonds: [{ a: 0, b: 1, order: 2 }, { a: 0, b: 2, order: 1 }]
    },
    cn: {
      root: 0, linkOrder: 1,
      atoms: [{ idx: 0, el: 'C', x: 0, y: 0 }, { idx: 1, el: 'N', x: 58, y: 0 }],
      bonds: [{ a: 0, b: 1, order: 3 }]
    }
  };

  window.MoleculeEditor = MoleculeEditor;
})();
