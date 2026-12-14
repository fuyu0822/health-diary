/**
 * 身体小记 · 网页版后端（Cloudflare Worker）
 *
 * 浏览器不能直接连小米和 AI 接口（CORS，而且小米的请求要签名），
 * 所以由这个 Worker 当中转：
 *   POST /api/login   账号密码登录（遇验证码要人工填）
 *   POST /api/refresh 用 userId + passToken 换一份新的登录态
 *   POST /api/data    取手环数据（RC4 + 签名都在这里做）
 *   POST /api/ai      转发 AI 对话
 *   POST /api/models  拉 AI 模型列表
 * 静态前端由 Workers 的 assets 一起托管，同一个域名，不用另配 CORS。
 */

const UA = 'MiFit/6.0.0 (Android 12; zh_CN)';
const SID = 'miothealth';
const LOGIN_URL = `https://account.xiaomi.com/pass/serviceLogin?_json=true&sid=${SID}`;
const AUTH_URL = 'https://account.xiaomi.com/pass/serviceLoginAuth2';
const START = '&&&START&&&';

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (url.pathname.startsWith('/api/')) {
      if (request.method === 'OPTIONS') return preflight(request, env);
      try {
        return await handleApi(request, url, env);
      } catch (e) {
        return json({ ok: false, message: shortMsg(e) }, 200, cors(request, env));
      }
    }

    // 静态资源交给 Workers 的 assets 绑定
    if (env.ASSETS) return env.ASSETS.fetch(request);
    return new Response('Not Found', { status: 404 });
  },
};

// ---------------------------------------------------------------- 路由

async function handleApi(request, url, env) {
  if (request.method !== 'POST') return json({ ok: false, message: '只支持 POST' }, 405, cors(request, env));
  const body = await readJson(request);
  const path = url.pathname.replace(/\/+$/, '');

  if (path === '/api/login') return json(await apiLogin(body), 200, cors(request, env));
  if (path === '/api/refresh') return json(await apiRefresh(body), 200, cors(request, env));
  if (path === '/api/data') return json(await apiData(body), 200, cors(request, env));
  if (path === '/api/ai') return json(await apiAi(body), 200, cors(request, env));
  if (path === '/api/models') return json(await apiModels(body), 200, cors(request, env));

  return json({ ok: false, message: '没有这个接口' }, 404, cors(request, env));
}

async function apiLogin(body) {
  const user = String(body.user || '').trim();
  const password = String(body.password || '');
  if (!user || !password) return { ok: false, message: '账号和密码都要填' };

  const jar = String(body.cookies || '');
  const captchaCode = body.captchaCode ? String(body.captchaCode).trim() : '';

  // 验证码是绑在上一次请求的会话上的：重试时必须沿用同一个 _sign 和同一份 cookie，
  // 否则第一步会把会话换掉，人填的码永远对不上。
  let sign = body.sign ? String(body.sign) : '';
  let callback = String(body.callback || '');
  let qs = String(body.qs || '');
  let jar1 = jar;

  if (!sign) {
    const r1 = await fetch(`https://account.xiaomi.com/pass/serviceLogin?sid=${SID}&_json=true`, {
      redirect: 'manual',
      headers: { 'User-Agent': UA, Cookie: `userId=${user}` },
    });
    jar1 = mergeCookies(jar, setCookiesOf(r1));
    const j1 = parseStart(await r1.text());

    // 已经登录过的话，第一步就直接给登录态了
    if (j1.ssecurity && j1.location) {
      return { ok: true, session: await finishLogin(j1) };
    }
    if (!j1._sign) {
      return { ok: false, message: `拿不到登录签名：${j1.desc || j1.code || '未知错误'}` };
    }
    sign = String(j1._sign);
    callback = String(j1.callback || '');
    qs = String(j1.qs || `%3Fsid%3D${SID}%26_json%3Dtrue`);
  }

  // 第二步：密码换 ssecurity。callback 和 qs 必须用第一步返回的那两个，写死会被判「Callback连接不合法」
  const params = new URLSearchParams({
    sid: SID,
    hash: md5Hex(password).toUpperCase(),
    callback,
    qs,
    user,
    _sign: sign,
    _json: 'true',
  });
  if (captchaCode) params.set('captCode', captchaCode);

  const r2 = await fetch(`${AUTH_URL}?${params.toString()}`, {
    method: 'POST',
    redirect: 'manual',
    headers: { 'User-Agent': UA, 'Content-Type': 'application/x-www-form-urlencoded', Cookie: jar1 },
  });
  const jar2 = mergeCookies(jar1, setCookiesOf(r2));
  const j2 = parseStart(await r2.text());

  if (j2.captchaUrl) {
    const image = await fetchCaptcha(j2.captchaUrl, jar2);
    return {
      ok: false,
      needCaptcha: true,
      captchaImage: image,
      cookies: jar2,
      sign,
      callback,
      qs,
      message: '小米要验证一下，把图里的字符填进去',
    };
  }
  if (j2.code === 87001) {
    // 验证码是一次性的，用掉了这张就作废。清掉签名重新要一张新的
    if (captchaCode) return apiLogin({ user, password, cookies: '' });
    return { ok: false, message: '验证码填错了，再试一次' };
  }
  if (j2.ssecurity && j2.location) return { ok: true, session: await finishLogin(j2) };

  if (j2.notificationUrl) {
    return {
      ok: false,
      need2fa: true,
      message: '这个账号开了二次验证，网页登录不了。请先在手机上的小米 App 里登录一次，再回来试。',
    };
  }
  return { ok: false, message: `登录失败：${j2.desc || j2.message || 'code=' + j2.code}` };
}

