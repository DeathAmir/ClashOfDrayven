"""One ZIP per changed PNG. Only explicitly named graphics can be published."""
import hashlib
import os
import struct
import threading
import zipfile
import zlib
from pathlib import Path

NAMES = ('city','army','heroes','mages','panels','title','icons','valley','loading')
LIMIT = 8*1024*1024

def validate(data):
    if not data.startswith(b'\x89PNG\r\n\x1a\n') or len(data)>LIMIT:
        raise ValueError('bad PNG')
    pos=8
    while pos+12<=len(data):
        size, kind=struct.unpack_from('>I4s',data,pos)
        end=pos+8+size
        if end+4>len(data) or zlib.crc32(data[pos+4:end])!=int.from_bytes(data[end:end+4],'big'):
            raise ValueError('incomplete PNG')
        if pos==8:
            w,h=struct.unpack_from('>II',data,pos+8)
            if kind!=b'IHDR' or not (32<=w<=4096 and 32<=h<=4096 and w*h<=4194304):
                raise ValueError('unsupported dimensions')
        pos=end+4
        if kind==b'IEND' and pos==len(data):
            return
    raise ValueError('missing PNG end')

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
                path=self.source/(name+'.png')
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
                    validate(data)
                    digest=hashlib.sha256(data).hexdigest()
                    dest=self.cache/(name+'-'+digest+'.zip')
                    if not dest.exists():
                        tmp=dest.with_suffix('.tmp')
                        with zipfile.ZipFile(tmp,'w',zipfile.ZIP_STORED) as archive:
                            archive.writestr(name+'.png',data)
                        os.replace(tmp,dest)
                    self.entries[name]=(stamp,digest,len(data))
                except (ValueError,OSError,struct.error) as error:
                    print('Keeping previous pack:',name,error,flush=True)
            return {k:{'hash':v[1],'bytes':v[2]} for k,v in self.entries.items()}

    def open_pack(self,name,digest):
        with self.lock:
            if name not in self.entries or self.entries[name][1]!=digest:
                raise ValueError('refresh_manifest')
            return (self.cache/(name+'-'+digest+'.zip')).open('rb')
