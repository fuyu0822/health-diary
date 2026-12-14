// 问身体：把最近的手环数据和补充记录塞给 AI，多轮对话。

import * as S from '../store.js';
import * as H from '../health.js';
import { aiChat } from '../api.js';
import { esc, onAct } from '../ui.js';

const messages = [];
const history = [];
let busy = false;
let rootRef = null;

const SUGGEST = ['我昨晚睡得怎么样', '今天该走多少步', '我最近身体怎么样'];

export function renderChat(root, app) {
  root.dataset.page = 'chat';
  rootRef = root;
  onAct(root, () => handlers(root));
  if (!messages.length) {
    messages.push({ text: '我是照着你手环的数据说话，问什么都行。', me: false });
  }
  draw(root);
  scrollBottom();
}

const isHere = () => rootRef && rootRef.isConnected && rootRef.dataset.page === 'chat';

function draw(root) {
  const input = root.querySelector('#c-input');
  const keep = input ? input.value : '';

  const bubbles = messages.map((m) =>
    `<div class="bubble ${m.me ? 'me' : 'ai'}">${esc(m.text)}</div>`).join('');

  root.innerHTML = `
    <h1 class="title">问问身体</h1>
    <div class="chat-wrap mt">
      <div class="chat grow" id="c-list">${bubbles}</div>
      <div class="suggest">
        ${SUGGEST.map((q) => `<button class="btn outline" data-act="ask" data-q="${esc(q)}">${q}</button>`).join('')}
      </div>
      <div class="composer">
        <input class="input grow" id="c-input" type="text" placeholder="比如：我昨晚睡得怎么样" value="${esc(keep)}">
        <button class="btn" data-act="send" ${busy ? 'disabled' : ''}>发送</button>
      </div>
    </div>`;

  const again = root.querySelector('#c-input');
  if (again && keep) again.value = keep;
}

function scrollBottom() {
  window.scrollTo(0, document.body.scrollHeight);
}

function replace(i, text) {
  if (i >= 0 && i < messages.length) messages[i] = { text, me: false };
}

async function getRaw() {
  if (H.cache.raw && Date.now() - H.cache.at < 300000) return H.cache.raw;
  const res = await H.loadAll(S.getSession());
  if (!res.ok) return {};
  S.setSession(res.session);
  H.cache.raw = res.raw;
  H.cache.at = Date.now();
  return res.raw;
}

async function ask(q) {
  if (!q || busy) return;
  messages.push({ text: q, me: true });
  busy = true;
  const pending = messages.push({ text: '正在看你的数据…', me: false }) - 1;
  if (isHere()) {
    draw(rootRef);
    scrollBottom();
  }

  let answer;
  try {
    if (!S.aiReady()) {
      answer = '还没填 AI 接口，先去设置里填一下。';
    } else if (!S.getSession()) {
      answer = '还没登录小米账号，读不到手环数据。';
    } else {
      const raw = await getRaw();
      const msgs = [
        { role: 'system', content: H.chatSystemPrompt(raw) },
        ...history,
        { role: 'user', content: q },
      ];
      const res = await aiChat(S.getAi(), msgs, 700);
      if (res.ok) {
        answer = (res.reply || '').trim() || 'AI 这次没回话，再问一次试试。';
        history.push({ role: 'user', content: q }, { role: 'assistant', content: answer });
        if (history.length > 8) history.splice(0, history.length - 8);
      } else {
        answer = `没问成：${res.message || '接口没回话'}`;
      }
    }
  } catch (e) {
    answer = '没问成：网络没通';
  }

  replace(pending, answer);
  busy = false;
  if (isHere()) {
    draw(rootRef);
    scrollBottom();
  }
}

function handlers(root) {
  return {
    ask: (el) => ask(el.dataset.q),
    send: () => {
      const input = root.querySelector('#c-input');
      const q = input ? input.value.trim() : '';
      if (!q) return;
      input.value = '';
      ask(q);
    },
  };
}
