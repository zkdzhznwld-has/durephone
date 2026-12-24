"""Gather third-party notices for the two release targets from the locked Cargo sources."""
import json, subprocess
from pathlib import Path
pkgs={}
for t in ['x86_64-pc-windows-gnu','aarch64-linux-android']:
    data=json.loads(subprocess.check_output(['cargo','metadata','--locked','--filter-platform',t,'--format-version','1']))
    for p in data['packages']:
        if p['source']:pkgs[(p['name'],p['version'])]=p
seen={}
entries=[]
for key,p in sorted(pkgs.items()):
    root=Path(p['manifest_path']).parent
    files=sorted(f for f in root.iterdir() if f.is_file() and f.name.lower().startswith(('license','licence','notice','copying','copyright')))
    if key[0]=='cesu8' and not files:
        text="Copyright 2012-2014 The Rust Project Developers and Eric Kidd.\n\n"+Path("LICENSE").read_text("utf8").split('contributors\n\n',1)[1]
        parts=[text]
    elif key[0]=='jni-sys-macros' and not files:
        parts=[(Path(pkgs['jni-sys',key[1]]['manifest_path']).parent/'LICENSE-MIT').read_text('utf8')]
    else:parts=[f.read_text('utf8') for f in files]
    assert parts,key
    refs=[]
    for text in parts:
        txt=text.strip()
        if txt not in seen:seen[txt]=len(seen)+1
        refs.append(str(seen[txt]))
    entries.append(f"{key[0]} {key[1]}   {p['license']}   notices {', '.join(refs)}")
Path("THIRD_PARTY_NOTICES.txt").write_text('DurePhone · third-party notices\n\n'+'\n'.join(entries)+'\n\n'+'\n\n'.join(f'--- {n} ---\n{t}' for t,n in seen.items())+'\n',encoding='utf8')
print(len(entries),'packages',len(seen),'notice texts')
