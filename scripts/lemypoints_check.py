"""CI check for the LemyPoints community database: unseal the address, connect, make the tables, write, read and
delete a test recipe. Prints only OK or the kind of error, never the address or login (the build log is public)."""
import hashlib, os, re, sys, time, uuid
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
import pymysql

pw = os.environ["LEANLINE_STORE_PASSWORD"].strip()
n, ct = open("app/lemypoints.sealed").read().strip().split(":")
uri = AESGCM(hashlib.sha256(("LemyPoints-v1:" + pw).encode()).digest()).decrypt(bytes.fromhex(n), bytes.fromhex(ct), b"lemypoints").decode()
user, password, host, port, db = re.match(r"^mysql://([^:]+):([^@]+)@([^:/]+):(\d+)/(.+)$", uri).groups()
step = "connect"
try:
    c = pymysql.connect(host=host, port=int(port), user=user, password=password, database=db, connect_timeout=20, charset="utf8mb4")
    with c.cursor() as k:
        step = "tables"
        k.execute("""CREATE TABLE IF NOT EXISTS lp_recipes (
            uid CHAR(36) PRIMARY KEY, name VARCHAR(80) NOT NULL, cuisine VARCHAR(30) NOT NULL, meal VARCHAR(20) NOT NULL,
            portions INT NOT NULL, minutes INT NOT NULL, steps TEXT NOT NULL, author VARCHAR(30) NOT NULL, owner CHAR(64) NOT NULL,
            points DOUBLE NOT NULL, kcal DOUBLE NOT NULL, likes INT NOT NULL DEFAULT 0, uses INT NOT NULL DEFAULT 0,
            reports INT NOT NULL DEFAULT 0, hidden TINYINT NOT NULL DEFAULT 0, created BIGINT NOT NULL, app VARCHAR(20) NOT NULL,
            INDEX (hidden, points), INDEX (owner)) CHARACTER SET utf8mb4""")
        k.execute("""CREATE TABLE IF NOT EXISTS lp_ingredients (
            uid CHAR(36) NOT NULL, pos INT NOT NULL, name VARCHAR(120) NOT NULL, grams DOUBLE NOT NULL,
            kcal DOUBLE NOT NULL, protein DOUBLE NOT NULL, fat DOUBLE NOT NULL, satfat DOUBLE NOT NULL, carbs DOUBLE NOT NULL,
            sugars DOUBLE NOT NULL, fibre DOUBLE NOT NULL, salt DOUBLE NOT NULL, PRIMARY KEY (uid, pos)) CHARACTER SET utf8mb4""")
        k.execute("""CREATE TABLE IF NOT EXISTS lp_ratings (
            uid CHAR(36) NOT NULL, voter CHAR(64) NOT NULL, stars TINYINT NOT NULL, at BIGINT NOT NULL,
            PRIMARY KEY (uid, voter)) CHARACTER SET utf8mb4""")
        k.execute("""CREATE TABLE IF NOT EXISTS lp_votes (
            uid CHAR(36) NOT NULL, voter CHAR(64) NOT NULL, kind VARCHAR(10) NOT NULL, at BIGINT NOT NULL,
            PRIMARY KEY (uid, voter, kind)) CHARACTER SET utf8mb4""")
        step = "write"
        u = str(uuid.uuid4())
        k.execute("INSERT INTO lp_recipes (uid,name,cuisine,meal,portions,minutes,steps,author,owner,points,kcal,hidden,created,app) "
                  "VALUES (%s,'CI test recipe','English','lunch',1,1,'[]','CI','0'*64,1,33,1,%s,'ci')".replace("'0'*64", "'" + "0" * 64 + "'"), (u, int(time.time() * 1000)))
        k.execute("INSERT INTO lp_ingredients VALUES (%s,0,'Example',100,33,1,1,0.5,5,1,1,0.1)", (u,))
        step = "read"
        k.execute("SELECT COUNT(*) FROM lp_ingredients WHERE uid=%s", (u,)); ok = k.fetchone()[0] == 1
        step = "delete"
        k.execute("DELETE FROM lp_ingredients WHERE uid=%s", (u,)); k.execute("DELETE FROM lp_recipes WHERE uid=%s", (u,))
        k.execute("SELECT COUNT(*) FROM lp_recipes WHERE hidden=0"); shown = k.fetchone()[0]
    c.commit(); c.close()
    print(f"LemyPoints database: OK (round trip {'passed' if ok else 'FAILED'}, {shown} shared recipes)")
except Exception as e:
    code = getattr(e, "args", [None])[0] if isinstance(getattr(e, "args", None), tuple) and e.args and isinstance(e.args[0], int) else ""
    print(f"LemyPoints database: FAILED at {step}: {type(e).__name__} {code}")
    sys.exit(1)
