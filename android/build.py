"""Build with the Android SDK build tools, API 36, JDK 17, and Rust. No Gradle downloads."""
from pathlib import Path
import os, subprocess, shutil, zipfile
root=Path(__file__).resolve().parents[1]
app=root/'android'
sdk=Path(os.environ['ANDROID_HOME'])
tools=sdk/'build-tools'/'35.0.0'
platform=sdk/'platforms'/'android-36'/'android.jar'
java=Path(os.environ['JAVA_HOME'])/'bin'
out=root/'out'
out.mkdir(exist_ok=True)
def run(*cmd):
    subprocess.run([str(s) for s in cmd],check=True,cwd=root)
ext='.exe' if os.name=='nt' else ''
def j(name):return java/(name+ext)
target='aarch64-linux-android'
dll=Path(os.environ.get('CARGO_TARGET_DIR',root/'target'))/target/'release'/'libdurephone.so'
key=Path(os.environ['DURE_KEY']).resolve()
if not os.environ.get('DURE_STORE_PASSWORD') or not key.is_file() or root in key.parents:
    raise SystemExit('Supply a signing key outside the repository and DURE_STORE_PASSWORD.')
os.environ.setdefault('CARGO_TARGET_AARCH64_LINUX_ANDROID_RUSTFLAGS','-C link-arg=-Wl,-z,max-page-size=16384')
run('cargo','build','--locked','--release','--lib','--target',target)
for d in ['gen','classes','dex']:
    (out/d).mkdir(exist_ok=True)
run(tools/('aapt2'+ext),'compile','--dir',app/'res','-o',out/'compiled.zip')
run(tools/('aapt2'+ext),'link','-I',platform,'--manifest',app/'AndroidManifest.xml','--java',out/'gen','-o',out/'base.apk',out/'compiled.zip')
run(j('javac'),'-encoding','UTF-8','-source','17','-target','17','-cp',platform,'-d',out/'classes',*sorted((app/'src').glob('*.java')),*sorted((out/'gen').rglob('*.java')))
run(j('jar'),'cf',out/'app.jar','-C',out/'classes','.')
run(j('java'),'-cp',tools/'lib'/'d8.jar','com.android.tools.r8.D8','--release','--min-api','34','--lib',platform,'--output',out/'dex',out/'app.jar')
with zipfile.ZipFile(out/'base.apk','a') as z:
    z.write(out/'dex'/'classes.dex','classes.dex',zipfile.ZIP_DEFLATED)
    z.write(dll,'lib/arm64-v8a/libdurephone.so',zipfile.ZIP_STORED)
run(tools/('zipalign'+ext),'-P','16','-f','4',out/'base.apk',out/'aligned.apk')
signer=tools/'lib'/'apksigner.jar'
run(j('java'),'-jar',signer,'sign','--ks',key,'--ks-pass','env:DURE_STORE_PASSWORD','--out',out/'durephone.apk',out/'aligned.apk')
run(j('java'),'-jar',signer,'verify','--verbose',out/'durephone.apk')
print(out/'durephone.apk')
