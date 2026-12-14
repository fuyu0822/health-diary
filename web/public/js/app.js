// 入口：套主题、播开屏、切底部导航、管子页面。

import * as S from './store.js';
import { applyTheme } from './theme.js';
import { playSplash } from './splash.js';
import { renderHome } from './pages/home.js';
import { renderDiet } from './pages/diet.js';
import { renderChat } from './pages/chat.js';
import { renderSettings } from './pages/settings.js';
import { renderLogin } from './pages/login.js';
import { renderWeight } from './pages/weight.js';
import { renderBp } from './pages/bp.js';

const PAGES = {
  home: renderHome,
  diet: renderDiet,
  chat: renderChat,
  settings: renderSettings,
  login: renderLogin,
  weight: renderWeight,
  bp: renderBp,
};

const TABS = ['home', 'diet', 'chat', 'settings'];

let current = 'home';
let stack = [];

export const app = {
  /** 切底部导航。 */
  tab(name) {
    stack = [];
    show(name);
  },
  /** 开一个子页面（带返回）。 */
  push(name) {
    stack.push(current);
    show(name);
  },
  back() {
    const prev = stack.pop() || 'home';
    show(prev);
  },
  /** 子页面里的返回按钮用。 */
  get canBack() {
    return stack.length > 0;
  },
  reload() {
    show(current);
  },
};

function show(name) {
  // 每次换页都换一个全新的空容器：旧页面没跑完的异步回调画不到当前页上，事件也不会重复挂
  const old = document.getElementById('page');
  const root = old.cloneNode(false);
  old.replaceWith(root);

  current = name;
  window.scrollTo(0, 0);

  const bar = document.getElementById('tabbar');
  bar.hidden = !TABS.includes(name);
  for (const btn of bar.querySelectorAll('.tab')) {
    btn.classList.toggle('on', btn.dataset.tab === name);
  }

  PAGES[name](root, app);
}

function boot() {
  applyTheme(S.getTheme());

  const splash = document.getElementById('splash');
  const appEl = document.getElementById('app');

  for (const btn of document.querySelectorAll('.tab')) {
    btn.addEventListener('click', () => app.tab(btn.dataset.tab));
  }

  // 第一次用直接去登录页
  if (S.isFirstRun()) {
    S.setFirstRun(false);
    splash.hidden = true;
    appEl.hidden = false;
    show('login');
    return;
  }

  const d = new Date();
  const nick = S.getNickname();
  const footer = `${d.getMonth() + 1}月${d.getDate()}日 · ${nick ? '欢迎回来，' + nick : '欢迎回来'}`;

  const stop = playSplash(
    document.getElementById('splash-canvas'),
    {
      title: '身体小记',
      subtitle: 'HEALTH DIARY',
      footer,
      labels: ['睡眠', '步数', '心率', '血氧', '压力'],
    },
    () => {
      splash.hidden = true;
      appEl.hidden = false;
      show('home');
    },
  );

  // 开屏最多 3 秒，超时就直接进首页，别把人卡住
  setTimeout(() => {
    if (!splash.hidden) {
      stop();
      splash.hidden = true;
      appEl.hidden = false;
      show('home');
    }
  }, 3000);
}

boot();
