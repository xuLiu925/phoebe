// Phoebe 固定入口（Cloudflare Pages，高级模式 _worker.js）
// 把 https://<项目>.pages.dev 的所有请求转发到 R730 上当前的 quick tunnel 地址。
//   - 隧道地址存在 KV（绑定名 TUNNEL，键 url），由 R730 的 tunnel-sync.sh 通过 POST /__tunnel 更新
//   - POST /__tunnel 需要请求头 X-Tunnel-Token 与 Pages 密钥 SET_TOKEN 一致
//   - 转发时把 Origin/Referer 改成隧道地址，否则后端会把同站请求当成跨站（CORS 403）
//   - 后端返回的跳转地址（Location）改回 pages.dev 地址
let cached = { url: null, at: 0 };

async function tunnelUrl(env) {
  if (cached.url && Date.now() - cached.at < 15000) return cached.url;
  const url = await env.TUNNEL.get('url');
  if (url) cached = { url, at: Date.now() };
  return url;
}

function swapOrigin(value, from, to) {
  return value && value.startsWith(from) ? to + value.slice(from.length) : value;
}

export default {
  async fetch(request, env) {
    const reqUrl = new URL(request.url);
    const self = reqUrl.origin;

    if (reqUrl.pathname === '/__tunnel') {
      if (request.method !== 'POST') return new Response('method not allowed', { status: 405 });
      const token = request.headers.get('X-Tunnel-Token') || '';
      if (!env.SET_TOKEN || token !== env.SET_TOKEN) return new Response('forbidden', { status: 403 });
      let body;
      try { body = await request.json(); } catch { return new Response('bad json', { status: 400 }); }
      const url = String(body.url || '');
      if (!/^https:\/\/[a-z0-9-]+\.trycloudflare\.com$/.test(url)) return new Response('bad url', { status: 400 });
      await env.TUNNEL.put('url', url);
      cached = { url, at: Date.now() };
      return Response.json({ ok: true, url });
    }

    const target = await tunnelUrl(env);
    if (!target) return new Response('Phoebe 后端暂时不可用（隧道地址未同步），请稍后再试。', { status: 503, headers: { 'content-type': 'text/plain; charset=utf-8' } });

    const headers = new Headers(request.headers);
    for (const h of ['Origin', 'Referer']) {
      const v = headers.get(h);
      if (v) headers.set(h, swapOrigin(v, self, target));
    }
    const init = { method: request.method, headers, redirect: 'manual' };
    if (!['GET', 'HEAD'].includes(request.method)) init.body = request.body;

    let resp;
    try {
      resp = await fetch(target + reqUrl.pathname + reqUrl.search, init);
    } catch (e) {
      cached = { url: null, at: 0 };
      return new Response('Phoebe 后端连接失败，请稍后刷新。', { status: 502, headers: { 'content-type': 'text/plain; charset=utf-8' } });
    }
    if (resp.status === 530) cached = { url: null, at: 0 };   // 隧道已失效，下次重新读 KV

    const out = new Response(resp.body, resp);
    const loc = out.headers.get('Location');
    if (loc) out.headers.set('Location', swapOrigin(loc, target, self));
    return out;
  },
};
