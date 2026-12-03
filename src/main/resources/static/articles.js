import { api } from './api.js';
import { closeModal, escapeHtml, formatDate, hydrateIcons, openModal, toast } from './utils.js';

export function createArticleManager() {
  const form = document.querySelector('#article-form');
  const titleInput = document.querySelector('#article-title');
  const contentInput = document.querySelector('#article-content');
  const submit = document.querySelector('#article-submit');
  let editingId = null;
  let pendingDelete = null;

  function setSubmitting(submitting) {
    submit.disabled = submitting;
    submit.innerHTML = submitting ? '<span>保存中…</span>' : '<span data-icon="check"></span>保存文章';
    hydrateIcons(submit);
  }

  function updateCount() {
    document.querySelector('#content-count').textContent = `${contentInput.value.length.toLocaleString('zh-CN')} / 1,000,000`;
  }

  async function openEditor(id = null) {
    editingId = id;
    form.reset();
    updateCount();
    document.querySelector('#article-modal-title').textContent = id ? '编辑文章' : '新建文章';
    submit.innerHTML = '<span data-icon="check"></span>保存文章';
    hydrateIcons(submit);
    openModal('article-modal');
    if (!id) return;
    try {
      const article = await api.article(id);
      titleInput.value = article.title;
      contentInput.value = article.content;
      updateCount();
      titleInput.focus();
    } catch (error) {
      closeModal('article-modal');
      toast(error.message, 'error');
    }
  }

  async function openDetail(id) {
    const body = document.querySelector('#detail-body');
    body.innerHTML = '<div class="skeleton-card"></div>';
    openModal('detail-modal');
    try {
      const article = await api.article(id);
      document.querySelector('#detail-title').textContent = article.title;
      body.innerHTML = `
        <div class="detail-meta">
          <span><span data-icon="calendar"></span>创建于 ${formatDate(article.createdAt)}</span>
          <span><span data-icon="refresh"></span>更新于 ${formatDate(article.updatedAt)}</span>
        </div>
        <div class="detail-content">${escapeHtml(article.content)}</div>`;
      hydrateIcons(body);
    } catch (error) {
      body.innerHTML = `<div class="empty-state"><div><h3>无法加载文章</h3><p>${escapeHtml(error.message)}</p></div></div>`;
    }
  }

  async function saveArticle(event) {
    event.preventDefault();
    const data = { title: titleInput.value.trim(), content: contentInput.value.trim() };
    if (!data.title || !data.content) {
      toast('标题和正文都不能为空', 'error');
      return;
    }
    setSubmitting(true);
    try {
      if (editingId) await api.updateArticle(editingId, data);
      else await api.createArticle(data);
      closeModal('article-modal');
      toast(editingId ? '文章已更新，搜索索引已重建' : '文章已创建，搜索索引已建立');
      document.dispatchEvent(new CustomEvent('articles:changed'));
    } catch (error) {
      toast(error.message, 'error');
    } finally {
      setSubmitting(false);
    }
  }

  function requestDelete(id) {
    pendingDelete = id;
    openModal('confirm-modal');
  }

  async function confirmDelete() {
    if (!pendingDelete) return;
    const button = document.querySelector('#confirm-delete');
    button.disabled = true;
    button.textContent = '删除中…';
    try {
      await api.deleteArticle(pendingDelete);
      closeModal('confirm-modal');
      toast('文章及关联索引已删除');
      document.dispatchEvent(new CustomEvent('articles:changed'));
    } catch (error) {
      toast(error.message, 'error');
    } finally {
      button.disabled = false;
      button.textContent = '确认删除';
      pendingDelete = null;
    }
  }

  form.addEventListener('submit', saveArticle);
  contentInput.addEventListener('input', updateCount);
  document.querySelector('#confirm-delete').addEventListener('click', confirmDelete);
  document.addEventListener('article:delete-request', (event) => requestDelete(event.detail.id));

  return {
    openEditor,
    openDetail,
    open: (id, mode) => mode === 'edit' ? openEditor(id) : openDetail(id),
  };
}
