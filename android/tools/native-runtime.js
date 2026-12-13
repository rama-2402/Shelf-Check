// Android services back the approved interface; no remote page receives this bridge.
function nativeBase64(value){const bytes=value instanceof Uint8Array?value:new TextEncoder().encode(String(value));let encoded='';for(let offset=0;offset<bytes.length;offset+=32768)encoded+=String.fromCharCode(...bytes.subarray(offset,offset+32768));return btoa(encoded)}
download=function(name,value,mime='application/json'){try{AndroidHost.saveDocument(name,mime,nativeBase64(value))}catch{toast('Could not start file export. Please try again.')}};
const androidTheme=applyTheme;
applyTheme=function(){androidTheme();AndroidHost.systemBars(phone.classList.contains('dark'))};
const androidModal=renderModal;
function settingsCard(symbol, title, body) {
  return `<div class="settings-card"><h3>${icon(symbol)}${title}</h3>${body}</div>`;
}

settings = function () {
  const enabled = AndroidHost.notificationsEnabled();
  return header('Settings') +
    settingsCard('phone', 'Saved on your phone', `<p>${items.length} items · ${locations.length} locations</p>`) +
    settingsCard('cloud', 'Backup & restore', `
      <p>Save a copy to your phone or choose Google Drive in Android’s file picker, if available.</p>
      <button class="primary" onclick="showModal('export')">Save backup</button>
      <button class="secondary" style="margin-top:10px" onclick="showModal('restore')">Restore backup</button>`) +
    settingsCard('sun', 'Appearance', `<div class="theme-switch">${themeButtons()}</div>${appearanceControls()}`) +
    settingsCard('bell', 'Expiry reminders', `
      <p>${enabled ? 'Notifications are enabled.' : 'Notifications are off. You can still view in-app reminders.'}</p>
      <button class="primary" onclick="AndroidHost.enableNotifications()">${enabled ? 'Notification settings' : 'Enable notifications'}</button>
      <button class="secondary" style="margin-top:10px" onclick="navigate('reminders')">View reminders</button>`) +
    settingsCard('file', 'Activity history', '<button class="secondary" onclick="navigate(\'activity\')">View activity</button>') +
    settingsCard('check', 'Shelf Check ' + esc(shelfCheckVersion), `
      <button class="secondary" onclick="AndroidHost.testNotification()">Send a test notification</button>
      <button class="secondary" style="margin-top:10px" onclick="showModal('testerFeedback')">Share test feedback</button>`);
};
function openNativeAttachment(){const file=attachments(items.find(i=>i.id===selected))[attachmentIndex];if(file?.data)AndroidHost.openDocument(file.name,file.type,file.data.split(',')[1])}
startScanCamera = function () {
  if (modal !== 'scanner') return;
  stopScanner();
  scanStatus('Opening camera…');
  AndroidHost.scanCode(scanToken);
};
window.nativeScanResult=function(value,token){if(modal==='scanner'&&token===scanToken)reviewCode(value,'camera')};
window.nativeScanError=function(message,token){if(modal==='scanner'&&token===scanToken)scanStatus(message)};
const openNativeScanner = openScanner;
openScanner = function (target) {
  openNativeScanner(target);
  scanStatus('');
};
applyTheme();

