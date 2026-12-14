// 设置：外观、我的信息、血压与体重、紧急联系人、AI 接口、账号

import * as S from '../store.js';
import { SCHEMES, FONT_NAMES, applyTheme } from '../theme.js';
import { aiChat, aiModels } from '../api.js';
import { icon } from '../icons.js';
import { esc, onAct, toast } from '../ui.js';

let models = [];
let aiStatus = '';

export function renderSettings(root, app) {
  root.dataset.page = 'settings';
  onAct(root, () => handlers(root, app));
  draw(root, app);
}

function draw(root, app) {
  const theme = S.getTheme();
  const p = S.getProfile();
  const ai = S.getAi();
  const e = S.getEmergency();
  const logged = !!S.getSession();
  const scheme = SCHEMES.find((s) => s.id === theme.scheme) || SCHEMES[0];

  root.innerHTML = `
    <h1 class="title">设置</h1>

    <!-- 外观 -->
    <div class="card">
      <div class="row">${icon('palette')}<span class="title">外观</span></div>

      <p class="label mt">深浅</p>
      <div class="seg">
        <button data-act="mode" data-v="light" class="${theme.mode === 'light' ? 'on' : ''}">浅色</button>
        <button data-act="mode" data-v="dark" class="${theme.mode === 'dark' ? 'on' : ''}">深色</button>
      </div>

      <p class="label mt">配色</p>
      <div class="swatches">
        ${SCHEMES.map((s) => `
          <button class="swatch ${s.id === theme.scheme ? 'on' : ''}" data-act="scheme" data-v="${s.id}"
                  aria-label="${s.name}" style="background:${s.bg}">
            <i style="background:${s.accent}"></i>
          </button>`).join('')}
      </div>
      <p class="caption mt-s">${scheme.name}</p>

      <p class="label mt">字体大小</p>
      <div class="seg">
        ${FONT_NAMES.map((n, i) => `<button data-act="font" data-v="${i}" class="${theme.font === i ? 'on' : ''}">${n}</button>`).join('')}
      </div>
    </div>

    <!-- 我的信息 -->
    <div class="card">
      <div class="row">${icon('person')}<span class="title">我的信息</span></div>
      <p class="sub">填一次就好，AI 会照着这个看你。</p>

      <div class="field">
        <label for="s-nick">称呼</label>
        <input class="input" id="s-nick" type="text" value="${esc(S.getNickname())}" placeholder="开屏会显示「欢迎回来，…」">
      </div>
      <div class="field">
        <label for="s-height">身高（厘米）</label>
        <input class="input" id="s-height" type="number" inputmode="numeric" value="${esc(p.height || '')}">
      </div>
      <div class="field">
        <label for="s-weight">体重（公斤）</label>
        <input class="input" id="s-weight" type="number" inputmode="decimal" value="${esc(p.weight || '')}">
      </div>
      <div class="field">
        <label for="s-age">年龄</label>
        <input class="input" id="s-age" type="number" inputmode="numeric" value="${esc(p.age || '')}">
      </div>
      <div class="field">
        <label for="s-goal">每天目标步数</label>
        <input class="input" id="s-goal" type="number" inputmode="numeric" value="${esc(p.stepGoal || '')}">
      </div>

      <p class="label mt">性别</p>
      <div class="seg">
        <button data-act="gender" data-v="男" class="${p.gender === '男' ? 'on' : ''}">男</button>
        <button data-act="gender" data-v="女" class="${p.gender === '女' ? 'on' : ''}">女</button>
      </div>

      <button class="btn block mt-l" data-act="save-profile">保存</button>
    </div>

    <!-- 血压与体重 -->
    <div class="card">
      <div class="row">${icon('bp')}<span class="title">血压和体重</span></div>
      <p class="sub">手环测不了血压，这里手动记；体重记在首页。</p>
      <button class="btn outline block mt" data-act="open-bp">血压记录</button>
      <button class="btn outline block mt-s" data-act="open-weight">体重记录</button>
    </div>

    <!-- 紧急联系人 -->
    <div class="card">
      <div class="row">${icon('call')}<span class="title">紧急联系人</span></div>
      <p class="sub">身体不舒服时，首页一键打给他。</p>
      <div class="field">
        <label for="s-em-name">姓名</label>
        <input class="input" id="s-em-name" type="text" value="${esc(e.name)}">
      </div>
      <div class="field">
        <label for="s-em-phone">电话</label>
        <input class="input" id="s-em-phone" type="tel" value="${esc(e.phone)}">
      </div>
      <button class="btn block mt-l" data-act="save-emergency">保存</button>
    </div>

    <!-- AI 接口 -->
    <div class="card">
      <div class="row">${icon('key')}<span class="title">AI 接口</span></div>
      <p class="sub">填一个兼容 OpenAI 的接口地址和密钥。密钥只存在这台设备上。</p>

      <div class="field">
        <label for="s-ai-endpoint">接口地址</label>
        <input class="input" id="s-ai-endpoint" type="url" value="${esc(ai.endpoint)}" placeholder="https://你的地址/v1/chat/completions">
      </div>
      <div class="field">
        <label for="s-ai-key">密钥</label>
        <input class="input" id="s-ai-key" type="password" value="${esc(ai.key)}" placeholder="sk-…">
      </div>
      <div class="field">
        <label for="s-ai-model">模型</label>
        <input class="input" id="s-ai-model" type="text" value="${esc(ai.model)}" placeholder="填模型名，或点下面拉取">
      </div>

      <div class="row mt">
        <button class="btn outline grow" data-act="fetch-models">拉取模型</button>
        <button class="btn outline grow" data-act="test-ai">测试模型</button>
      </div>
      ${aiStatus ? `<p class="caption mt-s">${esc(aiStatus)}</p>` : ''}
      ${models.length ? `
        <p class="label mt">拉到的模型</p>
        ${models.map((m) => `
          <div class="item" data-act="pick-model" data-v="${esc(m)}" style="cursor:pointer">
            <div class="main"><div class="name">${esc(m)}</div></div>
          </div>`).join('')}` : ''}
      <button class="btn block mt-l" data-act="save-ai">保存配置</button>
    </div>

    <!-- 账号 -->
    <div class="card">
      <div class="row">
        ${icon('person')}
        <span class="grow">${logged ? '已登录小米账号' : '还没登录'}</span>
        <button class="btn text danger" data-act="logout" ${logged ? '' : 'disabled'}>退出登录</button>
      </div>
    </div>`;
}

