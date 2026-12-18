"""Start the shipped server in an isolated folder and exercise hot updates."""
import hashlib
import io
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import time
import urllib.request
import zlib

root=Path(__file__).resolve().parents[1]
url='http://127.0.0.1:8456/content/v2/'
def manifest():
    with urllib.request.urlopen(url+'manifest',timeout=5) as response:
        return json.load(response)['files']

with tempfile.TemporaryDirectory(prefix='Dawn server ') as folder:
    tmp=Path(folder)
    for name in ('server.py','catalog.json','content_packs.py','combat.py','wire.py','payments.py','gameplay.lua'):
        shutil.copy(root/'server'/name,tmp)
    source=root/'android/app/src/main/assets/dawn'
    target=tmp/'content'
    shutil.copytree(source,target)
    shutil.copyfile(root/"engine/rules.lua",target/"rules.lua")
    env=dict(os.environ,HOST='127.0.0.1',LOCAL_TEST='1',PYTHONUTF8='0',STATE_DIRECTORY=str(tmp))
    command=[sys.executable,'-X','utf8=0','server.py']
    if len(sys.argv)>1:
        shutil.copytree(sys.argv[1],tmp,dirs_exist_ok=True)
        command=[str(tmp/'DawnServer.exe')]
    server=subprocess.Popen(command,cwd=tmp,env=env)
    try:
        for i in range(50):
            if server.poll() is not None:raise RuntimeError('Startup failed')
            try:
                first=manifest()
                break
            except OSError:time.sleep(.2)
        else:raise TimeoutError('No server response')
        assert len(first)==25, first
        for name,entry in first.items():
            raw=(tmp/'gameplay.lua').read_text(encoding='utf-8').replace('-- extensions','').encode() if name=='gameplay' else (target/(name+('.lua' if name=='rules' else '.webp'))).read_bytes()
            assert entry['hash']==hashlib.sha256(raw).hexdigest()
            with urllib.request.urlopen(url+'pack/'+name+'/'+entry['hash']) as r:
                assert zlib.decompress(r.read())==raw
        rules=target/'rules.lua'
        original=rules.read_bytes()
        rules.write_bytes(b'return os.execute("invalid")')
        assert manifest()==first
        rules.write_bytes(original.replace(b'march = 1.0',b'march = 1.2'))
        assert manifest()['rules']!=first['rules']
        rules.write_bytes(original)
        (target/'icons.webp').write_bytes(b'truncated')
        assert manifest()==first
        shutil.copyfile(source/'title.webp',target/'icons.webp')
        changed=manifest()
        assert [k for k in first if first[k]!=changed[k]]==['icons']
        assert changed['icons']['hash']==first['title']['hash']
        assert manifest()==changed
        assert (tmp/'world.sqlite').is_file()
        subprocess.run([sys.executable,str(root/'scripts/test_wire.py'),str(tmp)],check=True)
        (target/'festival.webp').write_bytes((target/'title.webp').read_bytes())
        assert 'festival' in manifest()
        (target/'bonus.lua').write_text('local prior=rules; rules=function(op,...) if op==14 then return 19,100,100,1 end return prior(op,...) end',encoding='utf-8')
        changed=manifest()
        assert changed['gameplay']!=first['gameplay']
        (target/'bonus.lua').write_text('not a valid chunk!',encoding='utf-8')
        assert manifest()==changed
        print('Startup, WebP and Lua pack roundtrip, invalid edit, single-file publish and repeat passed')
    finally:
        server.terminate()
        server.wait(timeout=10)
