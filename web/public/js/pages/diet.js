// 饮食：早餐、午餐、晚餐、加餐各一张卡，只记吃了什么和多少克，卡路里交给 AI 算。

import * as S from '../store.js';
import { aiChat } from '../api.js';
import { esc, onAct, toast } from '../ui.js';

const MEALS = ['早餐', '午餐', '晚餐', '加餐'];
let openMeal = -1;
const busy = new Set(); // 正在让 AI 算的条目

export function renderDiet(root, app) {
  root.dataset.page = 'diet';
  onAct(root, () => handlers(root, app));
  draw(root);
}

const isHere = (root) => root.isConnected && root.dataset.page === 'diet';

function draw(root) {
  const day = S.today();
  const items = S.getDiet(day);
  const now = new Date();
  const week = ['一', '二', '三', '四', '五', '六', '日'];
  const dateText = `${now.getMonth() + 1}月${now.getDate()}日 星期${week[now.getDay() === 0 ? 6 : now.getDay() - 1]}`;

  let total = 0;
  let pending = 0;
  for (const it of items) {
    if (it.kcal > 0) total += it.kcal;
    else pending++;
  }

  let summary;
  if (!items.length) {
    summary = '<span class="value">今天还没记</span>';
  } else {
    summary = `<span class="value">${total > 0 ? `今天一共 ${total} 千卡` : '卡路里还没算'}</span>`;
    const notes = [];
    if (pending > 0) notes.push(`还有 ${pending} 条没算出来`);
    if (!S.aiReady()) notes.push('还没填 AI 接口，算不了卡路里');
    if (notes.length) summary += `<p class="caption mt-s" style="margin-bottom:0">${notes.join('<br>')}</p>`;
  }

  let html = `
    <h1 class="title">今天吃了什么</h1>
    <p class="sub">${dateText}</p>
    <div class="card">${summary}</div>`;

  for (let m = 0; m < MEALS.length; m++) {
    const mine = items
      .map((it, i) => ({ it, i }))
      .filter((x) => x.it.meal === m);

    let mealTotal = 0;
    let mealPending = 0;
    for (const x of mine) {
      if (x.it.kcal > 0) mealTotal += x.it.kcal;
      else if (!busy.has(keyOf(x.it))) mealPending++;
    }

    const rows = mine.map(({ it, i }) => {
      const k = keyOf(it);
      const kcal = it.kcal > 0
        ? `${it.kcal} 千卡`
        : busy.has(k) ? '正在算…' : '还没算';
      return `
        <div class="item">
          <div class="main">
            <div class="name">${esc(it.name)} ${it.grams} 克</div>
            <div class="meta">${kcal}</div>
          </div>
          <button class="btn text danger" data-act="del" data-i="${i}">删除</button>
        </div>`;
    }).join('');

    const form = openMeal === m ? `
      <div class="mt-s">
        <div class="field">
          <label for="d-food">吃了什么</label>
          <input class="input" id="d-food" type="text" placeholder="比如：米饭">
        </div>
        <div class="field">
          <label for="d-grams">多少克</label>
          <input class="input" id="d-grams" type="number" inputmode="numeric" placeholder="150">
        </div>
        <div class="row mt-s">
          <button class="btn outline grow" data-act="cancel">取消</button>
          <button class="btn grow" data-act="save" data-meal="${m}">记下来</button>
        </div>
      </div>` : '';

    html += `
      <div class="card">
        <div class="row">
          <span class="title grow">${MEALS[m]}</span>
          <span class="caption">${mine.length ? (mealTotal > 0 ? `${mealTotal} 千卡` : '还没算') : ''}</span>
        </div>
        ${rows}
        ${mine.length ? '' : '<p class="caption mt-s" style="margin-bottom:0">还没记，点下面加一条</p>'}
        ${openMeal === m ? form : `<button class="btn text mt-s" data-act="open" data-meal="${m}">加一条</button>`}
      </div>`;
  }

  root.innerHTML = html;
}

const keyOf = (it) => `${it.meal}|${it.name}|${it.grams}`;

function handlers(root) {
  return {
    open: (el) => {
      openMeal = Number(el.dataset.meal);
      draw(root);
      const f = root.querySelector('#d-food');
      if (f) f.focus();
    },
    cancel: () => {
      openMeal = -1;
      draw(root);
    },
    save: (el) => {
      const meal = Number(el.dataset.meal);
      const name = (root.querySelector('#d-food').value || '').trim();
      const gramsText = (root.querySelector('#d-grams').value || '').trim();
      if (!name) {
        toast('先写吃了什么');
        return;
      }
      if (!gramsText) {
        toast('再写多少克');
        return;
      }
      const grams = Number(gramsText);
      const day = S.today();
      const items = S.getDiet(day);
      items.push({ meal, name, grams, kcal: S.KCAL_UNKNOWN });
      S.saveDiet(day, items);
      openMeal = -1;
      draw(root);
      toast('记下了');
      estimate(root, meal, name, grams);
    },
    del: (el) => {
      const day = S.today();
      const items = S.getDiet(day);
      items.splice(Number(el.dataset.i), 1);
      S.saveDiet(day, items);
      draw(root);
    },
  };
}

/** 让 AI 估这一条的热量。算不出来就一直是「还没算」，不编数字。 */
async function estimate(root, meal, name, grams) {
  if (!S.aiReady()) return;
  const k = `${meal}|${name}|${grams}`;
  busy.add(k);
  draw(root);

  let kcal = S.KCAL_UNKNOWN;
  try {
    const res = await aiChat(S.getAi(), [
      { role: 'system', content: '你是营养师。估算下面这份食物的热量，单位千卡。只回复一个整数，不要单位，不要任何解释。' },
      { role: 'user', content: `${name} ${grams}克` },
    ], 16);
    if (res.ok) {
      const m = /(\d+)/.exec(res.reply || '');
      if (m) kcal = Number(m[1]);
    }
  } catch (e) {
    // 算不出来就留空
  }

  busy.delete(k);
  const day = S.today();
  const items = S.getDiet(day);
  for (const it of items) {
    if (keyOf(it) === k && !(it.kcal > 0)) {
      it.kcal = kcal;
      break;
    }
  }
  S.saveDiet(day, items);
  if (isHere(root)) draw(root);
}