function readAi(root) {
  return {
    endpoint: (root.querySelector('#s-ai-endpoint').value || '').trim(),
    key: (root.querySelector('#s-ai-key').value || '').trim(),
    model: (root.querySelector('#s-ai-model').value || '').trim(),
  };
}

function handlers(root, app) {
  return {
    mode: (el) => {
      const t = S.getTheme();
      t.mode = el.dataset.v;
      S.setTheme(t);
      applyTheme(t);
      draw(root, app);
    },
    scheme: (el) => {
      const t = S.getTheme();
      t.scheme = el.dataset.v;
      S.setTheme(t);
      applyTheme(t);
      draw(root, app);
    },
    font: (el) => {
      const t = S.getTheme();
      t.font = Number(el.dataset.v);
      S.setTheme(t);
      applyTheme(t);
      draw(root, app);
    },
    gender: (el) => {
      const p = S.getProfile();
      p.gender = el.dataset.v;
      S.setProfile(p);
      draw(root, app);
    },
    'save-profile': () => {
      const p = S.getProfile();
      const val = (id) => (root.querySelector(id).value || '').trim();
      for (const [k, id] of [['height', '#s-height'], ['weight', '#s-weight'], ['age', '#s-age'], ['stepGoal', '#s-goal']]) {
        const v = val(id);
        if (v) p[k] = v;
        else delete p[k];
      }
      S.setProfile(p);
      S.setNickname(val('#s-nick'));
      toast('已保存');
    },
    'save-emergency': () => {
      S.setEmergency(
        (root.querySelector('#s-em-name').value || '').trim(),
        (root.querySelector('#s-em-phone').value || '').trim(),
      );
      toast('已保存');
    },
    'open-bp': () => app.push('bp'),
    'open-weight': () => app.push('weight'),
    'fetch-models': async () => {
      const ai = readAi(root);
      if (!ai.endpoint || !ai.key) {
        aiStatus = '先填接口地址和密钥';
        draw(root, app);
        return;
      }
      aiStatus = '正在拉取模型…';
      draw(root, app);
      const res = await aiModels(ai);
      models = res.ok ? res.models : [];
      aiStatus = res.ok
        ? (models.length ? `拉到 ${models.length} 个模型，点一个来用。` : '没拉到模型，检查地址和密钥。')
        : `没拉到模型：${res.message || ''}`;
      draw(root, app);
    },
    'pick-model': (el) => {
      root.querySelector('#s-ai-model').value = el.dataset.v;
    },
    'test-ai': async () => {
      const ai = readAi(root);
      if (!ai.endpoint || !ai.key || !ai.model) {
        aiStatus = '接口地址、密钥、模型都要填';
        draw(root, app);
        return;
      }
      aiStatus = '正在测试…';
      draw(root, app);
      const t0 = Date.now();
      const res = await aiChat(ai, [
        { role: 'system', content: '你是一个连通性测试助手，只回最短的一句话。' },
        { role: 'user', content: '请只回复两个字：正常' },
      ], 32);
      aiStatus = res.ok
        ? `能用，${Date.now() - t0} 毫秒后回话：${(res.reply || '').trim()}`
        : `没测通：${res.message || ''}`;
      draw(root, app);
    },
    'save-ai': () => {
      const ai = readAi(root);
      if (!ai.endpoint || !ai.key || !ai.model) {
        aiStatus = '接口地址、密钥、模型都要填';
        draw(root, app);
        return;
      }
      S.setAi(ai);
      aiStatus = '配置已保存';
      toast('配置已保存');
      draw(root, app);
    },
    logout: () => {
      S.setSession(null);
      toast('已退出登录');
      draw(root, app);
    },
  };
}
