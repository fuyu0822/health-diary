// 今天：AI 简报 + 睡眠 + 四张数据卡 + 今日体重 + 近 7 天趋势 + 血压 + 紧急呼叫

import * as S from '../store.js';
import * as H from '../health.js';
import { icon } from '../icons.js';
import { esc, onAct, spinnerHtml, fmtInt, toast } from '../ui.js';
import { drawBars } from '../charts.js';

const st = {
  loading: false,
  loaded: false,
  day: null,
  series: null,
  brief: '',
  error: '',
  trend: 0,
};

const WEEK = ['一', '二', '三', '四', '五', '六', '日'];
const STAGES = [
  ['深睡', '#6C9BFF'],
  ['浅睡', '#A5C2FF'],
  ['快速眼动', '#CBDCFF'],
  ['清醒', '#94A3B8'],
];

export function renderHome(root, app) {
  root.dataset.page = 'home';
  onAct(root, () => handlers(root, app));
  draw(root, app);
  if (S.getSession() && !st.loaded && !st.loading) load(root, app);
}

const isHere = (root) => root.isConnected && root.dataset.page === 'home';

async function load(root, app) {
  st.loading = true;
  st.error = '';
  draw(root, app);

  try {
    const res = await H.loadAll(S.getSession());
    if (!res.ok) {
      st.loading = false;
      st.error = res.message || '这次没连上';
      if (res.expired) S.setSession(null);
      if (isHere(root)) draw(root, app);
      return;
    }
    S.setSession(res.session);
    H.cache.raw = res.raw;
    H.cache.at = Date.now();
    st.day = res.day;
    st.series = res.series;
    st.loaded = true;
    st.loading = false;
    st.brief = '';
    if (isHere(root)) draw(root, app);

    // 简报可能要等 AI 写一会儿，先把页面给出来
    const brief = await H.briefFor(res.day);
    st.brief = brief;
    if (isHere(root)) draw(root, app);
  } catch (e) {
    st.loading = false;
    st.error = '这次没连上';
    if (isHere(root)) draw(root, app);
  }
}

// ---------- 画 ----------

function draw(root, app) {
  const session = S.getSession();
  const now = new Date();
  const dateText = `${now.getMonth() + 1}月${now.getDate()}日 星期${WEEK[now.getDay() === 0 ? 6 : now.getDay() - 1]}`;

  let html = `
    <div class="title-row">
      <div class="grow">
        <h1 class="title">身体小记</h1>
        <p class="sub">${dateText}</p>
      </div>
      <button class="btn icon-only" data-act="refresh" aria-label="刷新">${icon('refresh', 'icon big')}</button>
    </div>`;

  if (!session) {
    html += `
      <div class="card">
        <h2 class="title">还没连上手环</h2>
        <p class="sub">登录小米账号后，这里会显示你的睡眠、步数和心率。</p>
        <button class="btn block mt-l" data-act="login">登录小米账号</button>
      </div>`;
  } else if (!st.loaded && st.loading) {
    html += spinnerHtml();
  } else if (!st.loaded && st.error) {
    html += `
      <div class="card">
        <h2 class="title">这次没连上</h2>
        <p class="sub">${esc(st.error)}</p>
        <button class="btn block mt-l" data-act="refresh">再试一次</button>
      </div>`;
  } else if (st.loaded && st.day) {
    html += dataGroup(st.day);
  }

  root.innerHTML = html;
  afterDraw(root, app);
}

function dataGroup(d) {
  const s = st.series;
  return `
    ${briefCard()}
    ${sleepCard(d)}
    <div class="grid2">
      ${stepsCard(d)}
      ${hrCard(d)}
      ${spo2Card(d)}
      ${stressCard(d)}
    </div>
    ${weightCard()}
    ${trendCard(s)}
    ${bpCard()}
    ${emergencyButton()}
    <p class="caption center mt" id="h-updated"></p>`;
}

function briefCard() {
  const text = st.brief || '正在为你写今天的简报…';
  return `
    <div class="card dark">
      <div class="row">${icon('ai')}<span class="label">今天的简报</span></div>
      <p class="mt-s" style="margin-bottom:0">${esc(text)}</p>
    </div>`;
}

