"""Build a deterministic indexed atlas with individually inflated entries."""
import shutil,struct,sys,zlib
from pathlib import Path
src,dst=map(Path,sys.argv[1:])
if dst.resolve() in (src.resolve(),src.resolve().parent):raise ValueError('invalid output')
dst.mkdir(exist_ok=True,parents=True)
shutil.copytree(src/'fonts',dst/'fonts',dirs_exist_ok=True)
items=sorted((src/'dawn').glob('*.webp'))
data=[(p.stem.encode(),zlib.compress(p.read_bytes(),9)) for p in items]
data.append((b'rules',(src/'dawn/rules.z').read_bytes()))
data.append((b'gameplay',zlib.compress((Path(__file__).resolve().parents[1]/'engine/gameplay.lua').read_bytes(),9)))
with (dst/'world.atlas').open('wb') as out:
    out.write(struct.pack('>4sI',b'IRX1',len(data)))
    for name,payload in data:
        out.write(struct.pack('>20sI',name,len(payload)))
    for _,payload in data:out.write(payload)
