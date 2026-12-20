const $ = id => document.getElementById(id);

/* ===== DATA ===== */
let MY_STALL = null;
/* Who is logged in: 'vendor' | 'admin' | 'customer'. Only vendor/admin can see History.
   NOTE: this only hides it in the UI; real protection must be enforced by the server. */
const ROLE = 'vendor';
const API_BASE_URL = window.ISKOEATS_API_BASE || 'http://127.0.0.1:8080/api';
/* The logged-in vendor. Your login/backend should fill this in (or call IskoEats.setVendor). */
const currentVendor = { firstName: '', middleName: '', lastName: '' };
const vendorFullName = () => [currentVendor.firstName, currentVendor.middleName, currentVendor.lastName].filter(Boolean).join(' ');
const canSeeHistory = ROLE === 'vendor' || ROLE === 'admin';
const changeLog = [];
const foodHistoryEntries = [];
const ALLERGENS = ['Peanuts', 'Tree nuts', 'Milk', 'Egg', 'Wheat', 'Soy', 'Fish', 'Shellfish', 'Honey', 'Mushroom', 'Corn', 'Coconut', 'Chocolate'];
const MAX_FOOD_STOCK = 9999;
function logChange(action, title, detail) {
  const time = new Date();
  changeLog.unshift({ action, title, detail, time, by: ROLE === 'admin' ? 'Admin' : vendorFullName() });
  if (!$('historyModal').classList.contains('hidden')) renderHistory();
}
const foods = [];   // starts empty; vendors add their own with the + button
const STEPS = ['Pending', 'Preparing', 'Ready', 'Completed'];
const orders = [];
let orderLoadPromise = null;
let orderLoadGeneration = 0;
let refundRequests = [];
let refundRequestLoadPromise = null;
let accountDeletionAt = null;
let displayedDeletionNoticeFor = null;
function renderVendorName() { $('vendorName').textContent = vendorFullName(); }
function setVendor(v) {
  if (Number.isSafeInteger(v.id)) MY_STALL = v.id;
  if (typeof v.name === 'string') {
    currentVendor.firstName = v.name;
    currentVendor.middleName = '';
    currentVendor.lastName = '';
  }
  if (typeof v.stallName === 'string') stall.name = v.stallName;
  stall.verified = v.status === 'verified';
  const verificationStatus = $('vendorVerificationStatus');
  verificationStatus.textContent = stall.verified
    ? 'Verified'
    : v.status === 'notverified' ? 'Not Verified' : 'Status unavailable';
  verificationStatus.classList.toggle('is-verified', stall.verified);
  verificationStatus.classList.toggle('is-not-verified', v.status === 'notverified');
  updateAccountDeletionNotice(v.deletionScheduledAt || null);
  renderVendorName();
  renderInfo();
  renderMenu();
}
function updateAccountDeletionNotice(scheduledAt) {
  accountDeletionAt = scheduledAt;
  const banner = $('accountDeletionBanner');
  const overlay = $('accountDeletionModal');
  const deactivated = Boolean(scheduledAt);
  banner.classList.toggle('hidden', !deactivated);
  document.querySelectorAll('.tab').forEach(tab => {
    tab.classList.toggle('hidden', deactivated && tab.dataset.page !== 'cart');
  });
  ['editStallBtn', 'editDocsBtn', 'resetOrdersBtn', 'menuReport', 'menuHelp'].forEach(id => {
    $(id).classList.toggle('hidden', deactivated);
  });
  if (!deactivated) {
    displayedDeletionNoticeFor = null;
    overlay.classList.add('hidden');
    overlay.setAttribute('aria-hidden', 'true');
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
  if (displayedDeletionNoticeFor !== scheduledAt) {
    displayedDeletionNoticeFor = scheduledAt;
    document.querySelectorAll('.modal').forEach(modal => modal.classList.add('hidden'));
    closePopups();
    resetOrdersModal.classList.remove('is-open');
    resetOrdersModal.setAttribute('aria-hidden', 'true');
    overlay.classList.remove('hidden');
    overlay.setAttribute('aria-hidden', 'false');
    $('accountDeletionClose').focus();
  }
  if (currentPage !== 'cart') showPage('cart');
}
async function refreshAccount() {
  setVendor(await IskoEatsAuth.api('/auth/me'));
}
const REQUIRED_DOCUMENTS = [
  { type: 'owner-id', name: 'Valid government ID of Owner' },
  { type: 'stall-permit', name: 'PUP stall permit / contract' },
  { type: 'health-permit', name: 'Sanitary / health permit' }
];
let docs = REQUIRED_DOCUMENTS.map(document => ({
  ...document,
  fileName: '',
  sizeBytes: 0,
  uploadedAt: null
}));
let draftDocs = [];

async function loadFoods() {
  const savedFoods = await IskoEatsAuth.api('/vendor/foods');
  foods.splice(0, foods.length, ...savedFoods);
  renderMenu();
}
async function loadProfile() {
  const profile = await IskoEatsAuth.api('/vendor/profile');
  stall.gcash = profile.gcashNumber || '';
  if (typeof profile.stallName === 'string') stall.name = profile.stallName;
  stall.number = Number.isSafeInteger(profile.stallNumber) ? profile.stallNumber : null;
  stall.desc = typeof profile.stallDescription === 'string' ? profile.stallDescription : '';
  stall.hours = typeof profile.openingHours === 'string' ? profile.openingHours : '';
  renderInfo();
  return profile;
}
function mapVendorOrder(order) {
  return {
    id: Number(order.id),
    customer: order.customerName,
    code: 'IE-' + order.id,
    date: new Date(order.createdAt).toLocaleString('en-US', {
      month: 'short', day: 'numeric', year: 'numeric', hour: 'numeric', minute: '2-digit'
    }),
    pickupAt: order.pickupAt,
    status: order.status.charAt(0) + order.status.slice(1).toLowerCase(),
    payment: 'Gcash',
    proofFileName: order.proofFileName,
    items: order.items.map(item => ({
      name: item.foodName,
      qty: Number(item.quantity),
      amount: Number(item.unitPrice) * Number(item.quantity)
    }))
  };
}
async function loadOrders() {
  if (orderLoadPromise) return orderLoadPromise;
  const generation = orderLoadGeneration;
  orderLoadPromise = (async function() {
    const savedOrders = await IskoEatsAuth.api('/vendor/orders');
    if (!Array.isArray(savedOrders)) {
      throw new TypeError('The vendor order response is invalid.');
    }
    if (generation !== orderLoadGeneration) return orders;
    orders.splice(0, orders.length, ...savedOrders.map(mapVendorOrder));
    renderOrders();
    renderInfo();
    return orders;
  })();
  try {
    return await orderLoadPromise;
  } finally {
    orderLoadPromise = null;
  }
}
async function loadDocuments() {
  const savedDocuments = await IskoEatsAuth.api('/vendor/documents');
  if (!Array.isArray(savedDocuments)) {
    throw new TypeError('The vendor document response is invalid.');
  }
  docs = REQUIRED_DOCUMENTS.map(requiredDocument => {
    const savedDocument = savedDocuments.find(document => document.type === requiredDocument.type);
    return {
      ...requiredDocument,
      fileName: savedDocument ? savedDocument.fileName : '',
      sizeBytes: savedDocument ? savedDocument.sizeBytes : 0,
      uploadedAt: savedDocument ? savedDocument.uploadedAt : null
    };
  });
  renderDocumentChecklist();
  return docs;
}
async function loadAdminNotices() {
  const savedNotices = await IskoEatsAuth.api('/vendor/notices');
  if (!Array.isArray(savedNotices)) {
    throw new TypeError('The admin notice response is invalid.');
  }
  savedNotices.forEach(notice => {
    if (
      !notice ||
      !Number.isSafeInteger(notice.id) ||
      typeof notice.message !== 'string' ||
      typeof notice.createdAt !== 'string' ||
      Number.isNaN(new Date(notice.createdAt).getTime()) ||
      typeof notice.expiresAt !== 'string' ||
      Number.isNaN(new Date(notice.expiresAt).getTime())
    ) {
      throw new TypeError('The server returned an invalid admin notice.');
    }
  });

  const activeNotices = savedNotices.filter(notice =>
    new Date(notice.expiresAt).getTime() > Date.now()
  );
  const activeIds = new Set(activeNotices.map(notice => String(notice.id)));
  const container = $('adminNoticeToasts');
  Array.from(container.children).forEach(item => {
    if (!activeIds.has(item.dataset.noticeId)) item.remove();
  });

  activeNotices.forEach(notice => {
    const noticeId = String(notice.id);
    if (container.querySelector('[data-notice-id="' + noticeId + '"]')) return;

    const card = document.createElement('article');
    card.className = 'admin-notice-toast';
    card.dataset.noticeId = noticeId;

    const header = document.createElement('div');
    header.className = 'admin-notice-header';

    const title = document.createElement('div');
    title.className = 'admin-notice-title';

    const bell = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
    bell.classList.add('admin-notice-icon');
    bell.setAttribute('viewBox', '0 0 24 24');
    bell.setAttribute('aria-hidden', 'true');

    const bellShape = document.createElementNS('http://www.w3.org/2000/svg', 'path');
    bellShape.setAttribute(
      'd',
      'M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9M10 21h4'
    );
    bellShape.setAttribute('fill', 'none');
    bellShape.setAttribute('stroke', 'currentColor');
    bellShape.setAttribute('stroke-width', '2');
    bellShape.setAttribute('stroke-linecap', 'round');
    bellShape.setAttribute('stroke-linejoin', 'round');
    bell.appendChild(bellShape);

    const sender = document.createElement('strong');
    sender.textContent = 'From Admin';
    title.append(bell, sender);

    const dismiss = document.createElement('button');
    dismiss.type = 'button';
    dismiss.className = 'admin-notice-dismiss';
    dismiss.setAttribute('aria-label', 'Dismiss admin notice');
    dismiss.textContent = '×';
    dismiss.addEventListener('click', async () => {
      dismiss.disabled = true;
      try {
        await IskoEatsAuth.api(
          '/vendor/notices/' + encodeURIComponent(noticeId),
          { method: 'DELETE' }
        );
        card.remove();
      } catch (error) {
        console.error('Unable to dismiss admin notice.', error);
        toast(error.message || 'Unable to dismiss this notice.');
        dismiss.disabled = false;
      }
    });

    const message = document.createElement('p');
    message.className = 'admin-notice-message';
    message.textContent = notice.message;

    header.append(title, dismiss);
    card.append(header, message);
    container.appendChild(card);
  });
}
async function loadRefundRequests() {
  if (refundRequestLoadPromise) return refundRequestLoadPromise;
  refundRequestLoadPromise = (async function() {
    const savedRequests = await IskoEatsAuth.api('/vendor/refund-requests');
    if (!Array.isArray(savedRequests)) {
      throw new TypeError('The refund request response is invalid.');
    }
    refundRequests = savedRequests;
    renderRefundRequests();
    return refundRequests;
  })();
  try {
    return await refundRequestLoadPromise;
  } finally {
    refundRequestLoadPromise = null;
  }
}
window.IskoEats = {
  orders, setVendor, loadFoods, loadDocuments, loadProfile, loadOrders, loadRefundRequests,
  refreshAccount, loadAdminNotices
};
const stall = { gcash: '', name: '', desc: '', hours: '', number: null, verified: false };
let currentPage = 'map';
let pendingImage = '';
let orderFilter = 'All';


/* ===== input rules: letters, numbers, spaces and only ' @ ! ( ) " ===== */
const NOT_ALLOWED = /[^\p{L}\p{N} '@!()"]/gu;
const cleanText = s => s.replace(/[\u2018\u2019]/g, "'").replace(/[\u201C\u201D]/g, '"').replace(NOT_ALLOWED, '');
const limited = [];
function limitInput(id, max, counterId) {
  const el = $(id);
  el.maxLength = max;
  const update = () => { $(counterId).textContent = (max - el.value.length) + ' of ' + max + ' characters left'; };
  el.addEventListener('input', () => {
    const c = cleanText(el.value).slice(0, max);
    if (c !== el.value) el.value = c;
    update();
  });
  limited.push({ el, max, update });
}
function refreshLimits() { limited.forEach(l => l.update()); }
limitInput('stallNameInput', 30, 'stallNameCount');
limitInput('stallDescInput', 39, 'stallDescCount');
limitInput('foodName', 25, 'foodNameCount');

/* ===== helpers ===== */
let toastTimer;
function toast(msg) {
  const t = $('toast'); t.textContent = msg; t.classList.add('show');
  clearTimeout(toastTimer); toastTimer = setTimeout(() => t.classList.remove('show'), 2200);
}
const esc = s => String(s).replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
const orderTotal = o => o.items.reduce((s, i) => s + i.amount, 0);

if (!canSeeHistory) { const b = document.getElementById('historyBtn'); if (b) b.remove(); }
function setBg() { document.body.className = currentPage === 'cart' ? 'bg-red' : 'bg-normal'; }

/* ===== navigation ===== */
function showPage(name) {
  if (accountDeletionAt && name !== 'cart') name = 'cart';
  currentPage = name; setBg(); window.scrollTo(0, 0);
  document.querySelectorAll('.page').forEach(p => p.classList.add('hidden'));
  $('page-' + name).classList.remove('hidden');
  document.querySelectorAll('.tab').forEach(t => t.classList.toggle('active', t.dataset.page === name));
  if (name === 'map') renderInfo();
  if (name === 'menu') renderMenu();
  if (name === 'cart') renderOrders();
  closePopups();
}
document.querySelectorAll('.tab').forEach(t => t.onclick = () => showPage(t.dataset.page));

function closePopups() {
  $('burgerMenu').classList.add('hidden');
  $('burgerIcon').classList.remove('hidden');
  $('burgerX').classList.add('hidden');
}
$('accountDeletionBanner').addEventListener('click', () => {
  $('accountDeletionModal').classList.remove('hidden');
  $('accountDeletionModal').setAttribute('aria-hidden', 'false');
  $('accountDeletionClose').focus();
});
$('accountDeletionClose').addEventListener('click', () => {
  $('accountDeletionModal').classList.add('hidden');
  $('accountDeletionModal').setAttribute('aria-hidden', 'true');
  $('accountDeletionBanner').focus();
});
$('accountDeletionModal').addEventListener('click', event => {
  if (event.target === $('accountDeletionModal')) {
    $('accountDeletionModal').classList.add('hidden');
    $('accountDeletionModal').setAttribute('aria-hidden', 'true');
    $('accountDeletionBanner').focus();
  }
});
document.addEventListener('keydown', event => {
  if (event.key === 'Escape' && !$('accountDeletionModal').classList.contains('hidden')) {
    $('accountDeletionModal').classList.add('hidden');
    $('accountDeletionModal').setAttribute('aria-hidden', 'true');
    $('accountDeletionBanner').focus();
  }
});
$('burgerBtn').onclick = e => {
  e.stopPropagation();
  const open = $('burgerMenu').classList.contains('hidden');
  closePopups();
  if (open) { $('burgerMenu').classList.remove('hidden'); $('burgerIcon').classList.add('hidden'); $('burgerX').classList.remove('hidden'); }
};
$('menuLogout').onclick = () => IskoEatsAuth.logout().catch(error => toast(error.message));
document.addEventListener('click', e => { if (!e.target.closest('.burger-menu')) closePopups(); });
document.addEventListener('dragstart', e => e.preventDefault());

function renderRefundRequests() {
  $('refundInboxCount').textContent = String(refundRequests.length);
  $('refundInboxCount').classList.toggle('hidden', refundRequests.length === 0);
  const list = $('refundRequestList');
  if (!refundRequests.length) {
    list.innerHTML = '<div class="refund-empty">No refund requests right now.</div>';
    return;
  }
  list.innerHTML = refundRequests.map(request => `
    <article class="refund-request">
      <h3>${esc(request.customerName)} is asking for a refund</h3>
      <p><strong>Request:</strong> IE-R${esc(request.id)}</p>
      <p><strong>GCash number:</strong> ${esc(request.gcashNumber)}</p>
      <p><strong>GCash reference number:</strong> ${esc(request.referenceNumber || 'Not recorded')}</p>
      <p><strong>GCash name:</strong> ${esc(request.gcashName || 'Not provided')}</p>
      <p><strong>Message:</strong> ${esc(request.message || 'No message')}</p>
      <time datetime="${esc(request.createdAt)}">${esc(new Date(request.createdAt).toLocaleString())}</time>
    </article>`).join('');
}
$('refundInboxButton').onclick = () => $('refundInbox').classList.toggle('hidden');
$('refundInboxClose').onclick = () => $('refundInbox').classList.add('hidden');

/* ===== opening hours pickers (every 30 min, 5:00 AM - 10:00 PM) ===== */
const TIMES = [];
for (let m = 5 * 60; m <= 22 * 60; m += 30) {   // 5:00 AM to 10:00 PM only
  const h24 = Math.floor(m / 60), mm = String(m % 60).padStart(2, '0');
  TIMES.push((h24 % 12 || 12) + ':' + mm + ' ' + (h24 < 12 ? 'AM' : 'PM'));
}
['hoursOpen', 'hoursClose'].forEach(id => { $(id).innerHTML = TIMES.map(t => `<option>${t}</option>`).join(''); });

$('stallGcashInput').addEventListener('input', e => {
  e.target.value = e.target.value.replace(/\D/g, '').slice(0, 11);
  $('stallGcashHint').classList.remove('bad');
});

/* ===== INFO ===== */
function renderInfo() {
  $('stallNameText').textContent = stall.name || 'Stall name not set';
  $('stallDescText').textContent = stall.desc || 'Stall details are not set.';
  $('stallNumText').textContent = stall.number || 'Not assigned';
  $('stallGcashText').textContent = stall.gcash || 'Not set';
  $('stallHoursText').textContent = stall.hours || 'Not set';
  $('stallVerifText').textContent = stall.verified ? 'Verified' : 'Not Verified';
  const done = orders.filter(o => o.status === 'Completed');
  $('totalSales').textContent = '₱' + done.reduce((s, o) => s + orderTotal(o), 0);
  $('totalPending').textContent = orders.filter(o => o.status === 'Pending').length;
  $('totalOrders').textContent = orders.length;
  renderDocumentChecklist();
}
const resetOrdersModal = $('resetOrdersModal');
const cancelResetOrders = $('cancelResetOrders');
const confirmResetOrders = $('confirmResetOrders');
let resetOrdersTrigger = null;
let resettingOrders = false;
function closeResetOrdersModal() {
  if (resettingOrders) return;
  resetOrdersModal.classList.remove('is-open');
  resetOrdersModal.setAttribute('aria-hidden', 'true');
  cancelResetOrders.disabled = false;
  confirmResetOrders.disabled = false;
  confirmResetOrders.textContent = 'Reset';
  if (resetOrdersTrigger && document.contains(resetOrdersTrigger)) resetOrdersTrigger.focus();
  resetOrdersTrigger = null;
}
$('resetOrdersBtn').addEventListener('click', function() {
  resetOrdersTrigger = $('resetOrdersBtn');
  $('resetOrdersMessage').textContent =
    'This permanently deletes all ' + orders.length +
    ' orders for your stall, including customer order history. This cannot be undone. Continue?';
  resetOrdersModal.classList.add('is-open');
  resetOrdersModal.setAttribute('aria-hidden', 'false');
  cancelResetOrders.focus();
});
cancelResetOrders.addEventListener('click', closeResetOrdersModal);
resetOrdersModal.addEventListener('click', function(event) {
  if (event.target === resetOrdersModal && !resettingOrders) closeResetOrdersModal();
});
document.addEventListener('keydown', function(event) {
  if (event.key === 'Escape' && resetOrdersModal.classList.contains('is-open')) {
    closeResetOrdersModal();
  }
});
confirmResetOrders.addEventListener('click', async function() {
  if (resettingOrders) return;
  resettingOrders = true;
  cancelResetOrders.disabled = true;
  confirmResetOrders.disabled = true;
  confirmResetOrders.textContent = 'Resetting...';
  try {
    await IskoEatsAuth.api('/vendor/orders', { method: 'DELETE' });
    orderLoadGeneration += 1;
    orders.splice(0, orders.length);
    renderOrders();
    renderInfo();
    resettingOrders = false;
    closeResetOrdersModal();
    toast('Order history and sales summary reset.');
  } catch (error) {
    console.error('Unable to reset vendor orders.', error);
    resettingOrders = false;
    cancelResetOrders.disabled = false;
    confirmResetOrders.disabled = false;
    confirmResetOrders.textContent = 'Reset';
    toast('Unable to reset orders: ' + error.message);
  }
});
$('editStallBtn').onclick = () => {
  $('stallGcashInput').value = stall.gcash; $('stallGcashHint').classList.remove('bad'); $('stallGcashInput').classList.remove('invalid');
  $('stallNameInput').value = stall.name; $('stallNumInput').value = stall.number; $('stallNumInput').classList.remove('invalid'); $('stallDescInput').value = stall.desc; {
    const [o, c] = stall.hours.split(/\s*[-\u2013]\s*/);
    $('hoursOpen').value = TIMES.includes(o) ? o : '7:00 AM';
    $('hoursClose').value = TIMES.includes(c) ? c : '7:00 PM';
  }
  refreshLimits();
  $('stallModal').classList.remove('hidden');
};
$('closeStallBtn').onclick = () => $('stallModal').classList.add('hidden');
$('saveStallBtn').onclick = async () => {
  const before = { ...stall };
  if (TIMES.indexOf($('hoursClose').value) <= TIMES.indexOf($('hoursOpen').value)) return toast('Closing time must be after opening time');
  const gc = $('stallGcashInput').value.trim();
  const gcOk = /^09\d{9}$/.test(gc);
  $('stallGcashInput').classList.toggle('invalid', !gcOk);
  if (!gcOk) { $('stallGcashHint').classList.add('bad'); return toast(gc ? 'GCash number must be 11 digits starting with 09' : 'GCash number is required'); }
  const nm = cleanText($('stallNameInput').value).slice(0, 30).trim();
  if (!nm) return toast('Stall name is required');
  const num = $('stallNumInput').value.trim();
  const numOk = /^\d{1,2}$/.test(num) && +num >= 1 && +num <= 31;
  $('stallNumInput').classList.toggle('invalid', !numOk);
  if (!numOk) return toast(num ? 'Stall number must be from 1 to 31' : 'Stall number is required');
  if (!$('hoursOpen').value || !$('hoursClose').value) return toast('Opening hours are required');
  const saveButton = $('saveStallBtn');
  saveButton.disabled = true;
  try {
    await IskoEatsAuth.api('/vendor/profile', {
      method: 'PUT',
      body: {
        gcashNumber: gc,
        stallName: nm,
        stallNumber: +num,
        stallDescription: cleanText($('stallDescInput').value).slice(0, 39).trim(),
        openingHours: $('hoursOpen').value + ' - ' + $('hoursClose').value
      }
    });
  } catch (error) {
    toast('Unable to save GCash number: ' + error.message);
    return;
  } finally {
    saveButton.disabled = false;
  }
  stall.number = +num; stall.gcash = gc; stall.name = nm; stall.desc = cleanText($('stallDescInput').value).slice(0, 39).trim(); stall.hours = $('hoursOpen').value + ' - ' + $('hoursClose').value;
  const ch = [['name', 'Name'], ['number', 'Stall number'], ['desc', 'Description'], ['gcash', 'GCash number'], ['hours', 'Opening hours']].filter(([k]) => before[k] !== stall[k]).map(([k, l]) => `${l}: "${before[k]}" → "${stall[k]}"`);
  if (ch.length) logChange('Updated', 'Stall information', ch.join('; '));
  renderInfo(); $('stallModal').classList.add('hidden');
};
function renderDocSlots() {
  $('docsGrid').innerHTML = draftDocs.map((d, i) => `
    <div class="doc-slot">
      <label class="dropzone" for="docFile${i}">
        ${d.preview ? `<img class="thumb-preview" src="${d.preview}" alt="">` : `<div>
          <img src="assets/icon_upload_clean.png" class="up-icon" alt="">
          <small>${d.fileName ? 'Replace document' : 'Upload Document'}<br>Click to upload or drag and drop<br>JPG, JPEG, PNG, WEBP (MAX. 2.5 MB)</small></div>`}
      </label>
      <input type="file" id="docFile${i}" accept=".jpg,.jpeg,.png,.webp" class="hidden" onchange="pickDoc(${i}, this.files[0]); this.value=''">
      <span>${esc(d.name)}<br>${esc(d.selectedFile ? d.selectedFile.name : d.fileName || 'Not uploaded')}</span>
    </div>`).join('');
  document.querySelectorAll('.doc-slot .dropzone').forEach((z, i) => {
    z.ondragover = e => { e.preventDefault(); z.classList.add('drag'); };
    z.ondragleave = () => z.classList.remove('drag');
    z.ondrop = e => { e.preventDefault(); z.classList.remove('drag'); pickDoc(i, e.dataTransfer.files[0]); };
  });
}
function pickDoc(i, file) {
  if (!file) return;
  if (!/^image\/(jpe?g|png|webp)$/.test(file.type)) return toast('Use JPG, JPEG, PNG or WEBP');
  if (file.size > 2.5 * 1024 * 1024) return toast('Max file size is 2.5 MB');
  const r = new FileReader();
  r.onload = () => {
    draftDocs[i].selectedFile = file;
    draftDocs[i].preview = r.result;
    renderDocSlots();
  };
  r.readAsDataURL(file);
}
$('editDocsBtn').onclick = async () => {
  try {
    await loadDocuments();
    draftDocs = docs.map(d => ({ ...d, selectedFile: null, preview: '' }));
    renderDocSlots();
    $('docsModal').classList.remove('hidden');
  } catch (error) {
    console.error('Unable to load vendor documents.', error);
    toast(error.message || 'Unable to load your documents.');
  }
};
$('closeDocsBtn').onclick = () => $('docsModal').classList.add('hidden');
$('saveDocsBtn').onclick = async () => {
  const saveButton = $('saveDocsBtn');
  saveButton.disabled = true;
  let uploaded = 0;
  try {
    for (let i = 0; i < draftDocs.length; i += 1) {
      const document = draftDocs[i];
      if (!document.selectedFile) continue;

      const formData = new FormData();
      formData.append('file', document.selectedFile);
      const savedDocument = await IskoEatsAuth.api(
        '/vendor/documents/' + encodeURIComponent(document.type),
        { method: 'PUT', body: formData }
      );
      docs[i] = {
        type: document.type,
        name: document.name,
        fileName: savedDocument.fileName,
        sizeBytes: savedDocument.sizeBytes,
        uploadedAt: savedDocument.uploadedAt
      };
      document.fileName = savedDocument.fileName;
      document.selectedFile = null;
      document.preview = '';
      uploaded += 1;
    }

    renderDocumentChecklist();
    $('docsModal').classList.add('hidden');
    toast(uploaded ? 'Documents uploaded successfully' : 'No new documents selected');
  } catch (error) {
    console.error('Unable to save vendor documents.', error);
    renderDocumentChecklist();
    toast((uploaded ? uploaded + ' document(s) uploaded. ' : '') +
      (error.message || 'Unable to save documents.'));
  } finally {
    saveButton.disabled = false;
    renderDocSlots();
  }
};
function renderDocumentChecklist() {
  $('docList').innerHTML = docs.map(document =>
    `<li>${esc(document.name)} - ${document.fileName ? 'Submitted' : 'Not submitted'}</li>`
  ).join('');
}

/* ===== FOOD LIST ===== */
function renderMenu() {
  const list = foods.filter(f => f.vendorId === MY_STALL);
  $('addFoodBtn').classList.toggle('hidden', !stall.verified || Boolean(accountDeletionAt));
  $('foodList').innerHTML = list.length ? list.map(f => `
    <div class="food-row ${f.on ? '' : 'off'}">
      <img class="food-thumb" src="${esc(f.image)}" alt="">
      <div class="food-main">
        <div class="food-top">
          <h4>${esc(f.name)}</h4>
          <label class="switch"><input type="checkbox" ${f.on ? 'checked' : ''} onchange="toggleFood(${f.id}, this.checked)"><span class="slider"></span></label>
        </div>
        <p class="food-desc">${esc(f.desc)}</p>
        <div class="food-bottom">
          <span class="food-price">₱ ${f.price}</span>
          <button class="edit-green" onclick="editFood(${f.id})">Edit</button>
        </div>
      </div>
    </div>`).join('') : `<div class="empty">${
      stall.verified
        ? 'No food yet. Tap + to add one.'
        : 'Food uploads become available after your vendor account is verified.'
    }</div>`;
}
async function toggleFood(id, on) {
  const food = foods.find(item => item.id === id);
  if (!food) return;
  try {
    const updated = await IskoEatsAuth.api(`/vendor/foods/${id}/availability`, {
      method: 'PUT',
      body: { on }
    });
    Object.assign(food, updated);
    logChange('Updated', food.name, on ? 'Marked as available' : 'Marked as unavailable');
    renderMenu();
  } catch (error) {
    toast('Unable to update food availability: ' + error.message);
    renderMenu();
  }
}

function renderAllergens(sel) {
  const none = sel.length === 0 && sel.__none;
  $('allergenBox').innerHTML = ALLERGENS.map(a => `<label class="allergen"><input type="checkbox" value="${a}" ${sel.includes(a) ? 'checked' : ''}>${a}</label>`).join('')
    + `<label class="allergen"><input type="checkbox" value="__none" ${none ? 'checked' : ''}>None</label>`;
  const boxes = [...$('allergenBox').querySelectorAll('input')];
  boxes.forEach(b => b.onchange = () => {
    $('allergenErr').classList.add('hidden');
    if (b.value === '__none' && b.checked) boxes.forEach(x => { if (x !== b) x.checked = false; });
    else if (b.checked) boxes.find(x => x.value === '__none').checked = false;
  });
}
function readAllergens() {
  const boxes = [...$('allergenBox').querySelectorAll('input')];
  return { list: boxes.filter(b => b.checked && b.value !== '__none').map(b => b.value), none: boxes.find(b => b.value === '__none').checked };
}
function openFoodModal(f) {
  $('foodModalTitle').textContent = f ? 'Edit Food' : 'Add Food';
  $('foodId').value = f ? f.id : '';
  $('foodName').value = f ? f.name : '';
  $('foodDesc').value = f ? f.desc : '';
  $('foodPrice').value = f ? f.price : '';
  $('foodStock').value = f ? f.stock : '';
  pendingImage = f ? f.image : '';
  setThumb(pendingImage);
  const al = f ? [...f.allergens] : [];
  if (f && !al.length) al.__none = true;
  renderAllergens(al);
  $('foodHalal').checked = !!(f && f.halal);
  $('foodVegan').checked = !!(f && f.vegan);
  $('allergenErr').classList.add('hidden'); $('foodErr').classList.add('hidden');
  ['foodName','foodDesc','foodPrice','foodStock','dropzone','allergenBox'].forEach(i => $(i).classList.remove('invalid'));
  updateCount(); refreshLimits();
  $('deleteFoodBtn').classList.toggle('hidden', !f);
  $('foodModal').classList.remove('hidden');
}
function editFood(id) { const f = foods.find(x => x.id === id); if (f) openFoodModal(f); }
$('deleteFoodBtn').onclick = async () => {
  const id = Number($('foodId').value);
  const i = foods.findIndex(x => x.id === id);
  if (i === -1) return;
  if (!confirm('Delete "' + foods[i].name + '"? This cannot be undone.')) return;
  $('deleteFoodBtn').disabled = true;
  try {
    await IskoEatsAuth.api(`/vendor/foods/${id}`, { method: 'DELETE' });
    foods.splice(i, 1);
    renderMenu(); $('foodModal').classList.add('hidden');
    toast('Food deleted');
  } catch (error) {
    toast('Unable to delete food: ' + error.message);
  } finally {
    $('deleteFoodBtn').disabled = false;
  }
};
$('addFoodBtn').onclick = () => {
  if (!stall.verified) return toast('Food uploads are available after your account is verified.');
  openFoodModal(null);
};
$('closeFoodBtn').onclick = () => $('foodModal').classList.add('hidden');

function updateCount() { $('descCount').textContent = (46 - $('foodDesc').value.length) + ' characters'; }
$('foodDesc').oninput = updateCount;

function setThumb(src) {
  const img = $('thumbPreview');
  img.onerror = () => {
    if (!img.getAttribute('src')) return;
    pendingImage = ''; img.removeAttribute('src');
    img.classList.add('hidden'); $('dropHint').classList.remove('hidden');
    toast("That image couldn't be displayed. Try another file.");
  };
  if (src) img.src = src; else img.removeAttribute('src');
  img.classList.toggle('hidden', !src);
  $('dropHint').classList.toggle('hidden', !!src);
}
function loadFile(file) {
  if (!file) return;
  if (!/^image\/(jpe?g|png|webp)$/.test(file.type)) return toast('Use JPG, JPEG, PNG or WEBP');
  if (file.size > 2.5 * 1024 * 1024) return toast('Max file size is 2.5 MB');
  const r = new FileReader();
  r.onload = () => { pendingImage = r.result; setThumb(pendingImage); $('dropzone').classList.remove('invalid'); };
  r.readAsDataURL(file);
}
$('foodImage').onchange = e => { loadFile(e.target.files[0]); e.target.value = ''; };
const dz = $('dropzone');
dz.ondragover = e => { e.preventDefault(); dz.classList.add('drag'); };
dz.ondragleave = () => dz.classList.remove('drag');
dz.ondrop = e => { e.preventDefault(); dz.classList.remove('drag'); loadFile(e.dataTransfer.files[0]); };

$('saveFoodBtn').onclick = async () => {
  if (!stall.verified) return toast('Food uploads are available after your account is verified.');
  const name = cleanText($('foodName').value).slice(0, 25).trim();
  const al = readAllergens();
  const stockInput = $('foodStock').value;
  const stock = Number(stockInput);
  const stockOk = stockInput !== '' && Number.isInteger(stock) && stock >= 0 && stock <= MAX_FOOD_STOCK;
  const checks = [
    ['foodName', !!name],
    ['foodDesc', !!$('foodDesc').value.trim()],
    ['foodPrice', $('foodPrice').value !== '' && Number($('foodPrice').value) > 0],
    ['foodStock', stockOk],
  ];
  checks.forEach(([id, ok]) => $(id).classList.toggle('invalid', !ok));
  const imgOk = !!pendingImage;
  $('dropzone').classList.toggle('invalid', !imgOk);
  const alOk = al.list.length > 0 || al.none;
  $('allergenBox').classList.toggle('invalid', !alOk);
  $('allergenErr').classList.toggle('hidden', alOk);
  const allOk = checks.every(c => c[1]) && imgOk && alOk;
  $('foodErr').textContent = stockOk
    ? 'Please fill in all required fields.'
    : 'Stock must be a whole number between 0 and 9,999.';
  $('foodErr').classList.toggle('hidden', allOk);
  if (!allOk) return;
  const id = Number($('foodId').value);
  const existing = id ? foods.find(food => food.id === id) : null;
  if (id && !existing) return toast('This food item is no longer available. Reload the page and try again.');
  const data = {
    name,
    desc: $('foodDesc').value.trim(),
    price: Number($('foodPrice').value),
    stock,
    image: pendingImage,
    allergens: al.list,
    halal: $('foodHalal').checked,
    vegan: $('foodVegan').checked,
    on: existing ? existing.on : stock > 0
  };
  const button = $('saveFoodBtn');
  button.disabled = true;
  try {
    const saved = await IskoEatsAuth.api(
      id ? `/vendor/foods/${id}` : '/vendor/foods',
      { method: id ? 'PUT' : 'POST', body: data }
    );
    if (existing) {
      const labels = { name: 'Name', desc: 'Description', price: 'Price', stock: 'Stock' };
      const changes = Object.keys(labels)
        .filter(key => existing[key] !== data[key])
        .map(key => `${labels[key]}: ${existing[key]} → ${data[key]}`);
      if (existing.allergens.join(',') !== data.allergens.join(',')) {
        changes.push(`Allergens: ${existing.allergens.join(', ') || 'None'} → ${data.allergens.join(', ') || 'None'}`);
      }
      if (existing.halal !== data.halal) changes.push(`Halal: ${existing.halal ? 'Yes' : 'No'} → ${data.halal ? 'Yes' : 'No'}`);
      if (existing.vegan !== data.vegan) changes.push(`Vegan-friendly: ${existing.vegan ? 'Yes' : 'No'} → ${data.vegan ? 'Yes' : 'No'}`);
      if (existing.image !== data.image) changes.push('Thumbnail changed');
      Object.assign(existing, saved);
      if (changes.length) logChange('Updated', data.name, changes.join('; '));
    } else {
      foods.unshift(saved);
    }
    renderMenu();
    $('foodModal').classList.add('hidden');
    toast('Food saved');
  } catch (error) {
    toast('Unable to save food: ' + error.message);
  } finally {
    button.disabled = false;
  }
};

/* ===== ORDERS ===== */
function renderOrders() {
  const past = o => o.status === 'Completed' || o.status === 'Cancelled';
  const list = orders.filter(o => orderFilter === 'All' || (orderFilter === 'Past' ? past(o) : !past(o)));
  $('incomingOrders').innerHTML = list.length ? list.map(o => {
    const idx = STEPS.indexOf(o.status);
    const cancelled = o.status === 'Cancelled';
    const closed = cancelled || o.status === 'Completed';
    const pickup = new Date(o.pickupAt).toLocaleString('en-US', {
      month: 'short', day: 'numeric', year: 'numeric', hour: 'numeric', minute: '2-digit'
    });
    return `
    <div class="order-card ${closed ? 'faded' : ''}">
      <div class="o-cust">${esc(o.customer)}</div>
      <div class="o-code">${esc(o.code)}</div>
      <div class="o-date">${esc(o.date)}</div>
      <div class="o-date">Pickup: ${esc(pickup)}</div>
      <table class="o-table">
        <tr><th>ITEMS</th><th>QUANTITY</th><th>AMOUNT</th></tr>
        ${o.items.map(i => `<tr><td>${esc(i.name)}</td><td>${i.qty}</td><td>₱${i.amount}</td></tr>`).join('')}
      </table>
      <div class="tracker">
        ${STEPS.map((s, n) => `<div class="step ${idx >= 0 && n <= idx ? 'done' : ''} ${n === idx ? 'current' : ''}"><span class="dot"></span>${s}</div>`).join('')}
      </div>
      <div class="o-total"><span>TOTAL PRICE</span><span>₱${orderTotal(o)}</span></div>
      <div class="o-pay"><span>Mode of Payment</span><span>${esc(o.payment)}</span></div>
      <div class="o-actions">
        <button class="o-btn cancel" onclick="cancelOrder(${o.id})" ${closed ? 'disabled' : ''}>${cancelled ? 'Cancelled' : 'Cancel Order'}</button>
        <button class="o-btn receipt" onclick="checkReceipt(${o.id})">Check Receipt</button>
        <button class="o-btn update" onclick="updateStatus(${o.id})" ${closed ? 'disabled' : ''}>Update Status</button>
      </div>
    </div>`;
  }).join('') : '<div class="no-orders">No orders yet.</div>';
}
function closeFilter() { $('orderFilterMenu').classList.add('hidden'); $('orderFilterBtn').classList.remove('open'); }
$('orderFilterBtn').onclick = e => {
  e.stopPropagation();
  const open = $('orderFilterMenu').classList.toggle('hidden') === false;
  $('orderFilterBtn').classList.toggle('open', open);
};
document.querySelectorAll('#orderFilterMenu .opt').forEach(b => b.onclick = () => {
  orderFilter = b.dataset.v;
  $('orderFilterLabel').textContent = b.textContent;
  document.querySelectorAll('#orderFilterMenu .opt').forEach(x => x.classList.toggle('selected', x === b));
  closeFilter(); renderOrders();
});
document.addEventListener('click', closeFilter);
async function updateStatus(id) {
  const o = orders.find(x => x.id === id); if (!o) return;
  const i = STEPS.indexOf(o.status);
  if (i < 0 || i >= STEPS.length - 1) return;
  const nextStatus = STEPS[i + 1];
  const updateOrder = () => IskoEatsAuth.api('/vendor/orders/' + encodeURIComponent(id) + '/status', {
    method: 'PUT'
  });
  try {
    let updated;
    try {
      updated = await updateOrder();
    } catch (error) {
      if (error.status !== 403) throw error;

      let account;
      try {
        account = await IskoEatsAuth.api('/auth/me');
      } catch (sessionError) {
        if (sessionError.status === 401) {
          return;
        }
        throw sessionError;
      }

      if (!account || account.role !== 'VENDOR') {
        window.location.replace(new URL('../Login/index.html', window.location.href).href);
        return;
      }

      updated = await updateOrder();
    }
    const index = orders.findIndex(order => order.id === id);
    if (index >= 0) orders[index] = mapVendorOrder(updated);
    logChange('Updated', 'Order ' + o.code, o.status + ' → ' + nextStatus);
    toast('Order ' + o.code + ' is now ' + nextStatus);
    renderOrders();
    renderInfo();
  } catch (error) {
    toast(error.status === 403
      ? 'Update denied. Refresh and sign in again as the vendor.'
      : 'Unable to update order: ' + error.message);
  }
}
async function cancelOrder(id) {
  const o = orders.find(x => x.id === id); if (!o) return;
  if (!confirm('Cancel this order?')) return;
  try {
    const updated = await IskoEatsAuth.api('/vendor/orders/' + encodeURIComponent(id) + '/cancel', {
      method: 'PUT'
    });
    const index = orders.findIndex(order => order.id === id);
    if (index >= 0) orders[index] = mapVendorOrder(updated);
    logChange('Updated', 'Order ' + o.code, o.status + ' → Cancelled');
    renderOrders();
    renderInfo();
  } catch (error) {
    toast('Unable to cancel order: ' + error.message);
  }
}
let receiptObjectUrl = '';
async function checkReceipt(id) {
  const o = orders.find(x => x.id === id); if (!o) return;
  $('receiptModal').classList.remove('hidden');
  $('receiptBody').textContent = 'Loading payment proof...';
  try {
    const response = await fetch(
      API_BASE_URL + '/vendor/orders/' + encodeURIComponent(id) + '/proof/view',
      { credentials: 'include', headers: { Accept: 'image/*' } }
    );
    if (!response.ok) {
      let message = 'Unable to load payment proof.';
      try {
        const error = await response.json();
        if (error && typeof error.message === 'string') message = error.message;
      } catch (parseError) {
        console.error('Unable to read the payment proof error response.', parseError);
      }
      throw new Error(message);
    }
    if (receiptObjectUrl) URL.revokeObjectURL(receiptObjectUrl);
    receiptObjectUrl = URL.createObjectURL(await response.blob());
    $('receiptBody').innerHTML = `<img class="receiptImage" src="${receiptObjectUrl}" alt="Payment proof">
      <a href="${receiptObjectUrl}" download="${esc(o.proofFileName)}">Download payment proof</a>`;
  } catch (error) {
    console.error('Unable to load payment proof.', error);
    $('receiptBody').innerHTML = `<div class="no-receipt"><img src="assets/icon_warning.png" alt=""><p>${esc(error.message || 'Unable to load payment proof.')}</p></div>`;
  }
}
$('closeReceiptBtn').onclick = () => {
  $('receiptModal').classList.add('hidden');
  if (receiptObjectUrl) URL.revokeObjectURL(receiptObjectUrl);
  receiptObjectUrl = '';
};

/* ===== HISTORY ===== */
function renderHistory() {
  if (!canSeeHistory) return;
  const fmt = d => d.toLocaleString('en-PH', { month: 'short', day: 'numeric', year: 'numeric', hour: 'numeric', minute: '2-digit' });
  const entries = [
    ...foodHistoryEntries.map(entry => ({
      action: entry.action,
      title: entry.foodName,
      detail: entry.detail,
      time: new Date(entry.createdAt),
      by: entry.vendorName
    })),
    ...changeLog
  ].sort((a, b) => b.time - a.time);
  $('historyList').innerHTML = entries.length ? entries.map(h => `
    <div class="hist-item">
      <div class="hist-top"><span class="hist-tag ${h.action}">${h.action}</span><span class="hist-time">${fmt(h.time)}</span></div>
      <div class="hist-title">${esc(h.title)}</div>
      <div class="hist-detail">${esc(h.detail)}</div>
      <div class="hist-by">By ${esc(h.by)}</div>
    </div>`).join('') : '<div class="empty">No changes yet.</div>';
}

if ($('historyBtn')) $('historyBtn').onclick = async () => {
  if (!canSeeHistory) return;
  $('historyModal').classList.remove('hidden');
  $('historyList').textContent = 'Loading history...';
  try {
    const entries = await IskoEatsAuth.api('/vendor/food-history');
    if (!Array.isArray(entries) || entries.some(entry =>
      !entry ||
      ['Added', 'Removed', 'Deleted'].indexOf(entry.action) === -1 ||
      typeof entry.foodName !== 'string' ||
      typeof entry.detail !== 'string' ||
      typeof entry.vendorName !== 'string' ||
      typeof entry.createdAt !== 'string' ||
      Number.isNaN(new Date(entry.createdAt).getTime())
    )) {
      throw new TypeError('The server returned an invalid food history list.');
    }
    foodHistoryEntries.splice(0, foodHistoryEntries.length, ...entries.map(entry => ({
      ...entry,
      action: entry.action === 'Deleted' ? 'Removed' : entry.action
    })));
    renderHistory();
  } catch (error) {
    renderHistory();
    const message = document.createElement('div');
    message.className = 'empty';
    message.setAttribute('role', 'alert');
    message.textContent = 'Food history could not be loaded: ' + error.message;
    $('historyList').prepend(message);
  }
};
$('closeHistoryBtn').onclick = () => $('historyModal').classList.add('hidden');

/* ===== init ===== */
renderVendorName();
setBg();
renderInfo();
renderMenu();
renderOrders();

/* ===== Send a Report (to admin) ===== */
async function sendReportToAdmin(report) {
  return IskoEatsAuth.api('/reports', {
    method: 'POST',
    body: { type: report.type, message: report.message }
  });
}
const updateReportCount = () => { $('reportCount').textContent = $('reportMsg').value.length + '/4000'; };
$('menuReport').onclick = () => { closePopups(); $('reportModal').classList.remove('hidden'); };
$('reportClose').onclick = () => $('reportModal').classList.add('hidden');
$('reportMsg').oninput = updateReportCount;
$('reportSend').onclick = async () => {
  const message = $('reportMsg').value.trim().slice(0, 4000);
  if (!message) return toast('Please write your message first.');
  $('reportSend').disabled = true;
  try {
    await sendReportToAdmin({ type: $('reportType').value, message });
    $('reportMsg').value = '';
    updateReportCount();
    $('reportModal').classList.add('hidden');
    toast('Report sent to admin.');
  } catch (error) {
    toast('Could not send the report: ' + error.message);
  }
  $('reportSend').disabled = false;
};
