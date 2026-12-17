import json,urllib.request,urllib.error,hashlib,hmac,time,uuid,base64,zipfile,io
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
a=zipfile.ZipFile('releases/Drayven.apk')
assert not any('CLDRYPK' in name for name in a.namelist())
files=json.load(urllib.request.urlopen(url+'/content/v1/manifest'))['files']
assert len(files)==9
for name,item in files.items():
    data=a.read('assets/dawn/'+name+'.png')
    Image.open(io.BytesIO(data)).verify()
    assert hashlib.sha256(data).hexdigest()==item['hash']
assert b'irautox.ir:8456' in a.read('classes.dex')
assert json.load(urllib.request.urlopen(url+'/health'))['ok']
print('Game API and bundled artwork match the content server')
