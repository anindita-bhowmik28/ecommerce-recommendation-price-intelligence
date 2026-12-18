const state = { token: localStorage.getItem('marketLensToken'), products: [], productId: null, bestOffer: null, authMode: 'login' };
const $ = id => document.getElementById(id);
const country = $('countrySelect');
const context = $('priceChart').getContext('2d');

const money = (amount, currency = 'USD') => new Intl.NumberFormat(undefined, { style: 'currency', currency }).format(amount);
const relativeTime = date => {
  const seconds = Math.max(0, Math.floor((Date.now() - new Date(date).getTime()) / 1000));
  if (seconds < 60) return 'Updated just now';
  if (seconds < 3600) return `Updated ${Math.floor(seconds / 60)}m ago`;
  return `Updated ${Math.floor(seconds / 3600)}h ago`;
};

async function api(path, options = {}) {
  const headers = { 'Content-Type': 'application/json', ...(options.headers || {}) };
  if (state.token) headers.Authorization = `Bearer ${state.token}`;
  const response = await fetch(path, { ...options, headers });
  if (response.status === 401) clearSession();
  if (!response.ok) {
    const problem = await response.json().catch(() => ({}));
    throw new Error(problem.detail || problem.message || `Request failed (${response.status})`);
  }
  return response.status === 204 ? null : response.json();
}

async function search() {
  const query = $('searchInput').value.trim();
  if (query.length < 2) return;
  setSearching(true);
  try {
    await loadCapabilities();
    state.products = await api(`/api/products/search?query=${encodeURIComponent(query)}&country=${country.value}`);
    if (!state.products.length) throw new Error('No currently available products matched this search.');
    renderResults();
    updateDashboardFromSearch(query);
    $('emptyState').hidden = true;
    $('workspace').hidden = false;
    await selectProduct(state.products[0].id);
  } catch (error) {
    showToast(error.message, true);
  } finally { setSearching(false); }
}

function renderResults() {
  $('resultCount').textContent = state.products.length;
  $('productResults').innerHTML = state.products.map(product => `
    <button class="result-card ${product.id === state.productId ? 'active' : ''}" data-id="${product.id}" type="button">
      <img src="${safeUrl(product.imageUrl)}" alt="" />
      <span><small>${escapeHtml(product.brand)}</small><strong>${escapeHtml(product.name)}</strong><em>${product.offerCount} live offer${product.offerCount === 1 ? '' : 's'}</em></span>
      <b>${money(product.bestTotalPrice, product.currency)}</b>
    </button>`).join('');
  document.querySelectorAll('.result-card').forEach(button => button.addEventListener('click', () => selectProduct(Number(button.dataset.id))));
}

function updateDashboardFromSearch(query) {
  const prices = state.products.map(product => Number(product.bestTotalPrice)).filter(Number.isFinite);
  const lowest = prices.length ? Math.min(...prices) : null;
  const highest = prices.length ? Math.max(...prices) : null;
  const currency = state.products[0]?.currency || 'USD';
  $('dashboardQuery').textContent = `Searching “${query}”`;
  $('dashboardPulse').textContent = `${state.products.length} live product${state.products.length === 1 ? '' : 's'} found.`;
  $('dashboardPulseCopy').textContent = 'Opening the strongest match now to compare its current US sellers and landed prices.';
  $('dashboardProducts').textContent = state.products.length;
  $('dashboardRetailerCount').textContent = '…';
  $('dashboardBestPrice').textContent = lowest === null ? '—' : money(lowest, currency);
  $('dashboardSpread').textContent = lowest === null || highest === null ? '—' : money(highest - lowest, currency);
  $('dashboardActivity').textContent = 'Fetching exact retailer offers…';
  $('dashboardRetailers').innerHTML = '<span>Checking current stores…</span>';
}

