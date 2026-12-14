// 界面小工具

export function esc(s) {
  return String(s === undefined || s === null ? '' : s)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

let toastTimer = 0;

export function toast(text, ms = 1800) {
  const el = document.getElementById('toast');
  if (!el) return;
  el.textContent = text;
  el.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => {
    el.hidden = true;
  }, ms);
}

/** 事件代理：容器里带 data-act 的元素点了就调对应函数。整页只挂一次，handlers 用函数取。 */
export function onAct(root, getHandlers) {
  root.addEventListener('click', (e) => {
    const t = e.target.closest('[data-act]');
    if (!t || !root.contains(t)) return;
    const fn = getHandlers()[t.dataset.act];
    if (fn) fn(t, e);
  });
}

export function spinnerHtml() {
  return '<div class="spinner"></div>';
}

export function fmtInt(n) {
  return Number(n || 0).toLocaleString('zh-CN');
}
