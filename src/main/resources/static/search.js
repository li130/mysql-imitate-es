import { api } from './api.js';
import { escapeHtml, formatDate, formatNumber, highlight, hydrateIcons, toast } from './utils.js';

const PAGE_SIZE = 8;

export function createSearchController({ onSearch, onOpenArticle }) {
  const state = {
    mode: 'OR', fuzzy: false, query: '', nextSearchAfter: null,
    total: 0, loading: false, loadingMore: false, requestId: 0,
  };
  const form = document.querySelector('#search-form');
  const input = document.querySelector('#search-input');
  const clearButton = document.querySelector('#clear-search');
  const fuzzyToggle = document.querySelector('#fuzzy-toggle');
  const container = document.querySelector('#results-container');
  const pagination = document.querySelector('#pagination');
  const meta = document.querySelector('#results-meta');
  const submit = document.querySelector('#search-submit');

  function setMode(mode) {
    state.mode = mode;
    document.querySelectorAll('[data-mode]').forEach((button) => {
      const selected = button.dataset.mode === mode;
      button.classList.toggle('is-selected', selected);
      button.setAttribute('aria-pressed', String(selected));
    });
  }

  function setLoading(loading, loadingMore = false) {
    state.loading = loading;
    state.loadingMore = loadingMore;
    submit.disabled = loading;
    submit.innerHTML = loading && !loadingMore
      ? '<span>搜索中…</span>'
      : '<span data-icon="search"></span><span>搜索</span>';
    hydrateIcons(submit);
    container.setAttribute('aria-busy', String(loading));
    renderPagination();
  }

  function renderEmpty(title, message) {
    container.innerHTML = `<div class="empty-state"><div><div class="empty-visual" data-icon="search"></div><h3>${escapeHtml(title)}</h3><p>${escapeHtml(message)}</p></div></div>`;
    pagination.hidden = true;
    meta.innerHTML = '<span class="empty-dot"></span>暂无结果';
    hydrateIcons(container);
  }

  function resultCard(item, query) {
    return `<article class="result-card">
      <div class="result-head">
        <h3 class="result-title"><button type="button" data-detail="${escapeHtml(item.id)}">${highlight(item.title, query)}</button></h3>
        <span class="result-score"><span data-icon="spark"></span>BM25 ${formatNumber(item.score)}</span>
      </div>
      <p class="result-snippet">${highlight(item.snippet || '暂无正文摘要', query)}</p>
      <div class="result-footer">
        <span class="result-date"><span data-icon="calendar"></span>${formatDate(item.createdAt)}</span>
        <div class="result-actions">
          <button class="text-button" type="button" data-detail="${escapeHtml(item.id)}"><span data-icon="eye"></span>详情</button>
          <button class="text-button" type="button" data-edit="${escapeHtml(item.id)}"><span data-icon="edit"></span>编辑</button>
          <button class="text-button danger" type="button" data-delete="${escapeHtml(item.id)}"><span data-icon="trash"></span>删除</button>
        </div>
      </div>
    </article>`;
  }

  function renderResults(data, query, append = false) {
    if (append) container.insertAdjacentHTML('beforeend', data.items.map((item) => resultCard(item, query)).join(''));
    else container.innerHTML = data.items.map((item) => resultCard(item, query)).join('');
    hydrateIcons(container);
    state.total = data.total;
    state.nextSearchAfter = data.nextSearchAfter;
    meta.innerHTML = `<span class="empty-dot is-active"></span>找到 ${formatNumber(data.total)} 篇 · 已显示 ${container.querySelectorAll('.result-card').length} 篇`;
    renderPagination();
    document.querySelector('#metric-took').textContent = `${data.tookMs} ms`;
  }

  function renderPagination() {
    if (!state.nextSearchAfter || !container.querySelector('.result-card')) {
      pagination.hidden = true;
      pagination.innerHTML = '';
      return;
    }
    pagination.hidden = false;
    pagination.innerHTML = `<button class="load-more-button" type="button" data-load-more ${state.loading ? 'disabled' : ''}>${state.loadingMore ? '正在加载…' : '加载更多结果'}<span data-icon="down"></span></button>`;
    hydrateIcons(pagination);
  }

  async function search(query = input.value) {
    const value = query.trim();
    if (!value) {
      input.focus();
      return;
    }
    if (state.loading) return;
    input.value = value;
    clearButton.hidden = !value;
    state.query = value;
    state.nextSearchAfter = null;
    const requestId = ++state.requestId;
    setLoading(true);
    container.innerHTML = Array.from({ length: 3 }, () => '<div class="skeleton-card"></div>').join('');
    try {
      const data = await api.search(value, state.mode, 0, PAGE_SIZE, state.fuzzy, null);
      if (requestId !== state.requestId) return;
      if (!data.items.length) renderEmpty('没有找到匹配的文章', state.fuzzy ? '试试更短的关键词，或关闭模糊匹配确认拼写。' : '试试更短的关键词、切换为“任一命中”，或开启模糊匹配。');
      else renderResults(data, value);
      onSearch?.(value);
      document.dispatchEvent(new CustomEvent('search:completed', { detail: { query: value, ...data } }));
    } catch (error) {
      if (requestId === state.requestId) renderEmpty('搜索暂时不可用', error.message);
    } finally {
      if (requestId === state.requestId) setLoading(false);
    }
  }

  async function loadMore() {
    if (state.loading || !state.nextSearchAfter) return;
    const requestId = ++state.requestId;
    setLoading(true, true);
    try {
      const data = await api.search(state.query, state.mode, 0, PAGE_SIZE, state.fuzzy, state.nextSearchAfter);
      if (requestId !== state.requestId) return;
      if (data.items.length) renderResults(data, state.query, true);
      else {
        state.nextSearchAfter = null;
        renderPagination();
      }
    } catch (error) {
      if (requestId === state.requestId) toast(error.message, 'error');
    } finally {
      if (requestId === state.requestId) setLoading(false);
    }
  }

  form.addEventListener('submit', (event) => { event.preventDefault(); search(); });
  input.addEventListener('input', () => { clearButton.hidden = !input.value; });
  clearButton.addEventListener('click', () => { input.value = ''; clearButton.hidden = true; input.focus(); });
  document.querySelectorAll('[data-mode]').forEach((button) => button.addEventListener('click', () => {
    setMode(button.dataset.mode);
    if (state.query) search(state.query);
  }));
  fuzzyToggle?.addEventListener('change', () => {
    state.fuzzy = fuzzyToggle.checked;
    if (state.query) search(state.query);
  });
  document.querySelectorAll('[data-query]').forEach((button) => button.addEventListener('click', () => search(button.dataset.query)));
  pagination.addEventListener('click', (event) => {
    if (event.target.closest('[data-load-more]')) loadMore();
  });
  container.addEventListener('click', (event) => {
    const detail = event.target.closest('[data-detail]');
    const edit = event.target.closest('[data-edit]');
    const remove = event.target.closest('[data-delete]');
    if (detail) onOpenArticle?.(detail.dataset.detail, 'detail');
    if (edit) onOpenArticle?.(edit.dataset.edit, 'edit');
    if (remove) document.dispatchEvent(new CustomEvent('article:delete-request', { detail: { id: remove.dataset.delete } }));
  });

  renderEmpty('从一次搜索开始', '输入标题、正文或关键词，Luma 会通过 BM25 为你排序最相关的内容。');
  return { search, loadMore, focus: () => input.focus(), get query() { return state.query; } };
}
