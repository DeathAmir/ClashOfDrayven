"""Zarinpal v4. Never use redirect parameters as proof of payment."""
import json,re,secrets,sqlite3,time,urllib.request
from urllib.parse import urlsplit
from uuid import UUID

PRODUCTS={'diamonds':{'gems':100},'harvest':{'gold':10000,'elixir':10000}}
SCHEMA="""create table if not exists orders(
 id text primary key,uid integer not null,sku text not null,amount integer not null,
 grant_json text not null,created integer not null,authority text unique,ref text unique);
 create index if not exists order_owner on orders(uid,created);"""

def config(root):
    path=root/'payments.json'
    if not path.exists():return None
    data=json.loads(path.read_text(encoding='utf-8-sig'))
    if data.get('enabled') is not True:return None
    origin=urlsplit(data['public_origin'])
    if origin.scheme!='https' or not origin.hostname or origin.username or origin.path or origin.query or origin.fragment:
        raise ValueError('invalid_origin')
    UUID(data['merchant_id'])
    for sku in PRODUCTS:
        amount=data['prices_irr'][sku]
        if type(amount)!=int or not 10000<=amount<=10**11:raise ValueError('invalid_price')
    return data

def gateway(action,payload):
    url='https://payment.zarinpal.com/pg/v4/payment/'+action+'.json'
    req=urllib.request.Request(url,json.dumps(payload).encode(),{'Content-Type':'application/json','Accept':'application/json'})
    try:
        with urllib.request.urlopen(req,timeout=7) as response:
            data=json.load(response)['data']
            if not isinstance(data,dict):raise ValueError()
            return data
    except Exception:
        raise ValueError('gateway_unavailable') from None

def reserve(q,cfg,uid,sku):
    if not cfg or sku not in PRODUCTS:raise ValueError('store_closed')
    now=int(time.time())
    if q('select count(*) from orders where uid=? and created>?',(uid,now-60)).fetchone()[0]>=4:
        raise ValueError('too_many_orders')
    oid=secrets.token_hex(16)
    amount=cfg['prices_irr'][sku]
    q('insert into orders values(?,?,?,?,?,?,null,null)',(oid,uid,sku,amount,json.dumps(PRODUCTS[sku]),now))
    return {'checkout':oid}

def checkout(db,cfg,oid):
    with sqlite3.connect(db) as conn:
        amount,sku=conn.execute('select amount,sku from orders where id=?',(oid,)).fetchone()
        data=gateway('request',dict(merchant_id=cfg['merchant_id'],amount=amount,currency='IRR',
            callback_url=cfg['public_origin']+'/payment/return?order='+oid,description='iRauTox '+sku+' '+oid))
        auth=data.get('authority','')
        if data.get('code')!=100 or not re.fullmatch('[A-Za-z0-9]{36}',auth):raise ValueError('gateway_declined')
        conn.execute('update orders set authority=? where id=?',(auth,oid))
    return dict(order=oid,url='https://www.zarinpal.com/pg/StartPay/'+auth)

def verify(db,cfg,oid,auth,owner=None):
    if not cfg:raise ValueError('store_closed')
    with sqlite3.connect(db) as conn:
        q=conn.execute
        order=q('select uid,amount,grant_json,ref,authority from orders where id=?',(oid,)).fetchone()
        if not order or not order[4] or (owner is not None and owner!=order[0]) or (owner is None and auth!=order[4]):
            raise ValueError('unknown_order')
        uid,amount,grant,ref,authority=order
        if ref:return dict(paid=True,ref=ref)
        data=gateway('verify',dict(merchant_id=cfg['merchant_id'],authority=authority,amount=amount))
        ref=str(data.get('ref_id') or '')
        if data.get('code') not in (100,101) or not ref.isdecimal() or int(ref)<=0:
            raise ValueError('unverified')
        q('begin immediate')
        if q('update orders set ref=? where id=? and ref is null',(ref,oid)).rowcount:
            state=json.loads(q('select state from users where id=?',(uid,)).fetchone()[0])
            for key,n in json.loads(grant).items():state[key]+=n
            q('update users set state=? where id=?',(json.dumps(state),uid))
        return dict(paid=True,ref=q('select ref from orders where id=?',(oid,)).fetchone()[0])
