// Keep the form's existing change handlers while presenting its controls in the app theme.
let activeShelfPicker = null;
let mediaRequest = null;
let mediaSequence = 0;
const pickerMonths = Array.from({length: 12}, (_, month) =>
  new Intl.DateTimeFormat('en', {month: 'long'}).format(new Date(2024, month, 1)));

function dismissShelfPicker() {
  if (!activeShelfPicker) return false;
  const dialog = activeShelfPicker;
  activeShelfPicker = null;
  dialog.close();
  return true;
}

function openShelfPicker(title, opener) {
  dismissShelfPicker();
  const dialog = document.createElement('dialog');
  dialog.className = 'shelf-picker sheet';
  dialog.setAttribute('aria-labelledby', 'shelfPickerTitle');
  dialog.innerHTML = `<div class="handle"></div><div class="sheet-head">
    <h2 id="shelfPickerTitle">${esc(title)}</h2>
    <button class="icon-btn" type="button" aria-label="Close picker" data-dismiss>${icon('close')}</button>
    </div><div class="shelf-picker-content"></div>`;
  dialog.querySelector('[data-dismiss]').onclick = dismissShelfPicker;
  dialog.addEventListener('click', event => {
    if (event.target !== dialog) return;
    const bounds = dialog.getBoundingClientRect();
    if (event.clientX < bounds.left || event.clientX > bounds.right ||
        event.clientY < bounds.top || event.clientY > bounds.bottom) dismissShelfPicker();
  });
  dialog.addEventListener('close', () => {
    if (activeShelfPicker === dialog) activeShelfPicker = null;
    dialog.remove();
    if (opener.isConnected) opener.focus({preventScroll: true});
  });
  // Escape belongs to the topmost picker, not to an inventory or shopping form beneath it.
  dialog.addEventListener('keydown', event => { if (event.key === 'Escape') event.stopPropagation(); });
  phone.append(dialog);
  activeShelfPicker = dialog;
  return dialog;
}

function installPickerControl(control) {
  if (control.dataset.shelfPicker) return;
  control.dataset.shelfPicker = 'true';
  const date = control.type === 'date';
  const labels = [...(control.labels || [])];
  const label = control.getAttribute('aria-label') ||
    (labels[0] && [...labels[0].childNodes].filter(node => node.nodeType === 3).map(node => node.textContent).join(' ').trim()) ||
    (date ? 'Choose date' : 'Choose an option');
  const button = document.createElement('button');
  button.className = 'shelf-picker-trigger';
  button.type = 'button';
  button.setAttribute('aria-haspopup', 'dialog');
  if (control.id) {
    button.id = control.id + '-picker';
    labels.filter(element => element.htmlFor === control.id).forEach(element => { element.htmlFor = button.id; });
  }
  function update() {
    const value = date ? (control.value ? pretty(control.value) : 'Select date')
      : control.selectedOptions[0]?.textContent || 'Select an option';
    button.innerHTML = `<span>${esc(value)}</span>${date ? icon('calendar') : '<span aria-hidden="true" class="picker-chevron"></span>'}`;
    button.setAttribute('aria-label', label + ', ' + value);
    button.disabled = control.disabled;
  }
  function choose(value) {
    control.value = value;
    control.dispatchEvent(new Event('change', {bubbles: true}));
  }
  control.classList.add('picker-original');
  control.insertAdjacentElement('afterend', button);
  control.addEventListener('change', update);
  update();
  button.onclick = () => {
    if (date) showShelfCalendar(control, label, button, choose);
    else showShelfOptions(control, label, button, choose);
  };
  if (control.id === 'purchaseDate') {
    const today = control.parentElement.querySelector('.today-button');
    if (today) today.onclick = () => choose(localDate());
  }
}

function showShelfOptions(control, label, opener, choose) {
  const dialog = openShelfPicker(label.replace(/\s*\*$/, ''), opener);
  const body = dialog.querySelector('.shelf-picker-content');
  const options = [...control.options];
  const list = document.createElement('div');
  list.className = 'picker-option-list';
  if (options.length > 8) {
    const search = document.createElement('input');
    search.className = 'picker-search';
    search.type = 'search';
    search.placeholder = 'Find an option';
    search.setAttribute('aria-label', 'Find an option');
    const empty = document.createElement('p');
    empty.className = 'picker-empty';
    empty.textContent = 'No matches';
    empty.hidden = true;
    search.oninput = () => {
      const query = search.value.trim().toLocaleLowerCase();
      for (const row of list.children) row.hidden = !row.dataset.search.includes(query);
      empty.hidden = [...list.children].some(row => !row.hidden);
    };
    body.append(search, empty);
  }
  for (const option of options) {
    const row = document.createElement('button');
    const selected = option.index === control.selectedIndex;
    row.className = 'picker-option';
    row.type = 'button';
    row.disabled = option.disabled || (option.parentElement.tagName === 'OPTGROUP' && option.parentElement.disabled);
    row.setAttribute('aria-pressed', String(selected));
    row.dataset.search = option.textContent.toLocaleLowerCase();
    const names = control.id === 'loc' ? option.textContent.split(' › ') : [option.textContent];
    const name = names.pop();
    row.innerHTML = `<span><strong>${esc(name)}</strong>${names.length ? `<small>${esc(names.join(' › '))}</small>` : ''}</span>
      ${selected ? icon('check') : ''}`;
    row.onclick = () => {
      dismissShelfPicker();
      choose(option.value);
    };
    list.append(row);
  }
  body.append(list);
  dialog.showModal();
  list.querySelector('[aria-pressed="true"]')?.focus();
}

