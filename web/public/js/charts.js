// 图表：近 7 天柱状图 + 体重折线。用画布画，跟安卓版一个路子。

import { cssVar } from './theme.js';

function setup(canvas) {
  const dpr = window.devicePixelRatio || 1;
  const w = canvas.clientWidth;
  const h = canvas.clientHeight;
  canvas.width = Math.round(w * dpr);
  canvas.height = Math.round(h * dpr);
  const ctx = canvas.getContext('2d');
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  ctx.clearRect(0, 0, w, h);
  return { ctx, w, h };
}

function roundRect(ctx, x, y, w, h, r) {
  const rr = Math.min(r, w / 2, h / 2);
  ctx.beginPath();
  ctx.moveTo(x + rr, y);
  ctx.arcTo(x + w, y, x + w, y + h, rr);
  ctx.arcTo(x + w, y + h, x, y + h, rr);
  ctx.arcTo(x, y + h, x, y, rr);
  ctx.arcTo(x, y, x + w, y, rr);
  ctx.closePath();
}

const FONT = '-apple-system, "PingFang SC", sans-serif';

/** 近 7 天柱状图：只画柱子、星期和一条平均线。 */
export function drawBars(canvas, values, labels) {
  if (!canvas || !values || !values.length) return;
  const { ctx, w, h } = setup(canvas);

  const sub = cssVar('--sub');
  const accent = cssVar('--accent');
  const variant = cssVar('--variant');

  const textSize = 14;
  const bottom = h - (textSize + 6);
  const top = 8;
  const chartH = bottom - top;
  if (chartH <= 0) return;

  const n = values.length;
  const slot = w / n;
  const barW = Math.min(22, slot * 0.5);

  let max = 0, sum = 0, count = 0;
  for (const v of values) {
    if (v > max) max = v;
    if (v > 0) {
      sum += v;
      count++;
    }
  }
  if (max <= 0) max = 1;

  ctx.font = `${textSize}px ${FONT}`;
  ctx.textAlign = 'center';
  ctx.fillStyle = sub;

  for (let i = 0; i < n; i++) {
    const cx = slot * i + slot / 2;
    const v = values[i];
    const barH = chartH * (v / max);
    // 没数据的那天留一条淡淡的底，看得出是「没传上来」而不是画漏了
    ctx.fillStyle = v > 0 ? accent : variant;
    const y = v > 0 ? bottom - barH : bottom - 4;
    roundRect(ctx, cx - barW / 2, y, barW, bottom - y, barW / 2);
    ctx.fill();
    if (labels && labels[i]) ctx.fillText(labels[i], cx, h - 2);
  }

  if (count > 0) {
    const avg = sum / count;
    const y = bottom - chartH * (avg / max);
    ctx.save();
    ctx.globalAlpha = 0.45;
    ctx.strokeStyle = accent;
    ctx.lineWidth = 1;
    ctx.beginPath();
    ctx.moveTo(0, y);
    ctx.lineTo(w, y);
    ctx.stroke();
    ctx.restore();
  }
}

/** 体重折线：一条线加圆点，只标最后一个数和首尾日期。 */
export function drawLine(canvas, values, labels) {
  if (!canvas || !values || !values.length) return;
  const { ctx, w, h } = setup(canvas);

  const sub = cssVar('--sub');
  const ink = cssVar('--ink');
  const accentText = cssVar('--accent-text');

  const pad = 16;
  const top = 18;
  const bottom = h - 22;
  if (bottom <= top) return;

  let min = values[0], max = values[0];
  for (const v of values) {
    if (v < min) min = v;
    if (v > max) max = v;
  }
  if (max - min < 1) {
    max += 0.5;
    min -= 0.5;
  }

  // 三条淡淡的横线做参照
  ctx.save();
  ctx.globalAlpha = 0.25;
  ctx.strokeStyle = sub;
  ctx.lineWidth = 1;
  for (let i = 0; i <= 2; i++) {
    const y = top + ((bottom - top) * i) / 2;
    ctx.beginPath();
    ctx.moveTo(pad, y);
    ctx.lineTo(w - pad, y);
    ctx.stroke();
  }
  ctx.restore();

  const n = values.length;
  const step = n === 1 ? 0 : (w - pad * 2) / (n - 1);
  const xs = [];
  const ys = [];
  for (let i = 0; i < n; i++) {
    xs.push(n === 1 ? w / 2 : pad + step * i);
    ys.push(bottom - ((bottom - top) * (values[i] - min)) / (max - min));
  }

  ctx.strokeStyle = accentText;
  ctx.lineWidth = 2;
  ctx.lineJoin = 'round';
  ctx.lineCap = 'round';
  ctx.beginPath();
  for (let i = 0; i < n; i++) {
    if (i === 0) ctx.moveTo(xs[i], ys[i]);
    else ctx.lineTo(xs[i], ys[i]);
  }
  ctx.stroke();

  ctx.fillStyle = accentText;
  for (let i = 0; i < n; i++) {
    ctx.beginPath();
    ctx.arc(xs[i], ys[i], n > 20 ? 2 : 3, 0, Math.PI * 2);
    ctx.fill();
  }

  ctx.font = `12px ${FONT}`;
  ctx.textAlign = 'center';
  ctx.fillStyle = sub;
  if (labels && labels.length === n) {
    ctx.fillText(labels[0], xs[0], h - 4);
    if (n > 1) ctx.fillText(labels[n - 1], xs[n - 1], h - 4);
  }
  ctx.font = `14px ${FONT}`;
  ctx.fillStyle = ink;
  ctx.fillText(values[n - 1].toFixed(1), Math.min(xs[n - 1], w - 28), Math.max(ys[n - 1] - 10, 14));
}