function sleepCard(d) {
  if (!d.hasSleep) {
    return `
      <div class="card">
        <div class="row">${icon('sleep')}<span class="label">昨晚睡眠</span></div>
        <p class="label mt-s" style="margin-bottom:0">这两天的睡眠还没传上来</p>
      </div>`;
  }

  const when = H.whenLabel(d.sleepDay);
  const recent = when === '今天' || when === '昨天';
  const title = recent ? '昨晚睡眠' : `${when} 那晚`;
  const chip = d.sleepMinutes < 420
    ? `<span class="chip warn">${d.sleepMinutes < 300 ? '睡得有点短' : '还差一点'}</span>`
    : '<span class="chip good">睡得够</span>';

  let stageHtml = '';
  if (d.stageTotal > 0) {
    const values = [d.stageDeep, d.stageLight, d.stageRem, d.stageAwake];
    stageHtml = '<div class="stages">'
      + values.map((v, i) => (v > 0
        ? `<i style="width:${((v / d.stageTotal) * 100).toFixed(2)}%;background:${STAGES[i][1]}"></i>`
        : '')).join('')
      + '</div><div class="legend">'
      + STAGES.map(([n, c]) => `<span><i style="background:${c}"></i>${n}</span>`).join('')
      + '</div>';
  }

  return `
    <div class="card">
      <div class="row">${icon('sleep')}<span class="label grow">${title}</span>${chip}</div>
      <div class="baseline mt-s">
        <span class="display">${Math.floor(d.sleepMinutes / 60)}</span><span class="unit">小时</span>
        <span class="display">${d.sleepMinutes % 60}</span><span class="unit">分</span>
      </div>
      ${d.sleepScore > 0 ? `<p class="caption" style="margin-bottom:0">睡眠分 ${d.sleepScore}</p>` : ''}
      ${stageHtml}
    </div>`;
}

function metric(ic, title, has, value, unit, sub, extra, emptyText) {
  if (!has) {
    return `
      <div class="card">
        <div class="row">${icon(ic)}<span class="label">${title}</span></div>
        <p class="label mt-s" style="margin-bottom:0">${emptyText}</p>
      </div>`;
  }
  return `
    <div class="card">
      <div class="row">${icon(ic)}<span class="label">${title}</span></div>
      <div class="baseline mt-s"><span class="value">${value}</span><span class="unit">${unit}</span></div>
      ${extra || ''}
      ${sub ? `<p class="caption mt-s" style="margin-bottom:0">${sub}</p>` : ''}
    </div>`;
}

function stepsCard(d) {
  if (!d.hasSteps) return metric('steps', '步数', false, '', '', '', '', '这两天还没记录步数');
  const goal = S.stepGoal();
  const pct = Math.min(100, Math.floor((d.steps * 100) / goal));
  const sub = `${H.whenLabel(d.stepsDay)}<br>${d.steps >= goal ? '目标达成' : `还差 ${fmtInt(goal - d.steps)} 步`}`;
  return metric('steps', '步数', true, fmtInt(d.steps), '步', sub,
    `<div class="track"><i style="width:${pct}%"></i></div>`, '');
}

function hrCard(d) {
  if (!d.hasHr) return metric('heart', '心率', false, '', '', '', '', '这两天还没测心率');
  const sub = d.hrLast > 0
    ? `平均 ${d.hrAvg}<br>最高 ${d.hrMax}<br>最近 ${d.hrLast}`
    : `平均 ${d.hrAvg}<br>最高 ${d.hrMax}`;
  return metric('heart', '心率', true, d.hrAvg, '次/分', sub, '', '');
}

function spo2Card(d) {
  if (!d.hasSpo2) return metric('spo2', '血氧', false, '', '', '', '', '这两天还没测血氧');
  return metric('spo2', '血氧', true, d.spo2, '%', H.whenLabel(d.spo2Day), '', '');
}

function stressCard(d) {
  if (!d.hasStress) return metric('stress', '压力', false, '', '', '', '', '这两天还没测压力');
  return metric('stress', '压力', true, d.stress, '分', H.whenLabel(d.stressDay), '', '');
}

