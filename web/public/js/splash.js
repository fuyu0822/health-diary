// 开屏动画，和安卓版 SplashView 同一个画面：
// 竖轴从中心向两端长出，外圈细圆画满，三条彩色轨道浮现，轨道上的小点慢慢走，
// 中心光点像呼吸；下面衬线标题逐字浮现，再是副标题和「欢迎回来」。

import { cssVar } from './theme.js';

const TOTAL = 2500;
const T_AXIS = 500;
const T_CIRCLE = 700;
const T_ORBIT = 400;
const T_TITLE = 1200;
const T_SUB = 1500;
const T_LINE = 1900;

const clamp = (v) => (v < 0 ? 0 : v > 1 ? 1 : v);
const easeOut = (t) => 1 - Math.pow(1 - t, 3);
const easeInOut = (t) => (t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2);
const lerp = (a, b, t) => a + (b - a) * t;

/**
 * @param {HTMLCanvasElement} canvas
 * @param {{title:string, subtitle:string, footer:string, labels:string[]}} opts
 * @param {Function} onEnd
 */
export function playSplash(canvas, opts, onEnd) {
  const dpr = window.devicePixelRatio || 1;
  const w = canvas.clientWidth;
  const h = canvas.clientHeight;
  canvas.width = Math.round(w * dpr);
  canvas.height = Math.round(h * dpr);
  const ctx = canvas.getContext('2d');
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0);

  const ink = cssVar('--ink');
  const sub = cssVar('--sub');
  const accent = cssVar('--accent');
  const accentText = cssVar('--accent-text');

  const cx = w / 2;
  const cy = h * 0.38;
  const outerR = 86;
  const titleY = cy + 168;

  let raf = 0;
  let t = 0;
  const start = performance.now();

  function frame(now) {
    t = Math.min(TOTAL, now - start);
    ctx.clearRect(0, 0, w, h);

    // 竖轴
    const axisP = easeOut(clamp(t / T_AXIS));
    if (axisP > 0) {
      ctx.save();
      ctx.globalAlpha = 0.6 * axisP;
      ctx.strokeStyle = sub;
      ctx.lineWidth = 1;
      const half = 118 * axisP;
      ctx.beginPath();
      ctx.moveTo(cx, cy - half);
      ctx.lineTo(cx, cy + half);
      ctx.stroke();
      ctx.globalAlpha = 0.9 * axisP;
      ctx.fillStyle = sub;
      ctx.beginPath();
      ctx.arc(cx, cy - 118, 2.5, 0, Math.PI * 2);
      ctx.arc(cx, cy + 118, 2.5, 0, Math.PI * 2);
      ctx.fill();
      ctx.restore();
    }

    // 外圈
    const circleP = easeInOut(clamp(t / T_CIRCLE));
    if (circleP > 0) {
      ctx.save();
      ctx.globalAlpha = 0.28;
      ctx.strokeStyle = sub;
      ctx.lineWidth = 1;
      ctx.beginPath();
      ctx.arc(cx, cy, outerR, -Math.PI / 2, -Math.PI / 2 + Math.PI * 2 * circleP);
      ctx.stroke();
      ctx.restore();
    }

    // 三条轨道
    orbit(0, 22, 62, accentText, 1.5, 1.2);
    orbit(1, 26, -8, accent, 1.5, 0.9);
    orbit(2, 34, 18, sub, 1, 0.7);

    // 中心光点
    const appear = clamp((t - 300) / 400);
    if (appear > 0) {
      const breath = Math.sin((t / 1200) * Math.PI * 2);
      ctx.save();
      ctx.globalAlpha = 0.25 * appear;
      ctx.fillStyle = accent;
      ctx.beginPath();
      ctx.arc(cx, cy, 12 + 3 * breath, 0, Math.PI * 2);
      ctx.fill();
      ctx.globalAlpha = appear;
      ctx.beginPath();
      ctx.arc(cx, cy, 4.5, 0, Math.PI * 2);
      ctx.fill();
      ctx.restore();
    }

    // 轨道旁的小字
    const xs = [-0.8, 0.74, -1.04, 0.96, 0.36];
    const ys = [-0.54, -0.44, 0.18, 0.24, 0.9];
    ctx.save();
    ctx.font = `11px -apple-system, "PingFang SC", sans-serif`;
    ctx.textAlign = 'center';
    for (let i = 0; i < (opts.labels || []).length && i < xs.length; i++) {
      const a = clamp((t - (700 + i * 90)) / 400);
      if (a <= 0) continue;
      const x = cx + 96 * xs[i];
      const y = cy + 96 * ys[i];
      ctx.globalAlpha = 0.8 * a;
      ctx.fillStyle = sub;
      ctx.beginPath();
      ctx.arc(x - 16, y - 4, 1.5, 0, Math.PI * 2);
      ctx.fill();
      ctx.globalAlpha = 0.9 * a;
      ctx.fillText(opts.labels[i], x, y);
    }
    ctx.restore();

    // 标题：衬线，逐字浮现
    if (t >= T_TITLE && opts.title) {
      ctx.save();
      ctx.font = `700 30px "Songti SC", "STSong", serif`;
      ctx.textAlign = 'center';
      const title = opts.title;
      const total = ctx.measureText(title).width;
      const charW = total / title.length;
      const startX = cx - total / 2;
      const p = ((t - T_TITLE) / 500) * title.length;
      for (let i = 0; i < title.length; i++) {
        const a = clamp(p - i);
        ctx.globalAlpha = a;
        ctx.fillStyle = ink;
        ctx.fillText(title[i], startX + charW * i + charW / 2, titleY + 6 * (1 - a));
      }
      ctx.restore();
    }

    // 副标题
    if (t >= T_SUB && opts.subtitle) {
      ctx.save();
      ctx.globalAlpha = clamp((t - T_SUB) / 400);
      ctx.fillStyle = sub;
      ctx.font = `11px -apple-system, sans-serif`;
      ctx.textAlign = 'center';
      if ('letterSpacing' in ctx) ctx.letterSpacing = '2.4px';
      ctx.fillText(opts.subtitle, cx, titleY + 26);
      ctx.restore();
    }

    // 日期 + 欢迎语
    if (t >= T_LINE && opts.footer) {
      const a = clamp((t - T_LINE) / 500);
      ctx.save();
      ctx.globalAlpha = a;
      ctx.fillStyle = ink;
      ctx.font = `17px -apple-system, "PingFang SC", sans-serif`;
      ctx.textAlign = 'center';
      ctx.fillText(opts.footer, cx, titleY + 74 + 6 * (1 - a));
      ctx.restore();
    }

    if (t < TOTAL) {
      raf = requestAnimationFrame(frame);
    } else if (onEnd) {
      onEnd();
    }
  }

  function orbit(index, ry, rotate, color, lineW, speed) {
    const p = clamp((t - (200 + index * 120)) / T_ORBIT);
    if (p <= 0) return;
    ctx.save();
    ctx.translate(cx, cy);
    ctx.rotate(((rotate + 4 * (t / TOTAL)) * Math.PI) / 180);
    ctx.globalAlpha = (index === 2 ? 0.6 : 0.9) * p;
    ctx.strokeStyle = color;
    ctx.lineWidth = lineW;
    ctx.beginPath();
    ctx.ellipse(0, 0, outerR, ry, 0, 0, Math.PI * 2);
    ctx.stroke();

    const theta = index * 2.1 + (t / TOTAL) * Math.PI * 2 * speed;
    ctx.globalAlpha = p;
    ctx.fillStyle = color;
    ctx.beginPath();
    ctx.arc(outerR * Math.cos(theta), ry * Math.sin(theta), 3, 0, Math.PI * 2);
    ctx.fill();
    ctx.restore();
  }

  raf = requestAnimationFrame(frame);

  return () => cancelAnimationFrame(raf);
}
