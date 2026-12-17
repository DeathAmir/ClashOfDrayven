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
import zipfile

root=Path(__file__).resolve().parents[1]
url='http://127.0.0.1:8456/content/v1/'
def manifest():
    with urllib.request.urlopen(url+'manifest',timeout=5) as response:
        return json.load(response)['files']

with tempfile.TemporaryDirectory(prefix='Dawn server ') as folder:
    tmp=Path(folder)
    for name in ('server.py','catalog.json','content_packs.py'):
        shutil.copy(root/'server'/name,tmp)
    source=root/'android/app/src/main/assets/dawn'
    target=tmp/'content'
    shutil.copytree(source,target)
    env=dict(os.environ,HOST='127.0.0.1',PYTHONUTF8='0',STATE_DIRECTORY=str(tmp))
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
        assert len(first)==9, first
        for name,entry in first.items():
            raw=(source/(name+'.png')).read_bytes()
            assert entry['hash']==hashlib.sha256(raw).hexdigest()
            with urllib.request.urlopen(url+'pack/'+name+'/'+entry['hash']) as r:
                with zipfile.ZipFile(io.BytesIO(r.read())) as z:
                    assert z.namelist()==[name+'.png']
                    assert z.read(name+'.png')==raw
        (target/'icons.png').write_bytes(b'truncated')
        assert manifest()==first
        shutil.copyfile(source/'title.png',target/'icons.png')
        changed=manifest()
        assert [k for k in first if first[k]!=changed[k]]==['icons']
        assert changed['icons']['hash']==first['title']['hash']
        assert manifest()==changed
        assert (tmp/'world.sqlite').is_file()
        print('Startup, PNG pack roundtrip, invalid edit, single-file publish and repeat passed')
    finally:
        server.terminate()
        server.wait(timeout=10)
