"""Drayven Game API with encrypted HTTP game packets."""
import payments,combat,wire,zlib
from lupa.lua54 import LuaRuntime
import shutil, threading, sys
from collections import OrderedDict, deque
import base64, hashlib, hmac, json, os, secrets, sqlite3, time, struct
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlsplit, parse_qs

ROOT = Path(sys.executable if getattr(sys,'frozen',False) else __file__).resolve().parent
KEY=wire.load(Path(os.getenv("STATE_DIRECTORY",ROOT)))
CFG=payments.config(ROOT)
CAT = json.loads((ROOT/'catalog.json').read_text(encoding='utf-8-sig'))
BUILD = {v['id']:v for v in CAT['buildings']}
UNITS = {v['id']:v for v in CAT['units']}
DB = Path(os.getenv('STATE_DIRECTORY',ROOT))/'world.sqlite'
from content_packs import Publisher
CONTENT=ROOT/'content'
if not CONTENT.is_dir() and (ROOT.parent/'android/app/src/main/assets/dawn').is_dir():
    CONTENT=ROOT.parent/'android/app/src/main/assets/dawn'
PACKS=Publisher(CONTENT,DB.parent/'pack_cache')
def script():
    digest=PACKS.refresh()['gameplay']['hash']
    with PACKS.open_pack('gameplay',digest) as f:return zlib.decompress(f.read())

def check(ok, error='invalid_request'):
    if not ok:
        raise ValueError(error)

def password(p,salt):
    check(8<=len(p)<=256)
    return hashlib.pbkdf2_hmac('sha256',p.encode(),salt,250000)

def otp(secret,step):
    b=hmac.digest(base64.b32decode(secret),struct.pack('>Q',step),'sha1')
    i=b[-1]&15
    return '%06d'%((int.from_bytes(b[i:i+4],'big')&0x7fffffff)%1000000)

def verify(secret,b):
    check(secret and any(otp(secret,int(time.time()/30)+i)==b.get('otp') for i in (-1,0,1)),'invalid_otp')

def starter():
    return dict(gold=7000,elixir=7000,gems=250,level=1,xp=0,points=1000,units={},tick=int(time.time()),
                buildings=[dict(instanceId='starter-cannon',definitionId='cannon',x=8,y=10,level=1),dict(instanceId='starter-barracks',definitionId='barracks',x=11,y=9,level=1),dict(instanceId='starter-townhall',definitionId='townhall',x=9,y=9,level=1)])