async function apiRefresh(body) {
  const userId = String(body.userId || '');
  const passToken = String(body.passToken || '');
  if (!userId || !passToken) return { ok: false, message: '缺少登录态' };

  const r = await fetch(LOGIN_URL, {
    redirect: 'manual',
    headers: { 'User-Agent': UA, Cookie: `userId=${userId}; passToken=${passToken}` },
  });
  const j = parseStart(await r.text());
  if (!j.ssecurity || !j.location) {
    return { ok: false, message: `登录态过期了，请重新登录：${j.desc || j.code || ''}` };
  }
  return { ok: true, session: await finishLogin(j) };
}

async function apiData(body) {
  const session = body.session;
  const key = String(body.key || '');
  const start = String(body.start || '');
  const end = String(body.end || '');
  if (!session || !session.ssecurity || !session.cookies) return { ok: false, message: '还没登录' };
  if (!key || !start || !end) return { ok: false, message: '缺少参数' };

  const items = await fetchKey(session, key, start, end);
  return { ok: true, items };
}

async function apiAi(body) {
  const endpoint = String(body.endpoint || '').trim();
  const key = String(body.key || '').trim();
  const model = String(body.model || '').trim();
  const messages = Array.isArray(body.messages) ? body.messages : [];
  const maxTokens = Number(body.maxTokens) || 700;
  if (!endpoint || !key || !model) return { ok: false, message: '还没填 AI 接口' };

  const r = await fetch(endpoint, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json; charset=utf-8', Authorization: 'Bearer ' + key },
    body: JSON.stringify({ model, messages, max_tokens: maxTokens, temperature: 0.7 }),
  });
  const text = await r.text();
  if (!r.ok) return { ok: false, message: `接口 ${r.status}：${text.slice(0, 120)}` };
  const j = JSON.parse(text);
  const reply = j && j.choices && j.choices[0] && j.choices[0].message
    ? j.choices[0].message.content : '';
  return { ok: true, reply: reply || '' };
}

async function apiModels(body) {
  const endpoint = String(body.endpoint || '').trim();
  const key = String(body.key || '').trim();
  if (!endpoint || !key) return { ok: false, message: '先填接口地址和密钥' };

  const r = await fetch(modelsUrl(endpoint), {
    headers: { Authorization: 'Bearer ' + key, Accept: 'application/json' },
  });
  const text = await r.text();
  if (!r.ok) return { ok: false, message: `接口 ${r.status}：${text.slice(0, 120)}` };

  const root = JSON.parse(text);
  const data = root && root.data !== undefined ? root.data : root;
  const models = [];
  if (Array.isArray(data)) {
    for (const o of data) {
      if (o && typeof o === 'object' && o.id) models.push(String(o.id));
      else if (typeof o === 'string' && o) models.push(o);
    }
  }
  return { ok: true, models };
}

