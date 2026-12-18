"""All layouts must be fixed, complete and playable with the same battle VM as PvP."""
import json,sys
from pathlib import Path
from lupa.lua54 import LuaRuntime
root=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(root/'server'))
import combat
source=(root/'server/gameplay.lua').read_bytes()
assert source==(root/'engine/gameplay.lua').read_bytes()
rule=LuaRuntime(unpack_returned_tuples=True).execute(source)
units={v['id']:v for v in json.loads((root/'server/catalog.json').read_text(encoding='utf-8'))['units']}
seen=set()
for stage in range(1,21):
    base=[]
    for i in range(1,65):
        cell=rule(21,'',stage,i)
        if not cell:break
        kind,x,y,level=cell
        assert 0<=x<20 and 0<=y<20 and level>=1
        base.append(dict(definitionId=['townhall','cannon','archertower','mortar','wall'][kind-1],x=x,y=y,level=level))
    assert len(base)==len({(v['x'],v['y']) for v in base})
    assert sum(v['definitionId']=='townhall' for v in base)==1
    seen.add(json.dumps(base))
    army={'cyrus':1,'shapur':1,'nader':1,'stormcaller':10}
    commands=[dict(id=k,x=.49,y=.41,ability=k!='stormcaller') for k,count in army.items() for _ in range(count)]
    m=dict(level=3,kings=7,army=army.copy(),ranks={},heroes=dict(cyrus=1,shapur=1,nader=1),base=base,guards=0,gear=False)
    report=combat.play(source,m,commands,units,army)
    assert report['stars']==3 and report['frames']
assert len(seen)==20
assert rule(23,'',5)==-1 and rule(24,'',61)==2 and rule(22,'flag0',1)==0
print('20 unique layouts, abilities, builder pricing and stage victories passed')
