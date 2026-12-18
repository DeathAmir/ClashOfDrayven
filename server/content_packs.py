"""Zlib packs for game artwork and bounded Lua balance tables."""
import hashlib
import os
import struct
import threading
import re
import zlib
from pathlib import Path

NAMES = ('city','army','heroes','mages','panels','title','icons','valley','loading','kings','fx','barracks','hud','town','military','defenses','loot','magic','market','guide','frames','invaders','champions','war','forts','flags','rules','gameplay')
LIMIT = 8*1024*1024

def program(root,source):
    from lupa.lua54 import LuaRuntime
    code=(root/'gameplay.lua').read_text(encoding='utf-8-sig')
    mods=sorted(p for p in source.glob('*.lua') if p.stem not in ('gameplay','rules') and re.fullmatch('[a-z][a-z0-9_]{0,40}',p.stem) and not p.is_symlink())
    code=code.replace('-- extensions','\n'.join('do\n'+m.read_text(encoding='utf-8-sig')+'\nend' for m in mods))
    if len(code.encode())>65536:raise ValueError('Lua limit')
    lua=LuaRuntime(unpack_returned_tuples=True,register_eval=False,register_builtins=False)
    rules=lua.execute(code)
    if rules(13,'vanguard')!=1 or rules(1,'mage')[0]<=0:raise ValueError('invalid rules')
    return code.encode()

def validate(name,data):
    if name=='gameplay':return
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
            extra={p.stem for p in self.source.glob('*.webp') if re.fullmatch('[a-z][a-z0-9_]{0,39}',p.stem)}
            names=set(NAMES)|extra
            for old in set(self.entries)-names:self.entries.pop(old)
            for name in sorted(names):
                path=self.source/(name+('.lua' if name=='rules' else '.webp'))
                if name=='gameplay':
                    path=Path(__import__('sys').executable if getattr(__import__('sys'),'frozen',False) else __file__).resolve().parent/'gameplay.lua'
                if name=='rules' and not path.is_file() and self.source.name=='dawn':
                    path=Path(__file__).resolve().parents[1]/'engine'/'rules.lua'
                if not path.is_file() or path.is_symlink():
                    self.entries.pop(name,None)
                    continue
                try:
                    stat=path.stat()
                    stamp=(stat.st_mtime_ns,stat.st_size,stat.st_ino)
                    if name=='gameplay':stamp+=(tuple(sorted((p.name,p.stat().st_mtime_ns,p.stat().st_size) for p in self.source.glob("*.lua"))),)
                    if self.entries.get(name,(None,))[0]==stamp:
                        continue
                    if stat.st_size>LIMIT:raise ValueError('too large')
                    data=program(path.parent,self.source) if name=='gameplay' else path.read_bytes()
                    validate(name,data)
                    digest=hashlib.sha256(data).hexdigest()
                    dest=self.cache/(name+'-'+digest+'.z')
                    if not dest.exists():
                        tmp=dest.with_suffix('.tmp')
                        tmp.write_bytes(zlib.compress(data,9))
                        os.replace(tmp,dest)
                    self.entries[name]=(stamp,digest,len(data))
                except Exception as error:
                    print('Keeping previous pack:',name,error,flush=True)
            return {k:{'hash':v[1],'bytes':v[2]} for k,v in self.entries.items()}

    def open_pack(self,name,digest):
        with self.lock:
            if name not in self.entries or self.entries[name][1]!=digest:
                raise ValueError('refresh_manifest')
            return (self.cache/(name+'-'+digest+'.z')).open('rb')
