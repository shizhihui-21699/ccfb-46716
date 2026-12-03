/* 后端 API 客户端（原生 fetch，无依赖） */
window.API = {
  async post(path, body) {
    try {
      const r = await fetch(path, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(body || {})
      });
      const data = await r.json().catch(() => ({ ok: false, error: '服务器响应解析失败' }));
      if (!r.ok && data && !data.error) data.error = 'HTTP ' + r.status;
      return data;
    } catch (e) {
      return { ok: false, error: '无法连接后端服务（' + e.message + '）。请先用 ./run.sh 启动 Java 服务。' };
    }
  },
  async get(path) {
    const r = await fetch(path);
    return r.json();
  }
};
