"""Reproducible Android SDK build for hosts where Gradle daemon IPC is unavailable."""
from pathlib import Path
from tempfile import TemporaryDirectory
import os,re,subprocess,sys,zipfile,xml.etree.ElementTree as ET

root=Path(__file__).resolve().parents[1]
sdk=Path(os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT') or Path.home()/'AppData'/'Local'/'Android'/'Sdk')
jdk=Path(os.environ.get('JAVA_HOME',r'C:\Program Files\Android\Android Studio\jbr'))
tools=sdk/'build-tools'/'36.0.0'
android=sdk/'platforms'/'android-36'/'android.jar'
out=root/'build'/'offline'
out.mkdir(parents=True,exist_ok=True)
env=os.environ.copy();env['JAVA_HOME']=str(jdk)
def run(*args):
 print('Running '+Path(str(args[0])).name,flush=True)
 # Windows SDK tools can reject absolute paths containing non-ASCII characters.
 command=[str(a.relative_to(root)) if isinstance(a,Path) and a.is_relative_to(root) else str(a) for a in args]
 subprocess.run(command,check=True,env=env,cwd=root)
run(sys.executable,root/'tools'/'build_assets.py')
gradle=(root/'app'/'build.gradle.kts').read_text(encoding='utf-8')
version=re.search(r'versionName = "([^"]+)"',gradle).group(1)
version_code=re.search(r'versionCode = (\d+)',gradle).group(1)
manifest=ET.parse(root/'app'/'src'/'main'/'AndroidManifest.xml')
ET.register_namespace('android','http://schemas.android.com/apk/res/android')
manifest.getroot().set('package','app.nestkeep.inventory')
manifest.write(out/'AndroidManifest.xml',encoding='utf-8',xml_declaration=True)
compiled=out/'resources.zip';java=out/'generated';java.mkdir(exist_ok=True)
resource_dir=root/'app'/'src'/'main'/'res'
resource_input=out/'resource-input.zip'
with zipfile.ZipFile(resource_input,'w') as archive:
 for file in sorted(resource_dir.rglob('*')):
  if file.is_file():archive.write(file,file.relative_to(resource_dir.parent).as_posix())
run(tools/'aapt2.exe','compile','--zip',resource_input,'-o',compiled)
run(tools/'aapt2.exe','link','-I',android,'--manifest',out/'AndroidManifest.xml','--java',java,'--min-sdk-version','26','--target-sdk-version','36','--version-code',version_code,'--version-name',version,'-o',out/'resources.apk',compiled)
sources=list((root/'app'/'src'/'main'/'java').rglob('*.java'))+list(java.rglob('*.java'))
zxing=root/'app'/'libs'/'zxing-core.jar'
if not zxing.is_file():
 gradle_home=Path(os.environ.get('GRADLE_USER_HOME') or Path.home()/'.gradle')
 cached=gradle_home/'caches'/'modules-2'/'files-2.1'/'com.google.zxing'/'core'/'3.5.0'
 zxing=next(cached.glob('*/core-3.5.0.jar'),None)
 if zxing is None:raise SystemExit('Sync the Android project with Gradle to download ZXing 3.5.0 before building offline.')
# Fresh compiler outputs keep classes from deleted features out of the APK.
with TemporaryDirectory(prefix='compile-',dir=out) as build_directory:
 classes=Path(build_directory)/'classes';classes.mkdir()
 classes_jar=Path(build_directory)/'classes.jar'
 dex=Path(build_directory)/'dex';dex.mkdir()
 zxing_classpath=zxing.relative_to(root) if zxing.is_relative_to(root) else zxing
 run(jdk/'bin'/'javac.exe','--release','17','-encoding','UTF-8','-classpath',str(android)+os.pathsep+str(zxing_classpath),'-d',classes,*sources)
 run(jdk/'bin'/'jar.exe','--create','--file',classes_jar,'-C',classes,'.')
 run(jdk/'bin'/'java.exe','-cp',tools/'lib'/'d8.jar','com.android.tools.r8.D8','--release','--min-api','26','--lib',android,'--output',dex,classes_jar,zxing)
 with zipfile.ZipFile(out/'resources.apk') as resources,zipfile.ZipFile(out/'unsigned.apk','w') as apk:
  for info in resources.infolist():apk.writestr(info,resources.read(info.filename))
  for file in dex.glob('*.dex'):apk.write(file,file.name,compress_type=zipfile.ZIP_DEFLATED)
  for file in (root/'app'/'src'/'main'/'assets').rglob('*'):
   if file.is_file():apk.write(file,'assets/'+file.relative_to(root/'app'/'src'/'main'/'assets').as_posix(),compress_type=zipfile.ZIP_DEFLATED)
run(tools/'zipalign.exe','-f','4',out/'unsigned.apk',out/'aligned.apk')
key=root/'.local-signing'/'debug.jks';key.parent.mkdir(exist_ok=True)
if not key.exists():run(jdk/'bin'/'keytool.exe','-genkeypair','-keystore',key,'-storepass','android','-keypass','android','-alias','androiddebugkey','-keyalg','RSA','-keysize','2048','-validity','10000','-dname','CN=Shelf Check Development,O=Android,C=IN')
result=out/f'Shelf-Check-{version}.apk'
run(jdk/'bin'/'java.exe','-jar',tools/'lib'/'apksigner.jar','sign','--ks',key,'--ks-pass','pass:android','--key-pass','pass:android','--out',result,out/'aligned.apk')
run(jdk/'bin'/'java.exe','-jar',tools/'lib'/'apksigner.jar','verify','--verbose',result)
print('Built '+str(result.relative_to(root)),flush=True)