function showShelfCalendar(control, label, opener, choose) {
  const dialog = openShelfPicker(label.replace(/\s*\*$/, ''), opener);
  const body = dialog.querySelector('.shelf-picker-content');
  const today = localDate();
  const [initialYear, initialMonth] = (control.value || today).split('-').map(Number);
  let year = initialYear;
  let month = initialMonth - 1;
  const iso = (y, m, d) => [String(y).padStart(4, '0'), String(m + 1).padStart(2, '0'), String(d).padStart(2, '0')].join('-');
  const dateAt = (y, m, d) => {
    const date = new Date(0);
    date.setFullYear(y, m, d);
    date.setHours(12, 0, 0, 0);
    return date;
  };
  function commitDate(value) {
    dismissShelfPicker();
    choose(value);
  }
  function showMonth(nextYear, nextMonth, focus) {
    if (nextYear < 1 || nextYear > 9999) return;
    year = nextYear;
    month = nextMonth;
    renderMonth();
    if (focus) body.querySelector(focus)?.focus({preventScroll: true});
  }
  function renderMonth() {
    body.innerHTML = `<div class="calendar-heading">
      <button class="icon-btn" type="button" aria-label="Previous month" data-prev>${icon('back')}</button>
      <button class="calendar-month-label" type="button" aria-label="${pickerMonths[month]} ${year}. Choose month and year" data-jump>${pickerMonths[month]} ${year}</button>
      <button class="icon-btn" type="button" aria-label="Next month" data-next>${icon('back')}</button>
      </div>
      <div class="calendar-grid">${['Mo', 'Tu', 'We', 'Th', 'Fr', 'Sa', 'Su'].map(day => `<span class="calendar-weekday" aria-hidden="true">${day}</span>`).join('')}</div>
      <div class="calendar-footer">${!control.required && control.value ? '<button class="text-btn" type="button" data-clear>Clear date</button>' : ''}
        <button class="text-btn" type="button" data-today>Today</button></div>`;
    body.querySelector('[data-prev]').onclick = () => showMonth(month === 0 ? year - 1 : year, (month + 11) % 12, '[data-prev]');
    body.querySelector('[data-next]').onclick = () => showMonth(month === 11 ? year + 1 : year, (month + 1) % 12, '[data-next]');
    body.querySelector('[data-jump]').onclick = showMonthChooser;
    body.querySelector('[data-today]').onclick = () => commitDate(today);
    if (body.querySelector('[data-clear]')) body.querySelector('[data-clear]').onclick = () => commitDate('');
    const grid = body.querySelector('.calendar-grid');
    const offset = (dateAt(year, month, 1).getDay() + 6) % 7;
    for (let index = 0; index < offset; index++) grid.append(document.createElement('span'));
    const days = dateAt(year, month + 1, 0).getDate();
    for (let day = 1; day <= days; day++) {
      const value = iso(year, month, day);
      const button = document.createElement('button');
      button.type = 'button';
      button.className = 'calendar-day';
      button.textContent = day;
      button.setAttribute('aria-label', day + ' ' + pickerMonths[month] + ' ' + year);
      button.setAttribute('aria-pressed', String(control.value === value));
      if (value === today) button.setAttribute('aria-current', 'date');
      button.onclick = () => commitDate(value);
      grid.append(button);
    }
  }
  function showMonthChooser() {
    body.innerHTML = `<div class="calendar-year"><label for="shelfCalendarYear">Year</label>
      <input id="shelfCalendarYear" type="number" min="1" max="9999" inputmode="numeric" value="${year}"></div>
      <div class="calendar-month-grid"></div><button class="text-btn" type="button" data-days>Back to days</button>`;
    const yearField = body.querySelector('input');
    pickerMonths.forEach((name, index) => {
      const button = document.createElement('button');
      button.type = 'button';
      button.className = 'picker-option';
      button.textContent = name.slice(0, 3);
      button.setAttribute('aria-label', name);
      button.setAttribute('aria-pressed', String(index === month));
      button.onclick = () => {
        const nextYear = yearField.valueAsNumber;
        if (!Number.isInteger(nextYear) || nextYear < 1 || nextYear > 9999) {
          yearField.focus();
          return;
        }
        showMonth(nextYear, index, '[data-jump]');
      };
      body.querySelector('.calendar-month-grid').append(button);
    });
    body.querySelector('[data-days]').onclick = () => showMonth(year, month, '[data-jump]');
    body.querySelector('.picker-option[aria-pressed="true"]').focus({preventScroll: true});
  }
  renderMonth();
  dialog.showModal();
  (body.querySelector('.calendar-day[aria-pressed="true"]') || body.querySelector('[data-jump]')).focus();
}