function weightCard() {
  const today = S.today();
  const w = S.weightOn(today);
  const all = S.getWeights();

  if (!w) {
    const last = all[0];
    const sub = last
      ? `上次是 ${H.formatTime(last.t)}，${Number(last.kg).toFixed(1)} 公斤`
      : '今天还没称';
    return `
      <div class="card">
        <div class="row">${icon('weight')}<span class="label grow">今日体重</span>
          <button class="btn text" data-act="weight-history">看过往</button></div>
        <p class="caption mt-s">${sub}</p>
        <div class="row mt-s">
          <input class="input grow" id="h-weight" type="number" inputmode="decimal" placeholder="今天的体重">
          <button class="btn" data-act="weight-save">记下来</button>
        </div>
      </div>`;
  }

  const cur = Number(w.kg);
  let delta = '';
  if (all.length > 1) {
    const diff = cur - Number(all[1].kg);
    const text = Math.abs(diff).toFixed(1);
    delta = diff === 0 ? '和上次一样' : diff > 0 ? `比上次多 ${text} 公斤` : `比上次少 ${text} 公斤`;
  }

  return `
    <div class="card">
      <div class="row">${icon('weight')}<span class="label grow">今日体重</span>
        <button class="btn text" data-act="weight-history">看过往</button></div>
      <div class="baseline mt-s"><span class="value">${cur.toFixed(1)}</span><span class="unit">公斤</span></div>
      ${delta ? `<p class="caption mt-s" style="margin-bottom:0">${delta}</p>` : ''}
    </div>`;
}

function trendCard(s) {
  const kinds = ['睡眠', '步数', '心率'];
  return `
    <div class="card">
      <span class="label">近 7 天</span>
      <div class="seg">
        ${kinds.map((n, i) => `<button data-act="trend" data-kind="${i}" class="${st.trend === i ? 'on' : ''}">${n}</button>`).join('')}
      </div>
      ${s && s.any
        ? '<canvas class="chart" id="h-chart"></canvas><p class="caption mt-s" id="h-trend-sub" style="margin-bottom:0"></p>'
        : '<p class="caption mt-s" style="margin-bottom:0">这周还没有数据传上来</p>'}
    </div>`;
}

function bpCard() {
  const bp = S.latestBp();
  const head = `
    <div class="row">${icon('bp')}<span class="label grow">血压</span>
      <button class="btn text" data-act="bp">记一次</button></div>`;
  if (!bp) {
    return `<div class="card">${head}<p class="caption mt-s" style="margin-bottom:0">还没记录过血压，点右上角记一次</p></div>`;
  }
  return `
    <div class="card">${head}
      <div class="baseline mt-s"><span class="value">${bp.sys} / ${bp.dia}</span><span class="unit">毫米汞柱</span></div>
      <p class="caption mt-s" style="margin-bottom:0">${H.formatTime(bp.t)} 测的</p>
    </div>`;
}

function emergencyButton() {
  const e = S.getEmergency();
  if (!e.phone) return '';
  return `<button class="btn block mt" data-act="emergency">${icon('call')}<span>打给 ${esc(e.name || e.phone)}</span></button>`;
}

function afterDraw(root, app) {
  const s = st.series;
  const canvas = root.querySelector('#h-chart');
  if (canvas && s) {
    const values = st.trend === 1 ? s.steps : st.trend === 2 ? s.hr : s.sleep;
    drawBars(canvas, values, s.labels);
    const known = values.filter((v) => v > 0);
    const avg = known.length ? known.reduce((a, b) => a + b, 0) / known.length : 0;
    const text = st.trend === 1
      ? `这周平均 ${fmtInt(Math.round(avg))} 步`
      : st.trend === 2 ? `这周平均 ${avg.toFixed(0)} 次/分` : `这周平均 ${avg.toFixed(1)} 小时`;
    const sub = root.querySelector('#h-trend-sub');
    if (sub) sub.textContent = text;
  }

  const up = root.querySelector('#h-updated');
  if (up) {
    const d = new Date();
    up.textContent = `更新于 ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
  }
}

function handlers(root, app) {
  return {
    refresh: () => {
      if (!S.getSession()) {
        draw(root, app);
        return;
      }
      st.loaded = false;
      st.brief = '';
      if (!st.loading) load(root, app);
      else draw(root, app);
    },
    login: () => app.push('login'),
    'weight-save': () => {
      const input = root.querySelector('#h-weight');
      const kg = Number(input ? input.value : 0);
      if (!kg || kg <= 0) {
        toast('先填体重');
        return;
      }
      S.addWeight(kg);
      toast('记下了');
      draw(root, app);
    },
    'weight-history': () => app.push('weight'),
    trend: (el) => {
      st.trend = Number(el.dataset.kind) || 0;
      draw(root, app);
    },
    bp: () => app.push('bp'),
    emergency: () => {
      const e = S.getEmergency();
      if (e.phone) window.location.href = `tel:${e.phone}`;
    },
  };
}