function updateDashboardFromOffers(data) {
  const offers = data.recommendations || [];
  if (!offers.length) return;
  const best = offers[0];
  const totals = offers.map(offer => Number(offer.totalPrice));
  const minimum = Math.min(...totals), maximum = Math.max(...totals);
  $('dashboardQuery').textContent = data.product;
  $('dashboardPulse').textContent = `${offers.length} store${offers.length === 1 ? '' : 's'}. One clear price view.`;
  $('dashboardPulseCopy').textContent = `The best current landed price is ${money(best.totalPrice, best.currency)} at ${best.retailer}. Availability can change at checkout.`;
  $('dashboardRetailerCount').textContent = offers.length;
  $('dashboardBestPrice').textContent = money(best.totalPrice, best.currency);
  $('dashboardSpread').textContent = money(maximum - minimum, best.currency);
  $('dashboardActivity').textContent = `Latest comparison ${relativeTime(best.lastSeenAt).toLowerCase()}`;

  const visibleRetailers = offers.slice(0, 6);
  $('dashboardRetailers').innerHTML = visibleRetailers.map(offer => `
    <span class="dashboard-retailer-icon" title="${escapeHtml(offer.retailer)}">
      ${offer.retailerIconUrl ? `<img src="${safeUrl(offer.retailerIconUrl)}" alt="${escapeHtml(offer.retailer)}" />` : escapeHtml(offer.retailer.slice(0, 1))}
    </span>`).join('') + (offers.length > visibleRetailers.length ? `<b class="dashboard-retailer-more">+${offers.length - visibleRetailers.length}</b>` : '');

  $('dashboardBars').innerHTML = offers.slice(0, 4).map(offer => {
    const width = maximum === minimum ? 100 : 35 + ((Number(offer.totalPrice) - minimum) / (maximum - minimum)) * 65;
    return `<div class="price-bar"><span>${escapeHtml(offer.retailer)}</span><div><i style="width:${width.toFixed(1)}%"></i></div><b>${money(offer.totalPrice, offer.currency)}</b></div>`;
  }).join('');
}

async function selectProduct(id) {
  state.productId = id;
  renderResults();
  $('productName').textContent = 'Checking live retailer prices…';
  $('freshnessText').textContent = 'Requesting current US seller offers';
  try {
    const data = await api(`/api/products/${id}/recommendations?country=US`);
    const best = data.recommendations[0];
    state.bestOffer = best;
    $('productImage').src = safeUrl(data.imageUrl);
    $('productImage').alt = data.product;
    $('productBrand').textContent = data.brand;
    $('productName').textContent = data.product;
    $('freshnessText').textContent = relativeTime(best.lastSeenAt);
    $('bestPrice').textContent = money(best.totalPrice, best.currency);
    $('rankingScore').textContent = `${best.score.toFixed(1)} / 100`;
    $('offerCount').textContent = data.recommendations.length;
    $('deliveryTime').textContent = best.deliveryDays ? `About ${best.deliveryDays} days` : 'See retailer';
    $('updatedLabel').textContent = relativeTime(best.lastSeenAt);
    renderOffers(data.recommendations);
    updateDashboardFromOffers(data);
    renderExplanations(best.explanation);
    await Promise.all([loadHistory(best.offerId), loadDealInsight(best.offerId, best.explanation)]);
  } catch (error) {
    showToast(error.message, true);
    throw error;
  }
}

function renderOffers(offers) {
  $('offersList').innerHTML = offers.map((offer, index) => `
    <article class="offer-row ${index === 0 ? 'winner' : ''}">
      <span class="retailer-logo">${offer.retailerIconUrl ? `<img src="${safeUrl(offer.retailerIconUrl)}" alt="" />` : escapeHtml(offer.retailer.slice(0, 1))}</span>
      <div><strong>${escapeHtml(offer.retailer)}</strong><small>${escapeHtml(offer.dealLabel || 'Current listed price')} · ${relativeTime(offer.lastSeenAt)}</small></div>
      <div class="score"><span>Score</span><b>${offer.score.toFixed(1)}</b></div>
      <div class="offer-price"><strong>${money(offer.totalPrice, offer.currency)}</strong><small>${Number(offer.shipping) ? `Includes ${money(offer.shipping, offer.currency)} shipping` : 'Shipping included'}</small></div>
      <a href="${safeUrl(offer.productUrl)}" target="_blank" rel="noopener noreferrer sponsored">View at retailer ↗</a>
    </article>`).join('');
}

function renderExplanations(reasons) {
  $('explanationList').innerHTML = reasons.map((reason, index) => `<li><span>${index + 1}</span><p>${escapeHtml(reason)}</p></li>`).join('');
}

async function loadDealInsight(offerId, rankingReasons) {
  const insight = await api(`/api/products/${state.productId}/offers/${offerId}/deal-insight?days=90`);
  $('dealVerdict').textContent = insight.verdict.replaceAll('_', ' ').toLowerCase();
  renderExplanations([...rankingReasons, `${insight.explanation}. Based on ${insight.sampleSize} recorded observation${insight.sampleSize === 1 ? '' : 's'}.`]);
}

