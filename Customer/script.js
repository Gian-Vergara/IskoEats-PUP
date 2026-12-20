const vendors = [];
const foods = [];
let menuLoadState = 'loading';

function addVendor(v) { vendors.push(v); renderAll(); }
function addFood(f)   { foods.push(f);   renderAll(); }
function setData(d) {
  if (!d || !Array.isArray(d.vendors) || !Array.isArray(d.foods)) {
    throw new TypeError('The live menu response is invalid.');
  }
  const savedVendors = d.vendors.map(v => ({
    id: 'db-vendor-' + v.id,
    apiId: Number(v.id),
    name: v.stallName || 'Food stall',
    stallName: v.stallName,
    desc: '',
    hours: '',
    isOpen: true,
    gcash: v.gcashNumber || '',
    mapX: Number.isFinite(v.mapX) ? v.mapX : null,
    mapY: Number.isFinite(v.mapY) ? v.mapY : null
  }));
  const savedFoods = d.foods.map(f => ({
    id: 'db-food-' + f.id,
    apiId: Number(f.id),
    apiVendorId: Number(f.vendorId),
    name: f.name,
    desc: f.desc,
    price: Number(f.price),
    rating: 0,
    stall: 'db-vendor-' + f.vendorId,
    stock: f.stock,
    image: f.image,
    allergens: f.allergens,
    diet: [
      ...(f.halal ? ['Halal'] : []),
      ...(f.vegan ? ['Vegan-friendly'] : [])
    ],
    on: f.on
  }));
  vendors.splice(0, vendors.length, ...savedVendors);
  foods.splice(0, foods.length, ...savedFoods);
  menuLoadState = 'ready';
  renderAll();
}
function setOrderStatus(no, status) {
  const o = orders.find(x => x.no === no); if (!o) return;
  o.status = status; saveState(); renderOrders();
  if (status === 2) toast('Order ' + no + ' is ready for pickup!');
}
window.IskoEats = { addVendor, addFood, setData, setOrderStatus, setCustomer, loadOrders, refreshAccount, vendors, foods };

const API_BASE_URL = window.ISKOEATS_API_BASE || 'http://127.0.0.1:8080/api';
const VENDOR_API = API_BASE_URL + '/menu';
async function syncFromVendor() {
  try {
    const response = await fetch(VENDOR_API, { headers: { Accept: 'application/json' } });
    if (!response.ok) throw new Error('The server returned HTTP ' + response.status + '.');
    setData(await response.json());
    validateCart();
  } catch (error) {
    console.error('Unable to load the live food menu.', error);
    menuLoadState = 'error';
    renderAll();
    toast('Unable to load the live menu. Please try again later.');
  }
}
syncFromVendor();

let customerName = '';
let cart = {};
let sortMode = 'asc';
let stallFilter = null;
let paymentStep = false;
let orderFilter = 'all';
let proofs = {};
let currentPage = 'map';
let orderLoadPromise = null;
let accountDeletionAt = null;
let displayedDeletionNoticeFor = null;
let pendingRefundVendorId = null;
function setCustomer(account) {
  if (!account || account.role !== 'CUSTOMER' || typeof account.name !== 'string' || !account.name.trim()) {
    throw new TypeError('The signed-in customer account is invalid.');
  }
  customerName = account.name.trim();
  $('customerName').textContent = customerName;
  updateAccountDeletionNotice(account.deletionScheduledAt || null);
}
function updateAccountDeletionNotice(scheduledAt) {
  accountDeletionAt = scheduledAt;
  const banner = $('accountDeletionBanner');
  const overlay = $('accountDeletionModal');
  banner.classList.toggle('hidden', !scheduledAt);
  if (!scheduledAt) {
    displayedDeletionNoticeFor = null;
    overlay.classList.add('hidden');
    overlay.setAttribute('aria-hidden', 'true');
    document.querySelectorAll('.tab').forEach(tab => tab.classList.remove('hidden'));
    ['menuAllergens', 'menuHelp', 'menuReport'].forEach(id => $(id).classList.remove('hidden'));
    return;
  }
  const when = new Date(scheduledAt);
  if (Number.isNaN(when.getTime())) {
    throw new TypeError('The account deletion schedule is invalid.');
  }
  $('accountDeletionMessage').textContent =
    'Complete your active transactions. Permanent deletion is scheduled for ' +
    when.toLocaleString() +
    ' (24 hours after deactivation). If active orders remain then, deletion will wait until they are resolved.';
  document.querySelectorAll('.tab').forEach(tab => {
    tab.classList.toggle('hidden', tab.dataset.page !== 'orders');
  });
  ['menuAllergens', 'menuHelp', 'menuReport'].forEach(id => $(id).classList.add('hidden'));
  if (displayedDeletionNoticeFor !== scheduledAt) {
    displayedDeletionNoticeFor = scheduledAt;
    document.querySelectorAll('.modal').forEach(modal => modal.classList.add('hidden'));
    closePopups();
    overlay.classList.remove('hidden');
    overlay.setAttribute('aria-hidden', 'false');
    $('accountDeletionClose').focus();
  }
  if (currentPage !== 'orders') showPage('orders');
}
async function refreshAccount() {
  setCustomer(await IskoEatsAuth.api('/auth/me'));
}
async function loadOrders() {
  if (orderLoadPromise) return orderLoadPromise;
  orderLoadPromise = (async function() {
    const savedOrders = await IskoEatsAuth.api('/customer/orders');
    if (!Array.isArray(savedOrders)) {
      throw new TypeError('The customer order response is invalid.');
    }
    orders.splice(0, orders.length, ...savedOrders.map(mapOrderResponse));
    renderOrders();
  })();
  try {
    return await orderLoadPromise;
  } finally {
    orderLoadPromise = null;
  }
}
function mapOrderResponse(order) {
  return {
    id: Number(order.id),
    no: 'IE-' + order.id,
    date: fmtDate(order.createdAt),
    pickupAt: order.pickupAt,
    status: order.status,
    vendorId: Number(order.vendorId),
    vendorName: order.vendorName,
    items: order.items.map(item => ({
      foodId: Number(item.foodId),
      name: item.foodName,
      price: Number(item.unitPrice),
      qty: Number(item.quantity),
      vendorName: order.vendorName
    }))
  };
}

