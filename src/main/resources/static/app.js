import { createArticleManager } from './articles.js';
import { createSearchController } from './search.js';
import { createStatsManager } from './stats.js';
import { escapeHtml, hydrateIcons, initModalBehavior, openModal } from './utils.js';

const HISTORY_KEY = 'luma-search-history';
const history = loadHistory();
const stats = createStatsManager();
const articles = createArticleManager();
const sidebar = document.querySelector('#sidebar');
const backdrop = document.querySelector('#sidebar-backdrop');
let search;

function loadHistory() {
  try {
    const value = JSON.parse(localStorage.getItem(HISTORY_KEY) || '[]');
    return Array.isArray(value) ? value.filter((item) => typeof item === 'string').slice(0, 6) : [];
  } catch {
    return [];
  }
}

function saveHistory() {
  try { localStorage.setItem(HISTORY_KEY, JSON.stringify(history)); } catch { /* storage is optional */ }
}

function renderHistory() {
  const list = document.querySelector('#history-list');
  list.innerHTML = history.length
    ? history.map((query) => `<button class="history-item" type="button" data-history="${escapeHtml(query)}"><span data-icon="clock"></span><span>${escapeHtml(query)}</span></button>`).join('')
    : '<div class="history-empty">还没有搜索记录</div>';
  hydrateIcons(list);
}

function remember(query) {
  const next = [query, ...history.filter((item) => item.toLowerCase() !== query.toLowerCase())].slice(0, 6);
  history.splice(0, history.length, ...next);
  saveHistory();
  renderHistory();
}

function setMenu(open) {
  sidebar.classList.toggle('is-open', open);
  backdrop.hidden = !open;
}

function setActiveNav(action) {
  document.querySelectorAll('.nav-item').forEach((item) => item.classList.toggle('is-active', item.dataset.action === action));
}

function bindActions() {
  document.addEventListener('click', (event) => {
    const button = event.target.closest('[data-action]');
    if (!button) return;
    const action = button.dataset.action;
    if (action === 'workspace') { search.focus(); setActiveNav(action); window.scrollTo({ top: 0, behavior: 'smooth' }); }
    if (action === 'new-article') { articles.openEditor(); setActiveNav(action); }
    if (action === 'stats') { stats.open(); setActiveNav(action); }
    if (action === 'help') { openModal('help-modal'); setActiveNav(action); }
    if (action === 'clear-history') { history.length = 0; saveHistory(); renderHistory(); }
    if (action === 'menu') {
      setMenu(!sidebar.classList.contains('is-open'));
      return;
    }
    setMenu(false);
  });
  backdrop.addEventListener('click', () => setMenu(false));
  document.querySelector('#history-list').addEventListener('click', (event) => {
    const button = event.target.closest('[data-history]');
    if (button) search.search(button.dataset.history, 0);
  });
  document.addEventListener('keydown', (event) => {
    const typing = ['INPUT', 'TEXTAREA'].includes(document.activeElement?.tagName);
    if ((event.key === '/' && !typing) || ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k')) {
      event.preventDefault();
      search.focus();
    }
  });
  document.addEventListener('articles:changed', () => {
    stats.refresh();
    if (search.query) search.search(search.query, 0);
  });
}

hydrateIcons();
initModalBehavior();
renderHistory();
search = createSearchController({ onSearch: remember, onOpenArticle: articles.open });
bindActions();
stats.refresh();