async function loadHistory(offerId) {
  const data = await api(`/api/products/${state.productId}/offers/${offerId}/price-history?days=30`);
  $('historyEmpty').hidden = data.history.length > 1;
  renderChart(data.history);
}

function renderChart(points) {
  const canvas = $('priceChart');
  const width = canvas.width, height = canvas.height;
  context.clearRect(0, 0, width, height);
  if (points.length < 2) return;
  const values = points.map(point => Number(point.price));
  const max = Math.max(...values), min = Math.min(...values), pad = Math.max((max - min) * .2, 1);
  const gradient = context.createLinearGradient(0, 0, 0, height);
  gradient.addColorStop(0, 'rgba(99,102,241,.35)'); gradient.addColorStop(1, 'rgba(99,102,241,0)');
  const coords = values.map((value, index) => ({ x: 18 + index / (values.length - 1) * (width - 36), y: 18 + (max + pad - value) / (max - min + 2 * pad) * (height - 36) }));
  context.beginPath(); coords.forEach((point, index) => index ? context.lineTo(point.x, point.y) : context.moveTo(point.x, point.y));
  context.lineTo(coords.at(-1).x, height - 18); context.lineTo(coords[0].x, height - 18); context.closePath(); context.fillStyle = gradient; context.fill();
  context.beginPath(); coords.forEach((point, index) => index ? context.lineTo(point.x, point.y) : context.moveTo(point.x, point.y)); context.strokeStyle = '#818cf8'; context.lineWidth = 4; context.lineJoin = 'round'; context.stroke();
}

async function submitAuth() {
  const email = $('emailInput').value.trim(); const password = $('passwordInput').value;
  const endpoint = state.authMode === 'register' ? '/api/auth/register' : '/api/auth/login';
  const body = state.authMode === 'register' ? { email, password } : { username: email, password };
  const auth = await api(endpoint, { method: 'POST', body: JSON.stringify(body) });
  state.token = auth.accessToken; localStorage.setItem('marketLensToken', state.token);
  $('authDialog').close(); updateAccountUi(); await loadAlerts(); showToast('You’re signed in.');
}

function closeAccountMenu() { $('accountMenu').hidden = true; $('accountBtn').setAttribute('aria-expanded', 'false'); }
function openAuth(mode = 'login') { state.authMode = mode; updateAuthMode(); closeAccountMenu(); $('authDialog').showModal(); setTimeout(() => $('emailInput').focus(), 50); }
function updateAuthMode() {
  const register = state.authMode === 'register';
  $('authTitle').textContent = register ? 'Create your account' : 'Welcome back';
  $('authCopy').textContent = register ? 'Create alerts backed by live market observations.' : 'Sign in to create private price alerts and in-app notifications.';
  $('authSubmit').textContent = register ? 'Create account' : 'Sign in';
  $('authModeBtn').textContent = register ? 'Already have an account? Sign in' : 'Create a new account';
  $('forgotRow').hidden = register;
  $('passwordInput').autocomplete = register ? 'new-password' : 'current-password'; $('authError').textContent = '';
}
function clearSession() { state.token = null; localStorage.removeItem('marketLensToken'); updateAccountUi(); }
function updateAccountUi() {
  $('accountLabel').textContent = state.token ? 'My dashboard' : 'Account';
  $('menuAccountTitle').textContent = state.token ? 'You’re signed in' : 'Welcome!';
  $('menuAccountCopy').textContent = state.token ? 'Your alerts are private' : 'Sign in to save your watchlist';
  $('menuSignIn').hidden = Boolean(state.token);
  $('menuCreateAccount').hidden = Boolean(state.token);
  $('menuSignOut').hidden = !state.token;
  $('watchlistPanel').hidden = !state.token;
}

async function addAlert() {
  if (!state.token) return openAuth();
  if (!state.bestOffer) return;
  const suggested = (state.bestOffer.totalPrice * .95).toFixed(2);
  const target = prompt('Alert me when the landed price reaches (USD):', suggested);
  if (!target) return;
  await api('/api/alerts', { method: 'POST', body: JSON.stringify({ productId: state.productId, country: country.value, targetPrice: target, channel: 'in_app' }) });
  await loadAlerts(); showToast('Price alert created.');
}
async function loadAlerts() {
  if (!state.token) return;
  const alerts = await api('/api/alerts');
  $('watchedCount').textContent = alerts.filter(alert => alert.active).length;
  $('watchlist').innerHTML = alerts.length ? alerts.map(alert => `<div class="watch-row"><div><strong>${escapeHtml(alert.product)}</strong><small>${alert.country} · ${alert.active ? 'Monitoring' : 'Triggered'}</small></div><b>${money(alert.targetPrice, 'USD')}</b></div>`).join('') : '<p class="muted">No alerts yet. Track a live product to begin.</p>';
}

