"""Zlib packs for game artwork and bounded Lua balance tables."""
import hashlib
import os
import struct
import threading
import re
import zlib
from pathlib import Path

NAMES = ('city','army','heroes','mages','panels','title','icons','valley','loading','kings','fx','barracks','hud','town','military','defenses','loot','magic','market','rules')
LIMIT = 8*1024*1024

def validate(name,data):
    if name=='rules':
        keys=('march','damage','defense','heal','solar','freeze','cooldown','siege')
        pattern=r'return [{]' + ''.join(r'\s*'+k+r'\s*=\s*([0-9]+(?:[.][0-9]+)?)\s*,' for k in keys)+r'\s*[}]\s*'
        match=re.fullmatch(pattern,data.decode('ascii'))
        if not match or len(data)>2048 or any(len(v)>12 or not .1<=float(v)<=limit for v,limit in zip(match.groups(),(2,3,3,200,300,5,12,8))):
            raise ValueError('unsupported Lua rules')
    elif len(data)<32 or data[:4]!=b'RIFF' or data[8:12]!=b'WEBP' or int.from_bytes(data[4:8],'little')+8!=len(data):
        raise ValueError('bad WebP')

class Publisher:
    def __init__(self, source, cache):
        self.source=Path(source)
        self.cache=Path(cache)
        self.entries={}
        self.lock=threading.Lock()

    def refresh(self):
        with self.lock:
            self.cache.mkdir(parents=True,exist_ok=True)
            for name in NAMES:
                path=self.source/(name+('.lua' if name=='rules' else '.webp'))
                if name=='rules' and not path.is_file() and self.source.name=='dawn':
                    path=Path(__file__).resolve().parents[1]/'engine'/'rules.lua'
                if not path.is_file() or path.is_symlink():
                    self.entries.pop(name,None)
                    continue
                try:
                    stat=path.stat()
                    stamp=(stat.st_mtime_ns,stat.st_size,stat.st_ino)
                    if self.entries.get(name,(None,))[0]==stamp:
                        continue
                    if stat.st_size>LIMIT:raise ValueError('too large')
                    data=path.read_bytes()
                    validate(name,data)
                    digest=hashlib.sha256(data).hexdigest()
                    dest=self.cache/(name+'-'+digest+'.z')
                    if not dest.exists():
                        tmp=dest.with_suffix('.tmp')
                        tmp.write_bytes(zlib.compress(data,9))
                        os.replace(tmp,dest)
                    self.entries[name]=(stamp,digest,len(data))
                except (ValueError,OSError,struct.error) as error:
                    print('Keeping previous pack:',name,error,flush=True)
            return {k:{'hash':v[1],'bytes':v[2]} for k,v in self.entries.items()}

    def open_pack(self,name,digest):
        with self.lock:
            if name not in self.entries or self.entries[name][1]!=digest:
                raise ValueError('refresh_manifest')
            return (self.cache/(name+'-'+digest+'.z')).open('rb')
