// 浏览器不能直连小米和 AI（跨域 + 要签名），统一走同域的 /api 代理。

async function post(path, body) {
  const r = await fetch(path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });
  return r.json();
}

export const login = (user, password, extra = {}) =>
  post('/api/login', { user, password, ...extra });

export const refreshSession = (userId, passToken) =>
  post('/api/refresh', { userId, passToken });

export const aiChat = (ai, messages, maxTokens = 700) =>
  post('/api/ai', { endpoint: ai.endpoint, key: ai.key, model: ai.model, messages, maxTokens });

export const aiModels = (ai) => post('/api/models', { endpoint: ai.endpoint, key: ai.key });

/**
 * 取一段数据。登录态过期会自动用 passToken 换一份新的再试一次。
 * 返回 { ok, items, session }，session 是可能更新过的登录态。
 */
export async function fetchData(session, key, start, end) {
  let res = await post('/api/data', { session, key, start, end });
  if (res.ok) return { ok: true, items: res.items, session };

  const expired = /code=(-1|401|10001|20001)|登录态|未登录/i.test(res.message || '');
  if (!expired || !session.passToken) return { ok: false, message: res.message || '取数失败' };

  const fresh = await refreshSession(session.userId, session.passToken);
  if (!fresh.ok) return { ok: false, message: fresh.message || '登录态过期，请重新登录', expired: true };

  res = await post('/api/data', { session: fresh.session, key, start, end });
  if (!res.ok) return { ok: false, message: res.message || '取数失败' };
  return { ok: true, items: res.items, session: fresh.session };
}
