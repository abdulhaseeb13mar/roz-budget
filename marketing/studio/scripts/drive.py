#!/usr/bin/env -S python3 -I
"""Keeps the finished videos in Google Drive. Standard library only.

  drive.py connect [client_secret.json]   sign in once, in the browser (finds the file in ~/Downloads by itself)
  drive.py upload [film …]                send new and changed files; run it again at any time
  drive.py list                           what is in Drive now
  drive.py disconnect                     hand the access back to Google and forget it here

It asks Google for one permission, drive.file: it can see and change only the files it made itself, nothing else in the
Drive. The sign-in is kept in ~/.rozbudget/drive/, readable by you alone and never in this repository.
"""
import base64
import hashlib
import http.server
import json
import mimetypes
import os
import pathlib
import secrets
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

ACCOUNT = "hello@rozbudget.download"
FOLDER = "Roz Budget videos"
SCOPE = "https://www.googleapis.com/auth/drive.file"
AUTH = "https://accounts.google.com/o/oauth2/v2/auth"
OAUTH = "https://oauth2.googleapis.com"
API = "https://www.googleapis.com"
HOME = pathlib.Path.home() / ".rozbudget" / "drive"
VIDEOS = pathlib.Path(__file__).resolve().parents[2] / "videos"
CHUNK = 8 * 1024 * 1024  # Drive wants multiples of 256 KB
WAIT = 300  # seconds to finish signing in
IS_FOLDER = "application/vnd.google-apps.folder"

# The films: the start of their file names, and their title. In the order to post them, which numbers their folders.
FILMS = {
    "leak": ("roz-budget-the-leak", "The Leak"),
    "talk": ("roz-budget-we-need-to-talk", "We Need to Talk"),
    "skip": ("roz-budget-skip-ad", "Skip Ad"),
    "lineup": ("roz-budget-the-lineup", "The Lineup"),
    "payday": ("roz-budget-payday", "Payday"),
    "plans": ("roz-budget-our-plans", "Our Plans"),
    "drop": ("roz-budget-the-drop", "The Drop"),
    "list": ("roz-budget-the-list", "The List"),
}
FOLDERS = {film: f"{i} {title}" for i, (film, (_, title)) in enumerate(FILMS.items(), 1)}


class Refused(Exception):
    """Google said no. Carries the status, so that a passing problem can be told from a lasting one."""

    def __init__(self, status, text):
        super().__init__(f"Google answered {status}: {text[:400]}")
        self.status = status


class Keep308(urllib.request.HTTPRedirectHandler):
    """In an upload, 308 means "send the rest" and not "go elsewhere"."""

    def redirect_request(self, *a):
        return None


OPENER = urllib.request.build_opener(Keep308)


def call(method, url, data=None, headers=None, ok=(200, 201, 204)):
    """One request. Returns (status, headers, body)."""
    req = urllib.request.Request(url, data=data, method=method, headers=headers or {})
    try:
        with OPENER.open(req, timeout=120) as r:
            status, head, body = r.status, r.headers, r.read()
    except urllib.error.HTTPError as e:
        status, head, body = e.code, e.headers, e.read()
    if status not in ok:
        raise Refused(status, body.decode("utf-8", "replace"))
    return status, head, body


def patiently(job, tries=6):
    """Runs `job` again after a network hiccup or a busy server, each time after a longer pause."""
    for k in range(tries):
        try:
            return job()
        except (urllib.error.URLError, TimeoutError, ConnectionError, Refused) as e:
            if k == tries - 1 or (isinstance(e, Refused) and e.status not in (408, 429, 500, 502, 503, 504)):
                raise
            time.sleep(min(30, 2**k) + secrets.randbelow(1000) / 1000)


