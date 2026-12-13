"""Sign catalog.json with a private RSA key kept outside the repository."""
import sys, base64, hashlib, json, subprocess
from pathlib import Path

def encode(value):
    return base64.b64encode(value).decode('ascii')

key = sys.argv[1]
payload = Path(sys.argv[2]).read_bytes()
public = subprocess.check_output(['openssl', 'pkey', '-in', key, '-pubout', '-outform', 'DER'])
signature = subprocess.check_output(['openssl', 'dgst', '-sha256', '-sign', key], input=payload)
print(json.dumps(dict(key=encode(public), payload=encode(payload), signature=encode(signature),
                      sha256=hashlib.sha256(payload).hexdigest())))
