"""Authoritative battle snapshot and playback. Only deployment commands cross the trust boundary."""
from lupa.lua54 import lua_type
from lupa.lua54 import LuaRuntime

def play(code,match,commands,units,army):
    if not isinstance(commands,list) or not 1<=len(commands)<=48:raise ValueError('deployment_count')
    lua=LuaRuntime(unpack_returned_tuples=True,register_eval=False,register_builtins=False)
    rules=lua.execute(code)

    for cmd in commands:
        k,x,y=cmd['id'],cmd['x'],cmd['y']
        if not (type(x) in (int,float) and type(y) in (int,float) and .06<=x<=.94 and .13<=y<=.79
                and army.get(k,0)>0 and match['army'].get(k,0)>0):
            raise ValueError('invalid_deployment')
        if type(cmd.get('ability',False))!=bool or (cmd.get('ability') and k not in match['heroes']):
            raise ValueError('invalid_ability')
        army[k]-=1
        match['army'][k]-=1
    match['base'].sort(key=lambda v:v['x']+v['y'])
    frames,d,stars,gold,elixir=rules(20,'',lua.table_from(match,recursive=True),
        lua.table_from(commands,recursive=True),lua.table_from(units,recursive=True))
    def array(t):
        return [array(v) if lua_type(v)=='table' else v for v in t.values()]
    return dict(frames=array(frames),destruction=d,stars=stars,gold=gold,elixir=elixir)