// ---------------------------------------------------------------- 小米数据层

/** 第三步：跟着 location 拿业务 cookie，拼出后面要带的 Cookie 头。 */
async function finishLogin(j) {
  const cookies = await collectCookies(String(j.location));
  if (!cookies) throw new Error('拿不到业务 cookie');
  return {
    userId: String(j.userId),
    passToken: String(j.passToken),
    ssecurity: String(j.ssecurity),
    cookies,
    region: 'cn',
  };
}

async function collectCookies(location) {
  const r = await fetch(location, { redirect: 'manual', headers: { 'User-Agent': UA } });
  return setCookiesOf(r);
}

async function fetchCaptcha(captchaUrl, jar) {
  const url = captchaUrl.startsWith('/') ? 'https://account.xiaomi.com' + captchaUrl : captchaUrl;
  const r = await fetch(url, { headers: { 'User-Agent': UA, Cookie: jar } });
  const buf = new Uint8Array(await r.arrayBuffer());
  return 'data:image/png;base64,' + b64enc(buf);
}

function baseUrl(region) {
  return !region || region === 'cn' ? 'https://hlth.io.mi.com' : `https://${region}.hlth.io.mi.com`;
}

async function miRequest(session, apiPath, payload) {
  const form = { data: JSON.stringify(payload) };
  const nonce = genNonce();
  const signedNonce = await sha256(concat(b64dec(session.ssecurity), nonce));
  form.rc4_hash__ = await signature('POST', apiPath, form, signedNonce);

  const encrypted = {};
  for (const [k, v] of Object.entries(form)) {
    encrypted[k] = b64enc(rc4(signedNonce, new TextEncoder().encode(v)));
  }
  encrypted.signature = await signature('POST', apiPath, encrypted, signedNonce);
  encrypted._nonce = b64enc(nonce);

  const r = await fetch(baseUrl(session.region) + apiPath, {
    method: 'POST',
    redirect: 'manual',
    headers: {
      'User-Agent': UA,
      'Content-Type': 'application/x-www-form-urlencoded',
      Cookie: session.cookies,
    },
    body: new URLSearchParams(encrypted).toString(),
  });
  const text = (await r.text()).trim();
  const plain = rc4(signedNonce, b64dec(text));
  const body = JSON.parse(new TextDecoder().decode(plain));

  if (Number(body.code) !== 0) {
    throw new Error(`小米接口报错 code=${body.code} msg=${body.message || ''}`);
  }
  return body.result && typeof body.result === 'object' ? body.result : {};
}

/** 拉一段日期的某类数据，自动翻页。 */
async function fetchKey(session, key, startDate, endDate) {
  const [startTime, endTime] = dateRange(startDate, endDate);
  const items = [];
  let nextKey = null;

  for (let page = 0; page < 200; page++) {
    const payload = { start_time: startTime, end_time: endTime, key };
    if (nextKey !== null) payload.next_key = nextKey;

    const result = await miRequest(session, '/app/v1/data/get_fitness_data_by_time', payload);
    if (Array.isArray(result.data_list)) {
      for (const o of result.data_list) if (o && typeof o === 'object') items.push(o);
    }
    const more = result.has_more;
    if (!more || more === 'false' || result.next_key === undefined || result.next_key === null) break;
    nextKey = String(result.next_key);
  }
  return items;
}

/** 把日期换成东八区的起止时间戳（秒）。 */
function dateRange(startDate, endDate) {
  const cn = 8 * 3600;
  const s = Math.floor(new Date(startDate + 'T00:00:00Z').getTime() / 1000) - cn;
  const e = Math.floor(new Date(endDate + 'T23:59:59Z').getTime() / 1000) - cn;
  return [s, e];
}

