(() => {
  'use strict';

  /* ======================================================================
     Константы и конфигурация
     ====================================================================== */

  const STORAGE_KEY = 'assetdesk.data.v1';
  const CONFIG_KEY = 'assetdesk.gh-config.v1';
  const TOKEN_SESSION_KEY = 'assetdesk.gh-token.session';
  const TOKEN_LOCAL_KEY = 'assetdesk.gh-token.local';
  const UNSYNCED_KEY = 'assetdesk.unsynced';
  const LAST_SYNC_KEY = 'assetdesk.last-sync';
  const THEME_KEY = 'assetdesk.theme';

  const DEFAULT_CONFIG = {
    repo: 'brputktest013-design/Telegram-Android-build',
    branch: 'master',
    path: 'site-data/assets.json',
  };

  const CATEGORIES = {
    verification: {
      label: 'Верификация',
      icon: 'shield',
      titleLabel: 'Название / сервис',
      titlePlaceholder: 'Например, Google Workspace',
      identifierLabel: 'Аккаунт / e-mail / логин',
      identifierPlaceholder: 'user@example.com или @username',
      detailsPlaceholder: 'Сервис, способ подтверждения, код или срок действия…',
      statuses: {
        pending: 'На проверке',
        verified: 'Подтверждена',
        rejected: 'Отклонена',
        archived: 'Архив',
      },
    },
    phone: {
      label: 'Номер телефона',
      icon: 'phone',
      titleLabel: 'Номер телефона',
      titlePlaceholder: '+7 999 123-45-67',
      identifierLabel: 'Владелец / оператор',
      identifierPlaceholder: 'Например, МТС · Иван',
      detailsPlaceholder: 'Страна, регион, тариф, дата подключения…',
      statuses: {
        available: 'Свободен',
        in_use: 'В работе',
        sold: 'Продан',
        archived: 'Архив',
      },
    },
    gift: {
      label: 'Подарок',
      icon: 'gift',
      titleLabel: 'Название подарка',
      titlePlaceholder: 'Например, Heart Gram',
      identifierLabel: 'Получатель / владелец',
      identifierPlaceholder: '@username или название коллекции',
      detailsPlaceholder: 'Коллекция, редкость, дата вручения, ссылка…',
      statuses: {
        in_stock: 'В наличии',
        reserved: 'Зарезервирован',
        transferred: 'Передан',
        archived: 'Архив',
      },
    },
  };

  const CATEGORY_TONE = {
    verification: 'blue',
    phone: 'green',
    gift: 'purple',
  };

  const STATUS_TONE = {
    pending: 'amber',
    verified: 'green',
    rejected: 'rose',
    archived: 'slate',
    available: 'green',
    in_use: 'sky',
    sold: 'purple',
    in_stock: 'green',
    reserved: 'amber',
    transferred: 'blue',
  };

  /* ======================================================================
     DOM
     ====================================================================== */

  const $ = (selector, root = document) => root.querySelector(selector);
  const $$ = (selector, root = document) => Array.from(root.querySelectorAll(selector));

  const dom = {
    syncPill: $('#sync-pill'),
    syncPillText: $('#sync-pill-text'),
    syncDot: $('#sync-dot'),
    btnSync: $('#btn-sync'),
    btnExport: $('#btn-export'),
    btnImport: $('#btn-import'),
    importFile: $('#import-file'),
    btnTheme: $('#btn-theme'),
    btnAdd: $('#btn-add'),

    heroTotal: $('#hero-total'),
    heroAmount: $('#hero-amount'),
    statCards: $$('.stat-card'),

    searchInput: $('#search-input'),
    statusFilter: $('#status-filter'),
    sortSelect: $('#sort-select'),
    btnResetFilters: $('#btn-reset-filters'),

    itemsList: $('#items-list'),
    emptyState: $('#empty-state'),
    emptyTitle: $('#empty-title'),
    emptyText: $('#empty-text'),
    emptyQuick: $('#empty-quick'),
    emptyReset: $('#empty-reset'),

    itemDialog: $('#item-dialog'),
    itemForm: $('#item-form'),
    itemDialogTitle: $('#item-dialog-title'),
    titleLabel: $('#title-label'),
    itemTitle: $('#item-title'),
    titleError: $('#title-error'),
    identifierLabel: $('#identifier-label'),
    itemIdentifier: $('#item-identifier'),
    itemStatus: $('#item-status'),
    itemAmount: $('#item-amount'),
    itemDetails: $('#item-details'),
    itemTags: $('#item-tags'),
    itemSubmit: $('#item-submit'),

    syncDialog: $('#sync-dialog'),
    syncRepo: $('#sync-repo'),
    syncBranch: $('#sync-branch'),
    syncPath: $('#sync-path'),
    syncToken: $('#sync-token'),
    syncRemember: $('#sync-remember'),
    syncHint: $('#sync-hint'),
    syncForget: $('#sync-forget'),
    syncPull: $('#sync-pull'),
    syncPush: $('#sync-push'),

    confirmDialog: $('#confirm-dialog'),
    confirmTitle: $('#confirm-title'),
    confirmText: $('#confirm-text'),
    confirmIcon: $('#confirm-icon'),
    confirmOk: $('#confirm-ok'),
    confirmCancel: $('#confirm-cancel'),

    toasts: $('#toasts'),
  };

  /* ======================================================================
     Безопасное хранилище
     ====================================================================== */

  const storage = {
    get(key) {
      try { return window.localStorage.getItem(key); } catch { return null; }
    },
    set(key, value) {
      try { window.localStorage.setItem(key, value); return true; } catch { return false; }
    },
    remove(key) {
      try { window.localStorage.removeItem(key); } catch { /* ignore */ }
    },
  };

  const session = {
    get(key) {
      try { return window.sessionStorage.getItem(key); } catch { return null; }
    },
    set(key, value) {
      try { window.sessionStorage.setItem(key, value); return true; } catch { return false; }
    },
    remove(key) {
      try { window.sessionStorage.removeItem(key); } catch { /* ignore */ }
    },
  };

  /* ======================================================================
     Утилиты
     ====================================================================== */

  const ESC_MAP = {
    '&': '&amp;',
    '<': '&lt;',
    '>': '&gt;',
    '"': '&quot;',
    "'": '&#39;',
  };

  function esc(value) {
    return String(value ?? '').replace(/[&<>"']/g, (ch) => ESC_MAP[ch]);
  }

  function uid() {
    try {
      if (window.crypto && typeof window.crypto.randomUUID === 'function') {
        return window.crypto.randomUUID();
      }
    } catch { /* ignore */ }
    return `a-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 10)}`;
  }

  function isDateString(value) {
    return typeof value === 'string' && value.trim() !== '' && !Number.isNaN(Date.parse(value));
  }

  const moneyFormatter = new Intl.NumberFormat('ru-RU', { maximumFractionDigits: 2 });

  function formatMoney(value) {
    return `${moneyFormatter.format(Number(value) || 0)} ₽`;
  }

  function formatDate(iso) {
    const date = new Date(iso);
    if (Number.isNaN(date.getTime())) return '—';
    const now = new Date();
    const diff = now.getTime() - date.getTime();
    if (diff >= 0 && diff < 60_000) return 'только что';
    if (diff >= 0 && diff < 3_600_000) return `${Math.floor(diff / 60_000)} мин назад`;
    if (diff >= 0 && diff < 86_400_000) return `${Math.floor(diff / 3_600_000)} ч назад`;
    const sameYear = date.getFullYear() === now.getFullYear();
    return date.toLocaleDateString(
      'ru-RU',
      sameYear
        ? { day: '2-digit', month: 'short' }
        : { day: '2-digit', month: 'short', year: 'numeric' }
    );
  }

  function formatDateTime(iso) {
    const date = new Date(iso);
    if (Number.isNaN(date.getTime())) return '—';
    return date.toLocaleString('ru-RU', {
      day: '2-digit',
      month: '2-digit',
      hour: '2-digit',
      minute: '2-digit',
    });
  }

  function formatExactDate(iso) {
    const date = new Date(iso);
    if (Number.isNaN(date.getTime())) return '';
    return date.toLocaleString('ru-RU');
  }

  function plural(n, one, few, many) {
    const mod10 = n % 10;
    const mod100 = n % 100;
    if (mod10 === 1 && mod100 !== 11) return one;
    if (mod10 >= 2 && mod10 <= 4 && (mod100 < 10 || mod100 >= 20)) return few;
    return many;
  }

  function pluralItems(n) {
    return plural(n, 'запись', 'записи', 'записей');
  }

  function parseTags(raw) {
    return Array.from(
      new Set(
        String(raw || '')
          .split(',')
          .map((tag) => tag.trim())
          .filter(Boolean)
      )
    ).slice(0, 20);
  }

  /* ======================================================================
     Модель данных
     ====================================================================== */

  function normalizeItem(raw, index = 0) {
    if (!raw || typeof raw !== 'object' || Array.isArray(raw)) {
      throw new Error(`Запись ${index + 1} имеет неверный формат`);
    }

    const category = Object.prototype.hasOwnProperty.call(CATEGORIES, raw.category)
      ? raw.category
      : 'verification';
    const categoryDef = CATEGORIES[category];
    const statusKeys = Object.keys(categoryDef.statuses);
    const status = statusKeys.includes(raw.status) ? raw.status : statusKeys[0];

    let amount = null;
    if (raw.amount !== null && raw.amount !== undefined && raw.amount !== '') {
      const parsed = Number(String(raw.amount).replace(/\s+/g, '').replace(',', '.'));
      if (Number.isFinite(parsed) && parsed >= 0) amount = Math.round(parsed * 100) / 100;
    }

    let tags = [];
    if (Array.isArray(raw.tags)) {
      tags = raw.tags.map((tag) => String(tag).trim()).filter(Boolean);
    } else if (typeof raw.tags === 'string') {
      tags = raw.tags.split(',').map((tag) => tag.trim()).filter(Boolean);
    }
    tags = Array.from(new Set(tags)).slice(0, 20);

    const now = new Date().toISOString();
    const createdAt = isDateString(raw.createdAt) ? raw.createdAt : now;
    const updatedAt = isDateString(raw.updatedAt) ? raw.updatedAt : createdAt;

    return {
      id: typeof raw.id === 'string' && raw.id.trim() ? raw.id.trim().slice(0, 120) : uid(),
      category,
      title: String(raw.title ?? raw.name ?? '').trim().slice(0, 200) || 'Без названия',
      identifier: String(raw.identifier ?? '').trim().slice(0, 300),
      status,
      amount,
      details: String(raw.details ?? raw.note ?? '').trim().slice(0, 5000),
      tags,
      createdAt,
      updatedAt,
    };
  }

  function parseData(input) {
    let parsed = input;
    if (typeof input === 'string') {
      try {
        parsed = JSON.parse(input);
      } catch {
        throw new Error('Файл не является корректным JSON');
      }
    }
    if (!parsed || typeof parsed !== 'object') {
      throw new Error('Ожидается объект с полем items или массив записей');
    }
    const sourceItems = Array.isArray(parsed) ? parsed : parsed.items;
    if (!Array.isArray(sourceItems)) {
      throw new Error('В данных нет массива items');
    }

    const seenIds = new Set();
    const items = sourceItems.map((raw, index) => {
      const item = normalizeItem(raw, index);
      if (seenIds.has(item.id)) item.id = uid();
      seenIds.add(item.id);
      return item;
    });

    const updatedAt =
      !Array.isArray(parsed) && isDateString(parsed.updatedAt)
        ? parsed.updatedAt
        : new Date().toISOString();

    return { version: 1, updatedAt, items };
  }

  function loadState() {
    const raw = storage.get(STORAGE_KEY);
    if (!raw) return { version: 1, updatedAt: new Date().toISOString(), items: [] };
    try {
      return parseData(raw);
    } catch (error) {
      console.warn('Asset Desk: не удалось прочитать локальные данные', error);
      return { version: 1, updatedAt: new Date().toISOString(), items: [] };
    }
  }

  function loadSyncConfig() {
    const raw = storage.get(CONFIG_KEY);
    if (raw) {
      try {
        const parsed = JSON.parse(raw);
        if (
          parsed &&
          typeof parsed.repo === 'string' &&
          typeof parsed.branch === 'string' &&
          typeof parsed.path === 'string' &&
          parsed.repo &&
          parsed.branch &&
          parsed.path
        ) {
          return { repo: parsed.repo, branch: parsed.branch, path: parsed.path };
        }
      } catch { /* ignore */ }
    }
    return { ...DEFAULT_CONFIG };
  }

  function loadToken() {
    return storage.get(TOKEN_LOCAL_KEY) || session.get(TOKEN_SESSION_KEY) || '';
  }

  /* ======================================================================
     Состояние приложения
     ====================================================================== */

  let state = loadState();
  let filters = { category: 'all', status: 'all', query: '', sort: 'updated-desc' };
  let editingId = null;
  let unsynced = storage.get(UNSYNCED_KEY) === '1';
  let syncConfig = loadSyncConfig();
  let syncToken = loadToken();
  let remoteSha = null;
  let lastSyncAt = storage.get(LAST_SYNC_KEY) || '';
  let syncBusy = false;
  let confirmResolver = null;

  function saveState() {
    const ok = storage.set(STORAGE_KEY, JSON.stringify(state));
    if (!ok) {
      showToast('Не удалось сохранить данные: хранилище браузера недоступно или переполнено', 'error');
    }
    return ok;
  }

  function setUnsynced(value) {
    unsynced = Boolean(value);
    if (unsynced) storage.set(UNSYNCED_KEY, '1');
    else storage.remove(UNSYNCED_KEY);
    updateSyncBadge();
  }

  /* ======================================================================
     Уведомления
     ====================================================================== */

  function showToast(message, type = 'info') {
    if (!dom.toasts) return;
    const icons = { success: 'i-check', error: 'i-alert', info: 'i-info' };
    const toast = document.createElement('div');
    toast.className = `toast ${type}`;
    toast.setAttribute('role', type === 'error' ? 'alert' : 'status');

    const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
    svg.setAttribute('class', 'ico');
    svg.setAttribute('aria-hidden', 'true');
    const use = document.createElementNS('http://www.w3.org/2000/svg', 'use');
    use.setAttribute('href', `#${icons[type] || icons.info}`);
    svg.appendChild(use);

    const text = document.createElement('span');
    text.textContent = message;

    toast.append(svg, text);
    dom.toasts.appendChild(toast);

    while (dom.toasts.children.length > 4) {
      dom.toasts.firstElementChild.remove();
    }

    let removed = false;
    const remove = () => {
      if (removed) return;
      removed = true;
      toast.remove();
    };

    window.setTimeout(() => {
      toast.classList.add('is-leaving');
      toast.addEventListener('animationend', remove, { once: true });
      window.setTimeout(remove, 450);
    }, 3600);
  }

  /* ======================================================================
     Отрисовка
     ====================================================================== */

  function render() {
    renderStatsAndHero();
    renderStatusFilter();
    renderList();
    updateSyncBadge();
  }

  function renderStatsAndHero() {
    const counts = { all: state.items.length, verification: 0, phone: 0, gift: 0 };
    let totalAmount = 0;

    for (const item of state.items) {
      counts[item.category] = (counts[item.category] || 0) + 1;
      if (item.amount != null) totalAmount += item.amount;
    }

    for (const card of dom.statCards) {
      const category = card.dataset.categoryFilter;
      const active = filters.category === category;
      card.classList.toggle('is-active', active);
      card.setAttribute('aria-pressed', active ? 'true' : 'false');
      const countEl = card.querySelector('[data-count]');
      if (countEl) countEl.textContent = String(counts[category] ?? 0);
    }

    dom.heroTotal.textContent = String(state.items.length);
    dom.heroAmount.textContent = formatMoney(totalAmount);
  }

  function renderStatusFilter() {
    const categoryDef = filters.category !== 'all' ? CATEGORIES[filters.category] : null;

    dom.statusFilter.innerHTML = '';
    const addOption = (value, label) => {
      const option = document.createElement('option');
      option.value = value;
      option.textContent = label;
      dom.statusFilter.appendChild(option);
    };

    addOption('all', 'Все статусы');
    if (categoryDef) {
      for (const [key, label] of Object.entries(categoryDef.statuses)) {
        addOption(key, label);
      }
    }

    if (categoryDef && Object.prototype.hasOwnProperty.call(categoryDef.statuses, filters.status)) {
      dom.statusFilter.value = filters.status;
      dom.statusFilter.disabled = false;
    } else {
      filters.status = 'all';
      dom.statusFilter.value = 'all';
      dom.statusFilter.disabled = !categoryDef;
    }

    dom.sortSelect.value = filters.sort;
  }

  function renderList() {
    const filtersActive =
      filters.category !== 'all' || filters.status !== 'all' || filters.query.trim() !== '';
    dom.btnResetFilters.hidden = !filtersActive;

    const items = getFilteredItems();
    if (items.length === 0) {
      dom.itemsList.innerHTML = '';
      dom.emptyState.hidden = false;

      if (state.items.length > 0) {
        dom.emptyTitle.textContent = 'Ничего не найдено';
        dom.emptyText.textContent =
          'Попробуйте изменить запрос или сбросить фильтры — в реестре есть другие активы.';
        dom.emptyQuick.hidden = true;
        dom.emptyReset.hidden = false;
      } else {
        dom.emptyTitle.textContent = 'Реестр пока пуст';
        dom.emptyText.textContent =
          'Добавьте первый актив — верификацию, номер телефона или подарок. Записи сохраняются в этом браузере автоматически.';
        dom.emptyQuick.hidden = false;
        dom.emptyReset.hidden = true;
      }
      return;
    }

    dom.emptyState.hidden = true;
    dom.itemsList.innerHTML = items.map(itemRowHtml).join('');
  }

  function getFilteredItems() {
    const query = filters.query.trim().toLowerCase();

    const filtered = state.items.filter((item) => {
      if (filters.category !== 'all' && item.category !== filters.category) return false;
      if (filters.category !== 'all' && filters.status !== 'all' && item.status !== filters.status) {
        return false;
      }
      if (query) {
        const categoryDef = CATEGORIES[item.category];
        const haystack = [
          item.title,
          item.identifier,
          item.details,
          item.tags.join(' '),
          categoryDef.label,
          categoryDef.statuses[item.status] || '',
          item.amount != null ? String(item.amount) : '',
        ]
          .join(' ')
          .toLowerCase();
        if (!haystack.includes(query)) return false;
      }
      return true;
    });

    const sorted = filtered.slice();
    switch (filters.sort) {
      case 'updated-asc':
        sorted.sort((a, b) => Date.parse(a.updatedAt) - Date.parse(b.updatedAt));
        break;
      case 'title-asc':
        sorted.sort((a, b) =>
          a.title.localeCompare(b.title, 'ru', { sensitivity: 'base' })
        );
        break;
      case 'amount-desc':
        sorted.sort((a, b) => {
          if (a.amount == null && b.amount == null) return 0;
          if (a.amount == null) return 1;
          if (b.amount == null) return -1;
          return b.amount - a.amount;
        });
        break;
      case 'amount-asc':
        sorted.sort((a, b) => {
          if (a.amount == null && b.amount == null) return 0;
          if (a.amount == null) return 1;
          if (b.amount == null) return -1;
          return a.amount - b.amount;
        });
        break;
      case 'updated-desc':
      default:
        sorted.sort((a, b) => Date.parse(b.updatedAt) - Date.parse(a.updatedAt));
        break;
    }
    return sorted;
  }

  function itemRowHtml(item) {
    const categoryDef = CATEGORIES[item.category];
    const categoryTone = CATEGORY_TONE[item.category] || 'slate';
    const statusLabel = categoryDef.statuses[item.status] || item.status;
    const statusTone = STATUS_TONE[item.status] || 'slate';

    const details = item.details ? esc(item.details.replace(/\s+/g, ' ')) : '';
    const tags = item.tags.length
      ? `<div class="tag-list">${item.tags
          .map((tag) => `<span class="tag">${esc(tag)}</span>`)
          .join('')}</div>`
      : '';
    const hasDetails = Boolean(details || tags);

    const exactDate = esc(formatExactDate(item.updatedAt));
    const updatedAtAttr = esc(item.updatedAt);

    return `
      <article class="item-card" data-id="${esc(item.id)}">
        <div class="item-main">
          <span class="cat-icon tone-${categoryTone}" aria-hidden="true">
            <svg class="ico"><use href="#i-${categoryDef.icon}"></use></svg>
          </span>
          <div class="item-title-wrap">
            <h3 class="item-title" title="${esc(item.title)}">${esc(item.title)}</h3>
            <p class="item-sub">
              <span class="item-ident">${esc(item.identifier || 'Без идентификатора')}</span>
              <span class="sep" aria-hidden="true">·</span>
              <time datetime="${updatedAtAttr}" title="Обновлено: ${exactDate}">${esc(formatDate(item.updatedAt))}</time>
            </p>
          </div>
        </div>
        <div class="item-meta">
          <div class="item-category">
            <span class="badge tone-${categoryTone}">
              <svg class="ico" aria-hidden="true"><use href="#i-${categoryDef.icon}"></use></svg>
              ${esc(categoryDef.label)}
            </span>
          </div>
          <div class="item-status">
            <span class="status-pill tone-${statusTone}">${esc(statusLabel)}</span>
          </div>
        </div>
        <div class="item-details${hasDetails ? '' : ' is-empty'}">
          ${hasDetails ? `${details ? `<p class="details-text">${details}</p>` : ''}${tags}` : '<span class="details-empty">—</span>'}
        </div>
        <div class="item-amount">${item.amount != null ? esc(formatMoney(item.amount)) : '<span class="amount-empty">—</span>'}</div>
        <div class="item-actions">
          <button type="button" class="icon-btn edit-btn" data-action="edit" aria-label="Редактировать: ${esc(item.title)}" title="Редактировать">
            <svg class="ico" aria-hidden="true"><use href="#i-edit"></use></svg>
          </button>
          <button type="button" class="icon-btn delete-btn" data-action="delete" aria-label="Удалить: ${esc(item.title)}" title="Удалить">
            <svg class="ico" aria-hidden="true"><use href="#i-trash"></use></svg>
          </button>
        </div>
      </article>`;
  }

  /* ======================================================================
     Диалог подтверждения
     ====================================================================== */

  function askConfirm({
    title,
    text,
    confirmLabel = 'Подтвердить',
    danger = false,
    icon = 'i-alert',
  }) {
    return new Promise((resolve) => {
      if (confirmResolver) {
        const previous = confirmResolver;
        confirmResolver = null;
        previous(false);
      }

      dom.confirmTitle.textContent = title;
      dom.confirmText.textContent = text;
      dom.confirmOk.textContent = confirmLabel;
      dom.confirmOk.className = `btn ${danger ? 'btn-danger' : 'btn-primary'}`;
      dom.confirmCancel.textContent = 'Отмена';
      dom.confirmIcon.classList.toggle('danger', Boolean(danger));
      const use = dom.confirmIcon.querySelector('use');
      if (use) use.setAttribute('href', `#${icon}`);

      confirmResolver = resolve;
      dom.confirmDialog.returnValue = '';
      if (!dom.confirmDialog.open) dom.confirmDialog.showModal();
    });
  }

  /* ======================================================================
     Карточка актива: добавление, редактирование, удаление
     ====================================================================== */

  function setCategoryRadio(category) {
    const radio = dom.itemForm.querySelector(`input[name="category"][value="${category}"]`);
    if (radio) radio.checked = true;
  }

  function setupCategoryFields(category) {
    const categoryDef = CATEGORIES[category] || CATEGORIES.verification;

    dom.titleLabel.textContent = categoryDef.titleLabel;
    dom.itemTitle.placeholder = categoryDef.titlePlaceholder;
    dom.identifierLabel.textContent = categoryDef.identifierLabel;
    dom.itemIdentifier.placeholder = categoryDef.identifierPlaceholder;
    dom.itemDetails.placeholder = categoryDef.detailsPlaceholder;

    dom.itemStatus.innerHTML = '';
    for (const [key, label] of Object.entries(categoryDef.statuses)) {
      const option = document.createElement('option');
      option.value = key;
      option.textContent = label;
      dom.itemStatus.appendChild(option);
    }
  }

  function clearTitleError() {
    dom.titleError.hidden = true;
    dom.itemTitle.removeAttribute('aria-invalid');
  }

  function openItemDialog(id = null, presetCategory = null) {
    editingId = id || null;
    dom.itemForm.reset();
    clearTitleError();

    const item = id ? state.items.find((entry) => entry.id === id) : null;
    if (id && !item) {
      editingId = null;
      return;
    }

    let category =
      presetCategory && Object.prototype.hasOwnProperty.call(CATEGORIES, presetCategory)
        ? presetCategory
        : 'verification';
    if (item) category = item.category;

    setCategoryRadio(category);
    setupCategoryFields(category);

    if (item) {
      dom.itemStatus.value = item.status;
      dom.itemTitle.value = item.title;
      dom.itemIdentifier.value = item.identifier;
      dom.itemAmount.value = item.amount != null ? String(item.amount) : '';
      dom.itemDetails.value = item.details;
      dom.itemTags.value = item.tags.join(', ');
      dom.itemDialogTitle.textContent = 'Редактировать актив';
      dom.itemSubmit.textContent = 'Сохранить изменения';
    } else {
      dom.itemDialogTitle.textContent = 'Новый актив';
      dom.itemSubmit.textContent = 'Добавить актив';
    }

    if (!dom.itemDialog.open) dom.itemDialog.showModal();
    window.requestAnimationFrame(() => {
      try { dom.itemTitle.focus(); } catch { /* ignore */ }
    });
  }

  function handleItemSubmit(event) {
    event.preventDefault();

    const title = dom.itemTitle.value.trim();
    if (!title) {
      dom.titleError.hidden = false;
      dom.itemTitle.setAttribute('aria-invalid', 'true');
      dom.itemTitle.focus();
      return;
    }
    clearTitleError();

    const category = dom.itemForm.querySelector('input[name="category"]:checked')?.value;
    if (!category || !Object.prototype.hasOwnProperty.call(CATEGORIES, category)) return;

    const amountRaw = dom.itemAmount.value.trim();
    let amount = null;
    if (amountRaw !== '') {
      const parsedAmount = Number(amountRaw.replace(',', '.'));
      if (!Number.isFinite(parsedAmount) || parsedAmount < 0) {
        showToast('Стоимость должна быть неотрицательным числом', 'error');
        dom.itemAmount.focus();
        return;
      }
      amount = Math.round(parsedAmount * 100) / 100;
    }

    const statusValue = dom.itemStatus.value;
    const status = Object.prototype.hasOwnProperty.call(CATEGORIES[category].statuses, statusValue)
      ? statusValue
      : Object.keys(CATEGORIES[category].statuses)[0];

    const data = {
      category,
      title: title.slice(0, 200),
      identifier: dom.itemIdentifier.value.trim().slice(0, 300),
      status,
      amount,
      details: dom.itemDetails.value.trim().slice(0, 5000),
      tags: parseTags(dom.itemTags.value),
    };

    const now = new Date().toISOString();
    const isEdit = Boolean(editingId);

    if (isEdit) {
      const index = state.items.findIndex((entry) => entry.id === editingId);
      if (index === -1) {
        dom.itemDialog.close();
        return;
      }
      state.items[index] = { ...state.items[index], ...data, updatedAt: now };
    } else {
      state.items.unshift({ id: uid(), ...data, createdAt: now, updatedAt: now });
    }

    state.version = 1;
    state.updatedAt = now;
    saveState();
    setUnsynced(true);
    dom.itemDialog.close();
    render();
    showToast(isEdit ? 'Актив обновлён' : 'Актив добавлен', 'success');
  }

  async function handleDelete(id) {
    const item = state.items.find((entry) => entry.id === id);
    if (!item) return;

    const ok = await askConfirm({
      title: 'Удалить актив?',
      text: `«${item.title}» будет удалён из реестра. Это действие нельзя отменить.`,
      confirmLabel: 'Удалить',
      danger: true,
      icon: 'i-trash',
    });
    if (!ok) return;

    state.items = state.items.filter((entry) => entry.id !== id);
    state.updatedAt = new Date().toISOString();
    saveState();
    setUnsynced(true);
    render();
    showToast('Актив удалён', 'success');
  }

  function clearFilters() {
    filters.category = 'all';
    filters.status = 'all';
    filters.query = '';
    dom.searchInput.value = '';
    render();
  }

  /* ======================================================================
     Импорт и экспорт JSON
     ====================================================================== */

  function exportJson() {
    const payload = {
      version: 1,
      exportedAt: new Date().toISOString(),
      updatedAt: state.updatedAt,
      items: state.items,
    };
    const blob = new Blob([JSON.stringify(payload, null, 2) + '\n'], {
      type: 'application/json;charset=utf-8',
    });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `assets-${new Date().toISOString().slice(0, 10)}.json`;
    document.body.appendChild(link);
    link.click();
    link.remove();
    window.setTimeout(() => URL.revokeObjectURL(url), 1500);
    showToast(`Экспортировано: ${state.items.length} ${pluralItems(state.items.length)}`, 'success');
  }

  async function handleImportFile() {
    const file = dom.importFile.files && dom.importFile.files[0];
    if (!file) return;

    try {
      if (file.size > 5 * 1024 * 1024) {
        throw new Error('Файл слишком большой: максимум 5 МБ');
      }
      const text = await file.text();
      const parsed = parseData(text);

      const ok = await askConfirm({
        title: 'Импортировать данные?',
        text: `Будет загружено ${parsed.items.length} ${pluralItems(parsed.items.length)}. Текущий реестр (${state.items.length} ${pluralItems(state.items.length)}) будет заменён.`,
        confirmLabel: 'Импортировать',
        danger: false,
        icon: 'i-upload',
      });
      if (!ok) return;

      state = parsed;
      state.updatedAt = new Date().toISOString();
      saveState();
      setUnsynced(true);
      clearFilters();
      showToast(
        `Импортировано: ${state.items.length} ${pluralItems(state.items.length)}`,
        'success'
      );
    } catch (error) {
      showToast(error && error.message ? error.message : 'Не удалось импортировать файл', 'error');
    } finally {
      dom.importFile.value = '';
    }
  }

  /* ======================================================================
     GitHub-синхронизация (Contents API)
     ====================================================================== */

  function updateSyncBadge() {
    const hasToken = Boolean(syncToken);
    let dotClass = 'sync-dot is-local';
    let pillText = 'Локально';
    let pillTitle = 'Данные хранятся локально в этом браузере. Синхронизация с GitHub не настроена.';

    if (hasToken) {
      const repoName = syncConfig.repo.split('/')[1] || syncConfig.repo;
      pillText = repoName;

      if (unsynced) {
        dotClass = 'sync-dot is-dirty';
        pillTitle = `GitHub: ${syncConfig.repo} · есть несохранённые изменения`;
      } else if (lastSyncAt) {
        dotClass = 'sync-dot is-synced';
        pillTitle = `GitHub: ${syncConfig.repo} · синхронизировано ${formatDateTime(lastSyncAt)}`;
      } else {
        dotClass = 'sync-dot is-idle';
        pillTitle = `GitHub: ${syncConfig.repo} · токен сохранён, синхронизация ещё не выполнялась`;
      }
    }

    dom.syncDot.className = dotClass;
    dom.syncPillText.textContent = pillText;
    dom.syncPill.title = pillTitle;

    if (dom.syncPill.tagName === 'BUTTON') {
      dom.syncPill.setAttribute('aria-label', `${pillTitle}. Открыть настройки синхронизации`);
    }

    const syncTitle = hasToken
      ? `GitHub: ${syncConfig.repo} — открыть синхронизацию`
      : 'Синхронизация с GitHub не настроена — открыть настройки';
    dom.btnSync.title = syncTitle;
    dom.btnSync.setAttribute('aria-label', syncTitle);
  }

  function updateSyncDialogHint() {
    if (!syncToken) {
      dom.syncHint.textContent =
        'Токен не задан: можно только читать публичный репозиторий. Для сохранения вставьте fine-grained token с правом Contents: Read and write.';
      return;
    }
    if (unsynced) {
      dom.syncHint.textContent =
        'Токен активен. Есть локальные изменения, которые ещё не отправлены в GitHub.';
      return;
    }
    if (lastSyncAt) {
      dom.syncHint.textContent = `Токен активен. Последняя синхронизация: ${formatDateTime(lastSyncAt)}.`;
      return;
    }
    dom.syncHint.textContent =
      'Токен активен. Синхронизация ещё не выполнялась — загрузите данные из GitHub или сохраните локальные.';
  }

  function openSyncDialog() {
    dom.syncRepo.value = syncConfig.repo;
    dom.syncBranch.value = syncConfig.branch;
    dom.syncPath.value = syncConfig.path;
    dom.syncToken.value = syncToken;
    dom.syncRemember.checked = Boolean(storage.get(TOKEN_LOCAL_KEY));
    updateSyncDialogHint();
    if (!dom.syncDialog.open) dom.syncDialog.showModal();
    window.requestAnimationFrame(() => {
      try { dom.syncRepo.focus(); } catch { /* ignore */ }
    });
  }

  function storeToken(token, remember) {
    syncToken = token || '';
    if (!syncToken) {
      storage.remove(TOKEN_LOCAL_KEY);
      session.remove(TOKEN_SESSION_KEY);
      return;
    }
    if (remember) {
      storage.set(TOKEN_LOCAL_KEY, syncToken);
      session.remove(TOKEN_SESSION_KEY);
    } else {
      storage.remove(TOKEN_LOCAL_KEY);
      session.set(TOKEN_SESSION_KEY, syncToken);
    }
  }

  function readSyncForm({ requireToken = false } = {}) {
    const repo = dom.syncRepo.value.trim();
    const branch = dom.syncBranch.value.trim() || 'master';
    const path = dom.syncPath.value.trim().replace(/^\/+/, '').replace(/\/+$/, '');
    const token = dom.syncToken.value.trim();
    const remember = dom.syncRemember.checked;

    if (!/^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/.test(repo)) {
      throw new Error('Укажите репозиторий в формате owner/repo');
    }
    if (!branch || /[\s~^:?*[\]\\]/.test(branch) || branch.includes('..')) {
      throw new Error('Укажите корректное имя ветки');
    }
    const pathSegments = path.split('/');
    if (
      !path ||
      pathSegments.some(
        (segment) => !segment || segment === '.' || segment === '..' || /[\\\s]/.test(segment)
      )
    ) {
      throw new Error('Укажите корректный путь к файлу, например site-data/assets.json');
    }
    if (requireToken && !token) {
      throw new Error('Для сохранения нужен GitHub token с правом Contents: Read and write');
    }

    const nextConfig = { repo, branch, path };
    const configChanged =
      nextConfig.repo !== syncConfig.repo ||
      nextConfig.branch !== syncConfig.branch ||
      nextConfig.path !== syncConfig.path;

    syncConfig = nextConfig;
    storage.set(CONFIG_KEY, JSON.stringify(syncConfig));
    if (configChanged) {
      remoteSha = null;
      lastSyncAt = '';
      storage.remove(LAST_SYNC_KEY);
    }

    storeToken(token, remember);
    updateSyncBadge();
    updateSyncDialogHint();
  }

  function contentsUrl(config) {
    const repoPath = config.repo
      .split('/')
      .map((segment) => encodeURIComponent(segment))
      .join('/');
    const filePath = config.path
      .split('/')
      .map((segment) => encodeURIComponent(segment))
      .join('/');
    return `https://api.github.com/repos/${repoPath}/contents/${filePath}?ref=${encodeURIComponent(config.branch)}`;
  }

  function ghHeaders() {
    const headers = {
      Accept: 'application/vnd.github+json',
      'X-GitHub-Api-Version': '2022-11-28',
    };
    if (syncToken) headers.Authorization = `Bearer ${syncToken}`;
    return headers;
  }

  async function ghHttpError(response) {
    let message = '';
    try {
      const data = await response.json();
      if (data && data.message) message = String(data.message);
    } catch { /* ignore */ }

    if (response.status === 401) {
      return new Error('GitHub отклонил токен (401). Проверьте токен и срок его действия.');
    }
    if (response.status === 403) {
      if (/rate limit/i.test(message)) {
        return new Error('Превышен лимит запросов GitHub API. Попробуйте через несколько минут.');
      }
      return new Error(
        'Недостаточно прав (403). Нужен токен с доступом Contents: Read and write к этому репозиторию.'
      );
    }
    if (response.status === 404) {
      return new Error(
        'Репозиторий, ветка или файл не найдены (404). Проверьте настройки и права токена.'
      );
    }
    if (response.status === 409) {
      return new Error(
        'Конфликт версий (409): файл уже изменён в GitHub. Загрузите актуальную версию и повторите сохранение.'
      );
    }
    return new Error(
      `GitHub API вернул ошибку ${response.status}${message ? `: ${message}` : ''}`
    );
  }

  function describeSyncError(error) {
    if (error && error.name === 'TypeError' && /fetch/i.test(String(error.message))) {
      return 'Не удалось связаться с GitHub API. Проверьте подключение к интернету.';
    }
    return error && error.message ? error.message : 'Неизвестная ошибка синхронизации';
  }

  function toBase64(text) {
    const bytes = new TextEncoder().encode(text);
    let binary = '';
    const chunkSize = 0x8000;
    for (let i = 0; i < bytes.length; i += chunkSize) {
      binary += String.fromCharCode.apply(null, bytes.subarray(i, i + chunkSize));
    }
    return btoa(binary);
  }

  function decodeBase64(base64) {
    const clean = String(base64).replace(/\s+/g, '');
    const binary = atob(clean);
    const bytes = new Uint8Array(binary.length);
    for (let i = 0; i < binary.length; i += 1) {
      bytes[i] = binary.charCodeAt(i);
    }
    return new TextDecoder('utf-8').decode(bytes);
  }

  async function fetchRemoteFile() {
    const response = await fetch(contentsUrl(syncConfig), {
      method: 'GET',
      headers: ghHeaders(),
      cache: 'no-store',
    });
    if (response.status === 404) return null;
    if (!response.ok) throw await ghHttpError(response);
    return response.json();
  }

  async function readRemoteText(remote) {
    if (remote && typeof remote.content === 'string' && remote.content.trim() !== '') {
      return decodeBase64(remote.content);
    }
    if (remote && remote.download_url) {
      const response = await fetch(remote.download_url, { cache: 'no-store' });
      if (!response.ok) throw new Error('Не удалось скачать файл из репозитория');
      return response.text();
    }
    throw new Error('GitHub не вернул содержимое файла');
  }

  function setSyncBusy(busy, activeButton = null) {
    syncBusy = Boolean(busy);
    [dom.syncPull, dom.syncPush, dom.syncForget].forEach((button) => {
      button.disabled = syncBusy;
    });
    [dom.syncPull, dom.syncPush].forEach((button) => {
      button.classList.toggle('is-busy', syncBusy && button === activeButton);
    });
  }

  async function handlePull() {
    if (syncBusy) return;
    try {
      readSyncForm({ requireToken: false });
    } catch (error) {
      showToast(error.message, 'error');
      return;
    }

    if (unsynced) {
      const ok = await askConfirm({
        title: 'Заменить локальные данные?',
        text: 'В браузере есть изменения, которые ещё не отправлены в GitHub. После загрузки они будут заменены данными из репозитория.',
        confirmLabel: 'Загрузить из GitHub',
        danger: false,
        icon: 'i-download',
      });
      if (!ok) return;
    }

    setSyncBusy(true, dom.syncPull);
    try {
      const remote = await fetchRemoteFile();
      if (!remote) {
        throw new Error(
          'Файл не найден в репозитории. Проверьте ветку и путь; при первом сохранении файл будет создан автоматически.'
        );
      }
      const text = await readRemoteText(remote);
      const parsed = parseData(text);

      state = parsed;
      state.updatedAt = new Date().toISOString();
      remoteSha = remote.sha || null;
      lastSyncAt = new Date().toISOString();
      storage.set(LAST_SYNC_KEY, lastSyncAt);
      saveState();
      setUnsynced(false);

      filters.category = 'all';
      filters.status = 'all';
      filters.query = '';
      dom.searchInput.value = '';
      render();
      updateSyncDialogHint();
      showToast(
        `Загружено из GitHub: ${state.items.length} ${pluralItems(state.items.length)}`,
        'success'
      );
    } catch (error) {
      showToast(describeSyncError(error), 'error');
    } finally {
      setSyncBusy(false);
    }
  }

  async function handlePush() {
    if (syncBusy) return;
    try {
      readSyncForm({ requireToken: true });
    } catch (error) {
      showToast(error.message, 'error');
      return;
    }

    setSyncBusy(true, dom.syncPush);
    try {
      const existing = await fetchRemoteFile();

      if (existing && remoteSha && existing.sha && existing.sha !== remoteSha) {
        const ok = await askConfirm({
          title: 'Файл уже изменён в GitHub',
          text: 'С момента последней загрузки файл в репозитории изменился. Перезаписать его локальными данными?',
          confirmLabel: 'Перезаписать',
          danger: true,
          icon: 'i-alert',
        });
        if (!ok) return;
      } else if (existing && !remoteSha) {
        let remoteCount = 0;
        try {
          remoteCount = parseData(await readRemoteText(existing)).items.length;
        } catch { /* некорректный удалённый файл будет перезаписан */ }
        if (remoteCount > 0) {
          const ok = await askConfirm({
            title: 'Перезаписать данные в GitHub?',
            text: `В репозитории уже есть ${remoteCount} ${pluralItems(remoteCount)}. Они будут заменены локальным реестром (${state.items.length} ${pluralItems(state.items.length)}).`,
            confirmLabel: 'Перезаписать',
            danger: true,
            icon: 'i-alert',
          });
          if (!ok) return;
        }
      }

      const now = new Date().toISOString();
      const payload =
        JSON.stringify({ version: 1, updatedAt: now, items: state.items }, null, 2) + '\n';
      const body = {
        message: `Update assets (${state.items.length})`,
        content: toBase64(payload),
        branch: syncConfig.branch,
      };
      if (existing && existing.sha) body.sha = existing.sha;

      const response = await fetch(contentsUrl(syncConfig), {
        method: 'PUT',
        headers: { ...ghHeaders(), 'Content-Type': 'application/json' },
        body: JSON.stringify(body),
      });
      if (!response.ok) throw await ghHttpError(response);
      const result = await response.json();

      remoteSha =
        (result && result.content && result.content.sha) || (existing && existing.sha) || null;
      lastSyncAt = new Date().toISOString();
      state.updatedAt = now;
      storage.set(LAST_SYNC_KEY, lastSyncAt);
      saveState();
      setUnsynced(false);
      render();
      updateSyncDialogHint();
      showToast(
        `Сохранено в GitHub: ${state.items.length} ${pluralItems(state.items.length)}`,
        'success'
      );
    } catch (error) {
      showToast(describeSyncError(error), 'error');
    } finally {
      setSyncBusy(false);
    }
  }

  function forgetToken() {
    storeToken('', false);
    remoteSha = null;
    dom.syncToken.value = '';
    dom.syncRemember.checked = false;
    updateSyncBadge();
    updateSyncDialogHint();
    showToast('Токен удалён из браузера', 'success');
  }

  /* ======================================================================
     Тема
     ====================================================================== */

  function updateThemeButton(theme) {
    const isLight = theme === 'light';
    dom.btnTheme.innerHTML = `<svg class="ico" aria-hidden="true"><use href="#i-${isLight ? 'moon' : 'sun'}"></use></svg>`;
    const label = isLight ? 'Включить тёмную тему' : 'Включить светлую тему';
    dom.btnTheme.setAttribute('aria-label', label);
    dom.btnTheme.title = label;
  }

  function applyTheme(theme) {
    const normalized = theme === 'light' ? 'light' : 'dark';
    document.documentElement.dataset.theme = normalized;
    const meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.setAttribute('content', normalized === 'light' ? '#f3f5fa' : '#080b12');
    updateThemeButton(normalized);
  }

  function initTheme() {
    const saved = storage.get(THEME_KEY);
    const prefersLight =
      typeof window.matchMedia === 'function' &&
      window.matchMedia('(prefers-color-scheme: light)').matches;
    const theme = saved === 'light' || saved === 'dark' ? saved : prefersLight ? 'light' : 'dark';
    applyTheme(theme);
  }

  function toggleTheme() {
    const current = document.documentElement.dataset.theme === 'light' ? 'light' : 'dark';
    const next = current === 'light' ? 'dark' : 'light';
    storage.set(THEME_KEY, next);
    applyTheme(next);
  }

  /* ======================================================================
     События
     ====================================================================== */

  function bindEvents() {
    // Верхняя панель
    dom.btnTheme.addEventListener('click', toggleTheme);
    dom.btnAdd.addEventListener('click', () => openItemDialog());
    dom.btnSync.addEventListener('click', openSyncDialog);
    dom.syncPill.addEventListener('click', openSyncDialog);
    dom.btnExport.addEventListener('click', exportJson);
    dom.btnImport.addEventListener('click', () => dom.importFile.click());
    dom.importFile.addEventListener('change', handleImportFile);

    // Категории и фильтры
    dom.statCards.forEach((card) => {
      card.addEventListener('click', () => {
        const category = card.dataset.categoryFilter;
        filters.category =
          category !== 'all' && filters.category === category ? 'all' : category;
        filters.status = 'all';
        render();
      });
    });

    dom.searchInput.addEventListener('input', () => {
      filters.query = dom.searchInput.value;
      renderList();
    });

    dom.statusFilter.addEventListener('change', () => {
      filters.status = dom.statusFilter.value;
      renderList();
    });

    dom.sortSelect.addEventListener('change', () => {
      filters.sort = dom.sortSelect.value;
      renderList();
    });

    dom.btnResetFilters.addEventListener('click', clearFilters);
    dom.emptyReset.addEventListener('click', clearFilters);

    document.addEventListener('click', (event) => {
      const quickButton = event.target.closest('[data-quick-add]');
      if (quickButton) {
        openItemDialog(null, quickButton.dataset.quickAdd);
      }
    });

    // Список
    dom.itemsList.addEventListener('click', (event) => {
      const card = event.target.closest('.item-card');
      if (!card) return;
      const id = card.dataset.id;
      if (!id) return;

      const actionButton = event.target.closest('[data-action]');
      if (actionButton) {
        event.stopPropagation();
        if (actionButton.dataset.action === 'edit') openItemDialog(id);
        else if (actionButton.dataset.action === 'delete') handleDelete(id);
        return;
      }
      openItemDialog(id);
    });

    // Форма актива
    dom.itemForm.addEventListener('submit', handleItemSubmit);
    dom.itemForm.addEventListener('change', (event) => {
      if (event.target && event.target.name === 'category') {
        setupCategoryFields(event.target.value);
      }
    });
    dom.itemTitle.addEventListener('input', () => {
      if (dom.itemTitle.value.trim()) clearTitleError();
    });
    dom.itemDialog.addEventListener('close', () => {
      editingId = null;
      clearTitleError();
    });

    // Закрытие диалогов
    $$('[data-close-dialog]').forEach((button) => {
      button.addEventListener('click', () => {
        const dialog = button.closest('dialog');
        if (dialog) dialog.close();
      });
    });
    [dom.itemDialog, dom.syncDialog, dom.confirmDialog].forEach((dialog) => {
      dialog.addEventListener('click', (event) => {
        if (event.target === dialog) dialog.close();
      });
    });

    // Подтверждение
    dom.confirmOk.addEventListener('click', () => dom.confirmDialog.close('ok'));
    dom.confirmCancel.addEventListener('click', () => dom.confirmDialog.close('cancel'));
    dom.confirmDialog.addEventListener('close', () => {
      const resolve = confirmResolver;
      confirmResolver = null;
      if (resolve) resolve(dom.confirmDialog.returnValue === 'ok');
    });

    // GitHub-синхронизация
    dom.syncPull.addEventListener('click', handlePull);
    dom.syncPush.addEventListener('click', handlePush);
    dom.syncForget.addEventListener('click', forgetToken);

    // Горячие клавиши
    document.addEventListener('keydown', (event) => {
      const target = event.target;
      const isTyping =
        target &&
        (target.tagName === 'INPUT' ||
          target.tagName === 'TEXTAREA' ||
          target.tagName === 'SELECT' ||
          target.isContentEditable);
      const dialogOpen = $$('dialog[open]').length > 0;

      if (dialogOpen) return;

      const key = event.key.toLowerCase();
      if ((event.ctrlKey || event.metaKey) && event.code === 'KeyK') {
        event.preventDefault();
        dom.searchInput.focus();
        dom.searchInput.select();
        return;
      }
      if (!isTyping && !event.ctrlKey && !event.metaKey && !event.altKey) {
        if (event.key === '/' || event.code === 'Slash') {
          event.preventDefault();
          dom.searchInput.focus();
          dom.searchInput.select();
          return;
        }
        if (event.code === 'KeyN' || key === 'n') {
          event.preventDefault();
          openItemDialog();
        }
      }
    });
  }

  /* ======================================================================
     Запуск
     ====================================================================== */

  function init() {
    initTheme();
    bindEvents();
    dom.sortSelect.value = filters.sort;
    render();
    updateSyncDialogHint();
  }

  init();
})();
