import zlib,json,urllib.request,urllib.error,hashlib,hmac,time,uuid,base64,zipfile,io
from PIL import Image
url='http://127.0.0.1:8456'
def call(path,b=None,method=None,bad=False):
    verb=method or ('GET' if b is None else 'POST')
    raw=json.dumps(b).encode() if b is not None else b''
    path='/api/v1/'+path
    headers={}
    if session:
        t=str(int(time.time()))
        n=uuid.uuid4().hex
        msg='\n'.join([verb,path,t,n,hashlib.sha256(raw).hexdigest()])
        headers={'Authorization':'Bearer '+session['token'],'X-Drayven-Time':t,'X-Drayven-Nonce':n,'X-Drayven-Signature':hmac.digest(base64.urlsafe_b64decode(session['sessionKey']),msg.encode(),'sha256').hex()}
    try:r=json.load(urllib.request.urlopen(urllib.request.Request(url+path,raw,headers,method=verb)))
    except urllib.error.HTTPError as ex:r=json.load(ex)
    assert r['ok']!=bad,r
    return r
sessions=[]
tag=uuid.uuid4().hex[:8]
for _ in range(2):
    session=None
    name=uuid.uuid4().hex[:12]
    body=dict(username=name,password='test-only123',email=name+'@example.com')
    session=call('register',body)
    call('logout',{})
    session=None
    session=call('login',body)
    sessions.append(session)
    s=call('tutorial/complete',{})['state']
    assert call('tutorial/complete',{})['state']['gold']==10000
    s['buildings'].append(dict(instanceId='new',definitionId='armycamp',x=7,y=7,level=1))
    s['gold']=123456
    assert call('state',dict(state=s),'PUT')['state']['gold']==10000
    call("buildings/move",dict(instanceId="new",x=9,y=9),bad=True)
    call("buildings/move",dict(instanceId="new",x=-1,y=5),bad=True)
    moved=call("buildings/move",dict(instanceId="new",x=10,y=9))["state"]
    assert moved["buildings"][-1]["x"]==10 and moved["elixir"]==8500
    call('buildings/upgrade',dict(instanceId='new'),bad=True)
    assert moved['jobs']['new']>0
    call('builders/skip',dict(instanceId='new',price=1))
    call('buildings/upgrade',dict(instanceId='new'))
    call('builders/skip',dict(instanceId='new',price=2))
    call('army/train',dict(unitId='mage',count=1),bad=True)
    call('army/train',dict(unitId='ranger',count=2))
    call('shop/buy',dict(sku='hero_guardian'))
    if _==0:
        call('clans/create',dict(name='Dawn',tag=tag))
        call('chat/clan',dict(message='only clan'))
    else:
        call('chat/clan',dict(message='blocked'),bad=True)
        call('clans/join',dict(tag=tag))
        assert call('chat/clan?after=0')['messages'][-1]['message']=='only clan'
    receipt=call('shop/buy',dict(sku='legends'))
    assert receipt['price']==75 and receipt['reward'] in (1,2,4)
    call('shop/buy',dict(sku='legends'),bad=True)
    stock=call('shop/buy',dict(sku='supplies'))['state']
    assert stock['gems']==receipt['state']['gems']-25 and stock['gold']>=receipt['state']['gold']+2500
    candidate=call('state')['state']
    candidate['buildings'].append(dict(instanceId='hall',definitionId='hall',x=3,y=4,level=1))
    won=call('state',dict(state=candidate),'PUT')['state']
    won=call('builders/skip',dict(instanceId='hall',price=1))['state']
    won['buildings'].append(dict(instanceId='hall2',definitionId='hall',x=2,y=4,level=1))
    call('state',dict(state=won),'PUT',bad=True)
    call('chat/global',dict(message='hi'))
    assert not any(m['message']=='only clan' for m in call('chat/global?after=0')['messages'])
    msg=call('chat/global?after=0')['messages'][-1]
    card=call('player?id='+str(msg['playerId']))['player']
    assert set(card)=={'username','level','points','hall','clan','kings'} and card['username']==msg['username']
    call('player?id=0',bad=True)
assert call("shop")["prices"]=={}
m=call('battle/matchmake',{})
b=dict(matchId=m['matchId'],remaining=dict(guardian=0,mage=1),stars=3,destruction=100)
call('battle/finish',b,bad=True)
call('payment/start',dict(sku='diamonds',amount=1),bad=True)
assert len(m['heroes'])==1 and m['guards']
royal=next(iter(m['heroes']))
b=dict(matchId=m['matchId'],deploy=[dict(id='guardian',x=.5,y=.4),dict(id=royal,x=.45,y=.39)])
report=call('battle/finish',b)
assert report['state']['units']['guardian']==0 and report['frames'] and report['stars']==3
call('battle/finish',b,bad=True)
session=sessions[0]
revenge=call("battle/matchmake",{})
assert revenge["revenge"] and revenge["opponent"]==name
call('battle/matchmake',dict(stage=2),bad=True)
raid=call('battle/matchmake',dict(stage=1))
assert raid['defender']==call('battle/matchmake',dict(stage=1))['defender']
raid=call('battle/matchmake',dict(stage=1))
chosen=next(iter(raid['heroes']))
r=call('battle/finish',dict(matchId=raid['matchId'],deploy=[dict(id=chosen,x=.48,y=.42,ability=True)]))
assert r['stars'] and r['state']['cleared']==1
assert call('battle/matchmake',dict(stage=2))['stage']==2
assert call('heroes/upgrade',dict(hero=chosen,price=600))['state']['ranks'][chosen]==2
a=zipfile.ZipFile('releases/Drayven.apk')
assert not any('CLDRYPK' in name for name in a.namelist())
files=json.load(urllib.request.urlopen(url+'/content/v2/manifest'))['files']
assert len(files)==28
import struct
assert not any(v.startswith('assets/dawn/') for v in a.namelist())
stream=io.BytesIO(a.read('assets/world.atlas'))
assert stream.read(8)==struct.pack('>4sI',b'IRX1',len(files))
index=[struct.unpack('>20sI',stream.read(24)) for _ in files]
entries={name.rstrip(bytes(1)).decode():zlib.decompress(stream.read(size)) for name,size in index}
assert not stream.read()
for name,item in files.items():
    if name=='gameplay':
        data=entries[name].replace(b'-- extensions',b'')
    elif name=='rules':
        data=entries[name]
        data=data.replace(b'\r\n',b'\n')
    else:
        data=entries[name]
        Image.open(io.BytesIO(data)).verify()
    assert hashlib.sha256(data).hexdigest()==item['hash']
assert b'http://irautox.ir:8456' not in a.read('lib/arm64-v8a/libIrAutoX.so')
assert json.load(urllib.request.urlopen(url+'/health'))['ok']
print('Game API and bundled artwork match the content server')