def route(db,path,b,headers,method,url,raw):
    q=db.execute
    now=int(time.time())
    if path in ('register','login'):
        name=b['username'].strip()
        if path=='register':
            check(3<=len(name)<=20 and '@' not in name)
            mail=b.get('email','').strip() or None
            check(not mail or '@' in mail)
            salt=os.urandom(16)
            q('insert into users(name,email,salt,pw,state) values(?,?,?,?,?)',(name,mail,salt,password(b['password'],salt),json.dumps(starter())))
        row=q('select * from users where name=? or email=?',(name,name)).fetchone()
        check(row and hmac.compare_digest(password(b['password'],row['salt']),row['pw']),'invalid_credentials')
        if row['secret']:
            check(b.get('otp'),'otp_required')
            verify(row['secret'],b)
        token=secrets.token_hex(32)
        key=os.urandom(32)
        q('update users set token=?,key=?,expires=? where id=?',(token,key,now+604800,row['id']))
        return dict(token=token,sessionKey=base64.urlsafe_b64encode(key).decode(),user=dict(id=row['id'],username=row['name']))
    token=headers.get('Authorization','').removeprefix('Bearer ')
    row=q('select * from users where token=? and expires>?',(token,now)).fetchone()
    check(row,'unauthorized')
    uid=row['id']
    stamp=headers.get('X-Drayven-Time','0')
    nonce=headers.get('X-Drayven-Nonce','')
    payload='\n'.join([method,url,stamp,nonce,hashlib.sha256(raw).hexdigest()])
    check(abs(now-int(stamp))<180 and len(nonce)==32 and hmac.compare_digest(hmac.digest(row['key'],payload.encode(),'sha256').hex(),headers.get('X-Drayven-Signature','')),'bad_signature')
    q('delete from seen where ts<?',(now-360,))
    check(q('insert or ignore into seen values(?,?)',(nonce,now)).rowcount,'bad_signature')
    s=json.loads(row['state'])
    bs=s['buildings']
    army=s['units']
    jobs=s.setdefault('jobs',{})
    builders=s.setdefault('builders',1)
    ranks=s.setdefault('ranks',{})
    def complete(key):
        target=next(a for a in bs if a['instanceId']==key)
        target['level']+=1
        del jobs[key]
        s['xp']+=12+3*target['level']
    for key,finish in list(jobs.items()):
        if finish<=now:complete(key)
    def queue(v):
        key=v['instanceId']
        check(key not in jobs,'busy')
        seconds=rules(22,v['definitionId'],v['level']+1)
        if seconds:
            check(len(jobs)<builders,'no_builder')
            jobs[key]=now+seconds
        else:v['level']+=1
    ticks=int((now-s['tick'])/1.8)
    s['tick']+=ticks*1.8
    for v in bs:
        c={'goldmine':'gold','elixircollector':'elixir'}.get(v['definitionId'])
        if c and v["level"]:s[c]=max(s[c],min(9999999,s[c]+min(16000,ticks)*(2+2*v["level"])))
    def spend(c,n):
        check(s[c]>=n,'not_enough_resources')
        s[c]-=n
    result={}
    if path in ('shop','offers','shop/buy','army/train','state','battle/finish','battle/matchmake','builders/buy','builders/skip','heroes/upgrade','buildings/upgrade'):
        code=script()
        rules=LuaRuntime(unpack_returned_tuples=True).execute(code)
    if path=='offers':
        price,gold,elixir,maxUses=rules(14,'')
        return dict(image='festival' if 'festival' in PACKS.entries else '',price=price,gold=gold,elixir=elixir,left=max(0,maxUses-s.get('offers',0)))
    if path=='shop':
        return dict(prices=CFG['prices_irr'] if CFG else {},gear=s.get('gear',False))
    if path=='payment/start':
        check(method=='POST')
        check(CFG and CFG["prices_irr"].get(b["sku"])==b["amount"],"price_changed")
        return payments.reserve(q,CFG,uid,b['sku'])
    if path=='payment/check':
        check(method=='POST')
        return dict(verifyOrder=b['order'],owner=uid)
    if path=='builders/buy':
        price=rules(23,'',builders)
        check(price>0 and b['price']==price)
        spend('gems',price)
        s['builders']+=1
    elif path=='builders/skip':
        key=b['instanceId']
        check(key in jobs)
        price=rules(24,'',jobs[key]-now)
        check(0<=price<=b['price'])
        spend('gems',price)
        complete(key)
    elif path=='heroes/upgrade':
        hero=b['hero']
        check(any(a['definitionId']=='hall' and a['level'] for a in bs))
        check(s.get('kings',0)&(1<<('cyrus','shapur','nader').index(hero)))
        rank=ranks.get(hero,1)
        cost=rules(25,hero,rank)
        check(cost>0 and b['price']==cost)
        spend('gold',cost)
        ranks[hero]=rank+1
    elif path=='shop/buy' and b.get('sku')=='festival':
        price,gold,elixir,maxUses=rules(14,'')
        check(0<=price==b['price'] and s.get('offers',0)<maxUses)
        spend('gems',price)
        s['gold']+=gold
        s['elixir']+=elixir
        s['offers']=s.get('offers',0)+1
    elif path=='shop/buy' and b.get('sku')=='banner':
        check(not s.get('gear'))
        spend('gems',40)
        s['gear']=True
    elif path=='state' and method=='PUT':
        new=b['state']['buildings']
        check(len(bs)<400 and len(new)==len(bs)+1)
        v=new[-1]
        spec=BUILD[v['definitionId']]
        hall=next(a['level'] for a in bs if a['definitionId']=='townhall')
        check(sum(a['definitionId']==spec['id'] for a in bs)<rules(12,spec['id'],hall),'building_limit')
        check(isinstance(v['instanceId'],str) and 1<=len(v['instanceId'])<=64)
        check(v['level']==1 and all(type(v[k]) is int and 0<=v[k]<20 for k in ('x','y')))
        check(all(a['instanceId']!=v['instanceId'] and (a['x'],a['y'])!=(v['x'],v['y']) for a in bs))
        spend(spec['currency'],spec['cost'])
        item={k:v[k] for k in bs[0]}
        item['level']=0
        queue(item)
        bs.append(item)
    elif path=='buildings/move':
        v=next(a for a in bs if a['instanceId']==b['instanceId'])
        check(all(type(b[k]) is int and 0<=b[k]<20 for k in ('x','y')))
        check(not any((a['x'],a['y'])==(b['x'],b['y']) for a in bs),'occupied')
        v.update(x=b['x'],y=b['y'])
    elif path=='buildings/upgrade':
        v=next(a for a in bs if a['instanceId']==b['instanceId'])
        spec=BUILD.get(v['definitionId'],dict(max=12,cost=6500))
        check(v['level']<spec['max'])
        check(v['level']>0)
        spend('gold',int(rules(6,v['definitionId'],v['level'],spec['max'],spec['cost'])))
        queue(v)
    elif path=='shop/buy' and b.get('sku')=='supplies':
        spend('gems',25)
        s['gold']+=2500
        s['elixir']+=2500
    elif path=='shop/buy' and b.get('sku')=='legends':
        owned=s.get('kings',0)
        pool=[flag for flag in (1,2,4) if not owned&flag]
        check(pool,'collection_complete')
        price=75 if not owned else 100
        spend('gems',price)
        reward=secrets.choice(pool)
        s['kings']=owned|reward
        result.update(reward=reward,price=price)
    elif path in ('army/train','shop/buy'):
        if path=='shop/buy':
            check(b['sku']=='hero_guardian')
            k,n='guardian',1
        else:
            k,n=b['unitId'],b['count']
            check(type(n) is int and 1<=n<=20)
            level=max((a['level'] for a in bs if a['definitionId']=='barracks'),default=0)
            check(k not in ('cyrus','shapur','nader') and level>=rules(13,k) and n<=rules(15,'',level),'barracks_level')
        spend(UNITS[k]['currency'],UNITS[k]['cost']*n)
        army[k]=army.get(k,0)+n
    elif path=='tutorial/complete':
        s['tutorialDone']=True
        if not s.get("starterGiftClaimed"):
            s["starterGiftClaimed"]=True
            s["gold"]+=3000
            s["elixir"]+=3000
            s["gems"]+=25
    elif path=='battle/matchmake':
        heroes={}
        if any(a['definitionId']=='hall' and a['level'] for a in bs):
            heroes={k:1 for i,k in enumerate(('cyrus','shapur','nader')) if s.get('kings',0)&(1<<i)}
        check(sum(army.values())>0 or heroes)
        stage=b.get('stage',0)
        check(type(stage) is int and 0<=stage<=20 and stage<=s.get('cleared',0)+1,'locked_stage')
        if stage:
            enemy=dict(id=0,name='دژ دیوها '+str(stage))
            guards=0
            revenge=False
            base=[]
            for index in range(1,65):
                entry=rules(21,'',stage,index)
                if not entry:break
                kind,x,y,level=entry
                base.append(dict(definitionId=('townhall','cannon','archertower','mortar','wall')[kind-1],x=x,y=y,level=level))
            check(len(base)>0)
        else:
            enemy=q('select id,name,state from users where id=? and id!=?',(s.get('revenge',0),uid)).fetchone()
            revenge=bool(enemy)
            if not enemy:enemy=q('select id,name,state from users where id!=? order by random() limit 1',(uid,)).fetchone()
            check(enemy,'no_opponent')
            opp=json.loads(enemy['state'])
            base=[]
            for v in opp['buildings']:
                if v['definitionId'].startswith('flag'):continue
                level=v['level']+int(opp.get('jobs',{}).get(v['instanceId'],now+1)<=now)
                if level:base.append(dict(v,level=level))
            guards=opp.get('kings',0) if any(v['definitionId']=='hall' for v in base) else 0
        mid=secrets.token_hex(16)
        snapshot=dict(id=mid,ranks=ranks,stage=stage,base=base,guards=guards,heroes=heroes,army={**army,**heroes},level=s['level'],kings=s.get('kings',0),
                      gear=s.get('gear',False),enemy=enemy['id'])
        q('update users set match=?,started=? where id=?',(json.dumps(snapshot),now,uid))
        result=dict(matchId=mid,stage=stage,guards=guards,heroes=heroes,revenge=revenge,opponent=enemy['name'],skin=enemy['id']%3,
                    defender=dict(state=dict(buildings=base)))
    elif path=='battle/finish':
        check(method=='POST' and row['match'] and row['match'].startswith('{') and 0<=now-row['started']<=600)
        snapshot=json.loads(row['match'])
        check(snapshot['id']==b['matchId'] and set(b)=={'matchId','deploy'})
        check('ranks' in snapshot and 'stage' in snapshot,'restart_match')
        army.update(snapshot['heroes'])
        result=combat.play(code,snapshot,b['deploy'],UNITS,army)
        for k in snapshot['heroes']:army.pop(k,None)
        d,t=result['destruction'],result['stars']
        q('update users set match=null where id=?',(uid,))
        s['gold']+=result['gold']
        s['elixir']+=result['elixir']
        points,xp=rules(27,'',t,d)
        s['xp']+=xp
        if snapshot['stage']:
            if t:s['cleared']=max(s.get('cleared',0),snapshot['stage'])
        else:
            s['points']=max(0,s['points']+points)
            s.pop('revenge',None)
            target=snapshot['enemy']
            defender=json.loads(q('select state from users where id=?',(target,)).fetchone()[0])
            defender.update(revenge=uid,attacker=row['name'],damage=d)
            q('update users set state=? where id=?',(json.dumps(defender),target))
    elif path=='clans/join':
        check(not s.get('clan'))
        clan=q('select name,tag from clans where tag=?',(b['tag'],)).fetchone()
        check(clan is not None,'clan_not_found')
        s['clan']=dict(clan)
    elif path=='clans/create':
        check(not s.get('clan') and 1<=len(b['tag'])<=12 and 1<=len(b['name'])<=40)
        q('insert into clans values(?,?)',(b['tag'],b['name']))
        s['clan']=dict(name=b['name'],tag=b['tag'])
    elif path=='player':
        target=int(parse_qs(urlsplit(url).query).get('id',['0'])[0])
        check(0<target<2**63)
        player=q('select name,state from users where id=?',(target,)).fetchone()
        check(player is not None,'player_not_found')
        public=json.loads(player['state'])
        hall=next(v for v in public['buildings'] if v['definitionId']=='townhall')
        return dict(player=dict(username=player['name'],level=public['level'],points=public['points'],
                    hall=hall['level'],clan=(public.get('clan') or {}).get('name',''),kings=public.get('kings',0)))
    elif path.startswith('chat/'):
        scope=path[5:]
        if scope=='clan':
            check(s.get('clan'),'join_clan_first')
            scope='clan:'+s['clan']['tag']
        else:check(scope in ('global','world'))
        if method=='POST':
            check(0<len(b['message'])<=400)
            q('insert into chat(scope,username,message) values(?,?,?)',(scope,row['name'],b['message']))
        result['messages']=[dict(x) for x in q('select c.rowid as id,c.username,c.message,u.id as playerId from chat c left join users u on u.name=c.username where c.scope=? order by c.rowid desc limit 60',(scope,))][::-1]
    elif path=='account/link':
        check('@' in b['email'])
        salt=os.urandom(16)
        q('update users set email=?,salt=?,pw=? where id=?',(b['email'],salt,password(b['password'],salt),uid))
    elif path=='2fa/begin':
        check(not row['secret'])
        result['secret']=base64.b32encode(os.urandom(20)).decode()
        q('update users set pending=? where id=?',(result['secret'],uid))
    elif path in ('2fa/confirm','2fa/disable'):
        enable=path.endswith('confirm')
        verify(row['pending' if enable else 'secret'],b)
        q('update users set secret=?,pending=null where id=?',(row['pending'] if enable else None,uid))
    elif path=='logout':q('update users set token=null,key=null where id=?',(uid,))
    else:check(path in ('state','profile','clans/me','shop'))
    while s['xp']>=s['level']*220:
        s['xp']-=s['level']*220
        s['level']+=1
        s['gems']+=10
    q('update users set state=? where id=?',(json.dumps(s),uid))
    return dict(serverTime=now,state=s,user=dict(id=uid,username=row['name'],points=s['points']),**result)