def save(name, value):
    HOME.mkdir(parents=True, exist_ok=True)
    HOME.chmod(0o700)
    path = HOME / name
    fd = os.open(path.with_suffix(".new"), os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
    with os.fdopen(fd, "w") as f:
        json.dump(value, f)
    path.with_suffix(".new").replace(path)


def stored(name):
    path = HOME / name
    return json.loads(path.read_text()) if path.exists() else None


def token_request(**fields):
    body = urllib.parse.urlencode(fields).encode()
    return json.loads(call("POST", f"{OAUTH}/token", body, {"Content-Type": "application/x-www-form-urlencoded"})[2])


class Drive:
    """The few Drive calls needed here, with an access token that renews itself."""

    def __init__(self, client, token):
        self.client, self.refresh, self.token, self.until = client, token["refresh_token"], None, 0

    def bearer(self):
        if time.time() > self.until - 60:
            t = patiently(lambda: token_request(client_id=self.client["client_id"], client_secret=self.client["client_secret"], refresh_token=self.refresh, grant_type="refresh_token"))
            self.token, self.until = t["access_token"], time.time() + t.get("expires_in", 3600)
        return {"Authorization": f"Bearer {self.token}"}

    def api(self, method, path, query=None, body=None):
        url = f"{API}/drive/v3/{path}" + (f"?{urllib.parse.urlencode(query)}" if query else "")
        data = None if body is None else json.dumps(body).encode()
        head = lambda: self.bearer() | ({"Content-Type": "application/json; charset=UTF-8"} if data else {})
        out = patiently(lambda: call(method, url, data, head())[2])
        return json.loads(out) if out else {}

    def user(self):
        return self.api("GET", "about", {"fields": "user(emailAddress)"})["user"]["emailAddress"]

    def children(self, parent=None, folder=None):
        """Files made by this script: those inside `parent`, or the folders called `folder`."""
        q = ["trashed = false", "appProperties has { key='made' and value='rozbudget-studio' }"]
        if parent:
            q.append(f"'{parent}' in parents")
        if folder:
            q += [f"mimeType = '{IS_FOLDER}'", "name = '" + folder.replace("\\", "\\\\").replace("'", "\\'") + "'"]
        files, page = [], None
        while True:
            query = {"q": " and ".join(q), "fields": "nextPageToken,files(id,name,md5Checksum,size,mimeType,webViewLink)", "pageSize": 100, "orderBy": "name"}
            r = self.api("GET", "files", query | ({"pageToken": page} if page else {}))
            files += r.get("files", [])
            page = r.get("nextPageToken")
            if not page:
                return files

    def folder(self, name, parent=None):
        found = self.children(parent, name)
        if found:
            return found[0]
        body = {"name": name, "mimeType": IS_FOLDER, "appProperties": {"made": "rozbudget-studio"}} | ({"parents": [parent]} if parent else {})
        return self.api("POST", "files", {"fields": "id,name,webViewLink"}, body)

    def renumber(self, top):
        """Folders follow the posting order. One with last time's number is renamed, so that its link stays good."""
        there = {f["name"].partition(" ")[2]: f for f in self.children(top)}
        for film, name in FOLDERS.items():
            old = there.get(FILMS[film][1])
            if old and old["name"] != name:
                self.api("PATCH", f"files/{old['id']}", {"fields": "id"}, {"name": name})
                print(f"  {old['name']} is now {name}")

    def send(self, path, parent, old=None):
        """Uploads one file in pieces, and picks up where it stopped if the network drops. A changed file keeps its link."""
        size, kind = path.stat().st_size, mimetypes.guess_type(path.name)[0] or "application/octet-stream"
        if path.suffix == ".srt":
            kind = "text/plain"
        meta = {"name": path.name} if old else {"name": path.name, "parents": [parent], "appProperties": {"made": "rozbudget-studio"}}
        url = f"{API}/upload/drive/v3/files{'/' + old['id'] if old else ''}?uploadType=resumable&fields=id,name,md5Checksum,size"
        head = lambda: self.bearer() | {"Content-Type": "application/json; charset=UTF-8", "X-Upload-Content-Type": kind, "X-Upload-Content-Length": str(size)}
        session = patiently(lambda: call("PATCH" if old else "POST", url, json.dumps(meta).encode(), head())[1])["Location"]
        done, stumbles = 0, 0
        with path.open("rb") as f:
            while True:
                f.seek(done)
                part = f.read(CHUNK)
                try:
                    status, h, body = call("PUT", session, part, {"Content-Range": f"bytes {done}-{done + len(part) - 1}/{size}", "Content-Type": kind}, ok=(200, 201, 308))
                    stumbles = 0
                except (urllib.error.URLError, TimeoutError, ConnectionError, Refused) as e:
                    stumbles += 1
                    if stumbles > 6 or (isinstance(e, Refused) and e.status < 500 and e.status not in (408, 429)):
                        raise
                    time.sleep(min(30, 2**stumbles))
                    status, h, body = patiently(lambda: call("PUT", session, b"", {"Content-Range": f"bytes */{size}"}, ok=(200, 201, 308)))
                if status in (200, 201):
                    return json.loads(body)
                done = int(h["Range"].rsplit("-", 1)[1]) + 1 if h.get("Range") else 0
                print(f"    {path.name}: {done * 100 // size}%", flush=True)


def connected():
    client, token = stored("client.json"), stored("token.json")
    if not client or not token:
        sys.exit("Not connected to Google Drive yet. Run: marketing/studio/scripts/drive.py connect")
    return Drive(client, token)


def find_client(given):
    """The sign-in client: the file given, the newest download, or the one from last time."""
    downloads = sorted((pathlib.Path.home() / "Downloads").glob("client_secret*.json"), key=lambda p: p.stat().st_mtime)
    path = pathlib.Path(given).expanduser() if given else downloads[-1] if downloads else None
    if path is None:
        client = stored("client.json")
        if client:
            return client
        sys.exit("No client_secret….json in ~/Downloads. Create a Desktop app client first (see marketing/README.md, \"Google Drive\").")
    data = json.loads(path.read_text())
    if "installed" not in data:
        sys.exit(f"{path.name} is not for a Desktop app. In Google's console choose the application type \"Desktop app\".")
    client = {k: data["installed"][k] for k in ("client_id", "client_secret")}
    save("client.json", client)
    print(f"Using {path.name}. A private copy is kept in {HOME}, so you can delete the download.")
    return client


def sign_in(client, open_page):
    """The standard desktop sign-in: Google's page in the browser, and the answer comes back to this computer only."""
    verifier, state = secrets.token_urlsafe(64), secrets.token_urlsafe(24)
    challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).rstrip(b"=").decode()
    answer = {}

    class Handler(http.server.BaseHTTPRequestHandler):
        def do_GET(self):
            q = dict(urllib.parse.parse_qsl(urllib.parse.urlsplit(self.path).query))
            mine = secrets.compare_digest(q.get("state", ""), state)
            if mine:
                answer.update(q)
            text = "Done. You can close this tab and go back to the terminal." if mine and "code" in q else "Roz Budget did not get access." if mine else "Nothing to see here."
            page = f"<!doctype html><meta charset=utf-8><title>Roz Budget</title><body style='font:20px system-ui;background:#0B0F0C;color:#F3F4F6;display:grid;place-items:center;height:100vh;margin:0'>{text}".encode()
            self.send_response(200 if mine else 404)
            self.send_header("Content-Type", "text/html; charset=utf-8")
            self.send_header("Content-Length", str(len(page)))
            self.end_headers()
            self.wfile.write(page)

        def log_message(self, *a):
            pass

    with http.server.HTTPServer(("127.0.0.1", 0), Handler) as server:
        back = f"http://127.0.0.1:{server.server_port}"
        url = AUTH + "?" + urllib.parse.urlencode({
            "client_id": client["client_id"], "redirect_uri": back, "response_type": "code", "scope": SCOPE, "state": state,
            "code_challenge": challenge, "code_challenge_method": "S256", "access_type": "offline", "prompt": "consent", "login_hint": ACCOUNT})
        print(f"Opening Google's sign-in page. Choose {ACCOUNT}, then Allow.\nIf no page opens, visit:\n{url}\n", flush=True)
        open_page(url)
        server.timeout, until = 1, time.time() + WAIT
        while not answer and time.time() < until:
            server.handle_request()
    if "code" not in answer:
        sys.exit("Access was declined, nothing changed." if answer else "No answer within five minutes. Run connect again when you are ready.")
    return token_request(client_id=client["client_id"], client_secret=client["client_secret"], code=answer["code"], code_verifier=verifier, grant_type="authorization_code", redirect_uri=back)


