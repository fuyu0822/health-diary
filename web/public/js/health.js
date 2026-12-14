// 把小米返回的原始结构拢成界面直接能用的数据，逻辑和安卓版 HealthRepo 一致。

import * as S from './store.js';
import { fetchData, aiChat } from './api.js';

const pad = (n) => String(n).padStart(2, '0');

export function num(o) {
  if (o === null || o === undefined) return 0;
  if (typeof o === 'number') return Math.trunc(o);
  const n = Number(o);
  return Number.isFinite(n) ? Math.trunc(n) : 0;
}

export function valueOf(item) {
  const raw = item.value;
  if (raw && typeof raw === 'object') return raw;
  if (typeof raw === 'string') {
    try {
      return JSON.parse(raw);
    } catch (e) {
      return {};
    }
  }
  return {};
}

/** item 的时间戳按它自带的时区换算成日期。 */
export function dateOf(item) {
  let ts = num(item.time);
  const off = num(item.zone_offset) || 28800;
  if (ts < 1000000000) ts *= 1000;
  const d = new Date((ts + off) * 1000);
  return `${d.getUTCFullYear()}-${pad(d.getUTCMonth() + 1)}-${pad(d.getUTCDate())}`;
}

function dayOffset(days) {
  const d = new Date();
  d.setDate(d.getDate() + days);
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

export function whenLabel(day) {
  if (!day) return '';
  if (day === S.today()) return '今天';
  if (day === dayOffset(-1)) return '昨天';
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(day);
  return m ? `${Number(m[2])}月${Number(m[3])}日` : day;
}

const WEEK = ['一', '二', '三', '四', '五', '六', '日'];

function periodOf(h) {
  if (h < 6) return '凌晨';
  if (h < 9) return '早上';
  if (h < 12) return '上午';
  if (h < 14) return '中午';
  if (h < 18) return '下午';
  if (h < 21) return '晚上';
  return '夜里';
}

/** 当前时间写成人话，AI 才知道「今天」「昨晚」是哪天。 */
export function nowText() {
  const d = new Date();
  const minute = d.getMinutes() > 0 ? `${d.getMinutes()}分` : '整';
  return `${d.getFullYear()}年${d.getMonth() + 1}月${d.getDate()}日 星期${WEEK[d.getDay() === 0 ? 6 : d.getDay() - 1]} `
    + `${periodOf(d.getHours())}${d.getHours()}点${minute}`;
}

export function formatTime(ms) {
  if (!ms) return '';
  const d = new Date(ms);
  return `${d.getMonth() + 1}月${d.getDate()}日 ${periodOf(d.getHours())}${d.getHours()}点${pad(d.getMinutes())}分`;
}

// ---------- 一天的汇总 ----------

export function buildDay(raw) {
  const d = {
    sleepDay: '', sleepMinutes: 0, sleepScore: 0, stages: [0, 0, 0, 0, 0, 0],
    stepsDay: '', steps: 0, distance: 0,
    hrDay: '', hrAvg: 0, hrMax: 0, hrLast: 0,
    spo2Day: '', spo2: 0,
    stressDay: '', stress: 0,
  };

  // 步数：按天累加，取最近有步数的一天
  const stepsByDay = new Map();
  for (const it of raw.steps || []) {
    const day = dateOf(it);
    const v = valueOf(it);
    const a = stepsByDay.get(day) || [0, 0];
    a[0] += num(v.steps);
    a[1] += num(v.distance);
    stepsByDay.set(day, a);
  }
  for (const [day, a] of stepsByDay) {
    if (a[0] > 0) {
      d.stepsDay = day;
      d.steps = a[0];
      d.distance = a[1];
    }
  }

  // 睡眠：取最近一晚有时长的，顺手把分期分钟数攒出来
  for (const it of raw.sleep || []) {
    const v = valueOf(it);
    const dur = num(v.duration);
    if (dur <= 0) continue;
    const day = dateOf(it);
    if (d.sleepDay && day <= d.sleepDay) continue;

    d.sleepDay = day;
    d.sleepMinutes = dur;
    d.sleepScore = num(v.score !== undefined ? v.score : v.sleep_score);
    d.stages = [0, 0, 0, 0, 0, 0];
    if (Array.isArray(v.items)) {
      for (const seg of v.items) {
        const state = num(seg.state);
        const mins = Math.floor((num(seg.end_time) - num(seg.start_time)) / 60);
        if (state >= 1 && state <= 5 && mins > 0) d.stages[state] += mins;
      }
    }
  }

  // 心率：按天算平均和最高，再记最近一次
  const hrByDay = new Map();
  const hrLastByDay = new Map();
  for (const it of raw.heart_rate || []) {
    const bpm = num(valueOf(it).bpm);
    if (bpm <= 0) continue;
    const day = dateOf(it);
    const a = hrByDay.get(day) || [0, 0, 0];
    a[0] += bpm;
    a[1] += 1;
    if (bpm > a[2]) a[2] = bpm;
    hrByDay.set(day, a);

    const ts = num(it.time);
    const last = hrLastByDay.get(day);
    if (!last || ts > last[0]) hrLastByDay.set(day, [ts, bpm]);
  }
  for (const [day, a] of hrByDay) {
    if (d.hrDay && day <= d.hrDay) continue;
    d.hrDay = day;
    d.hrAvg = Math.floor(a[0] / a[1]);
    d.hrMax = a[2];
    const last = hrLastByDay.get(day);
    d.hrLast = last ? last[1] : 0;
  }

  // 血氧
  const spo2ByDay = new Map();
  for (const it of raw.spo2 || []) {
    const v = valueOf(it);
    const s = num(v.spo2 !== undefined ? v.spo2 : v.value);
    if (s <= 0) continue;
    const day = dateOf(it);
    if (!spo2ByDay.has(day) || s > spo2ByDay.get(day)) spo2ByDay.set(day, s);
  }
  for (const [day, s] of spo2ByDay) {
    if (d.spo2Day && day <= d.spo2Day) continue;
    d.spo2Day = day;
    d.spo2 = s;
  }

  // 压力
  const stressByDay = new Map();
  for (const it of raw.stress || []) {
    const v = valueOf(it);
    const s = num('stress' in v ? v.stress : v.value);
    if (s <= 0) continue;
    const day = dateOf(it);
    if (!stressByDay.has(day) || s > stressByDay.get(day)) stressByDay.set(day, s);
  }
  for (const [day, s] of stressByDay) {
    if (d.stressDay && day <= d.stressDay) continue;
    d.stressDay = day;
    d.stress = s;
  }

  d.hasSleep = d.sleepMinutes > 0;
  d.hasSteps = d.steps > 0;
  d.hasHr = d.hrAvg > 0;
  d.hasSpo2 = d.spo2 > 0;
  d.hasStress = d.stress > 0;
  d.any = d.hasSleep || d.hasSteps || d.hasHr || d.hasSpo2 || d.hasStress;
  d.stageDeep = d.stages[1];
  d.stageLight = d.stages[2] + d.stages[3];
  d.stageAwake = d.stages[4];
  d.stageRem = d.stages[5];
  d.stageTotal = d.stageDeep + d.stageLight + d.stageAwake + d.stageRem;
  return d;
}

// ---------- 近 7 天 ----------

export function buildSeries(raw) {
  const end = S.today();
  const days = [];
  for (let i = 6; i >= 0; i--) days.push(dayOffset(-i));

  const sleepByDay = new Map();
  for (const it of raw.sleep || []) {
    const dur = num(valueOf(it).duration);
    if (dur <= 0) continue;
    const day = dateOf(it);
    if (!sleepByDay.has(day) || dur > sleepByDay.get(day)) sleepByDay.set(day, dur);
  }

  const stepsByDay = new Map();
  for (const it of raw.steps || []) {
    const day = dateOf(it);
    const v = num(valueOf(it).steps);
    stepsByDay.set(day, (stepsByDay.get(day) || 0) + v);
  }

  const hrByDay = new Map();
  for (const it of raw.heart_rate || []) {
    const bpm = num(valueOf(it).bpm);
    if (bpm <= 0) continue;
    const day = dateOf(it);
    const a = hrByDay.get(day) || [0, 0];
    a[0] += bpm;
    a[1] += 1;
    hrByDay.set(day, a);
  }

  const s = { sleep: [], steps: [], hr: [], labels: [], any: false };
  for (const day of days) {
    const d = new Date(day + 'T00:00:00');
    s.labels.push(WEEK[d.getDay() === 0 ? 6 : d.getDay() - 1]);
    s.sleep.push((sleepByDay.get(day) || 0) / 60);
    s.steps.push(stepsByDay.get(day) || 0);
    const hr = hrByDay.get(day);
    s.hr.push(hr ? hr[0] / hr[1] : 0);
  }
  s.any = s.sleep.some((v) => v > 0) || s.steps.some((v) => v > 0) || s.hr.some((v) => v > 0);
  return s;
}

// ---------- 给 AI 看的文字 ----------

export function dataText(d) {
  const out = [];
  if (d.hasSleep) {
    let line = `睡眠：${whenLabel(d.sleepDay)}睡了${Math.floor(d.sleepMinutes / 60)}小时${d.sleepMinutes % 60}分`;
    if (d.sleepScore > 0) line += `，睡眠分${d.sleepScore}`;
    out.push(line);
  }
  if (d.hasSteps) out.push(`步数：${whenLabel(d.stepsDay)}走了${d.steps}步`);
  if (d.hasHr) out.push(`心率：平均${d.hrAvg}，最高${d.hrMax}`);
  if (d.hasSpo2) out.push(`血氧：${d.spo2}%`);
  if (d.hasStress) out.push(`压力：${d.stress}分`);
  return out.join('\n');
}

export function localBrief(d) {
  const out = [];
  if (d.hasSleep) out.push(`昨晚睡了 ${Math.floor(d.sleepMinutes / 60)} 小时 ${d.sleepMinutes % 60} 分。`);
  if (d.hasSteps) out.push(`${whenLabel(d.stepsDay)}走了 ${d.steps} 步。`);
  if (d.hasHr) out.push(`心率平均 ${d.hrAvg}，最高 ${d.hrMax}。`);
  return out.length ? out.join('') : '这两天的数据还没传上来';
}

/** 最近两小时的心率/血氧/压力，加上昨晚睡眠和今天步数。 */
export function recentText(raw) {
  const out = [];
  const now = Math.floor(Date.now() / 1000);
  const from = now - 2 * 3600;
  const today = S.today();

  let hrN = 0, hrSum = 0, hrMax = 0;
  for (const it of raw.heart_rate || []) {
    if (num(it.time) < from) continue;
    const bpm = num(valueOf(it).bpm);
    if (bpm <= 0) continue;
    hrN++;
    hrSum += bpm;
    if (bpm > hrMax) hrMax = bpm;
  }
  out.push(hrN > 0
    ? `最近两小时心率：测了${hrN}次，均值${Math.floor(hrSum / hrN)}，最高${hrMax}。`
    : '最近两小时没读到心率。');

  let spo2 = 0;
  for (const it of raw.spo2 || []) {
    if (num(it.time) < from) continue;
    const v = valueOf(it);
    const s = num(v.spo2 !== undefined ? v.spo2 : v.value);
    if (s > spo2) spo2 = s;
  }
  out.push(spo2 > 0 ? `最近血氧：${spo2}%。` : '最近没测血氧。');

  let stress = 0;
  for (const it of raw.stress || []) {
    if (num(it.time) < from) continue;
    const v = valueOf(it);
    const s = num('stress' in v ? v.stress : v.value);
    if (s > stress) stress = s;
  }
  out.push(stress > 0 ? `最近压力：${stress}分。` : '最近没测压力。');

  let dur = 0;
  for (const it of raw.sleep || []) {
    const v = num(valueOf(it).duration);
    if (v > dur) dur = v;
  }
  out.push(dur > 0
    ? `昨晚睡了 ${Math.floor(dur / 60)} 小时 ${dur % 60} 分。`
    : '昨晚的睡眠没读到。');

  let steps = 0;
  for (const it of raw.steps || []) {
    if (dateOf(it) !== today) continue;
    steps += num(valueOf(it).steps);
  }
  out.push(`今天走了 ${steps} 步。`);

  return out.join('\n');
}

/** 体重、血压、今天吃了什么。 */
export function extraText() {
  const out = [];

  const w = S.latestWeight();
  if (w) out.push(`最近体重：${Number(w.kg).toFixed(1)}公斤（${S.dayOf(w.t)}）。`);

  const bp = S.latestBp();
  if (bp) out.push(`最近血压：${bp.sys}/${bp.dia}（${formatTime(bp.t)}）。`);

  const diet = S.getDiet(S.today());
  if (diet.length) {
    const names = ['早餐', '午餐', '晚餐', '加餐'];
    let total = 0;
    const parts = [];
    for (const it of diet) {
      const meal = names[it.meal] || '';
      let line = `${meal} ${it.name} ${it.grams}克`;
      if (it.kcal > 0) {
        line += `（${it.kcal}千卡）`;
        total += it.kcal;
      }
      parts.push(line);
    }
    out.push(`今天饮食：${parts.join('；')}${total > 0 ? `合计约${total}千卡` : ''}。`);
  }
  return out.join('\n');
}

export function briefSystemPrompt() {
  return '你是一个陪长辈看身体的助手。现在是：' + nowText() + '。\n'
    + '每天早上一份简报，说三句以内的白话，先说昨天睡得怎么样，再说动得多不多，最后给一句实在的提醒。'
    + '不吓人、不用专业词、不用 markdown、不列条目。\n'
    + '对方情况：' + S.profileText();
}

export function chatSystemPrompt(raw) {
  return '你是陪长辈看身体的助手，说话短、具体、不吓人。\n'
    + '现在是：' + nowText() + '。\n'
    + '对方的基本情况：' + S.profileText() + '\n'
    + '这是最近一段的手环数据：\n' + recentText(raw) + '\n'
    + '这是对方自己补充记录的：\n' + extraText() + '\n'
    + '只依据这些数据回答，数据没有就直说没读到，别编。'
    + '语气像家里人，不像医生，别用专业词。不要用 markdown。';
}

// ---------- 取数 ----------

/** 最近一次拉到的原始数据，对话页直接用，省一轮请求。 */
export const cache = { raw: null, at: 0 };

/** 拉最近 14 天的五类数据，顺手算好一天的汇总和近 7 天趋势。 */
export async function loadAll(session) {
  const end = S.today();
  const start = dayOffset(-13);
  const keys = ['steps', 'sleep', 'heart_rate', 'spo2', 'stress'];
  const raw = {};
  let sess = session;

  for (const key of keys) {
    const r = await fetchData(sess, key, start, end);
    if (!r.ok) return { ok: false, message: r.message, expired: !!r.expired };
    sess = r.session;
    raw[key] = r.items;
  }
  return { ok: true, raw, session: sess, day: buildDay(raw), series: buildSeries(raw) };
}

/** 当天只让 AI 写一次，写不出来就退回本地拼的那几句。 */
export async function briefFor(d) {
  const day = S.today();
  const cached = S.getBrief(day);
  if (cached) return cached;
  if (!d.any) return '这两天的数据还没传上来';

  if (S.aiReady()) {
    try {
      const reply = await aiChat(S.getAi(), [
        { role: 'system', content: briefSystemPrompt() },
        { role: 'user', content: dataText(d) },
      ], 400);
      if (reply && reply.trim().length > 8) {
        const text = reply.trim();
        S.setBrief(day, text);
        return text;
      }
    } catch (e) {
      // 掉到本地文案
    }
  }
  return localBrief(d);
}
