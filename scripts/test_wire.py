"""Cross-check encrypted HTTP, tamper rejection and per-packet replay control."""
import urllib.request,urllib.error,os,json,time,zlib,sys,uuid,base64,hashlib,hmac
from pathlib import Path
from cryptography.hazmat.primitives import serialization,hashes
from cryptography.hazmat.primitives.asymmetric import padding,rsa
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
root=Path(sys.argv[1])
keyfile=root/'transport.pem'
if len(sys.argv)>2 and sys.argv[2]=='init':
    with keyfile.open('xb') as f:
        f.write(rsa.generate_private_key(public_exponent=65537,key_size=3072).private_bytes(
            serialization.Encoding.PEM,serialization.PrivateFormat.PKCS8,serialization.NoEncryption()))
    sys.exit(0)
public=serialization.load_pem_private_key(keyfile.read_bytes(),password=None).public_key()
endpoint='http://127.0.0.1:8456/wire'
assert urllib.request.urlopen(endpoint.replace('/wire','/public-key')).read()==public.public_bytes(serialization.Encoding.DER,serialization.PublicFormat.SubjectPublicKeyInfo)
def exchange(path,body=None,headers=None,replay=False):
    key=os.urandom(32)
    aes=AESGCM(key)
    head=public.encrypt(key,padding.OAEP(mgf=padding.MGF1(hashes.SHA1()),algorithm=hashes.SHA256(),label=None))
    r=dict(path=path,headers=headers or {},body=body or '',method='POST' if body else 'GET',time=int(time.time()))
    packet=head+aes.encrypt(bytes(12),json.dumps(r).encode(),b'IRX12')
    reply=urllib.request.urlopen(endpoint,data=packet).read()
    if replay:
        for bad in [packet,packet[:-1]+bytes([packet[-1]^1])]:
            try:urllib.request.urlopen(endpoint,data=bad)
            except urllib.error.HTTPError as error:assert error.code==400
            else:raise AssertionError()
    return aes.decrypt(bytes(11)+b'\1',reply,b'IRX12')
assert json.loads(exchange('/health',replay=True))['ok']
user='t'+uuid.uuid4().hex[:12]
account=json.loads(exchange('/api/v1/register',json.dumps(dict(username=user,password='test-only123'))))
nonce=uuid.uuid4().hex
ts=str(int(time.time()))
path='/api/v1/offers'
payload='\n'.join(['GET',path,ts,nonce,hashlib.sha256(b'').hexdigest()])
headers={'Authorization':'Bearer '+account['token'],'X-Drayven-Time':ts,'X-Drayven-Nonce':nonce,
         'X-Drayven-Signature':hmac.digest(base64.urlsafe_b64decode(account['sessionKey']),payload.encode(),'sha256').hex()}
assert json.loads(exchange(path,headers=headers))['price']==20
files=json.loads(exchange('/content/v2/manifest'))['files']
for name in ['gameplay','invaders']:
    digest=files[name]['hash']
    assert hashlib.sha256(zlib.decompress(exchange('/content/v2/pack/'+name+'/'+digest))).hexdigest()==digest
print('Wire health, replay, tampering, signed order catalog and encrypted pack tests passed')
