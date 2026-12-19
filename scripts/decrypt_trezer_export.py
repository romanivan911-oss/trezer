import sys, hashlib, getpass
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

if len(sys.argv) < 2:
    print("Usage: python decrypt_trezer_export.py <file.trezer> [out.zip]"); sys.exit(1)
src = sys.argv[1]
dst = sys.argv[2] if len(sys.argv) > 2 else src.removesuffix(".trezer") + ".zip"
data = open(src, "rb").read()
assert data[:8] == b"TRZEXP01", "Invalid magic"
salt, iv, ct = data[8:24], data[24:36], data[36:]
pw = getpass.getpass("Password: ").encode("utf-8")
key = hashlib.pbkdf2_hmac("sha256", pw, salt, 200_000, dklen=32)
plain = AESGCM(key).decrypt(iv, ct, None)
open(dst, "wb").write(plain)
print(f"OK: {dst} ({len(plain)} bytes)")
