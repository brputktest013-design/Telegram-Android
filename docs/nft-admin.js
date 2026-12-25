(() => {
  'use strict';
  const CONFIG_KEY = 'assetdesk.gh-config.v1';
  const TOKEN_SESSION_KEY = 'assetdesk.gh-token.session';
  const TOKEN_LOCAL_KEY = 'assetdesk.gh-token.local';
  const DEFAULT_CONFIG = { repo: 'brputktest013-design/Telegram-Android-build', branch: 'master', path: 'site-data/assets.json' };
  const NFT_PATH = 'site-data/nft-usernames.json';

  const $ = (s) => document.querySelector(s);
  const tbody = $('#nft-tbody');
  const hint = $('#nft-hint');
  const msg = (t, ok=true) => { hint.textContent = t; hint.style.color = ok ? '' : '#f87171'; };

  function getConfig() {
    try { return Object.assign({}, DEFAULT_CONFIG, JSON.parse(localStorage.getItem(CONFIG_KEY) || '{}')); } catch { return { ...DEFAULT_CONFIG }; }
  }
  function getToken() {
    return localStorage.getItem(TOKEN_LOCAL_KEY) || sessionStorage.getItem(TOKEN_SESSION_KEY) || '';
  }
  function headers() {
    const h = { 'Accept': 'application/vnd.github+json', 'X-GitHub-Api-Version': '2022-11-28' };
    const t = getToken(); if (t) h['Authorization'] = 'Bearer ' + t;
    return h;
  }
  function contentsUrl(repo, branch, path) {
    const repoPath = repo.split('/').map(encodeURIComponent).join('/');
    const filePath = path.split('/').map(encodeURIComponent).join('/');
    return `https://api.github.com/repos/${repoPath}/contents/${filePath}?ref=${encodeURIComponent(branch)}`;
  }
  function toBase64(text) {
    const bytes = new TextEncoder().encode(text);
    let bin = ''; const chunk = 0x8000;
    for (let i=0;i<bytes.length;i+=chunk) bin += String.fromCharCode.apply(null, bytes.subarray(i,i+chunk));
    return btoa(bin);
  }
  function fromBase64(b64) {
    const bin = atob(String(b64).replace(/\s+/g,''));
    const bytes = new Uint8Array(bin.length);
    for (let i=0;i<bin.length;i++) bytes[i]=bin.charCodeAt(i);
    return new TextDecoder('utf-8').decode(bytes);
  }

  let items = [];
  let remoteSha = null;

  function esc(s){ return String(s??'').replace(/[&<>"']/g, c=>({ '&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;' }[c])); }
  function render() {
    if (!items.length) { tbody.innerHTML = '<tr><td colspan="6" class="empty-cell">Пока пусто. Добавьте NFT юзернейм.</td></tr>'; return; }
    tbody.innerHTML = items.map((it, idx) => `
      <tr>
        <td><strong>@${esc(it.username)}</strong></td>
        <td>${esc(it.user_id)}</td>
        <td>${esc(it.title||'')}</td>
        <td>${it.status==='active' ? '<span style="color:#34d399">active</span>' : '<span style="color:#f87171">revoked</span>'}</td>
        <td>${esc(it.updated_at||'')}</td>
        <td><button class="btn btn-ghost btn-sm" data-del="${idx}" type="button">Удалить</button></td>
      </tr>`).join('');
    tbody.querySelectorAll('[data-del]').forEach(btn => btn.addEventListener('click', () => {
      items.splice(Number(btn.dataset.del), 1); render(); msg('Удалено локально (не забудьте сохранить в GitHub).');
    }));
  }

  async function loadRemote() {
    const cfg = getConfig();
    msg('Загрузка из GitHub...');
    try {
      const r = await fetch(contentsUrl(cfg.repo, cfg.branch, NFT_PATH), { headers: headers(), cache:'no-store' });
      if (r.status === 404) { items=[]; remoteSha=null; render(); msg('Файл nft-usernames.json ещё не создан — будет создан при сохранении.'); return; }
      if (!r.ok) { const t=await r.text(); throw new Error('GitHub API ' + r.status + ': ' + t.slice(0,200)); }
      const data = await r.json();
      remoteSha = data.sha || null;
      const text = data.content ? fromBase64(data.content) : '';
      const parsed = JSON.parse(text || '{}');
      items = Array.isArray(parsed.items) ? parsed.items : (Array.isArray(parsed) ? parsed : []);
      render();
      msg('Загружено NFT юзернеймов: ' + items.length);
    } catch (e) { msg('Ошибка загрузки: ' + (e.message||e), false); }
  }

  async function saveRemote() {
    const cfg = getConfig();
    const token = getToken();
    if (!token) { msg('Нужен GitHub token. Откройте «Облако» и укажите token.', false); return; }
    msg('Сохранение в GitHub...');
    try {
      // refresh sha
      const head = await fetch(contentsUrl(cfg.repo, cfg.branch, NFT_PATH), { headers: headers(), cache:'no-store' });
      if (head.ok) { const d = await head.json(); remoteSha = d.sha || remoteSha; }
      else if (head.status !== 404) { const t=await head.text(); throw new Error('GitHub API ' + head.status + ': ' + t.slice(0,200)); }

      const payload = JSON.stringify({ version: 1, updated_at: new Date().toISOString(), items }, null, 2) + '\n';
      const body = { message: `Update NFT usernames (${items.length})`, content: toBase64(payload), branch: cfg.branch };
      if (remoteSha) body.sha = remoteSha;
      const r = await fetch(contentsUrl(cfg.repo, cfg.branch, NFT_PATH), {
        method:'PUT', headers: { ...headers(), 'Content-Type':'application/json' }, body: JSON.stringify(body)
      });
      if (!r.ok) { const t=await r.text(); throw new Error('GitHub API ' + r.status + ': ' + t.slice(0,200)); }
      const res = await r.json();
      remoteSha = (res.content && res.content.sha) || remoteSha;
      msg('Сохранено в GitHub: ' + items.length + ' NFT юзернеймов.');
    } catch (e) { msg('Ошибка сохранения: ' + (e.message||e), false); }
  }

  function addOrUpdate() {
    const username = ($('#nft-username').value||'').trim().replace(/^@/, '').toLowerCase();
    const user_id = ($('#nft-userid').value||'').trim();
    const title = ($('#nft-title').value||'').trim();
    const status = ($('#nft-status').value||'active').trim();
    if (!username) { msg('Укажите юзернейм.', false); return; }
    if (!/^[a-z0-9_]{5,32}$/.test(username)) { msg('Юзернейм: 5-32 символа, a-z, 0-9, _', false); return; }
    if (!/^\d+$/.test(user_id)) { msg('User ID должен быть числом.', false); return; }
    const now = new Date().toISOString();
    const idx = items.findIndex(x => x.username === username);
    const rec = { username, user_id: Number(user_id), title, status, updated_at: now };
    if (idx >= 0) items[idx] = rec; else items.push(rec);
    items.sort((a,b)=>a.username.localeCompare(b.username));
    render();
    msg('Добавлено/обновлено локально: @' + username + ' (не забудьте сохранить в GitHub).');
  }

  document.addEventListener('DOMContentLoaded', () => {
    $('#nft-add').addEventListener('click', addOrUpdate);
    $('#nft-reload').addEventListener('click', loadRemote);
    $('#nft-save').addEventListener('click', saveRemote);
    render();
  });
})();
