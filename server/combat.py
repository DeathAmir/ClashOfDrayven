"""Authoritative battle snapshot and playback. Only deployment commands cross the trust boundary."""
import math
from lupa.lua54 import LuaRuntime

def play(root,match,commands,units,army):
    if not isinstance(commands,list) or not 1<=len(commands)<=48:raise ValueError('deployment_count')
    lua=LuaRuntime(unpack_returned_tuples=True,register_eval=False,register_builtins=False)
    rules=lua.execute((root/'gameplay.lua').read_text(encoding='utf-8'))
    troops=[]
    for cmd in commands:
        k,x,y=cmd['id'],cmd['x'],cmd['y']
        if not (type(x) in (int,float) and type(y) in (int,float) and .06<=x<=.94 and .13<=y<=.79
                and army.get(k,0)>0 and match['army'].get(k,0)>0):
            raise ValueError('invalid_deployment')
        army[k]-=1
        match['army'][k]-=1
        troops.append([x,y,110+units[k]['power']*6,0,k,rules(1,k),rules(9,k)])
    level=match['level']
    base=[]
    for v in match['base']:
        k,x,y,l=v['definitionId'],v['x'],v['y'],v['level']
        base.append([.5+(x-y)*.018,.17+(x+y)*.0156,rules(3,k,max(l,level)),0,k,rules(2,k,l)])
    base.sort(key=lambda b:b[1])
    for building in base:building.append(building[2])
    kings=match['kings']
    frames=[]
    impacts=[]
    def impact(b,damage,style):
        b[2]=max(0,b[2]-damage)
        if style[2]:
            for other in base:
                if other is not b and dist(other,b)<style[2]:
                    other[2]=max(0,other[2]-damage*style[3])
    def dist(a,b):return math.hypot(a[0]-b[0],a[1]-b[1])
    for tick in range(480):
        events=[]
        for due,b,damage,style in impacts:
            if due==tick:impact(b,damage,style)
        impacts=[hit for hit in impacts if hit[0]>tick]
        for i,u in enumerate(troops):
            if u[2]<=0:continue
            if tick%20==0:
                radius,heal,freeze,solar=rules(11,u[4])
                if heal:
                    for ally in troops:
                        if ally[2]>0 and dist(u,ally)<radius:
                            ally[2]=min(110+units[ally[4]]['power']*6,ally[2]+heal)
                if freeze or solar:
                    for building in base:
                        if building[2]>0 and dist(u,building)<radius:
                            building[2]=max(1,building[2]-solar)
                            if freeze:building[3]=max(building[3],tick+freeze)
            t=min((j for j,b in enumerate(base) if b[2]>0),key=lambda j:dist(u,base[j]),default=None)
            if t is None:break
            b=base[t]
            speed,radius,power,delay=u[5]
            d=dist(u,b)
            if d>radius+.00001:
                step=min(d-radius,.25*speed*(1.12 if kings&4 else 1))
                for axis in (0,1):u[axis]+=(b[axis]-u[axis])*step/d
            elif tick>=u[3]:
                damage=rules(10,u[4],power,kings&1,int(match['gear']),int(b[4]=='wall'))
                travel=math.ceil(u[6][1]*4)
                if travel:impacts.append((tick+travel,b,damage,u[6]))
                else:impact(b,damage,u[6])
                u[3]=tick+max(1,round(delay*4))
                events.append([i,t,round(damage)])
        for j,b in enumerate(base):
            radius,damage,delay=b[5]
            if not radius or b[2]<=0 or tick<b[3]:continue
            i=min((i for i,u in enumerate(troops) if u[2]>0),key=lambda i:dist(b,troops[i]),default=None)
            if i is not None and dist(b,troops[i])<=radius:
                troops[i][2]=max(0,troops[i][2]-damage*(.88 if kings&2 else 1))
                b[3]=tick+round(delay*4)
                events.append([i,j,0])
        done=not any(b[2]>0 for b in base) or (not impacts and not any(u[2]>0 for u in troops))
        # Sparse frames include only changed building health.
        hp=[[j,round(b[2],2)] for j,b in enumerate(base) if b[2]!=b[-1]]
        for b in base:
            b[-1]=b[2]
        frames.append([[[round(u[0],4),round(u[1],4),round(u[2],2)] for u in troops],hp,events])
        if done:break
    d=round(100*sum(b[2]<=0 for b in base)/len(base))
    stars=rules(7,'',d,int(any(b[2]<=0 and b[4]=='townhall' for b in base)))
    gold,elixir=rules(8,'',level,d,stars)
    return dict(frames=frames,destruction=d,stars=stars,gold=gold,elixir=elixir)