// ---------------------------------------------------------------- 签名与加密

async function signature(method, path, values, signedNonce) {
  let base = `${method}&${path}&data=${values.data}`;
  if ('rc4_hash__' in values) base += `&rc4_hash__=${values.rc4_hash__}`;
  base += '&' + b64enc(signedNonce);
  return b64enc(await sha1(base));
}

/** 小米用的 RC4：密钥调度后先空转 1024 字节再加密。 */
function rc4(key, data) {
  const s = new Uint8Array(256);
  for (let i = 0; i < 256; i++) s[i] = i;
  let j = 0;
  for (let i = 0; i < 256; i++) {
    j = (j + s[i] + key[i % key.length]) & 0xff;
    const t = s[i];
    s[i] = s[j];
    s[j] = t;
  }
  let i = 0;
  j = 0; // 和小米原版一致：空转前把 j 重置，否则密钥流全错
  for (let k = 0; k < 1024; k++) {
    i = (i + 1) & 0xff;
    j = (j + s[i]) & 0xff;
    const t = s[i];
    s[i] = s[j];
    s[j] = t;
  }
  const out = new Uint8Array(data.length);
  for (let k = 0; k < data.length; k++) {
    i = (i + 1) & 0xff;
    j = (j + s[i]) & 0xff;
    const t = s[i];
    s[i] = s[j];
    s[j] = t;
    out[k] = data[k] ^ s[(s[i] + s[j]) & 0xff];
  }
  return out;
}

function genNonce() {
  const raw = new Uint8Array(12);
  crypto.getRandomValues(raw.subarray(0, 8));
  const minute = Math.floor(Date.now() / 60000);
  raw[8] = (minute >>> 24) & 0xff;
  raw[9] = (minute >>> 16) & 0xff;
  raw[10] = (minute >>> 8) & 0xff;
  raw[11] = minute & 0xff;
  return raw;
}

async function sha1(str) {
  return new Uint8Array(await crypto.subtle.digest('SHA-1', new TextEncoder().encode(str)));
}

async function sha256(bytes) {
  return new Uint8Array(await crypto.subtle.digest('SHA-256', bytes));
}

function concat(a, b) {
  const out = new Uint8Array(a.length + b.length);
  out.set(a, 0);
  out.set(b, a.length);
  return out;
}

function b64enc(bytes) {
  let s = '';
  for (let i = 0; i < bytes.length; i++) s += String.fromCharCode(bytes[i]);
  return btoa(s);
}

