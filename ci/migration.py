"""Create a populated schema-2 fixture and verify Room upgraded it in the emulator."""
import sqlite3
import subprocess
import sys
from pathlib import Path

if sys.argv[1] == "seed":
    with sqlite3.connect("legacy.db") as db:
        db.executescript("""
            PRAGMA user_version=2;
            CREATE TABLE Title (url TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL,
                category TEXT NOT NULL, subtitle TEXT NOT NULL, saved INTEGER NOT NULL,
                position INTEGER NOT NULL, duration INTEGER NOT NULL, updated INTEGER NOT NULL);
            CREATE TABLE Repository (url TEXT NOT NULL PRIMARY KEY, fingerprint TEXT NOT NULL);
            CREATE TABLE Installed (id TEXT NOT NULL PRIMARY KEY, origin TEXT NOT NULL,
                document TEXT NOT NULL, enabled INTEGER NOT NULL);
            CREATE TABLE Watch (id INTEGER NOT NULL PRIMARY KEY, json TEXT NOT NULL);
            INSERT INTO Title VALUES ('https://example.org/test.mp4','Upgrade fixture','GL','',1,30000,90000,1);
            INSERT INTO Watch VALUES (123,'{"id":123,"name":"Watch fixture"}');
        """)
    subprocess.run(["adb", "shell", "-T", 'run-as app.nekodrama sh -c "mkdir -p databases && cat > databases/library.db"'],
                   input=Path("legacy.db").read_bytes(), check=True)
else:
    subprocess.run(["adb","shell","am","force-stop","app.nekodrama"], check=True)
    for suffix in ["","-wal"]:
        name = "library.db" + suffix
        data = subprocess.run(["adb","exec-out","run-as","app.nekodrama","cat","databases/"+name],capture_output=True).stdout
        if data and not data.startswith(b"cat:"):
            Path(name).write_bytes(data)
    with sqlite3.connect("library.db") as db:
        assert db.execute("PRAGMA user_version").fetchone() == (3,)
        assert db.execute("SELECT saved,position,duration,watched,hidden FROM Title").fetchone() == (1,30000,90000,0,0)
        assert db.execute("SELECT id FROM Watch").fetchone() == (123,)
        print("Verified Room 2 to 3 migration, saved stream, watchlist and resume position")
