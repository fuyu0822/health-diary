// 登录：用小米账号密码换登录态。小米要验证码时把图显示出来让人填。
// 账号开了二次验证的话，密码登录会被挡，这时可以从安卓 App 里把登录态粘过来。

import * as S from '../store.js';
import { login, refreshSession } from '../api.js';
import { esc, onAct, toast } from '../ui.js';

export function renderLogin(root, app) {
  // 验证码那一步要带回去的东西：cookie + 签名 + 回调参数。
  // 少了签名，重试时会被当成一次新登录，人填的码就对不上了。
  let pending = null;

  root.innerHTML = `
    <div class="title-row">
      ${app.canBack ? '<button class="btn icon-only" data-act="back" aria-label="返回">‹</button>' : ''}
      <h1 class="title">登录小米账号</h1>
    </div>
    <p class="sub">登一次就好，之后数据会自动同步。账号密码只用来向小米换取登录态，不存在别处。</p>

    <div class="card">
      <div class="field">
        <label for="lg-user">账号</label>
        <input class="input" id="lg-user" type="text" inputmode="email" autocomplete="username" placeholder="手机号 / 邮箱 / 小米ID">
      </div>
      <div class="field">
        <label for="lg-pass">密码</label>
        <input class="input" id="lg-pass" type="password" autocomplete="current-password" placeholder="密码">
      </div>
      <div id="lg-captcha" class="field" hidden>
        <label for="lg-code">验证码</label>
        <img id="lg-img" alt="验证码" style="display:block;margin-bottom:.5rem;border-radius:.75rem">
        <input class="input" id="lg-code" type="text" autocomplete="off" placeholder="照着图里填">
      </div>
      <p class="err-text" id="lg-err" hidden></p>
      <button class="btn block mt-l" id="lg-submit" data-act="submit">登录</button>
    </div>

    <div class="card mt-l">
      <h2 class="h2">或者，从安卓版导入</h2>
      <p class="sub">小米这个账号要是开了二次验证，网页里登会被挡住。安卓版在手机上登过一次之后，把里面的登录态粘到这里就行。</p>
      <div class="field">
        <label for="lg-import">登录态</label>
        <textarea class="input" id="lg-import" rows="3" placeholder="userId::passToken"></textarea>
      </div>
      <p class="err-text" id="lg-import-err" hidden></p>
      <button class="btn block" id="lg-import-btn" data-act="import">导入</button>
    </div>
  `;

  const user = root.querySelector('#lg-user');
  const pass = root.querySelector('#lg-pass');
  const code = root.querySelector('#lg-code');
  const box = root.querySelector('#lg-captcha');
  const img = root.querySelector('#lg-img');
  const err = root.querySelector('#lg-err');
  const btn = root.querySelector('#lg-submit');
  const importBox = root.querySelector('#lg-import');
  const importErr = root.querySelector('#lg-import-err');
  const importBtn = root.querySelector('#lg-import-btn');

  function showError(text) {
    err.textContent = text;
    err.hidden = !text;
  }

  function showImportError(text) {
    importErr.textContent = text;
    importErr.hidden = !text;
  }

  onAct(root, () => ({
    back: () => app.back(),
    submit: async () => {
      const u = user.value.trim();
      const p = pass.value;
      if (!u || !p) {
        showError('账号和密码都要填');
        return;
      }
      showError('');
      btn.disabled = true;
      btn.textContent = '正在登录…';
      try {
        const res = await login(u, p, {
          cookies: pending ? pending.cookies : '',
          captchaCode: code.value.trim(),
          sign: pending ? pending.sign : '',
          callback: pending ? pending.callback : '',
          qs: pending ? pending.qs : '',
        });
        if (res.ok && res.session) {
          S.setSession(res.session);
          toast('登录好了');
          app.tab('home');
          return;
        }
        if (res.needCaptcha) {
          pending = {
            cookies: res.cookies || '',
            sign: res.sign || '',
            callback: res.callback || '',
            qs: res.qs || '',
          };
          img.src = res.captchaImage || '';
          box.hidden = false;
          code.value = '';
          code.focus();
          showError(res.message || '把图里的字符填进去');
        } else {
          if (/验证码填错/.test(res.message || '')) pending = null;
          showError(res.message || '登录失败');
        }
      } catch (e) {
        showError('网络没通，稍后再试');
      } finally {
        btn.disabled = false;
        btn.textContent = '登录';
      }
    },
    import: async () => {
      const raw = importBox.value.trim();
      if (!raw) {
        showImportError('把登录态粘进来');
        return;
      }
      const parts = raw.split(/::|\||\s+/).filter(Boolean);
      if (parts.length < 2) {
        showImportError('格式是 userId::passToken');
        return;
      }
      const userId = parts[0].replace(/^userId\s*=\s*/i, '').trim();
      const passToken = parts.slice(1).join('::').replace(/^passToken\s*=\s*/i, '').trim();
      showImportError('');
      importBtn.disabled = true;
      importBtn.textContent = '正在导入…';
      try {
        const res = await refreshSession(userId, passToken);
        if (res.ok && res.session) {
          S.setSession(res.session);
          toast('登录好了');
          app.tab('home');
          return;
        }
        showImportError(res.message || '这份登录态用不了');
      } catch (e) {
        showImportError('网络没通，稍后再试');
      } finally {
        importBtn.disabled = false;
        importBtn.textContent = '导入';
      }
    },
  }));
}