function b64dec(str) {
  const bin = atob(str);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

/** MD5：登录时要传密码的 MD5，Web Crypto 没有，只能自己实现。 */
function md5Hex(str) {
  const K = new Int32Array(64);
  for (let i = 0; i < 64; i++) K[i] = Math.floor(Math.abs(Math.sin(i + 1)) * 4294967296);

  const input = new TextEncoder().encode(str);
  const msgLen = input.length;
  const padLen = (56 - ((msgLen + 1) % 64) + 64) % 64;
  const total = msgLen + 1 + padLen + 8;

  const buf = new Uint8Array(total);
  buf.set(input);
  buf[msgLen] = 0x80;
  const dv = new DataView(buf.buffer);
  const bitLen = msgLen * 8;
  dv.setUint32(total - 8, bitLen >>> 0, true);
  dv.setUint32(total - 4, Math.floor(bitLen / 4294967296), true);

  const s = [
    7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22,
    5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20,
    4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23,
    6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21,
  ];

  let a0 = 0x67452301, b0 = 0xefcdab89, c0 = 0x98badcfe, d0 = 0x10325476;

  for (let off = 0; off < total; off += 64) {
    const M = new Int32Array(16);
    for (let i = 0; i < 16; i++) M[i] = dv.getInt32(off + i * 4, true);

    let A = a0, B = b0, C = c0, D = d0;
    for (let i = 0; i < 64; i++) {
      let F, g;
      if (i < 16) {
        F = (B & C) | (~B & D);
        g = i;
      } else if (i < 32) {
        F = (D & B) | (~D & C);
        g = (5 * i + 1) % 16;
      } else if (i < 48) {
        F = B ^ C ^ D;
        g = (3 * i + 5) % 16;
      } else {
        F = C ^ (B | ~D);
        g = (7 * i) % 16;
      }
      F = (F + A + K[i] + M[g]) | 0;
      A = D;
      D = C;
      C = B;
      B = (B + rotl(F, s[i])) | 0;
    }
    a0 = (a0 + A) | 0;
    b0 = (b0 + B) | 0;
    c0 = (c0 + C) | 0;
    d0 = (d0 + D) | 0;
  }

  const out = new Uint8Array(16);
  const odv = new DataView(out.buffer);
  odv.setInt32(0, a0, true);
  odv.setInt32(4, b0, true);
  odv.setInt32(8, c0, true);
  odv.setInt32(12, d0, true);

  let hex = '';
  for (let i = 0; i < 16; i++) hex += out[i].toString(16).padStart(2, '0');
  return hex;
}

function rotl(x, c) {
  return (x << c) | (x >>> (32 - c));
}

// ---------------------------------------------------------------- 小工具

function parseStart(text) {
  let t = text;
  if (t.charCodeAt(0) === 0xfeff) t = t.slice(1);
  const i = t.indexOf(START);
  if (i >= 0) t = t.slice(i + START.length);
  try {
    return JSON.parse(t);
  } catch (e) {
    throw new Error('小米返回的不是预期格式：' + t.slice(0, 80));
  }
}

function setCookiesOf(response) {
  const list = typeof response.headers.getSetCookie === 'function'
    ? response.headers.getSetCookie()
    : [];
  return list.map((c) => c.split(';')[0]).filter(Boolean).join('; ');
}

function mergeCookies(oldJar, newJar) {
  if (!newJar) return oldJar || '';
  const map = new Map();
  for (const part of (oldJar || '').split(';')) {
    const t = part.trim();
    if (!t) continue;
    const eq = t.indexOf('=');
    if (eq > 0) map.set(t.slice(0, eq), t);
  }
  for (const part of newJar.split(';')) {
    const t = part.trim();
    if (!t) continue;
    const eq = t.indexOf('=');
    if (eq > 0) map.set(t.slice(0, eq), t);
  }
  return Array.from(map.values()).join('; ');
}

function modelsUrl(endpoint) {
  let e = endpoint.trim();
  while (e.endsWith('/')) e = e.slice(0, -1);
  const lower = e.toLowerCase();
  if (lower.endsWith('/chat/completions')) return e.slice(0, -'/chat/completions'.length) + '/models';
  if (lower.endsWith('/completions')) return e.slice(0, -'/completions'.length) + '/models';
  if (lower.endsWith('/models')) return e;
  return e + '/models';
}

async function readJson(request) {
  try {
    return await request.json();
  } catch (e) {
    return {};
  }
}

function shortMsg(e) {
  const m = e && e.message ? e.message : String(e);
  return m.length > 160 ? m.slice(0, 160) : m;
}

function json(data, status, extra) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { 'Content-Type': 'application/json; charset=utf-8', ...(extra || {}) },
  });
}

/** 默认同源，不开跨域；确实要分开部署时用 ALLOWED_ORIGIN 指定。 */
function cors(request, env) {
  const allow = env && env.ALLOWED_ORIGIN;
  const origin = request.headers.get('Origin');
  if (!allow || !origin || origin !== allow) return {};
  return {
    'Access-Control-Allow-Origin': origin,
    'Access-Control-Allow-Headers': 'Content-Type',
    'Access-Control-Allow-Methods': 'POST, OPTIONS',
    Vary: 'Origin',
  };
}

function preflight(request, env) {
  return new Response(null, { status: 204, headers: cors(request, env) });
}

/** 给本地自测用的出口，不影响线上行为。 */
export const _internal = { md5Hex, rc4, genNonce, signature, dateRange, parseStart, modelsUrl, mergeCookies };
