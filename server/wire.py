"""One random 256-bit AES key per request. Separate GCM nonces for each direction."""
import json,os,base64,sqlite3,time,hashlib
from cryptography.hazmat.primitives import serialization,hashes
from cryptography.hazmat.primitives.asymmetric import padding,rsa
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

def load(root):
    path=root/'transport.pem'
    testing=os.getenv('LOCAL_TEST')=='1' and os.getenv('HOST')=='127.0.0.1'
    if not path.exists() and not testing:
        raise SystemExit('Existing transport.pem required beside DawnServer.exe or in STATE_DIRECTORY. No new key created.')
    if not path.exists():
        key=rsa.generate_private_key(public_exponent=65537,key_size=3072)
        buf=key.private_bytes(serialization.Encoding.PEM,serialization.PrivateFormat.PKCS8,serialization.NoEncryption())
        with os.fdopen(os.open(path,os.O_WRONLY|os.O_CREAT|os.O_EXCL,0o600),'wb') as stream:
            stream.write(buf)
    key=serialization.load_pem_private_key(path.read_bytes(),password=None)
    if not isinstance(key,rsa.RSAPrivateKey) or key.key_size!=3072:raise ValueError("Invalid transport.pem")
    if not testing and hashlib.sha256(public(key)).hexdigest()[:20].upper()!='736B34D73FC7CCA65F6D':
        raise SystemExit('Wrong transport.pem for Dawn 12; restore your original key.')
    return key

def public(key):
    return key.public_key().public_bytes(serialization.Encoding.DER,serialization.PublicFormat.SubjectPublicKeyInfo)

def unpack(private,packet,db):
    if private is None:raise ValueError('missing_transport_key')
    if not 400<len(packet)<=200000:raise ValueError('bad_packet')
    try:
        secret=private.decrypt(packet[:384],padding.OAEP(mgf=padding.MGF1(hashes.SHA1()),algorithm=hashes.SHA256(),label=None))
        box=AESGCM(secret)
        request=json.loads(box.decrypt(bytes(12),packet[384:],b'IRX12'))
        if abs(int(request['time'])-time.time())>180:raise ValueError()
        if not isinstance(request,dict):raise ValueError()
    except Exception:raise ValueError('invalid_packet') from None
    with sqlite3.connect(db) as con:
        con.execute('delete from seen where ts<?',(int(time.time())-370,))
        if not con.execute('insert or ignore into seen values(?,?)',(hashlib.sha256(secret).hexdigest(),int(time.time()))).rowcount:
            raise ValueError('duplicate_packet')
    return box,request

def reply(box,payload):
    return box.encrypt(bytes(11)+b'\1',payload,b'IRX12')
