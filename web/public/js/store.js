// 本地存储：登录态、档案、AI 配置、饮食、体重、血压、外观都放这里。
// 登录态只存在这台设备的浏览器里，不上传到别处。

const KEY = 'health';

function readAll() {
  try {
    return JSON.parse(localStorage.getItem(KEY)) || {};
  } catch (e) {
    return {};
  }
}

function writeAll(obj) {
  localStorage.setItem(KEY, JSON.stringify(obj));
}

export const store = {
  get(k, def) {
    const v = readAll()[k];
    return v === undefined ? def : v;
  },
  set(k, v) {
    const o = readAll();
    o[k] = v;
    writeAll(o);
  },
  remove(k) {
    const o = readAll();
    delete o[k];
    writeAll(o);
  },
};

// ---------- 小米登录态 ----------
export const getSession = () => store.get('session', null);
export const setSession = (s) => (s ? store.set('session', s) : store.remove('session'));

// ---------- 个人档案 ----------
export const getProfile = () => store.get('profile', {});
export const setProfile = (p) => store.set('profile', p);
export const stepGoal = () => Number(getProfile().stepGoal) || 6000;

export function profileText() {
  const p = getProfile();
  const parts = [];
  if (p.nickname) parts.push(`称呼${p.nickname}`);
  if (p.height) parts.push(`身高${p.height}厘米`);
  if (p.weight) parts.push(`体重${p.weight}公斤`);
  if (p.age) parts.push(`${p.age}岁`);
  if (p.gender) parts.push(p.gender);
  if (p.stepGoal) parts.push(`每天目标${p.stepGoal}步`);
  return parts.length ? parts.join('，') : '（还没填身高体重年龄）';
}

// ---------- AI 接口 ----------
export const getAi = () => store.get('ai', { endpoint: '', key: '', model: '' });
export const setAi = (a) => store.set('ai', a);
export const aiReady = () => {
  const a = getAi();
  return !!(a.endpoint && a.key && a.model);
};

// ---------- 当天简报缓存 ----------
export const getBrief = (day) => {
  const b = store.get('brief', null);
  return b && b.day === day && b.text ? b.text : null;
};
export const setBrief = (day, text) => store.set('brief', { day, text });

// ---------- 称呼与紧急联系人 ----------
export const getNickname = () => store.get('nickname', '');
export const setNickname = (v) => store.set('nickname', (v || '').trim());
export const getEmergency = () => store.get('emergency', { name: '', phone: '' });
export const setEmergency = (name, phone) =>
  store.set('emergency', { name: (name || '').trim(), phone: (phone || '').trim() });

// ---------- 血压 ----------
export const getBp = () => store.get('bp', []);
export const addBp = (sys, dia) => {
  const list = getBp();
  list.unshift({ t: Date.now(), sys, dia });
  store.set('bp', list);
};
export const deleteBp = (i) => {
  const list = getBp();
  list.splice(i, 1);
  store.set('bp', list);
};
export const latestBp = () => getBp()[0] || null;

// ---------- 体重：一天一条，新的在前 ----------
export const getWeights = () => store.get('weight', []);
export const addWeight = (kg) => {
  const today = dayOf(Date.now());
  const list = getWeights().filter((m) => dayOf(m.t) !== today);
  list.unshift({ t: Date.now(), kg });
  store.set('weight', list);
};
export const deleteWeight = (i) => {
  const list = getWeights();
  list.splice(i, 1);
  store.set('weight', list);
};
export const weightOn = (day) => getWeights().find((m) => dayOf(m.t) === day) || null;
export const latestWeight = () => getWeights()[0] || null;

// ---------- 饮食：按天存 ----------
export const KCAL_UNKNOWN = -1;
export const getDiet = (day) => store.get('diet', {})[day] || [];
export const saveDiet = (day, items) => {
  const all = store.get('diet', {});
  all[day] = items;
  store.set('diet', all);
};

// ---------- 外观 ----------
export const getTheme = () => store.get('theme', { scheme: 'lime', mode: 'light', font: 1 });
export const setTheme = (t) => store.set('theme', t);

// ---------- 首次使用 ----------
export const isFirstRun = () => store.get('firstRun', true);
export const setFirstRun = (v) => store.set('firstRun', v);

// ---------- 时间小工具 ----------
export function dayOf(ms) {
  if (!ms) return '';
  const d = new Date(ms);
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

export function today() {
  return dayOf(Date.now());
}
