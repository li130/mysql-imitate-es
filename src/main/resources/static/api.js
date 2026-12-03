const BASE_URL = '/api';

async function request(path, options = {}) {
  const response = await fetch(`${BASE_URL}${path}`, {
    headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
    ...options,
  });

  if (response.status === 204) return null;
  const contentType = response.headers.get('content-type') || '';
  const payload = contentType.includes('application/json') ? await response.json() : null;

  if (!response.ok) {
    const message = payload?.message || payload?.error || `请求失败（${response.status}）`;
    const error = new Error(message);
    error.status = response.status;
    throw error;
  }
  return payload;
}

export const api = {
  search(query, mode, page, size, fuzzy = false, searchAfter = null) {
    const params = new URLSearchParams({ q: query, mode, page: String(page), size: String(size), fuzzy: String(fuzzy) });
    if (searchAfter) params.set('searchAfter', searchAfter);
    return request(`/articles/search?${params}`);
  },
  article(id) {
    return request(`/articles/${encodeURIComponent(id)}`);
  },
  createArticle(data) {
    return request('/articles', { method: 'POST', body: JSON.stringify(data) });
  },
  updateArticle(id, data) {
    return request(`/articles/${encodeURIComponent(id)}`, { method: 'PUT', body: JSON.stringify(data) });
  },
  deleteArticle(id) {
    return request(`/articles/${encodeURIComponent(id)}`, { method: 'DELETE' });
  },
  stats() {
    return request('/admin/search/stats');
  },
  rebuildStats() {
    return request('/admin/search/stats/rebuild', { method: 'POST' });
  },
};
