import os,json,urllib.request,urllib.error,hashlib,hmac,time,uuid,base64,zipfile,zlib,struct,io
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
for _ in range(2):
    session=None
    name=uuid.uuid4().hex[:12]
    body=dict(username=name,password='test-only123',email=name+'@example.com')
    session=call('register',body)
    call('logout',{})
    session=None
    session=call('login',body)
    s=call('tutorial/complete',{})['state']
    assert call('tutorial/complete',{})['state']['gold']==10000
    s['buildings'].append(dict(instanceId='new',definitionId='barracks',x=7,y=7,level=1))
    s['gold']=123456
    assert call('state',dict(state=s),'PUT')['state']['gold']==10000
    call("buildings/move",dict(instanceId="new",x=9,y=9),bad=True)
    call("buildings/move",dict(instanceId="new",x=-1,y=5),bad=True)
    moved=call("buildings/move",dict(instanceId="new",x=10,y=9))["state"]
    assert moved["buildings"][-1]["x"]==10 and moved["elixir"]==8800
    call('buildings/upgrade',dict(instanceId='new'))
    call('army/train',dict(unitId='mage',count=1))
    call('shop/buy',dict(sku='hero_guardian'))
    call('chat/global',dict(message='hi'))
    assert call('chat/global?after=0')['messages']
m=call('battle/matchmake',{})
b=dict(matchId=m['matchId'],remaining=dict(guardian=0,mage=1),stars=3,destruction=100)
assert call('battle/finish',b)['state']['units']['guardian']==0
call('battle/finish',b,bad=True)
assert json.load(urllib.request.urlopen(url+"/update"))['versionCode']==70400
apk=open('releases/Drayven.apk','rb').read()
assert urllib.request.urlopen(url+"/update.apk").read()==apk
print('LAN tests passed')
a=zipfile.ZipFile(io.BytesIO(apk))
files={}
for i in range(1,21):
 data=a.read('assets/packs/CLDRYPK'+str(i))
 assert data[:8]==b'CLDRYPK\x1a'
 raw=zlib.decompress(data[56:],-15)
 assert hashlib.sha256(raw).digest()==data[24:56]
 f=io.BytesIO(raw)
 for n in range(int.from_bytes(f.read(4),'little')):
    k=f.read(f.read(1)[0]).decode()
    length=int.from_bytes(f.read(8),'little')
    digest=f.read(int.from_bytes(f.read(4),'little'))
    val=f.read(length)
    assert hashlib.sha256(val).digest()==digest
    files[k]=val
    if k.endswith('.png'):Image.open(io.BytesIO(val)).verify()
assert sum(k.endswith('_atlas.png') for k in files)==10
print(len(files),'validated files')
assert b'irautox.ir:8456' in a.read('classes.dex')
assert 'res/drawable-nodpi-v4/royal_icons.png' in a.namelist() or any(name.endswith('/royal_icons.png') for name in a.namelist())
assert json.load(urllib.request.urlopen(url+'/health'))['ok']
print('Default host, icon sheet and HTTP health verified')
