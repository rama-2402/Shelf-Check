from pathlib import Path
import re

root = Path(__file__).parent
source = (root / 'index.html').read_text(encoding='utf-8')
css = re.search(r'<style>(.*?)</style>', source, re.S).group(1)
body = re.search(r'<body>(.*?)<script>', source, re.S).group(1)
script = re.search(r'<script>(.*?)</script>', source, re.S).group(1)
features = (root / 'final-features.js').read_text(encoding='utf-8')
features += '\n' + (root / 'shopping-and-theme.js').read_text(encoding='utf-8')
features += '\n' + (root / 'shopping-extras.js').read_text(encoding='utf-8')
features += '\n' + (root / 'navigation-motion.js').read_text(encoding='utf-8')
script = script.replace("locations.push(...read('nk-extra-locations-v1',[]));document.getElementById('brand')", features + "\ndocument.getElementById('brand')")
script = script.replace('add:addForm,settings}[view]', 'add:addForm,settings,reminders,activity,shopping}[view]')
home_overview = '''<div class="home-overview" aria-label="Inventory overview"><button type="button" onclick="filter='all';navigate('items')">${icon('box')}<strong>${items.length}</strong><span>items</span></button><button type="button" onclick="openLocation(currentLoc)">${icon('folder')}<strong>${locations.length}</strong><span>locations</span></button></div>'''
script, home_banners = re.subn(r'<div class="hero"><span class="eyebrow">A PLACE FOR EVERYTHING</span>[\s\S]*?(?=<div class="section-head"><h2>Your spaces</h2>)', lambda m: home_overview, script)
assert home_banners == 1, 'Home banner changed; check compact overview placement.'
# Retain the live bottom bar while legacy view renderers refresh their content.
script, nav_writes = re.subn(r"document\.getElementById\('nav'\)\.innerHTML=([\s\S]*?);(?=(?:document\.getElementById\('feedbackScreen'\)|applyTheme\(\)))", lambda m: 'writeLegacyNav(' + m.group(1) + ');', script)
assert nav_writes == 2, 'Bottom navigation renderer changed; check persistent navigation integration.'
script = script.replace("if(theme==='system')render()", "if(theme==='system')applyTheme()")
script = script.replace('const paths={', "const paths={scan:'M4 8V4h4M16 4h4v4M20 16v4h-4M8 20H4v-4M4 12h16',shopping:'M3 3h2l3 12h10l3-9H6M9 20h.01M18 20h.01',")
script = script.replace('Includes items, locations, photos, bills and history.', 'Includes items, shopping lists, locations, photos, bills and history.')
# Window.location is unforgeable in browsers: a global function named location
# prevents the entire script from starting, even though a plain Node VM accepts it.
script = re.sub(r'\blocation(?=\s*\()', 'getLocation', script)
body = body.replace('<div class="screen" id="screen"></div>', '<div class="screen" id="screen"><div class="hero"><span class="eyebrow">YOUR PERSONAL INVENTORY</span><h2>NestKeep</h2><p>Starting your interactive preview…</p></div></div>')
body = body.replace('<div class="theme-switch" id="themes"></div>', '<div class="theme-switch" id="themes"></div><div id="appearanceControls"></div>')
css += '\n' + (root / 'final-styles.css').read_text(encoding='utf-8')
css += '\n' + (root / 'shopping-and-theme.css').read_text(encoding='utf-8')
css += '\n' + (root / 'shopping-extras.css').read_text(encoding='utf-8')
css += '\n' + (root / 'navigation-motion.css').read_text(encoding='utf-8')
# A standalone copy also works without the conversation host.
standalone = source.replace(re.search(r'<style>(.*?)</style>', source, re.S).group(1), css)
standalone = standalone.replace(re.search(r'<script>(.*?)</script>', source, re.S).group(1), script)
standalone = standalone.replace(re.search(r'<body>(.*?)<script>', source, re.S).group(1), body)
(root / 'nestkeep-prototype.html').write_text(standalone, encoding='utf-8')
css = css.replace(':root{', '#nestkeep-preview{').replace('body{', '#nestkeep-preview{')
css = css.replace('background:#eef0f3;', 'background:transparent;')
css += '\n#nestkeep-preview .workspace{min-height:0;padding:16px 8px;gap:24px} #nestkeep-preview .phone{height:800px} @media(max-width:700px){#nestkeep-preview .phone{height:760px;min-height:0}}'
icon_start = script.index('const paths=')
icon_end = script.index('function esc(')
script = script[:icon_start] + '''const iconMap={scan:'scan-line',shopping:'shopping-cart',box:'package',folder:'folder',home:'house',plus:'plus',minus:'minus',bell:'bell',settings:'settings',chevron:'chevron-right',back:'chevron-left',move:'arrow-right-left',calendar:'calendar-days',clip:'paperclip',file:'file-text',book:'book-open',battery:'battery-full',medical:'briefcase-medical',coffee:'coffee',sofa:'armchair',kitchen:'cooking-pot',archive:'archive',cloud:'cloud-upload',phone:'smartphone',check:'check',close:'x',camera:'camera',wifi:'wifi',signal:'signal',sun:'sun',edit:'pencil',search:'search'};
function icon(n,cls=''){return `<i data-lucide="${iconMap[n]||'package'}" class="${cls}" aria-hidden="true"></i>`}
function refreshIcons(){try{if(globalThis.lucide?.createIcons)lucide.createIcons({attrs:{width:22,height:22}})}catch{}}
''' + script[icon_end:]
script = script.replace('document.getElementById(\'overlay\').innerHTML=html}', "document.getElementById('overlay').innerHTML=html;refreshIcons()}")
script = script.replace("function persist(k,v){try{", "function persist(k,v){if(window.openai?.setWidgetState){window.openai.setWidgetState({modelContent:{feedback:notes.slice(-15).map(n=>({screen:n.screen,theme:n.theme,text:n.text.slice(0,500)})),theme},privateContent:{view,currentLoc,selected}}).catch(()=>{})}try{")
script += '''
const saved=window.openai?.widgetState;
function restoreWidget(s){if(!s)return;const before=JSON.stringify([view,currentLoc,selected,theme,notes]);const state=s.privateContent||{};if(state.view&&['home','items','locations','settings','detail','reminders','activity','shopping'].includes(state.view))view=state.view;if(state.currentLoc&&getLocation(state.currentLoc))currentLoc=state.currentLoc;if(state.selected&&items.some(i=>i.id===state.selected))selected=state.selected;if(view==='detail'&&!items.some(i=>i.id===selected))view='items';if(!notes.length&&s.modelContent?.feedback)notes=s.modelContent.feedback;if(s.modelContent?.theme)theme=s.modelContent.theme;if(before!==JSON.stringify([view,currentLoc,selected,theme,notes]))render()}
restoreWidget(saved);
window.addEventListener('openai:set_globals',event=>restoreWidget(event.detail?.globals?.widgetState));
'''
# Scoped styles keep the product independent of conversation styles.
fragment = '<div id="nestkeep-preview">\n<style>\n@scope (#nestkeep-preview) {\n' + css + '\n}\n</style>\n' + body + '\n</div>\n<script>\n' + script + '\n</script>\n'
(root / 'nestkeep-preview.html').write_text(fragment, encoding='utf-8')
(root / 'nestkeep-final.html').write_text(fragment, encoding='utf-8')
(root / 'nestkeep-fixed.html').write_text(fragment, encoding='utf-8')
(root / 'nestkeep-shopping.html').write_text(fragment, encoding='utf-8')
(root / 'nestkeep-amoled.html').write_text(fragment, encoding='utf-8')
(root / 'nestkeep-navigation.html').write_text(fragment, encoding='utf-8')
(root / 'nestkeep-home.html').write_text(fragment, encoding='utf-8')
(root / 'preview-check.js').write_text(script, encoding='utf-8')
