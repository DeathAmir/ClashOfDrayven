from pathlib import Path
import zlib
src=Path("engine/gameplay.lua").read_bytes()
packed=zlib.compress(src,9)
Path("engine/gameplay.inc").write_text(",\n".join(",".join(str(b) for b in packed[i:i+24]) for i in range(0,len(packed),24))+"\n")