renderModal = function () {
  let panel;
  if (modal === 'export') {
    panel = sheet('Save a backup', 'Includes inventory, shopping lists, photos and attachments.', `
      <div class="backup-actions">
        <button class="primary" onclick="exportInventoryBackup('phone')">${icon('phone')} Save to phone</button>
        <button class="secondary" onclick="exportInventoryBackup('drive')">${icon('cloud')} Save to Google Drive</button>
      </div>
      <button class="text-btn" onclick="copyInventoryBackup()">Copy backup text</button>`);
  } else if (modal === 'restore') {
    panel = sheet('Restore a backup', 'Choose a Shelf Check backup from your phone or Google Drive.', `
      <button class="primary" onclick="document.getElementById('restoreFile').click()">Choose backup file</button>
      <input class="picker-original" id="restoreFile" type="file" accept=".json,application/json" onchange="readBackupFile(this)">
      <details style="margin-top:14px"><summary>Paste backup text</summary>
        <div class="field"><label for="restoreText">Backup text</label><textarea id="restoreText" rows="4"></textarea></div>
        <button class="secondary" onclick="previewRestore(document.getElementById('restoreText').value)">Review backup</button>
      </details>`);
  } else if (modal === 'scanner') {
    panel = sheet('Scan a code', '', `
      <div class="scanner-actions">
        <button class="primary" type="button" onclick="startScanCamera()">${icon('camera')} Camera</button>
        <button class="secondary" type="button" onclick="requestShelfPhoto('scan','gallery')">Gallery</button>
      </div>
      <p id="scanStatus" class="scanner-status" role="status">${esc(scanState)}</p>
      <form class="scanner-manual" onsubmit="event.preventDefault();reviewCode(scanValue)">
        <div class="field"><label for="scanCode">Enter a code</label>
          <input id="scanCode" required maxlength="4096" placeholder="Type or paste" value="${esc(scanValue)}" oninput="scanValue=this.value">
        </div>
        <button class="secondary" type="submit">Review code</button>
      </form>`);
  } else if (modal === 'attachment') {
    const file = attachments(items.find(i => i.id === selected))[attachmentIndex];
    if (!file?.data) return androidModal();
    const preview = file.type.startsWith('image/')
      ? `<img class="attachment-preview" src="${esc(file.data)}" alt="${esc(file.name)}">` : '';
    panel = sheet(esc(file.name), 'Open with an app on your phone or save a copy.', preview + `
      <button class="primary" onclick="openNativeAttachment()">Open attachment</button>
      <button class="secondary" style="margin-top:10px" onclick="downloadAttachment()">Save a copy</button>`);
  } else if (modal === 'testerFeedback') {
    panel = sheet('Share test feedback', 'Tell us what you tried and what happened.', `
      <form onsubmit="shareTesterFeedback(event)">
        <div class="field"><label for="testerMessage">Feedback</label>
        <textarea id="testerMessage" rows="5" required maxlength="2500"
          placeholder="Steps, what you expected, and what happened"></textarea></div>
        <p class="field-hint">The report includes the app version and Android version. Please leave out personal inventory details.</p>
        <button class="primary" type="submit">Choose where to share</button>
      </form>`);
  } else {
    androidModal();
    return;
  }
  document.getElementById('overlay').innerHTML = panel;
}

function exportInventoryBackup(destination) {
  const today = localDate();
  const backup = makeBackup();
  if (new Blob([backup]).size > 67108864) {
    toast('This backup exceeds 64 MB.');
    return;
  }
  AndroidHost.saveBackup('shelf-check-' + today + '.json', backup, destination);
}

function copyInventoryBackup() {
  const backup = makeBackup();
  if (new Blob([backup]).size > 256000) {
    toast('This backup is too large to copy. Choose where to save it instead.');
    return;
  }
  AndroidHost.copyText(backup);
  toast('Backup copied');
}

function shareTesterFeedback(event) {
  event.preventDefault();
  const message = document.getElementById('testerMessage').value.trim();
  if (!message) {
    toast('Enter feedback before sharing.');
    return;
  }
  AndroidHost.shareFeedback(message);
}

readBackupFile = function (input) {
  const file = input.files[0];
  if (!file) return;
  if (file.size > 67108864) {
    toast('This backup exceeds 64 MB.');
    return;
  }
  const reader = new FileReader();
  reader.onload = () => {
    if (modal === 'restore' && input.isConnected) previewRestore(reader.result);
  };
  reader.onerror = () => toast('Could not open that backup. Check your connection or choose another file.');
  reader.readAsText(file);
};