def browser(url):
    subprocess.Popen(["open" if sys.platform == "darwin" else "xdg-open", url], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, start_new_session=True)


def revoke(token):
    call("POST", f"{OAUTH}/revoke", urllib.parse.urlencode({"token": token}).encode(), {"Content-Type": "application/x-www-form-urlencoded"}, ok=(200, 400))


def connect(args, open_page=browser):
    client = find_client(args[0] if args else None)
    token = sign_in(client, open_page)
    if SCOPE not in token.get("scope", "").split() or "refresh_token" not in token:
        sys.exit("Google signed you in but gave no access to Drive files. Run connect again and leave the box for Google Drive ticked.")
    who = Drive(client, token).user()
    if who != ACCOUNT:
        revoke(token["refresh_token"])
        sys.exit(f"That was {who}. The videos belong to {ACCOUNT}, so nothing was kept: run connect again and pick that account.")
    save("token.json", {"refresh_token": token["refresh_token"]})
    print(f"Connected to the Google Drive of {who}. It can see only the files it uploads.")


def upload(args):
    drive = connected()
    films = args or list(FILMS)
    unknown = [a for a in films if a not in FILMS]
    if unknown:
        sys.exit(f"Unknown film {unknown[0]}. Films: {', '.join(FILMS)}")
    todo = [(FOLDERS[f], sorted(VIDEOS.glob(FILMS[f][0] + "[-.]*"))) for f in films]
    missing = [name for name, files in todo if not any(p.suffix == ".mp4" for p in files)]
    if missing:
        sys.exit(f"Not rendered yet: {', '.join(missing)}")
    print(f"Google Drive of {drive.user()}")
    top = drive.folder(FOLDER)
    drive.renumber(top["id"])
    sent = same = 0
    for name, files in todo:
        place = drive.folder(name, top["id"])
        there = {f["name"]: f for f in drive.children(place["id"])}
        for p in files:
            md5 = hashlib.md5(p.read_bytes(), usedforsecurity=False).hexdigest()
            old = there.get(p.name)
            if old and old.get("md5Checksum") == md5:
                same += 1
                print(f"  {name}/{p.name}: already there")
                continue
            new = drive.send(p, place["id"], old)
            if new.get("md5Checksum") != md5:
                sys.exit(f"{p.name} arrived damaged. Run upload again.")
            sent += 1
            print(f"  {name}/{p.name}: {'replaced' if old else 'uploaded'}, {p.stat().st_size / 1e6:.1f} MB, checked")
    print(f"{sent} sent, {same} already there. Folder: {top['webViewLink']}")


def listing(_):
    drive = connected()
    print(f"Google Drive of {drive.user()}")
    for top in drive.children(folder=FOLDER):
        print(f"{top['name']}  {top['webViewLink']}")
        for film in drive.children(top["id"]):
            print(f"  {film['name']}  {film['webViewLink']}")
            for f in drive.children(film["id"]):
                print(f"    {f['name']}  {int(f.get('size', 0)) / 1e6:.1f} MB")


def disconnect(_):
    token = stored("token.json")
    if token:
        revoke(token["refresh_token"])
    for name in ("token.json", "client.json"):
        (HOME / name).unlink(missing_ok=True)
    print("Disconnected. The videos stay in Drive.")


if __name__ == "__main__":
    commands = {"connect": connect, "upload": upload, "list": listing, "disconnect": disconnect}
    if len(sys.argv) < 2 or sys.argv[1] not in commands:
        sys.exit(__doc__)
    try:
        commands[sys.argv[1]](sys.argv[2:])
    except (Refused, urllib.error.URLError) as e:
        sys.exit(str(e))
