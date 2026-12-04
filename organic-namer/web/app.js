/* 有机化合物命名工具前端：原生 JS + SVG，无第三方依赖。 */
(function () {
  "use strict";

  const SVGNS = "http://www.w3.org/2000/svg";
  const svg = document.getElementById("canvas");
  const state = {
    atoms: [],   // {id, element, x, y, h:-1}
    bonds: [],   // {id, a, b, order:1|2|3, stereo:'none'|'wedge'|'dash'}
    tool: "select",
    bondOrder: 1,
    bondStereo: "none",
    selectedAtoms: [],
    selectedBond: null,
    nextAtom: 0,
    nextBond: 0,
    history: [],
  };

  // ---------------- 工具切换 ----------------
  document.querySelectorAll("[data-tool]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.tool = btn.dataset.tool;
      document.querySelectorAll("[data-tool]").forEach((b) => b.classList.toggle("active", b === btn));
    });
  });
  document.querySelectorAll("[data-bond]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const v = btn.dataset.bond;
      document.querySelectorAll("[data-bond]").forEach((b) => b.classList.toggle("active", b === btn));
      if (v === "wedge") { state.bondOrder = 1; state.bondStereo = "wedge"; }
      else if (v === "dash") { state.bondOrder = 1; state.bondStereo = "dash"; }
      else { state.bondOrder = parseInt(v, 10); state.bondStereo = "none"; }
    });
  });
  document.querySelectorAll("[data-atom]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.tool = "atom:" + btn.dataset.atom;
      document.querySelectorAll("[data-tool]").forEach((b) => b.classList.remove("active"));
    });
  });

  // ---------------- 坐标换算 ----------------
  function toSvg(evt) {
    const pt = svg.createSVGPoint();
    pt.x = evt.clientX; pt.y = evt.clientY;
    const p = pt.matrixTransform(svg.getScreenCTM().inverse());
    return { x: Math.round(p.x / 8) * 8, y: Math.round(p.y / 8) * 8 };
  }

  function pushHistory() {
    state.history.push(JSON.stringify({ atoms: state.atoms, bonds: state.bonds }));
    if (state.history.length > 40) state.history.shift();
  }

  // ---------------- 图元增删 ----------------
  function addAtom(element, x, y) {
    pushHistory();
    const a = { id: state.nextAtom++, element, x, y, h: -1 };
    state.atoms.push(a);
    return a;
  }

  function addBond(a, b, order, stereo) {
    if (a === b || state.bonds.some((bd) => (bd.a === a && bd.b === b) || (bd.a === b && bd.b === a))) return;
    pushHistory();
    state.bonds.push({ id: state.nextBond++, a, b, order: order || 1, stereo: stereo || "none" });
  }

  function atomById(id) { return state.atoms.find((a) => a.id === id); }
  function bondById(id) { return state.bonds.find((b) => b.id === id); }

  // ---------------- 画板交互 ----------------
  let dragAtom = null;
  svg.addEventListener("click", (evt) => {
    const pos = toSvg(evt);
    const hitAtom = evt.target.closest ? evt.target.closest("[data-atom-id]") : null;
    const hitBond = evt.target.closest ? evt.target.closest("[data-bond-id]") : null;

    if (state.tool === "select") {
      if (hitBond) {
        state.selectedBond = parseInt(hitBond.dataset.bondId, 10);
        state.selectedAtoms = [];
        applyBondToSelected();
      } else if (hitAtom) {
        state.selectedBond = null;
        const id = parseInt(hitAtom.dataset.atomId, 10);
        if (evt.shiftKey) {
          if (!state.selectedAtoms.includes(id)) state.selectedAtoms.push(id);
        } else {
          state.selectedAtoms = [id];
        }
      } else {
        state.selectedAtoms = [];
        state.selectedBond = null;
      }
      render();
      return;
    }

    if (hitBond) { // 任意工具下点键：改键级/楔形
      state.selectedBond = parseInt(hitBond.dataset.bondId, 10);
      applyBondToSelected();
      render();
      return;
    }

    if (state.tool === "chain") {
      const a = addAtom("C", pos.x, pos.y);
      if (state.atoms.length > 1) {
        const prev = state.atoms[state.atoms.length - 2];
        addBond(prev.id, a.id, state.bondOrder, state.bondStereo);
      }
      render();
      return;
    }

    if (state.tool.startsWith("atom:")) {
      addAtom(state.tool.split(":")[1], pos.x, pos.y);
      render();
      return;
    }

    if (state.tool === "ring3" || state.tool === "ring6" || state.tool === "benzene") {
      placeRing(state.tool, pos.x, pos.y);
      render();
    }
  });

  svg.addEventListener("mousedown", (evt) => {
    if (state.tool !== "select") return;
    const hit = evt.target.closest ? evt.target.closest("[data-atom-id]") : null;
    if (hit) dragAtom = parseInt(hit.dataset.atomId, 10);
  });
  svg.addEventListener("mousemove", (evt) => {
    if (dragAtom === null) return;
    const pos = toSvg(evt);
    const a = atomById(dragAtom);
    if (a) { a.x = pos.x; a.y = pos.y; render(); }
  });
  window.addEventListener("mouseup", () => {
    if (dragAtom !== null) { pushHistory(); dragAtom = null; }
  });

  function applyBondToSelected() {
    const bd = bondById(state.selectedBond);
    if (!bd) return;
    pushHistory();
    if (state.bondStereo === "none") { bd.order = state.bondOrder; bd.stereo = "none"; }
    else { bd.order = 1; bd.stereo = state.bondStereo; }
  }

  // ---------------- 环模板 ----------------
  function placeRing(kind, cx, cy) {
    const n = kind === "ring3" ? 3 : 6;
    const r = n === 3 ? 38 : 52;
    const ids = [];
    pushHistory();
    for (let i = 0; i < n; i++) {
      const ang = -Math.PI / 2 + (i * 2 * Math.PI) / n;
      ids.push(addAtom("C", Math.round(cx + r * Math.cos(ang)), Math.round(cy + r * Math.sin(ang))).id);
    }
    for (let i = 0; i < n; i++) {
      const aromatic = kind === "benzene";
      const order = aromatic && i % 2 === 0 ? 2 : 1;
      addBond(ids[i], ids[(i + 1) % n], order, "none");
    }
  }

  // ---------------- 渲染 ----------------
  function render() {
    svg.innerHTML = "";
    // 键先画
    state.bonds.forEach((bd) => drawBond(bd));
    state.atoms.forEach((a) => drawAtom(a));
  }

  function drawBond(bd) {
    const a = atomById(bd.a), b = atomById(bd.b);
    if (!a || !b) return;
    const g = document.createElementNS(SVGNS, "g");
    g.setAttribute("data-bond-id", bd.id);
    g.style.cursor = "pointer";
    const sel = state.selectedBond === bd.id;
    const mk = (x1, y1, x2, y2) => {
      const l = document.createElementNS(SVGNS, "line");
      l.setAttribute("x1", x1); l.setAttribute("y1", y1);
      l.setAttribute("x2", x2); l.setAttribute("y2", y2);
      l.setAttribute("class", "bond-line" + (sel ? " bond-sel" : ""));
      return l;
    };
    if (bd.order === 2) {
      const off = offset(a, b, 4);
      g.appendChild(mk(a.x + off.x, a.y + off.y, b.x + off.x, b.y + off.y));
      g.appendChild(mk(a.x - off.x, a.y - off.y, b.x - off.x, b.y - off.y));
    } else if (bd.order === 3) {
      const off = offset(a, b, 5);
      g.appendChild(mk(a.x, a.y, b.x, b.y));
      g.appendChild(mk(a.x + off.x, a.y + off.y, b.x + off.x, b.y + off.y));
      g.appendChild(mk(a.x - off.x, a.y - off.y, b.x - off.x, b.y - off.y));
    } else if (bd.stereo === "wedge") {
      g.appendChild(wedge(a, b, false));
    } else if (bd.stereo === "dash") {
      g.appendChild(wedge(a, b, true));
    } else {
      g.appendChild(mk(a.x, a.y, b.x, b.y));
    }
    svg.appendChild(g);
  }

  function offset(a, b, d) {
    const dx = b.x - a.x, dy = b.y - a.y;
    const len = Math.hypot(dx, dy) || 1;
    return { x: (-dy / len) * d, y: (dx / len) * d };
  }

  function wedge(a, b, dashed) {
    const l = document.createElementNS(dashed ? SVGNS : SVGNS, "line");
    if (dashed) {
      l.setAttribute("x1", a.x); l.setAttribute("y1", a.y);
      l.setAttribute("x2", b.x); l.setAttribute("y2", b.y);
      l.setAttribute("class", "bond-line");
      l.setAttribute("stroke-dasharray", "3 4");
    } else {
      const g = document.createElementNS(SVGNS, "polygon");
      const w = 7;
      const off = offset(a, b, w);
      g.setAttribute("points", `${a.x},${a.y} ${b.x + off.x},${b.y + off.y} ${b.x - off.x},${b.y - off.y}`);
      g.setAttribute("fill", "#243b53");
      g.setAttribute("data-bond-id", state.bonds.find((x) => x.a === a.id && x.b === b.id)?.id ?? "");
      return g;
    }
    return l;
  }

  function drawAtom(a) {
    const g = document.createElementNS(SVGNS, "g");
    g.setAttribute("data-atom-id", a.id);
    g.style.cursor = "pointer";
    const sel = state.selectedAtoms.includes(a.id);
    if (a.element === "C") {
      const c = document.createElementNS(SVGNS, "circle");
      c.setAttribute("cx", a.x); c.setAttribute("cy", a.y); c.setAttribute("r", 9);
      c.setAttribute("class", "atom-node" + (sel ? " sel" : ""));
      g.appendChild(c);
    } else {
      const c = document.createElementNS(SVGNS, "circle");
      c.setAttribute("cx", a.x); c.setAttribute("cy", a.y); c.setAttribute("r", 13);
      c.setAttribute("class", "atom-node atom-hetero" + (sel ? " sel" : ""));
      g.appendChild(c);
      const t = document.createElementNS(SVGNS, "text");
      t.setAttribute("x", a.x); t.setAttribute("y", a.y + 5);
      t.setAttribute("text-anchor", "middle");
      t.setAttribute("class", "atom-label");
      t.textContent = a.element;
      g.appendChild(t);
    }
    svg.appendChild(g);
  }

  // ---------------- 撤销 / 清空 / 示例 ----------------
  document.getElementById("undo").addEventListener("click", () => {
    const snap = state.history.pop();
    if (!snap) return;
    const d = JSON.parse(snap);
    state.atoms = d.atoms; state.bonds = d.bonds;
    state.selectedAtoms = []; state.selectedBond = null;
    render();
  });
  document.getElementById("clear").addEventListener("click", () => {
    pushHistory();
    state.atoms = []; state.bonds = []; state.selectedAtoms = []; state.selectedBond = null;
    render();
    document.getElementById("nameResult").innerHTML = "";
    document.getElementById("steps").innerHTML = "";
  });
  document.getElementById("sample").addEventListener("click", loadSample);

  function loadSample() {
    // 2-甲基丁烷
    state.atoms = []; state.bonds = []; state.nextAtom = 0; state.nextBond = 0;
    const pts = [[120, 300], [200, 300], [280, 300], [360, 300], [200, 220]];
    pts.forEach(([x, y]) => state.atoms.push({ id: state.nextAtom++, element: "C", x, y, h: -1 }));
    [[0, 1], [1, 2], [2, 3], [1, 4]].forEach(([i, j]) =>
      state.bonds.push({ id: state.nextBond++, a: state.atoms[i].id, b: state.atoms[j].id, order: 1, stereo: "none" }));
    render();
  }

  // ---------------- 序列化与 API ----------------
  function payload() {
    return JSON.stringify({
      atoms: state.atoms.map((a) => ({ element: a.element, x: a.x, y: a.y, h: a.h })),
      bonds: state.bonds.map((b) => {
        const o = { a: b.a, b: b.b, order: b.order };
        if (b.stereo !== "none") o.stereo = b.stereo;
        return o;
      }),
    });
  }

  document.getElementById("nameBtn").addEventListener("click", async () => {
    if (state.atoms.length === 0) { alert("请先绘制分子结构"); return; }
    try {
      const resp = await fetch("/api/name", {
        method: "POST", headers: { "Content-Type": "application/json" }, body: payload(),
      });
      const data = await resp.json();
      if (!resp.ok) throw new Error(data.error || "命名失败");
      showName(data);
    } catch (e) {
      document.getElementById("nameResult").innerHTML =
        `<div class="name-line"><span class="tag">错误</span><span class="val">${e.message}</span></div>`;
    }
  });

  function showName(d) {
    document.getElementById("nameResult").innerHTML = `
      <div class="name-line"><span class="tag">CCS 2017 式</span><span class="val">${d.cn2017}</span></div>
      <div class="name-line"><span class="tag">教材传统式</span><span class="val">${d.cnTraditional}</span></div>
      <div class="name-line en"><span class="tag">IUPAC 英文名</span><span class="val">${d.english}</span></div>`;
    document.getElementById("steps").innerHTML = (d.steps || []).map((s) => `<li>${s}</li>`).join("");
  }

  document.getElementById("parseBtn").addEventListener("click", async () => {
    const name = document.getElementById("nameInput").value.trim();
    const msg = document.getElementById("parseMsg");
    msg.textContent = "";
    if (!name) { msg.textContent = "请输入名称"; return; }
    try {
      const resp = await fetch("/api/parse", {
        method: "POST", headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ name }),
      });
      const data = await resp.json();
      if (!resp.ok) throw new Error(data.error || "解析失败");
      loadMolecule(data);
    } catch (e) {
      msg.textContent = e.message;
    }
  });

  function loadMolecule(data) {
    state.atoms = []; state.bonds = []; state.nextAtom = 0; state.nextBond = 0;
    data.atoms.forEach((a) => state.atoms.push({
      id: state.nextAtom++, element: a.element, x: a.x, y: a.y, h: a.h ?? -1,
    }));
    data.bonds.forEach((b) => state.bonds.push({
      id: state.nextBond++, a: b.a, b: b.b, order: b.order || 1, stereo: b.stereo || "none",
    }));
    state.selectedAtoms = []; state.selectedBond = null;
    render();
  }

  loadSample();
  render();
})();
