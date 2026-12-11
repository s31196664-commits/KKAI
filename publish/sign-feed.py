"""Sign a flat update feed in place. Usage: python sign-feed.py latest.json signing.p12 password-file (requires cryptography)."""
import base64, json, os, sys, tempfile
from pathlib import Path
from cryptography.hazmat.primitives.serialization import pkcs12
from cryptography.hazmat.primitives.asymmetric import padding
from cryptography.hazmat.primitives import hashes
p, key_path, pass_path=map(Path,sys.argv[1:])
base=json.loads(p.read_bytes().decode("utf-8-sig"))
for k in ("signed","signature"): base.pop(k,None)
payload=json.dumps(base,ensure_ascii=False,separators=(",",":")).encode()
key,_,_=pkcs12.load_key_and_certificates(key_path.read_bytes(),pass_path.read_text(encoding="utf-8-sig").strip().encode())
enc=lambda b:base64.b64encode(b).decode()
base.update(signed=enc(payload),signature=enc(key.sign(payload,padding.PKCS1v15(),hashes.SHA256())))
with tempfile.NamedTemporaryFile(dir=p.parent,delete=False) as f:
    f.write(json.dumps(base,ensure_ascii=False,indent=2).encode()); temp=f.name
os.replace(temp,p)