function setSearching(value) { $('searchBtn').disabled = value; $('searchBtn').textContent = value ? 'Checking market…' : 'Search live prices'; }
function showToast(message, error = false) { const toast = $('toast'); toast.textContent = message; toast.className = `toast show ${error ? 'error' : ''}`; setTimeout(() => toast.classList.remove('show'), 4500); }
function safeUrl(value) { if (!value) return 'data:image/svg+xml,%3Csvg xmlns="http://www.w3.org/2000/svg" width="300" height="220"%3E%3Crect width="100%25" height="100%25" fill="%23161a2b"/%3E%3C/svg%3E'; try { const url = new URL(value, location.origin); return ['http:', 'https:', 'data:'].includes(url.protocol) ? url.href : '#'; } catch { return '#'; } }
function escapeHtml(value) { return String(value ?? '').replace(/[&<>'"]/g, char => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', "'": '&#39;', '"': '&quot;' })[char]); }

async function loadCapabilities() {
  try {
    const data = await api('/api/products/markets');
    if (!data.liveDataConfigured) {
      $('liveStatus').innerHTML = '<i></i> Setup required';
      $('sourceNote').textContent = 'The RapidAPI host and product-search endpoint are still required before live search can run.';
      $('dashboardPulse').textContent = 'Connect your RapidAPI source';
      $('dashboardPulseCopy').textContent = 'Add the subscribed RapidAPI configuration to activate live retailer comparisons.';
      return;
    }
    country.value = 'US';
    $('liveStatus').innerHTML = '<i></i> US market live';
    $('sourceNote').textContent = `Live sources: ${data.sources.join(', ')}. No synthetic catalog data.`;
    if (!state.products.length) {
      $('dashboardPulse').textContent = 'Live US prices are ready when you are.';
      $('dashboardPulseCopy').textContent = 'Search any product to compare current retailer offers, landed prices, and availability.';
      $('dashboardActivity').textContent = `${data.sources.length} live source${data.sources.length === 1 ? '' : 's'} connected`;
    }
  } catch { $('liveStatus').textContent = 'Service unavailable'; }
}

window.addEventListener('focus', () => loadCapabilities());

$('searchForm').addEventListener('submit', event => { event.preventDefault(); search(); });
$('accountBtn').addEventListener('click', event => {
  event.stopPropagation();
  const opening = $('accountMenu').hidden;
  $('accountMenu').hidden = !opening;
  $('accountBtn').setAttribute('aria-expanded', String(opening));
});
$('accountMenu').addEventListener('click', event => event.stopPropagation());
document.addEventListener('click', closeAccountMenu);
$('menuSignIn').addEventListener('click', () => openAuth('login'));
$('menuCreateAccount').addEventListener('click', () => openAuth('register'));
$('menuSignOut').addEventListener('click', () => { clearSession(); closeAccountMenu(); showToast('Signed out securely.'); });
$('closeAuth').addEventListener('click', () => $('authDialog').close());
$('authModeBtn').addEventListener('click', () => { state.authMode = state.authMode === 'login' ? 'register' : 'login'; updateAuthMode(); });
$('forgotPasswordBtn').addEventListener('click', () => { $('authDialog').close(); $('recoveryDialog').showModal(); });
$('backToSignIn').addEventListener('click', () => setTimeout(() => openAuth('login'), 0));
$('togglePassword').addEventListener('click', () => {
  const showing = $('passwordInput').type === 'text';
  $('passwordInput').type = showing ? 'password' : 'text';
  $('togglePassword').textContent = showing ? '◉' : '⊘';
  $('togglePassword').setAttribute('aria-label', showing ? 'Show password' : 'Hide password');
});
$('authForm').addEventListener('submit', event => { event.preventDefault(); $('authError').textContent = ''; submitAuth().catch(error => $('authError').textContent = error.message); });
$('alertBtn').addEventListener('click', () => addAlert().catch(error => showToast(error.message, true)));
updateAccountUi(); loadCapabilities(); if (state.token) loadAlerts().catch(clearSession);