/* diet on each food = the other restrictions it meets, e.g. diet: ['Halal', 'Vegan-friendly'] */
let myRestrictions = [];
try { myRestrictions = JSON.parse(localStorage.getItem('restrictions') || '[]'); } catch (e) {}
let myAllergens = [];
try { myAllergens = JSON.parse(localStorage.getItem('allergens') || '[]'); } catch (e) {}

let toastTimer;
function toast(msg) {
  const t = $('toast'); t.textContent = msg; t.classList.add('show');
  clearTimeout(toastTimer); toastTimer = setTimeout(() => t.classList.remove('show'), 2200);
}
function saveState() { try { localStorage.setItem('iskoCart', JSON.stringify(cart)); } catch (e) {} }
function setBg() {
  const blurred = currentPage === 'cart' || (currentPage === 'menu' && stallFilter);
  /* red blur background on the Map and Orders pages */
  document.body.className = blurred ? 'bg-normal' : (currentPage === 'orders' || currentPage === 'map') ? 'bg-red' : '';
}

const orders = [];

try { localStorage.removeItem('iskoOrders2'); } catch (e) {}
try { localStorage.removeItem('iskoCart'); } catch (e) {} /* the cart starts empty every time the page opens */

const $ = id => document.getElementById(id);
const food = id => foods.find(f => String(f.id) === String(id));
const vendor = id => vendors.find(v => String(v.id) === String(id));
const peso = n => '₱' + n;
const canOrder = f => f.on !== false && f.stock > 0 && vendor(f.stall) && vendor(f.stall).isOpen;
const cartTotal = () => Object.keys(cart).reduce((s, id) => s + food(id).price * cart[id], 0);
const escHtml = value => String(value == null ? '' : value)
  .replace(/&/g, '&amp;')
  .replace(/</g, '&lt;')
  .replace(/>/g, '&gt;')
  .replace(/"/g, '&quot;')
  .replace(/'/g, '&#39;');
const jsStringArg = value => JSON.stringify(String(value)).replace(/"/g, '&quot;');
const stallLabel = id => {
  const stall = vendor(id);
  return stall
    ? (stall.stallName ? escHtml(stall.stallName) : escHtml(id) + ' ' + escHtml(stall.name))
    : escHtml(id);
};
const cartCount = () => Object.values(cart).reduce((a, b) => a + b, 0);

function showPage(name) {
  if (accountDeletionAt && name !== 'orders') name = 'orders';
  currentPage = name;
  setBg();
  window.scrollTo(0, 0);
  document.querySelectorAll('.page').forEach(p => p.classList.add('hidden'));
  $('page-' + name).classList.remove('hidden');
  document.querySelectorAll('.tab').forEach(t => t.classList.toggle('active', t.dataset.page === name));
  if (name === 'menu' && !stallFilter) renderMenu();
  if (name === 'cart') { paymentStep = false; renderCart(); }
  if (name === 'orders') renderOrders();
  closePopups();
  updateBar();
}
function closeAccountDeletionModal() {
  $('accountDeletionModal').classList.add('hidden');
  $('accountDeletionModal').setAttribute('aria-hidden', 'true');
  $('accountDeletionBanner').focus();
}
$('accountDeletionBanner').addEventListener('click', () => {
  $('accountDeletionModal').classList.remove('hidden');
  $('accountDeletionModal').setAttribute('aria-hidden', 'false');
  $('accountDeletionClose').focus();
});
$('accountDeletionClose').addEventListener('click', closeAccountDeletionModal);
$('accountDeletionModal').addEventListener('click', event => {
  if (event.target === $('accountDeletionModal')) closeAccountDeletionModal();
});
document.addEventListener('keydown', event => {
  if (event.key === 'Escape' && !$('accountDeletionModal').classList.contains('hidden')) {
    closeAccountDeletionModal();
  }
});
document.querySelectorAll('.tab').forEach(t => t.onclick = () => {
  if (t.dataset.page === 'menu') stallFilter = null;
  showPage(t.dataset.page);
});

function closePopups() {
  $('burgerMenu').classList.add('hidden');
  $('burgerIcon').classList.remove('hidden');
  $('burgerX').classList.add('hidden');
  $('orderFilterMenu').classList.add('hidden');
  $('sortMenu').classList.add('hidden');
}
$('burgerBtn').onclick = e => {
  e.stopPropagation();
  const open = $('burgerMenu').classList.contains('hidden');
  closePopups();
  if (open) {
    $('burgerMenu').classList.remove('hidden');
    $('burgerIcon').classList.add('hidden');
    $('burgerX').classList.remove('hidden');
  }
};
$('menuHelp').onclick = () => {
  window.open('https://mail.google.com/mail/u/0/?fs=1&to=IskoEatsPH@gmail.com&tf=cm', '_blank');
  closePopups();
};
$('menuLogout').onclick = () => {
  IskoEatsAuth.logout().catch(error => toast(error.message || 'Unable to log out.'));
};
document.addEventListener('click', e => {
  if (!e.target.closest('.burger-menu,.select-menu')) closePopups();
});
document.addEventListener('contextmenu', e => { if (e.target.tagName === 'IMG') e.preventDefault(); });
document.addEventListener('dragstart', e => e.preventDefault());
document.addEventListener('keydown', e => { if (e.key === 'Escape') { closePopups(); $('allergenModal').classList.add('hidden'); $('reportModal').classList.add('hidden'); $('termsModal').classList.add('hidden'); } });
$('allergenModal').addEventListener('click', e => { if (e.target === $('allergenModal')) $('allergenModal').classList.add('hidden'); });

const allergenNames = ['Peanuts', 'Tree nuts', 'Milk', 'Egg', 'Wheat', 'Soy', 'Fish', 'Shellfish', 'Honey', 'Mushroom', 'Corn', 'Coconut', 'Chocolate'];
const restrictionNames = ['Halal', 'Vegan-friendly'];
$('menuAllergens').onclick = () => {
  $('allergenList').innerHTML = allergenNames.map(a =>
    `<label><input type="checkbox" value="${a}" ${myAllergens.includes(a) ? 'checked' : ''}> ${a}</label>`).join('');
  $('restrictionList').innerHTML = restrictionNames.map(a =>
    `<label><input type="checkbox" value="${a}" ${myRestrictions.includes(a) ? 'checked' : ''}> ${a}</label>`).join('');
  $('allergenModal').classList.remove('hidden');
  closePopups();
};
$('allergenClose').onclick = () => $('allergenModal').classList.add('hidden');
$('allergenSave').onclick = () => {
  myAllergens = [...document.querySelectorAll('#allergenList input:checked')].map(i => i.value);
  myRestrictions = [...document.querySelectorAll('#restrictionList input:checked')].map(i => i.value);
  try { localStorage.setItem('allergens', JSON.stringify(myAllergens)); localStorage.setItem('restrictions', JSON.stringify(myRestrictions)); } catch (e) {}
  $('allergenModal').classList.add('hidden');
  toast(myAllergens.length || myRestrictions.length ? 'Food restrictions saved' : 'Saved: nothing to avoid');
  renderMenu();
};

function renderMap() {
  const wrap = $('mapWrap');
  wrap.querySelectorAll('.hotspot, .map-empty-message').forEach(element => element.remove());
  const mappedVendors = vendors.filter(v =>
    Number.isFinite(v.mapX) && Number.isFinite(v.mapY)
  );
  mappedVendors.forEach(v => {
    const h = document.createElement('div');
    h.className = 'hotspot';
    h.style.left = v.mapX + '%';
    h.style.top = v.mapY + '%';
    h.innerHTML = `<span class="label">${escHtml(v.name).toUpperCase()}</span>`;
    h.onclick = () => {
      wrap.querySelectorAll('.hotspot').forEach(x => x.classList.remove('show'));
      h.classList.add('show');
      setTimeout(() => { h.classList.remove('show'); stallFilter = v.id; renderMenu(); showPage('menu'); }, 700);
    };
    wrap.appendChild(h);
  });

  if (mappedVendors.length === 0) {
    const message = document.createElement('p');
    message.className = 'map-empty-message';
    message.textContent = menuLoadState === 'loading'
      ? 'Loading verified vendors...'
      : menuLoadState === 'error'
        ? 'Vendor locations are unavailable right now.'
        : vendors.length
          ? 'Verified vendor locations have not been assigned yet.'
          : 'No verified vendors are available yet.';
    wrap.appendChild(message);
  }
}

/* ===== SEND REPORT (to admin) ===== */
/* this is the 4000 character limit of the report message, with a live counter */
const MAX_REPORT_CHARS = 4000;
function updateReportCount() { $('reportCount').textContent = $('reportMsg').value.length + ' / ' + MAX_REPORT_CHARS; }
$('reportMsg').addEventListener('input', () => {
  if ($('reportMsg').value.length > MAX_REPORT_CHARS) $('reportMsg').value = $('reportMsg').value.slice(0, MAX_REPORT_CHARS);   /* also cuts pasted text */
  updateReportCount();
});
function openReport() { $('reportMsg').value = ''; updateReportCount(); $('reportModal').classList.remove('hidden'); closePopups(); }
$('menuReport').onclick = openReport;
$('reportModal').addEventListener('click', e => { if (e.target === $('reportModal')) $('reportModal').classList.add('hidden'); });
$('reportClose').onclick = () => $('reportModal').classList.add('hidden');
$('reportSend').onclick = () => {
  const msg = $('reportMsg').value.trim(), type = $('reportType').value;
  if (!msg) { toast('Please write your report first'); return; }
  const btn = $('reportSend');
  btn.disabled = true; btn.textContent = 'Sending...';
  IskoEatsAuth.api('/reports', {
    method: 'POST',
    body: { type, message: msg }
  })
    .then(() => { $('reportModal').classList.add('hidden'); $('reportMsg').value = ''; updateReportCount(); toast('Report sent to the admin'); })
    .catch(error => toast('Could not send the report: ' + error.message))
    .finally(() => { btn.disabled = false; btn.textContent = 'Send'; });
};

/* search + sort (by price) */
$('menuSearch').oninput = renderMenu;
$('sortBtn').onclick = e => { e.stopPropagation(); $('sortMenu').classList.toggle('hidden'); };
$('sortMenu').querySelectorAll('button').forEach(btn => btn.onclick = () => {
  sortMode = btn.dataset.s;
  $('sortMenu').querySelectorAll('button').forEach(x => x.classList.toggle('active', x === btn));
  $('sortMenu').classList.add('hidden');
  renderMenu();
});

function renderMenu() {
  const b = $('stallBanner'), v = vendor(stallFilter);
  b.classList.toggle('hidden', !v);
  $('menuTitle').classList.toggle('hidden', !!v);
  if (v) b.innerHTML = `<span class="badge ${v.isOpen ? 'open' : 'closed'}">${v.isOpen ? 'Open' : 'Closed'}</span>
    <h2>${escHtml(v.name).toUpperCase()}</h2><p>${escHtml(v.desc)}<br>Open: ${escHtml(v.hours)}</p>`;

  let list = foods.filter(f => !stallFilter || String(f.stall) === String(stallFilter));
  const q = $('menuSearch').value.trim().toLowerCase();
  if (q) list = list.filter(f => (f.name + ' ' + f.desc + ' ' + ((vendor(f.stall) || {}).name || '')).toLowerCase().includes(q));

  /* 'avail' = foods you can order now come first (then the unavailable ones), cheapest first inside each group */
  list.sort((a, c) => sortMode === 'avail' ? (Number(!!canOrder(c)) - Number(!!canOrder(a))) || (a.price - c.price)
    : sortMode === 'asc' ? a.price - c.price : c.price - a.price);

  const emptyMessage = menuLoadState === 'loading'
    ? 'Loading the verified menu...'
    : menuLoadState === 'error'
      ? 'The menu is unavailable right now.'
      : foods.length === 0
        ? 'No verified vendors have published food yet.'
        : 'No food matches your search.';
  $('foodList').innerHTML = list.length
    ? list.map(foodCard).join('')
    : `<div class="empty">${emptyMessage}</div>`;
  setBg();
}
function foodCard(f) {
  const v = vendor(f.stall) || { name: '', isOpen: false };
  const ok = canOrder(f);
  const bad = f.allergens.filter(a => myAllergens.includes(a));
  const unmet = myRestrictions.filter(r => !(f.diet || []).includes(r));
  const foodId = jsStringArg(f.id);
  return `<div class="card ${ok ? '' : 'unavailable'}">
    <div class="pic"><img class="food" src="${escHtml(f.image)}" alt="">
      </div>
    <div class="info">
      <div class="top-row"><h4>${escHtml(f.name)}</h4>
        <span class="badges"><span class="badge ${v.isOpen ? 'open' : 'closed'}">${v.isOpen ? 'Open' : 'Closed'}</span>
        <span class="badge ${f.stock > 0 ? 'left' : 'out'}">${f.stock} Left</span></span></div>
      <p class="desc">${escHtml(f.desc)}</p>
      <p class="stall">Stall: ${stallLabel(f.stall)}</p>
      ${bad.length || unmet.length ? `<div class="caution"><img src="assets/icon_warning.png" alt=""><span>${[bad.length ? 'Contains ' + bad.map(escHtml).join(', ') : '', unmet.length ? 'Not ' + unmet.map(escHtml).join(', ') : ''].filter(Boolean).join(' · ')}</span></div>` : ''}
      <div class="bottom-row"><span class="price">${peso(f.price)}</span>
        ${cart[f.id] ? `<span class="incart">In cart: ${cart[f.id]}</span>` : ''}
        <!-- ICON_ADDTOCART button: disabled when sold out, closed, or the cart already holds all the stock -->
        <button class="add-btn" onclick="addToCart(${foodId})" ${ok && (cart[f.id] || 0) < f.stock ? '' : 'disabled'}>
          <img src="assets/icon_addtocart.png" alt=""></button></div>
    </div></div>`;
}

function addToCart(id) {
  const f = food(id);
  if (canOrder(f) && (cart[id] || 0) < f.stock) { cart[id] = (cart[id] || 0) + 1; toast('Added ' + f.name); }
  else toast('Only ' + f.stock + ' available');
  saveState(); renderMenu(); updateBar();
}
function changeQty(id, d) {
  const f = food(id), n = (cart[id] || 0) + d;
  if (n > f.stock) { toast('Only ' + f.stock + ' available'); return; }
  if (n <= 0) delete cart[id]; else cart[id] = n;
  saveState(); renderCart(); updateBar();
}
function updateBar() {
  const n = cartCount();
  const onMenu = !$('page-menu').classList.contains('hidden');
  $('checkoutBar').classList.toggle('hidden', !(n > 0 && onMenu));
  document.documentElement.classList.toggle('has-bar', n > 0 && onMenu);
  $('cartCount').textContent = n;
  $('tabBadge').textContent = n; $('tabBadge').classList.toggle('hidden', n === 0);
  $('barItems').textContent = n + ' items';
  $('barTotal').textContent = peso(cartTotal());
}
$('checkoutBtn').onclick = () => showPage('cart');

function makeOrderNo(d) {
  const hour12 = d.getHours() % 12 || 12;
  const hhmm = String(hour12) + String(d.getMinutes()).padStart(2, '0');
  const nameParts = customerName.trim().split(/\s+/).filter(Boolean);
  const initials = nameParts.length
    ? nameParts[0][0] + nameParts[nameParts.length - 1][0]
    : 'CU';
  return initials.toUpperCase() + d.getDate() + '-' + hhmm;
}

function renderCart() {
  const ids = Object.keys(cart);
  if (!ids.length) { $('cartArea').innerHTML = '<div class="empty">Your cart is empty.<br><button class="btn" onclick="stallFilter=null;showPage(\'menu\')">Browse the menu</button></div>'; return; }
  paymentStep ? renderPayment(ids) : renderSummary(ids);
}
/* the DATE of the order can be changed (e.g. order for tomorrow); past dates are not allowed.
   Pick-up times are only from 8:00 AM to 7:00 PM, every 30 minutes. */
const p2 = n => String(n).padStart(2, '0');
function dateStr(d) { return d.getFullYear() + '-' + p2(d.getMonth() + 1) + '-' + p2(d.getDate()); }
const TIME_SLOTS = (() => { const a = []; for (let h = 8; h <= 19; h++) { a.push(p2(h) + ':00'); if (h < 19) a.push(p2(h) + ':30'); } return a; })();
function slotsFor(day) {
  const now = new Date();
  if (day !== dateStr(now)) return TIME_SLOTS;
  const cur = p2(now.getHours()) + ':' + p2(now.getMinutes());
  return TIME_SLOTS.filter(t => t >= cur);
}
function fmtSlot(t) { const h = +t.slice(0, 2); return (h % 12 || 12) + ':' + t.slice(3) + ' ' + (h < 12 ? 'AM' : 'PM'); }
function fmtDate(v) {
  return new Date(v).toLocaleString('en-US', { month: 'short', day: 'numeric', year: 'numeric', hour: 'numeric', minute: '2-digit' });
}
/* makes sure orderDate / orderTime are valid (not in the past, inside 8 AM - 7 PM) */
function fixOrderDate() {
  const now = new Date(); let day = window.orderDate;
  if (!day || day < dateStr(now)) day = dateStr(now);
  if (!slotsFor(day).length) { const t = new Date(now); t.setDate(t.getDate() + 1); day = dateStr(t); }  /* stalls closed for today: use tomorrow */
  window.orderDate = day;
  const slots = slotsFor(day);
  if (!slots.includes(window.orderTime)) window.orderTime = slots[0];
}
function timeOptionsHtml() {
  return slotsFor(window.orderDate).map(t => `<option value="${t}" ${t === window.orderTime ? 'selected' : ''}>${fmtSlot(t)}</option>`).join('');
}
function setOrderDate(v) {
  const before = v;
  window.orderDate = v;
  fixOrderDate();
  if (window.orderDate !== before) toast('Pick a date from today onwards. Pick-up is 8:00 AM to 7:00 PM.');
  $('orderDate').value = window.orderDate;
  $('orderTime').innerHTML = timeOptionsHtml();
}
function setOrderTime(v) { window.orderTime = v; }
function renderSummary(ids) {
  const now = new Date();
  window.orderNo = makeOrderNo(now);
  fixOrderDate();
  const minDate = dateStr(now);
  $('cartArea').innerHTML = `<div class="paper"><h2>Order Summary</h2><p class="sub">ISKOEATS PRE-ORDER</p><hr>
    <div class="row"><span>ORDER NO.</span><span>${window.orderNo}</span></div>
    <div class="row date-row"><span>DATE</span><span class="date-pick"><input type="date" id="orderDate" class="date-input" value="${window.orderDate}" min="${minDate}" onchange="setOrderDate(this.value)"><select id="orderTime" class="date-input" onchange="setOrderTime(this.value)">${timeOptionsHtml()}</select></span></div>
    <div class="row"><span>CUSTOMER NAME</span><span>${customerName}</span></div><hr>
    <table class="t"><tr><th>ITEMS</th><th>STALL</th><th class="c">QUANTITY</th><th class="r">AMOUNT</th></tr>
    ${ids.map(id => { const f = food(id);
      return `<tr><td>${escHtml(f.name)}</td><td>${stallLabel(f.stall)}</td>
      <td class="c"><span class="qty"><button onclick="changeQty(${jsStringArg(id)},-1)">-</button><span>${cart[id]}</span>
      <!-- the + button is disabled when the quantity reached the available stock -->
      <button onclick="changeQty(${jsStringArg(id)},1)" ${cart[id] >= f.stock ? 'disabled' : ''}>+</button></span></td>
      <td class="r">${peso(f.price * cart[id])}</td></tr>`; }).join('')}</table><hr>
    <div class="row"><span>Total Item</span><span>${cartCount()}</span></div><hr>
    <div class="row total"><span>TOTAL PRICE</span><span>${peso(cartTotal())}</span></div><hr>
    <div class="row"><span>Mode of Payment</span><span>Gcash</span></div>
    <button class="btn right" onclick="startPayment()">Place Order</button></div>`;
}
function validateCart() {
  let changed = false;
  Object.keys(cart).forEach(id => {
    const f = food(id);
    if (!f || !canOrder(f)) { delete cart[id]; changed = true; }
    else if (cart[id] > f.stock) { cart[id] = f.stock; changed = true; }
  });
  if (changed) { toast('Your cart was updated because some items changed.'); saveState(); updateBar(); }
  return Object.keys(cart).length > 0;
}
function startPayment() {
  if (!validateCart()) { renderCart(); return; }
  paymentStep = true; proofs = {}; renderCart();
}
function renderPayment(ids) {
  const byStall = {};
  ids.forEach(id => { const f = food(id); byStall[f.stall] = (byStall[f.stall] || 0) + f.price * cart[id]; });
  const stalls = Object.keys(byStall);
  const missingGcash = stalls.some(stallId => !/^09\d{9}$/.test(vendor(stallId).gcash));
  $('cartArea').innerHTML = `<div class="paper"><h2>E-Payment</h2><hr>
    <table class="t"><tr><th>STALL</th><th>GCASH NUMBER</th><th class="r">AMOUNT</th></tr>
    ${stalls.map(s => `<tr><td>${stallLabel(s)}</td><td>${escHtml(vendor(s).gcash || 'Not set')}</td><td class="r">${peso(byStall[s])}</td></tr>`).join('')}</table><hr>
    <div class="row total"><span>TOTAL PRICE</span><span>${peso(cartTotal())}</span></div><hr>
    <b>UPLOAD SCREENSHOT</b><p style="font-size:13px">Send each amount to the number above, then attach your proof of payment (max 2.5 MB per image).</p>
    ${missingGcash ? '<p class="terms-note">You cannot place this order until every vendor has saved a valid GCash number.</p>' : ''}
    ${stalls.map(s => `<div class="upload-row"><div><b>${stallLabel(s)}</b><br>${proofs[s] ? `<img class="thumb" src="${proofs[s].url}" alt="">${escHtml(proofs[s].name.slice(0, 18))}` : 'Required'}</div>
      <!-- this is the ICON_UPLOAD button (a hidden file input sits on top of it) -->
      <label class="upload-btn ${proofs[s] ? 'done' : ''}"><img src="assets/icon_upload.png" alt="">
      <input type="file" accept=".jpg,.jpeg,.png,.webp,image/jpeg,image/png,image/webp" onchange="setProof(${jsStringArg(s)},this)"></label></div>`).join('')}
    <!-- the full payment terms open in a pop-up (see termsModal in index.html) -->
    <p class="terms-note">Before completing your order, please read the <button type="button" class="link-btn" onclick="openTerms()">Payment Terms and Reminders</button>. They explain how payments, verification and pickup work, and what happens to orders we can't verify.</p>
    <label class="terms"><input type="checkbox" id="agree" onchange="checkComplete()"> <span>I confirm that I have read, understood, and agreed to the terms and conditions of the Payment Terms and Reminders.</span></label>
    <button id="completeBtn" class="btn right" onclick="completeOrder()" disabled>Complete</button></div>`;
  window.needStalls = stalls;
}
function openTerms() { $('termsModal').classList.remove('hidden'); }
$('termsClose').onclick = () => $('termsModal').classList.add('hidden');
$('termsModal').addEventListener('click', e => { if (e.target === $('termsModal')) $('termsModal').classList.add('hidden'); });
const MAX_PROOF_BYTES = 2_621_440;
function setProof(stall, input) {
  const file = input.files[0];
  if (!file) return;
  if (file.size > MAX_PROOF_BYTES) { input.value = ''; toast('Picture is too big (max 2.5 MB)'); return; }
  if (!/^image\/(jpeg|png|webp)$/.test(file.type)) {
    input.value = '';
    toast('Use a JPG, PNG or WEBP image.');
    return;
  }
  if (proofs[stall]) URL.revokeObjectURL(proofs[stall].url);
  proofs[stall] = { file, name: file.name, url: URL.createObjectURL(file) };
  renderPayment(Object.keys(cart));
}
function checkComplete() {
  const ok = window.needStalls.every(s => proofs[s] && /^09\d{9}$/.test(vendor(s).gcash)) && $('agree').checked;
  $('completeBtn').disabled = !ok;
}
async function completeOrder() {
  if (accountDeletionAt) {
    toast('This account is deactivated and cannot place new orders.');
    return;
  }
  if (!validateCart()) { paymentStep = false; renderCart(); return; }
  const button = $('completeBtn');
  button.disabled = true;
  button.textContent = 'Uploading...';
  try {
    const stalls = window.needStalls;
    const request = {
      pickupAt: window.orderDate + 'T' + window.orderTime + ':00',
      orders: stalls.map(stallId => ({
        vendorId: vendor(stallId).apiId,
        items: Object.keys(cart)
          .filter(id => String(food(id).stall) === String(stallId))
          .map(id => ({ foodId: food(id).apiId, quantity: cart[id] }))
      }))
    };
    const formData = new FormData();
    formData.append('request', new Blob([JSON.stringify(request)], { type: 'application/json' }));
    stalls.forEach(stallId => formData.append('proofs', proofs[stallId].file, proofs[stallId].name));
    const createdOrders = await IskoEatsAuth.api('/customer/orders', { method: 'POST', body: formData });
    if (!Array.isArray(createdOrders)) throw new TypeError('The order response is invalid.');
    orders.splice(0, orders.length, ...createdOrders.map(mapOrderResponse));
    Object.values(proofs).forEach(proof => URL.revokeObjectURL(proof.url));
    cart = {};
    proofs = {};
    window.orderNo = null;
    window.orderDate = null;
    window.orderTime = null;
    paymentStep = false;
    saveState();
    await syncFromVendor();
    toast('Order placed! The vendor can now review your GCash proof.');
    showPage('orders');
  } catch (error) {
    console.error('Unable to place customer order.', error);
    if (error.code === 'stock-unavailable' && Number.isSafeInteger(error.vendorId)) {
      button.disabled = false;
      button.textContent = 'Complete';
      openRefundRequest(error.vendorId);
      return;
    }
    toast(error.message || 'Unable to place the order. Please try again.');
    button.disabled = false;
    button.textContent = 'Complete';
  }
}
const _rp = renderPayment; renderPayment = function (ids) { _rp(ids); checkComplete(); };

function openRefundRequest(vendorId) {
  const stall = vendors.find(item => item.apiId === vendorId);
  if (!stall) {
    toast('The unavailable stall could not be identified. Please contact support.');
    return;
  }
  pendingRefundVendorId = vendorId;
  $('refundIntro').textContent =
    'The selected food is no longer available at ' + stall.stallName +
    '. Send your GCash details to the stall to request a refund.';
  $('refundFormPanel').classList.remove('hidden');
  $('refundSuccessPanel').classList.add('hidden');
  $('refundGcashNumber').value = '';
  $('refundReferenceNumber').value = '';
  $('refundGcashName').value = '';
  $('refundMessage').value = '';
  $('refundModal').classList.remove('hidden');
  $('refundGcashNumber').focus();
}

$('refundForm').addEventListener('submit', async event => {
  event.preventDefault();
  if (!pendingRefundVendorId) {
    toast('The refund request is missing its stall. Please contact support.');
    return;
  }
  const button = $('refundSend');
  button.disabled = true;
  button.textContent = 'Sending...';
  try {
    const request = await IskoEatsAuth.api('/customer/refund-requests', {
      method: 'POST',
      body: {
        vendorId: pendingRefundVendorId,
        gcashNumber: $('refundGcashNumber').value.trim(),
        referenceNumber: $('refundReferenceNumber').value.trim(),
        gcashName: $('refundGcashName').value.trim(),
        message: $('refundMessage').value.trim()
      }
    });
    if (!request || !Number.isSafeInteger(request.id)) {
      throw new TypeError('The refund request response is invalid.');
    }
    const stall = vendors.find(item => item.apiId === pendingRefundVendorId);
    $('refundConfirmationStall').textContent = stall ? stall.stallName : 'Food stall';
    $('refundConfirmationId').textContent = 'IE-R' + request.id;
    $('refundConfirmationNumber').textContent = request.gcashNumber;
    $('refundConfirmationReference').textContent = request.referenceNumber;
    $('refundFormPanel').classList.add('hidden');
    $('refundSuccessPanel').classList.remove('hidden');
    Object.values(proofs).forEach(proof => URL.revokeObjectURL(proof.url));
    proofs = {};
    cart = {};
    paymentStep = false;
    saveState();
    updateBar();
  } catch (error) {
    toast(error.message || 'Unable to send the refund request. Please try again.');
  } finally {
    button.disabled = false;
    button.textContent = 'Ask for a refund';
  }
});
$('refundDone').onclick = () => {
  $('refundModal').classList.add('hidden');
  pendingRefundVendorId = null;
  showPage('cart');
};

function renderOrders() {
  const statusIndex = { PENDING: 0, PREPARING: 1, READY: 2, COMPLETED: 3, CANCELLED: 3 };
  const list = orders.filter(o => orderFilter === 'all' || (orderFilter === 'active'
    ? o.status !== 'COMPLETED' && o.status !== 'CANCELLED'
    : o.status === 'COMPLETED' || o.status === 'CANCELLED'));
  const steps = ['Pending', 'Preparing', 'Ready', 'Completed'];
  $('orderList').innerHTML = list.length ? list.map(o => {
    const cancelled = o.status === 'CANCELLED';
    const index = statusIndex[o.status] == null ? 0 : statusIndex[o.status];
    const progress = cancelled ? 0 : index;
    const total = o.items.reduce((sum, item) => sum + item.price * item.qty, 0);
    const done = o.status === 'COMPLETED' || cancelled;
    return `<div class="order ${done ? 'past' : ''}"><h3>${o.no}</h3><div class="date">${escHtml(o.date)}</div>
      <table class="t"><tr><th>ITEMS</th><th>STALL</th><th class="c">QUANTITY</th><th class="r">AMOUNT</th></tr>
      ${o.items.map(item => `<tr><td>${escHtml(item.name)}</td><td>${escHtml(item.vendorName)}</td><td class="c">${item.qty}</td><td class="r">${peso(item.price * item.qty)}</td></tr>`).join('')}</table>
      <!-- progress tracker: the red line stops at the current status -->
      <div class="track"><div class="fill" style="width:${progress * 25}%"></div>
      ${steps.map((s, n) => `<div class="step ${!cancelled && n <= index ? 'on' : ''}"><i></i>${s}</div>`).join('')}</div>
      <div class="date">Status: ${cancelled ? 'Cancelled' : steps[index]}</div><hr style="border:0;border-top:1px solid #aaa">
      <div class="row total"><span>TOTAL PRICE</span><span>${peso(total)}</span></div><hr style="border:0;border-top:1px solid #aaa">
      <div class="row"><span>Mode of Payment</span><span>Gcash</span></div>
      ${o.status === 'READY' ? `<button class="btn right" onclick="receiveOrder(${o.id})">Order Received</button>` : ''}</div>`;
  }).join('') : '<div class="empty">No orders here yet.</div>';
}
async function receiveOrder(id) {
  try {
    await IskoEatsAuth.api('/customer/orders/' + encodeURIComponent(id) + '/received', { method: 'PUT' });
    const order = orders.find(item => item.id === id);
    if (order) order.status = 'COMPLETED';
    toast('Enjoy your meal!');
    renderOrders();
  } catch (error) {
    toast(error.message || 'Unable to update the order.');
  }
}

$('orderFilterBtn').onclick = e => { e.stopPropagation(); $('orderFilterMenu').classList.toggle('hidden'); };
$('orderFilterMenu').querySelectorAll('button').forEach(btn => btn.onclick = () => {
  orderFilter = btn.dataset.f;
  $('orderFilterLabel').textContent = btn.textContent;
  $('orderFilterMenu').querySelectorAll('button').forEach(x => x.classList.toggle('active', x === btn));
  $('orderFilterMenu').classList.add('hidden');
  renderOrders();
});

function renderAll() { renderMap(); renderMenu(); renderCart(); renderOrders(); updateBar(); }
$('customerName').textContent = customerName;
renderAll();
