from pathlib import Path
import hashlib,json,re
import xml.etree.ElementTree as ET

project=Path(__file__).resolve().parents[1]
source=project.parent/'prototype'/'nestkeep-prototype.html'
html=source.read_text(encoding='utf-8')
app_name=ET.parse(project/'app'/'src'/'main'/'res'/'values'/'strings.xml').findtext("string[@name='app_name']")
# Keep the identifier used by the backup writer and validator stable so older exports still open.
html=re.sub(r'(?<!app:\x27)(?<!app!==\x27)NestKeep',lambda match:app_name,html)
html=html.replace('nestkeep-backup.json','shelf-check-backup.json')
html=html.replace(f'{app_name} · Design preview',app_name)
runtime=(project/'tools'/'native-runtime.js').read_text(encoding='utf-8')
bootstrap='''<script>
const androidStorageGet=Storage.prototype.getItem;
const androidStorageSet=Storage.prototype.setItem;
Storage.prototype.getItem=function(key){return key==='nk-complete-v2'?AndroidHost.loadState():androidStorageGet.call(this,key)};
Storage.prototype.setItem=function(key,value){if(key==='nk-complete-v2'){AndroidHost.saveState(String(value));return;}androidStorageSet.call(this,key,value)};
</script>'''
html=html.replace('<style>',bootstrap+'<style>',1)
native_css='''
html,body{margin:0;padding:0;background:#000;height:100%;overscroll-behavior:none}
/* WebView's default blue tap overlay is separate from the design's keyboard focus ring. */
*,*::before,*::after{-webkit-tap-highlight-color:transparent}
:root{accent-color:#ff4500}
.workspace{display:block!important;padding:0!important;min-height:0!important;max-width:none!important;margin:0!important}
.left,.review,.preview-label,.below,.statusbar,.camera,.home-bar{display:none!important}
.center{display:block!important;margin:0;padding:0}
.phone{width:100%!important;height:100dvh!important;height:100vh;min-height:0!important;border:0!important;border-radius:0!important;box-shadow:none!important;margin:0}
.screen{padding-top:22px!important}.bottom{padding-bottom:18px!important}
'''
html=html.replace('</style>',native_css+'</style>',1)
app_css='\n'.join((project/'tools'/file).read_text(encoding='utf-8')
                  for file in ('native-pickers.css','native-storage-labels.css'))
html=html.replace('</style>',app_css+'\n</style>',1)
html=html.replace("matchMedia('(prefers-color-scheme:dark)').matches",'AndroidHost.isSystemDark()')
html=html.replace('6500000','67108864').replace('6.5 MB','64 MB')
html=html.replace('This backup is too large for the prototype.','This backup exceeds 64 MB.')
html=html.replace('Could not save. Browser storage may be unavailable or full. Nothing was changed.','Could not save to your phone. Your previous inventory was kept.')
html=html.replace('System notifications are simulated.','Android reminders use your selected date.')
html=html.replace('Notification delivery is simulated in this design preview.','Enable Android notifications in Settings to receive expiry reminders.')
html=html.replace('In-app reminder controls work here. Android push notifications will come with the app.','Reminders are scheduled for 9:00 a.m. local time. Android may deliver them later.')
html=html.replace('Backup restored. Your design notes were kept.','Backup restored.')
html=html.replace(' Your design feedback stays.','')
html=html.replace('recentStoreNames,appearance},null,2)', 'recentStoreNames,appearance})')

html=html.replace('For this preview,','For this app,').replace('for this prototype','for this app')
html=html.replace('Decoding needs a supported browser.','Scanning runs on your phone.')
html=html.replace('Camera access is optional. You can also scan an image or type a code.','Use the Android camera, scan an image, or enter a code.')
html=re.sub(r'<button class="text-btn" style="margin-top:14px" onclick="reviewCode\(\x278901234567890\x27,\x27demo\x27\)">Try a labelled sample scan</button>','',html)
version=re.search(r'versionName = "([^"]+)"',(project/'app'/'build.gradle.kts').read_text(encoding='utf-8')).group(1)
app_runtime='\n'.join((project/'tools'/file).read_text(encoding='utf-8')
                      for file in ('native-pickers.js','native-storage-labels.js'))
html=html.replace('</script></body>',f'const shelfCheckVersion = {json.dumps(version)};\n'+runtime+'\n'+app_runtime+'\n</script></body>')
if runtime not in html:raise RuntimeError('Runtime insertion failed')
csp="default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline' data:; img-src data: content:; media-src blob:; object-src 'none'; base-uri 'none'; form-action 'none'"
html=html.replace('<head>','<head><meta http-equiv="Content-Security-Policy" content="'+csp+'">',1)
assets=project/'app'/'src'/'main'/'assets'
assets.mkdir(parents=True,exist_ok=True)
(assets/'index.html').write_text(html,encoding='utf-8')
metadata={'prototype_sha256':hashlib.sha256(source.read_bytes()).hexdigest(),'asset_sha256':hashlib.sha256(html.encode()).hexdigest(),'app':app_name,'version':version,'interface':'approved offline UI with Android platform integrations'}
(assets/'build-info.json').write_text(json.dumps(metadata,indent=2),encoding='utf-8')
print('Prepared Android interface and native integrations.')