function requestShelfPhoto(target, source) {
  if (mediaRequest) return;
  const token = ++mediaSequence;
  const owner = target === 'shopping' ? shoppingDraft : draft;
  mediaRequest = {target, owner, token, scanner: scanToken};
  if (target === 'scan') scanStatus('Opening gallery…');
  AndroidHost.choosePhoto(source, token, target === 'scan');
}

window.nativePickedPhoto = function (token, value, error) {
  if (mediaRequest?.token !== token) return;
  const {target, owner, scanner} = mediaRequest;
  mediaRequest = null;
  if (target === 'scan') {
    if (modal !== 'scanner' || scanner !== scanToken) return;
    if (value) reviewCode(value, 'image');
    else scanStatus(error || '');
    return;
  }
  if (target === 'shopping' ? modal !== 'shoppingEdit' || owner !== shoppingDraft : view !== 'add' || owner !== draft) return;
  if (error) return toast(error);
  if (!value) return;
  if (target === 'attachment') {
    owner.attachments ??= [];
    if (owner.attachments.length >= 5) return toast('You can attach up to 5 files per item.');
    owner.attachments.push({name: 'Photo ' + localDate() + ' ' + Date.now().toString().slice(-6) + '.jpg', type: 'image/jpeg', data: value});
  } else {
    owner.photo = value;
  }
  if (target === 'shopping') renderModal();
  else render();
};

const saveItemWithPhoto = saveItem;
saveItem = function (event) {
  if (mediaRequest?.owner === draft && ['item', 'attachment'].includes(mediaRequest.target)) {
    event.preventDefault();
    return toast('Wait for the photo to finish loading.');
  }
  return saveItemWithPhoto(event);
};

const saveShoppingWithPhoto = saveShopping;
saveShopping = function (event) {
  if (mediaRequest?.target === 'shopping' && mediaRequest.owner === shoppingDraft) {
    event.preventDefault();
    return toast('Wait for the photo to finish loading.');
  }
  return saveShoppingWithPhoto(event);
};

function installPhotoButtons(id, target) {
  const input = document.getElementById(id);
  if (!input || input.dataset.shelfPhoto) return;
  input.dataset.shelfPhoto = 'true';
  const actions = document.createElement('div');
  actions.className = 'shelf-photo-actions';
  actions.innerHTML = `<button class="secondary" type="button" data-camera>${icon('camera')}Take photo</button>
    <button class="secondary" type="button" data-gallery>Gallery</button>`;
  actions.querySelector('[data-camera]').onclick = () => requestShelfPhoto(target, 'camera');
  actions.querySelector('[data-gallery]').onclick = () => requestShelfPhoto(target, 'gallery');
  if (target === 'attachment') {
    input.accept = 'application/pdf,.pdf,image/jpeg,image/png,image/webp';
    const chooseFile = document.createElement('button');
    chooseFile.type = 'button';
    chooseFile.className = 'text-btn';
    chooseFile.textContent = 'Choose file';
    chooseFile.onclick = () => input.click();
    input.insertAdjacentElement('afterend', chooseFile);
  } else {
    const label = input.labels[0];
    if (label) {
      const header = document.createElement('div');
      header.className = label.className + ' shelf-photo-heading';
      header.innerHTML = label.innerHTML;
      label.replaceWith(header);
    }
  }
  input.classList.add('picker-original');
  input.insertAdjacentElement('afterend', actions);
}

const renderBeforeShelfPickers = renderModal;
renderModal = function () {
  renderBeforeShelfPickers();
  phone.querySelectorAll('#screen select, #overlay select, #screen input[type="date"], #overlay input[type="date"]').forEach(installPickerControl);
  installPhotoButtons('photo', 'item');
  installPhotoButtons('shoppingPhoto', 'shopping');
  installPhotoButtons('bill', 'attachment');
};
renderModal();
