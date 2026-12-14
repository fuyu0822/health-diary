// 血压记录：手环测不了，这里手动记

import * as S from '../store.js';
import * as H from '../health.js';
import { icon } from '../icons.js';
import { onAct, toast } from '../ui.js';

export function renderBp(root, app) {
  root.dataset.page = 'bp';
  onAct(root, () => handlers(root, app));
  draw(root);
}

function draw(root) {
  const items = S.getBp();

  root.innerHTML = `
    <div class="title-row">
      <button class="btn icon-only" data-act="back" aria-label="返回">${icon('back', 'icon big')}</button>
      <h1 class="title">血压记录</h1>
    </div>

    <div class="card">
      <div class="field">
        <label for="b-sys">高压（收缩压）</label>
        <input class="input" id="b-sys" type="number" inputmode="numeric" placeholder="128">
      </div>
      <div class="field">
        <label for="b-dia">低压（舒张压）</label>
        <input class="input" id="b-dia" type="number" inputmode="numeric" placeholder="82">
      </div>
      <button class="btn block mt-l" data-act="save">记下来</button>
    </div>

    ${items.length ? '' : '<p class="empty">还没有记录，上面填两个数就能记一次。</p>'}

    ${items.map((m, i) => `
      <div class="card">
        <div class="row">
          <div class="grow">
            <div class="value">${m.sys} / ${m.dia} <span class="unit">毫米汞柱</span></div>
            <div class="caption mt-s">${H.formatTime(m.t)}</div>
          </div>
          <button class="btn text danger" data-act="del" data-i="${i}">删除</button>
        </div>
      </div>`).join('')}`;
}

function handlers(root, app) {
  return {
    back: () => app.back(),
    save: () => {
      const sys = Number(root.querySelector('#b-sys').value);
      const dia = Number(root.querySelector('#b-dia').value);
      if (!sys) {
        toast('先填高压');
        return;
      }
      if (!dia) {
        toast('再填低压');
        return;
      }
      S.addBp(sys, dia);
      toast('记下了');
      draw(root);
    },
    del: (el) => {
      S.deleteBp(Number(el.dataset.i));
      draw(root);
    },
  };
}
