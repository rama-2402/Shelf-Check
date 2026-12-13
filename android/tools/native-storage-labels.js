const storageLabelIdPattern = /^[0-9A-F]{32}$/;
const storageLabelPattern = /^SCH1:([LI]):([0-9A-F]{32})$/;
let storageLabelPreview = null;
let scannedStorage = null;
let showNestedStorageAt = null;

function storageLabelTarget(kind) {
  return kind === 'L' ? getLocation(currentLoc) : items.find(item => item.id === selected);
}

function createShelfLabel(kind) {
  const record = storageLabelTarget(kind);
  if (!record) return toast('That location or item could not be found.');
  if (!storageLabelIdPattern.test(record.labelId || '')) {
    const nextId = Array.from(crypto.getRandomValues(new Uint8Array(16)), byte =>
      byte.toString(16).padStart(2, '0')).join('').toUpperCase();
    if (!commit(() => { record.labelId = nextId; })) return;
  }
  const caption = kind === 'L' ? (record.parent ? path(record.parent) : '') : path(record.loc);
  const code = 'SCH1:' + kind + ':' + record.labelId;
  const image = AndroidHost.createStorageLabel(code, record.name, caption);
  if (!image.startsWith('data:image/png;base64,')) return toast('Could not create a QR label. Please try again.');
  storageLabelPreview = {name: record.name, image, code};
  showModal('shelfLabel');
}

function downloadShelfLabel() {
  if (!storageLabelPreview) return;
  const {name, image, code} = storageLabelPreview;
  const filename = name.replace(/[^\p{L}\p{N}]+/gu, '-').replace(/^-|-$/g, '').slice(0, 48);
  const data = Uint8Array.from(atob(image.split(',')[1]), char => char.charCodeAt(0));
  download('shelf-check-' + (filename || 'label') + '-' + code.slice(-8).toLowerCase() + '.png', data, 'image/png');
}

const locationOpenBeforeLabels = openLocation;
openLocation = function (id) {
  showNestedStorageAt = null;
  return locationOpenBeforeLabels(id);
};

const locationViewBeforeLabels = locationView;
locationView = function () {
  const actions = `<div class="storage-label-actions">
    <button class="scan-shortcut" type="button" onclick="openScanner('inventory')">${icon('scan')} Scan a label</button>
    <button class="scan-shortcut" type="button" onclick="createShelfLabel('L')">${icon('print')} QR label</button>
  </div>`;
  let page = locationViewBeforeLabels().replace('<div class="breadcrumb">', actions + '<div class="breadcrumb">');
  if (currentLoc === showNestedStorageAt) {
    const nested = items.filter(item => item.loc !== currentLoc && inside(item.loc, currentLoc));
    if (nested.length) {
      const section = `<div class="section-head"><h2>Items in nested locations</h2></div>${nested.map(row).join('')}`;
      page = page.replace('<div class="button-pair"><button class="secondary" onclick="showModal(\'renameLocation\')">', section + '$&');
    }
  }
  return page;
};

paths.print = 'M6 8V3h12v5 M6 17H3V9h18v8h-3 M6 14h12v7H6z M17 11h1';
const detailBeforeLabels = detail;
detail = function () {
  return detailBeforeLabels().replace('<div class="detail-info">',
    `<button class="scan-shortcut item-label-button" type="button" onclick="createShelfLabel('I')">${icon('print')} QR label</button><div class="detail-info">`);
};

const reviewBeforeLabels = reviewCode;
reviewCode = function (raw, format) {
  const value = String(raw || '').trim();
  if (!/^SCH1:/i.test(value)) return reviewBeforeLabels(raw, format);
  const match = value.toUpperCase().match(storageLabelPattern);
  if (!match) return scanStatus('This Shelf Check label is invalid.');
  const [, kind, id] = match;
  const matches = (kind === 'L' ? locations : items).filter(record => record.labelId === id);
  if (matches.length !== 1) {
    return scanStatus(matches.length ? 'This label matches more than one record.' : 'Label not found in this inventory.');
  }
  const [record] = matches;
  stopScanner();
  if (scanFromForm) {
    scannedStorage = {kind, record};
    showModal('shelfLabelContents');
  } else if (kind === 'L') {
    showNestedStorageAt = record.id;
    locationOpenBeforeLabels(record.id);
  } else {
    openItem(record.id);
  }
};

const closeBeforeLabels = closeModal;
closeModal = function () {
  if (modal === 'shelfLabelContents') {
    scannedStorage = null;
    return cancelScanner();
  }
  if (modal === 'shelfLabel') storageLabelPreview = null;
  return closeBeforeLabels();
};

const renderBeforeLabels = renderModal;
renderModal = function () {
  const overlay = document.getElementById('overlay');
  if (modal === 'shelfLabel' && storageLabelPreview) {
    const {image, name} = storageLabelPreview;
    overlay.innerHTML = sheet('QR label', 'Save or print this label, then scan it in Shelf Check.', `
      <img class="storage-qr-image" src="${esc(image)}" alt="QR label for ${esc(name)}">
      <button class="primary" type="button" onclick="downloadShelfLabel()">Save label image</button>`);
    return;
  }
  if (modal === 'shelfLabelContents' && scannedStorage) {
    const {kind, record} = scannedStorage;
    const contents = kind === 'L' ? items.filter(item => inside(item.loc, record.id)) : [record];
    const subtitle = kind === 'L' ? contents.length + (contents.length === 1 ? ' item' : ' items') : 'Inventory item';
    const rows = contents.map(item => `<li><div><strong>${esc(item.name)}</strong>
      <small>${esc(path(item.loc))}</small></div><span>×${item.qty}</span></li>`).join('');
    overlay.innerHTML = sheet(esc(record.name), subtitle, `
      ${rows ? `<ul class="storage-contents">${rows}</ul>` : '<p class="quiet">This location is empty.</p>'}
      <button class="secondary" type="button" onclick="closeModal()">Back to form</button>`);
    return;
  }
  renderBeforeLabels();
};
