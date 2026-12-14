// 体重历史：近 30 天折线 + 每一条记录

import * as S from '../store.js';
import * as H from '../health.js';
import { icon } from '../icons.js';
import { onAct, toast } from '../ui.js';
import { drawLine } from '../charts.js';

export function renderWeight(root, app) {
  root.dataset.page = 'weight';
  onAct(root, () => handlers(root, app));
  draw(root);
}

function draw(root) {
  const items = S.getWeights();
  const recent = items.slice(0, 30).reverse();
  const values = recent.map((m) => Number(m.kg));
  const labels = recent.map((m) => S.dayOf(m.t).slice(5));

  root.innerHTML = `
    <div class="title-row">
      <button class="btn icon-only" data-act="back" aria-label="返回">${icon('back', 'icon big')}</button>
      <h1 class="title">体重</h1>
    </div>

    <div class="card">
      <div class="row">
        <input class="input grow" id="w-kg" type="number" inputmode="decimal" placeholder="今天的体重">
        <button class="btn" data-act="save">记下来</button>
      </div>
    </div>

    ${items.length ? `
      <div class="card">
        <span class="label">近 30 天</span>
        <canvas class="chart" id="w-chart"></canvas>
      </div>` : ''}

    ${items.length ? '' : '<p class="empty">还没有记录，上面填一个数就能开始。</p>'}

    ${items.map((m, i) => `
      <div class="card">
        <div class="row">
          <div class="grow">
            <div class="value">${Number(m.kg).toFixed(1)} <span class="unit">公斤</span></div>
            <div class="caption mt-s">${H.formatTime(m.t)}</div>
          </div>
          <button class="btn text danger" data-act="del" data-i="${i}">删除</button>
        </div>
      </div>`).join('')}`;

  const canvas = root.querySelector('#w-chart');
  if (canvas) drawLine(canvas, values, labels);
}

function handlers(root, app) {
  return {
    back: () => app.back(),
    save: () => {
      const kg = Number(root.querySelector('#w-kg').value);
      if (!kg || kg <= 0) {
        toast('先填体重');
        return;
      }
      S.addWeight(kg);
      toast('记下了');
      draw(root);
    },
    del: (el) => {
      S.deleteWeight(Number(el.dataset.i));
      draw(root);
    },
  };
}
