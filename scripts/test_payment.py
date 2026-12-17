"""No live credentials or external network calls."""
import sys,sqlite3,json,tempfile,concurrent.futures
from pathlib import Path
from unittest.mock import patch
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'server'))
import payments
cfg=dict(merchant_id='testing',prices_irr={'diamonds':500000},public_origin='https://example.org')
auth='A'+'0'*35
with tempfile.TemporaryDirectory() as tmp:
    db=Path(tmp)/'test.sqlite'
    with sqlite3.connect(db) as con:
        con.executescript(payments.SCHEMA+'create table users(id integer primary key,state text);')
        con.execute('insert into users values(1,?)',(json.dumps(dict(gems=10)),))
        oid=payments.reserve(con.execute,cfg,1,'diamonds')['checkout']
    with patch.object(payments,'gateway',return_value=dict(code=100,authority=auth)) as start:
        assert payments.checkout(db,cfg,oid)['url'].endswith(auth)
        payload=start.call_args.args[1]
        assert payload['amount']==500000 and payload['callback_url'].endswith(oid)
    with patch.object(payments,'gateway',return_value=dict(code=-51)):
        for authority,owner in [('wrong',None),(None,2),(auth,None)]:
            try:payments.verify(db,cfg,oid,authority,owner)
            except ValueError:pass
            else:raise AssertionError('unverified order')
    def fake(action,payload):
        assert payload['amount']==500000 and payload['authority']==auth
        return dict(code=101,ref_id=1234)
    with patch.object(payments,'gateway',side_effect=fake),concurrent.futures.ThreadPoolExecutor(5) as pool:
        assert all(r['paid'] for r in pool.map(lambda _:payments.verify(db,cfg,oid,auth),range(8)))
    with sqlite3.connect(db) as con:
        assert json.loads(con.execute('select state from users').fetchone()[0])['gems']==110
print('Zarinpal mocked order, failed verification, ownership and concurrent replay passed')