class GameServer(ThreadingHTTPServer):
    # Bound simultaneous clients, including slow uploads.
    slots=threading.BoundedSemaphore(48)
    def process_request(self,request,address):
        if not self.slots.acquire(False):
            self.shutdown_request(request)
            return
        try:
            super().process_request(request,address)
        except Exception:
            self.slots.release()
            raise

    def process_request_thread(self,request,address):
        try:
            super().process_request_thread(request,address)
        finally:
            self.slots.release()

class API(BaseHTTPRequestHandler):
    timeout=15
    server_version='Drayven'
    sys_version=''
    recent=OrderedDict()
    lock=threading.Lock()

    def log_request(self,code='-',size='-'):
        self.log_message('%s %s %s',self.command,urlsplit(self.path).path,code)

    def allowed(self,path):
        auth=path in ('/api/v1/login','/api/v1/register')
        peer=self.client_address[0]
        if peer=='127.0.0.1':peer=self.headers.get('X-Forwarded-For',peer).split(',')[-1].strip()
        key=(peer,auth)
        with self.lock:
            now=time.monotonic()
            history=self.recent.setdefault(key,deque())
            self.recent.move_to_end(key)
            if len(self.recent)>4096:self.recent.popitem(last=False)
            while history and history[0]<now-60:history.popleft()
            if len(history)>=(20 if auth else 240):return False
            history.append(now)
            return True


    def encrypted(self):
        n=int(self.headers.get('Content-Length','0'))
        check(400<n<=200000)
        box,r=wire.unpack(KEY,self.rfile.read(n),DB)
        url=r['path']
        path=urlsplit(url).path
        if path in ('/api/v1/login','/api/v1/register') and not self.allowed(path):
            raise ValueError('rate_limit')
        if path.startswith('/content/v2/pack/'):
            name,digest=path[len('/content/v2/pack/'):].split('/')
            with PACKS.open_pack(name,digest) as f:data=f.read()
        else:
            try:
                if path=='/health':result={}
                elif path=='/content/v2/manifest':result=dict(format=2,engine=12,files=PACKS.refresh())
                else:
                    check(path.startswith('/api/v1/') and len(path)<100)
                    raw=r['body'].encode()
                    body=json.loads(raw or b'{}')
                    check(isinstance(body,dict))
                    with sqlite3.connect(DB) as db:
                        db.row_factory=sqlite3.Row
                        db.execute('begin immediate')
                        result=route(db,path[8:],body,r['headers'],r['method'],url,raw)
                    if 'checkout' in result:result=payments.checkout(DB,CFG,result['checkout'])
                    if 'verifyOrder' in result:result=payments.verify(DB,CFG,result['verifyOrder'],None,result['owner'])
                result['ok']=True
            except sqlite3.IntegrityError:result=dict(ok=False,error='username_or_email_exists')
            except (ValueError,TypeError,KeyError,AttributeError,StopIteration,OverflowError,sqlite3.Error,RecursionError) as e:
                result=dict(ok=False,error=str(e) if type(e)==ValueError else 'invalid_request')
            data=json.dumps(result).encode()
        response=wire.reply(box,data)
        self.send_response(200)
        self.send_header('Content-Type','application/octet-stream')
        self.send_header('Content-Length',str(len(response)))
        self.end_headers()
        self.wfile.write(response)

    def handle_api(self):
        code=200
        try:
            path=urlsplit(self.path).path
            if not self.allowed(path):
                self.send_response(429)
                self.send_header('Retry-After','60')
                self.send_header('Content-Type','application/json')
                self.end_headers()
                self.wfile.write(b'{"ok":false,"error":"rate_limit"}')
                return
            if path=='/public-key':
                data=wire.public(KEY)
                self.send_response(200)
                self.send_header('Content-Type','application/octet-stream')
                self.send_header('Content-Length',str(len(data)))
                self.end_headers()
                self.wfile.write(data)
                return
            if path=='/wire':return self.encrypted()
            if path not in ('/payment/return','/health') and not (self.client_address[0]=='127.0.0.1' and os.getenv('LOCAL_TEST')=='1'):
                raise ValueError('encrypted_transport_required')
            if path.startswith('/content/v2/pack/'):
                name,digest=path[len('/content/v2/pack/'):].split('/')
                with PACKS.open_pack(name,digest) as stream:
                    self.send_response(200)
                    self.send_header('Content-Type','application/zlib')
                    self.send_header('Content-Length',str(os.fstat(stream.fileno()).st_size))
                    self.end_headers()
                    shutil.copyfileobj(stream,self.wfile)
                return
            if path=='/payment/return':
                query=parse_qs(urlsplit(self.path).query)
                message='پرداخت لغو شد'
                if query.get('Status')==['OK']:
                    try:
                        receipt=payments.verify(DB,CFG,query['order'][0],query['Authority'][0])
                        message='خرید ثبت شد • کد پیگیری '+receipt['ref']
                    except (ValueError,KeyError,sqlite3.Error):
                        message='پرداخت تأیید نشد. در فروشگاه دوباره بررسی کنید.'
                page=('<html lang="fa" dir="rtl"><meta charset="utf-8"><meta name="viewport" content="width=device-width">'
                      '<body style="background:#102737;color:#ffd782;text-align:center;padding:12%"><h1>'+message+
                      '</h1><a style="color:white" href="irautox://return">بازگشت به طلوع عصر باستان</a></body></html>').encode()
                self.send_response(200)
                self.send_header('Content-Type','text/html; charset=utf-8')
                self.send_header('Cache-Control','no-store')
                self.send_header('Referrer-Policy','no-referrer')
                self.end_headers()
                self.wfile.write(page)
                return
            if path=='/health':result={}
            elif path=='/content/v2/manifest':
                result=dict(format=2,engine=12,files=PACKS.refresh())
            elif path=='/update':result=dict(versionCode=0)
            else:
                check(path.startswith('/api/v1/'))
                n=int(self.headers.get('Content-Length','0'))
                check(0<=n<=131072)
                raw=self.rfile.read(n)
                check(len(raw)==n)
                body=json.loads(raw or b'{}')
                check(isinstance(body,dict))
                with sqlite3.connect(DB) as db:
                    db.row_factory=sqlite3.Row
                    db.execute('begin immediate')
                    result=route(db,path[8:],body,self.headers,self.command,self.path,raw)
                if 'checkout' in result:result=payments.checkout(DB,CFG,result['checkout'])
                if 'verifyOrder' in result:result=payments.verify(DB,CFG,result['verifyOrder'],None,result['owner'])
            result['ok']=True
        except sqlite3.IntegrityError:
            code,result=409,dict(ok=False,error='username_or_email_exists')
        except (RecursionError,ValueError,TypeError,KeyError,StopIteration,AttributeError,OverflowError) as e:
            code,result=400,dict(ok=False,error=str(e) if type(e)==ValueError else 'invalid_request')
        data=json.dumps(result).encode()
        self.send_response(code)
        self.send_header('Content-Type','application/json')
        self.send_header('Content-Length',str(len(data)))
        self.end_headers()
        self.wfile.write(data)
    do_GET=do_POST=do_PUT=handle_api

if __name__=='__main__':
    with sqlite3.connect(DB) as db:
        db.executescript(payments.SCHEMA)
        db.executescript('''
        create table if not exists users(id integer primary key,name text unique collate nocase,email text unique collate nocase,salt blob,pw blob,state text,token text,key blob,expires int,match text,started int,pending text,secret text);
        create table if not exists seen(nonce text primary key,ts int);
        create table if not exists chat(scope text,username text,message text);
        create table if not exists clans(tag text primary key,name text);
        ''')
    print('HTTP :8456 | game packs:',len(PACKS.refresh()),flush=True)
    print("Dawn 12 | automatic server identity verification",flush=True)
    GameServer((os.getenv('HOST','0.0.0.0'),8456),API).serve_forever()
