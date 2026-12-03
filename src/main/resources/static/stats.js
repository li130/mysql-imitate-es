import { api } from './api.js';
import { formatNumber, hydrateIcons, openModal, toast } from './utils.js';

export function createStatsManager() {
  const body = document.querySelector('#stats-body');
  const rebuildButton = document.querySelector('#rebuild-stats');
  let currentStats = [];

  function render(stats) {
    currentStats = stats || [];
    const title = currentStats.find((item) => item.field === 1);
    const content = currentStats.find((item) => item.field === 2);
    document.querySelector('#metric-docs').textContent = formatNumber(title?.totalDocs || 0);
    document.querySelector('#metric-title-avg').textContent = formatNumber(title?.avgDocLen || 0);
    document.querySelector('#metric-content-avg').textContent = formatNumber(content?.avgDocLen || 0);
    body.innerHTML = `
      <table class="stats-table">
        <thead><tr><th>字段</th><th>文档数</th><th>总词数</th><th>平均词数</th></tr></thead>
        <tbody>
          <tr><td>标题 title</td><td>${formatNumber(title?.totalDocs)}</td><td>${formatNumber(title?.sumDocLen)}</td><td>${formatNumber(title?.avgDocLen)}</td></tr>
          <tr><td>正文 content</td><td>${formatNumber(content?.totalDocs)}</td><td>${formatNumber(content?.sumDocLen)}</td><td>${formatNumber(content?.avgDocLen)}</td></tr>
        </tbody>
      </table>
      <div class="stats-explainer">global_stats 是可重建缓存，数据源为 article_stats。搜索窗口内的 N、df 与 avgdl 使用同一份统计，避免逐篇累加造成漂移。</div>`;
  }

  async function refresh() {
    try {
      render(await api.stats());
      setConnection(true);
    } catch (error) {
      setConnection(false);
      toast(`无法连接搜索服务：${error.message}`, 'error');
    }
  }

  async function open() {
    body.innerHTML = '<div class="skeleton-card"></div>';
    openModal('stats-modal');
    await refresh();
  }

  async function rebuild() {
    rebuildButton.disabled = true;
    rebuildButton.innerHTML = '<span>重建中…</span>';
    try {
      render(await api.rebuildStats());
      toast('统计缓存已从 article_stats 重新聚合');
    } catch (error) {
      toast(error.message, 'error');
    } finally {
      rebuildButton.disabled = false;
      rebuildButton.innerHTML = '<span data-icon="refresh"></span>重建统计缓存';
      hydrateIcons(rebuildButton);
    }
  }

  rebuildButton.addEventListener('click', rebuild);
  return { refresh, open, rebuild };
}

function setConnection(online) {
  const status = document.querySelector('#connection-status');
  status.classList.toggle('is-online', online);
  status.classList.toggle('is-offline', !online);
  status.innerHTML = `<span class="status-dot"></span><span>${online ? '搜索服务运行中' : '搜索服务未连接'}</span>`;
}
