#!/usr/bin/env python3
"""Đối chiếu hành vi HTTP của monolith với backend gốc (cùng kịch bản, cùng dữ liệu seed dev).

Cách dùng (cần `pip install requests`; cả hai server chạy profile dev trên DB RIÊNG, đã nạp seed
backend/modules/content/src/main/resources/db/dev/content/V900__dev_seed.sql, tắt rate limit: --app.rate-limit.enabled=false):

    python3 tools/compare_with_backend.py http://localhost:<backend> http://localhost:<monolith> [dump.json]

In ra từng bước khác nhau (status / header chọn lọc / body đã chuẩn hóa UUID, thời gian, token). Kết quả mong đợi hiện tại:
chỉ khác duy nhất "internal path" (thân 404 của /internal/** — monolith không có API nội bộ, FE không dùng).
Gồm cả các tình huống đồng thời: tạo đơn, webhook trùng, ghi tiến độ/XP song song. Lưu ý: dữ liệu đổi sau mỗi lần chạy, nên dựng DB mới.
"""
import hashlib, hmac, json, re, sys, time, uuid
from concurrent.futures import ThreadPoolExecutor
import requests

RUN = uuid.uuid4().hex[:8]
SEED = "00000000-0000-4000-8000-"
UUID_RE = re.compile(r"[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
TS_RE = re.compile(r"\d{4}-\d\d-\d\d[T ][\d:.]+(?:Z|[+-]\d\d:?\d\d)?")
JWT_RE = re.compile(r"eyJ[\w-]+\.[\w-]+\.[\w-]+")
HDRS = ["content-type", "cache-control", "retry-after", "x-degraded", "location", "www-authenticate", "allow"]


def norm_str(s):
    s = JWT_RE.sub("<jwt>", s)
    s = UUID_RE.sub(lambda m: m.group(0) if m.group(0).startswith(SEED) else "<id>", s)
    return TS_RE.sub("<ts>", s)


def norm(o, key=None):
    if isinstance(o, dict):
        return {k: norm(v, k) for k, v in sorted(o.items())}
    if isinstance(o, list):
        return [norm(v) for v in o]
    if isinstance(o, str):
        if key in ("requestId",): return "<rid>"
        if key in ("transferContent", "content"): return "<code>" if re.fullmatch(r"[A-Z0-9 ]{6,}", o) else norm_str(o)
        if key == "qrImageUrl": return re.sub(r"addInfo=[^&]*", "addInfo=<code>", o)
        return norm_str(o)
    return o


class Srv:
    def __init__(self, name, base):
        self.name, self.base, self.out = name, base, []
        self.admin = self.free = None

    def call(self, label, method, path, token=None, js=None, sess=None, headers=None, data=None, quiet=False, params=None):
        h = dict(headers or {})
        if token: h["Authorization"] = f"Bearer {token}"
        if js is not None: h["Content-Type"] = "application/json"
        s = sess or requests
        try:
            r = s.request(method, self.base + path, headers=h, json=js, data=data, timeout=20, params=params)
        except Exception as e:
            self.out.append((label, "EXC", {}, str(type(e).__name__))); return None
        try: body = norm(r.json())
        except Exception: body = norm_str(r.text[:300]) if r.text else ""
        hd = {k: re.sub(r"refresh_token=[^;]*", "refresh_token=<v>", re.sub(r"Expires=[^;]*;?", "", r.headers.get(k, ""))) for k in HDRS if k in r.headers}
        sc = r.headers.get("set-cookie")
        if sc: hd["set-cookie"] = re.sub(r"refresh_token=[^;]*", "refresh_token=<v>", re.sub(r"Expires=[^;]*;?\s*", "", sc))
        if not quiet: self.out.append((label, r.status_code, hd, body))
        return r

    def rec(self, label, value):
        self.out.append((label, "REC", {}, value))


def tok(r): return r.json()["accessToken"] if r is not None and r.status_code in (200, 201) else None


def sign(secret, raw): return hmac.new(secret.encode(), raw, hashlib.sha256).hexdigest()


def run(S: Srv):
    c = S.call
    # ---------- ẩn danh ----------
    c("levels", "GET", "/api/v1/levels")
    c("plans", "GET", "/api/v1/plans")
    c("anon lessons", "GET", "/api/v1/levels/N5/lessons")
    c("anon me", "GET", "/api/v1/me")
    c("404 path", "GET", "/api/v1/nope")
    c("internal path", "GET", "/internal/v1/users/x")
    c("405", "DELETE", "/api/v1/levels")
    c("bad json login", "POST", "/api/v1/auth/login", data="{bad", headers={"Content-Type": "application/json"})
    c("login missing", "POST", "/api/v1/auth/login", js={})
    c("register invalid", "POST", "/api/v1/auth/register", js={"email": "x", "password": "1", "fullName": ""})
    c("body 300KB", "POST", "/api/v1/auth/login", data="x" * 300000, headers={"Content-Type": "application/json"})
    c("health", "GET", "/actuator/health")
    c("bad uuid path", "GET", "/api/v1/lessons/not-a-uuid", token="x")
    # ---------- đăng ký / phiên ----------
    email = f"rev.{RUN}@example.com"
    sess = requests.Session()
    c("register", "POST", "/api/v1/auth/register", js={"email": email, "password": "Passw0rd!x", "fullName": "Rev"}, sess=sess)
    c("register dup", "POST", "/api/v1/auth/register", js={"email": email.upper(), "password": "Passw0rd!x", "fullName": "Rev"})
    c("login wrong", "POST", "/api/v1/auth/login", js={"email": email, "password": "wrong"})
    c("login unknown", "POST", "/api/v1/auth/login", js={"email": "nobody@example.com", "password": "wrong"})
    s2 = requests.Session()
    r = c("login", "POST", "/api/v1/auth/login", js={"email": email.upper(), "password": "Passw0rd!x"}, sess=s2)
    T = tok(r)
    old = s2.cookies.get("refresh_token")
    c("refresh bad origin", "POST", "/api/v1/auth/refresh", sess=s2, headers={"Origin": "http://evil.example"})
    r = c("refresh", "POST", "/api/v1/auth/refresh", sess=s2, headers={"Origin": "http://localhost:5174"})
    c("refresh reuse old", "POST", "/api/v1/auth/refresh", sess=requests.Session(), headers={}, params=None) if False else None
    s3 = requests.Session(); s3.cookies.set("refresh_token", old, path="/api/v1/auth")
    c("refresh reuse (old cookie)", "POST", "/api/v1/auth/refresh", sess=s3)
    c("refresh after family revoked", "POST", "/api/v1/auth/refresh", sess=s2)
    r = c("login again", "POST", "/api/v1/auth/login", js={"email": email, "password": "Passw0rd!x"}, sess=s2); T = tok(r)
    c("logout", "POST", "/api/v1/auth/logout", sess=s2)
    c("refresh after logout", "POST", "/api/v1/auth/refresh", sess=s2)
    T = tok(c("login (learner)", "POST", "/api/v1/auth/login", js={"email": email, "password": "Passw0rd!x"}))

    # ---------- học viên Free ----------
    c("me", "GET", "/api/v1/me", token=T)
    c("jwks", "GET", "/.well-known/jwks.json", quiet=True)
    n5 = c("lessons N5", "GET", "/api/v1/levels/N5/lessons", token=T)
    for lv in ("N4", "N3", "N2", "N1"): c(f"lessons {lv}", "GET", f"/api/v1/levels/{lv}/lessons", token=T)
    c("lessons bad level", "GET", "/api/v1/levels/N9/lessons", token=T)
    c("flashcards N5", "GET", "/api/v1/levels/N5/flashcards", token=T)
    c("flashcards N5 paging", "GET", "/api/v1/levels/N5/flashcards", token=T, params={"limit": 3})
    ls = n5.json() if n5 is not None and n5.status_code == 200 else []
    free = [x["id"] for x in ls if not x.get("locked")]
    allv = []
    for lv in ("N5", "N4", "N3", "N2", "N1"):
        rr = c(f"(all {lv})", "GET", f"/api/v1/levels/{lv}/lessons", token=T, quiet=True)
        if rr is not None and rr.status_code == 200: allv += rr.json()
    locked = [x["id"] for x in allv if x.get("locked")]
    fid = free[0] if free else None
    d = c("lesson free", "GET", f"/api/v1/lessons/{fid}", token=T)
    detail = d.json() if d is not None and d.status_code == 200 else {}
    c("lesson locked", "GET", f"/api/v1/lessons/{locked[0]}", token=T) if locked else S.rec("lesson locked", "no locked lesson in seed")
    c("lesson unknown", "GET", f"/api/v1/lessons/{uuid.uuid4()}", token=T)
    vocab = [v["id"] for v in detail.get("vocab", detail.get("vocabulary", []))] if isinstance(detail, dict) else []
    quizzes = [q["id"] for q in detail.get("quizzes", detail.get("quiz", []))] if isinstance(detail, dict) else []
    S.rec("detail keys", sorted(detail.keys()) if isinstance(detail, dict) else None)
    if vocab:
        c("card mastered", "PUT", f"/api/v1/cards/{vocab[0]}/progress", token=T, js={"status": "mastered"})
        c("card mastered again", "PUT", f"/api/v1/cards/{vocab[0]}/progress", token=T, js={"status": "mastered"})
        c("card review", "PUT", f"/api/v1/cards/{vocab[0]}/progress", token=T, js={"status": "review"})
        if len(vocab) > 1: c("card #2 mastered", "PUT", f"/api/v1/cards/{vocab[1]}/progress", token=T, js={"status": "mastered"})
    c("card invalid status", "PUT", f"/api/v1/cards/{vocab[0] if vocab else uuid.uuid4()}/progress", token=T, js={"status": "zzz"})
    c("card unknown vocab", "PUT", f"/api/v1/cards/{uuid.uuid4()}/progress", token=T, js={"status": "mastered"})
    c("lesson complete", "PUT", f"/api/v1/lessons/{fid}/progress", token=T, js={"completed": True})
    c("lesson complete again", "PUT", f"/api/v1/lessons/{fid}/progress", token=T, js={"completed": True})
    c("lesson uncomplete", "PUT", f"/api/v1/lessons/{fid}/progress", token=T, js={"completed": False})
    c("lesson complete (re)", "PUT", f"/api/v1/lessons/{fid}/progress", token=T, js={"completed": True})
    c("lesson progress unknown", "PUT", f"/api/v1/lessons/{uuid.uuid4()}/progress", token=T, js={"completed": True})
    if quizzes:
        q = quizzes[0]
        c("quiz wrong", "POST", f"/api/v1/quiz-questions/{q}/answers", token=T, js={"selectedIndex": 99})
        c("quiz neg", "POST", f"/api/v1/quiz-questions/{q}/answers", token=T, js={"selectedIndex": -1})
        r1 = c("quiz ans 0", "POST", f"/api/v1/quiz-questions/{q}/answers", token=T, js={"selectedIndex": 0})
        ci = (r1.json().get("correctIndex") if r1 is not None and r1.status_code == 200 else 0) or 0
        c("quiz ans correct", "POST", f"/api/v1/quiz-questions/{q}/answers", token=T, js={"selectedIndex": ci})
        c("quiz ans correct again", "POST", f"/api/v1/quiz-questions/{q}/answers", token=T, js={"selectedIndex": ci})
    c("quiz unknown", "POST", f"/api/v1/quiz-questions/{uuid.uuid4()}/answers", token=T, js={"selectedIndex": 0})
    c("stats", "GET", "/api/v1/me/stats", token=T)
    c("settings patch", "PATCH", "/api/v1/me/settings", token=T, js={"dailyCardsGoal": 30})
    c("settings patch level", "PATCH", "/api/v1/me/settings", token=T, js={"lastLevel": "n4", "dailyListeningGoalMin": 15})
    c("settings invalid", "PATCH", "/api/v1/me/settings", token=T, js={"dailyCardsGoal": 0})
    c("settings invalid level", "PATCH", "/api/v1/me/settings", token=T, js={"lastLevel": "ZZ"})
    c("me after", "GET", "/api/v1/me", token=T)

    # ---------- đồng thời (XP/tiến độ) ----------
    E2 = f"rev2.{RUN}@example.com"
    T2 = tok(c("register#2", "POST", "/api/v1/auth/register", js={"email": E2, "password": "Passw0rd!x", "fullName": "R2"}))
    if T2 and len(vocab) > 1 and quizzes:
        with ThreadPoolExecutor(10) as ex:
            res = list(ex.map(lambda i: S.call("x", "POST", f"/api/v1/quiz-questions/{quizzes[0]}/answers", token=T2, js={"selectedIndex": ci}, quiet=True), range(10)))
        S.rec("concurrent same quiz answer x10: statuses", sorted(set(r.status_code for r in res if r is not None)))
        with ThreadPoolExecutor(10) as ex:
            res = list(ex.map(lambda i: S.call("x", "PUT", f"/api/v1/cards/{vocab[1]}/progress", token=T2, js={"status": "mastered"}, quiet=True), range(10)))
        S.rec("concurrent first card progress x10: statuses", sorted(r.status_code for r in res if r is not None))
        with ThreadPoolExecutor(10) as ex:
            res = list(ex.map(lambda i: S.call("x", "PUT", f"/api/v1/lessons/{fid}/progress", token=T2, js={"completed": True}, quiet=True), range(10)))
        S.rec("concurrent lesson complete x10: statuses", sorted(r.status_code for r in res if r is not None))
        c("stats after concurrency", "GET", "/api/v1/me/stats", token=T2)

    # ---------- billing ----------
    pl = c("plans (learner)", "GET", "/api/v1/plans", token=T).json()
    buy = [p["id"] for p in pl if p.get("purchasable")]
    if buy:
        o1 = c("order create", "POST", "/api/v1/orders", token=T, js={"planId": buy[0]})
        c("order create again (idempotent)", "POST", "/api/v1/orders", token=T, js={"planId": buy[0]})
        c("order bad plan", "POST", "/api/v1/orders", token=T, js={"planId": str(uuid.uuid4())})
        c("order no plan", "POST", "/api/v1/orders", token=T, js={})
        oid = o1.json().get("id") if o1 is not None and o1.status_code in (200, 201) else None
        if oid:
            c("order get", "GET", f"/api/v1/orders/{oid}", token=T)
            c("order get (other user)", "GET", f"/api/v1/orders/{oid}", token=T2)
            c("order get unknown", "GET", f"/api/v1/orders/{uuid.uuid4()}", token=T)
        if len(buy) > 1 and T2:
            with ThreadPoolExecutor(8) as ex:
                res = list(ex.map(lambda i: S.call("x", "POST", "/api/v1/orders", token=T2, js={"planId": buy[1]}, quiet=True), range(8)))
            S.rec("concurrent create order x8: statuses", sorted(r.status_code for r in res if r is not None))
            S.rec("concurrent create order: distinct ids", len({r.json().get("id") for r in res if r is not None and r.status_code in (200, 201)}))
        if oid:
            c("dev mark-paid", "POST", f"/api/v1/dev/orders/{oid}/mark-paid", token=T)
            c("dev mark-paid again", "POST", f"/api/v1/dev/orders/{oid}/mark-paid", token=T)
            c("me (entitled)", "GET", "/api/v1/me", token=T)
            c("lessons N4 (entitled)", "GET", "/api/v1/levels/N4/lessons", token=T)
            if locked: c("lesson locked (entitled)", "GET", f"/api/v1/lessons/{locked[0]}", token=T)
        # webhook
        secret = "dev-webhook-secret"
        T3 = tok(c("register#3", "POST", "/api/v1/auth/register", js={"email": f"rev3.{RUN}@example.com", "password": "Passw0rd!x", "fullName": "R3"}))
        ow = c("order for webhook", "POST", "/api/v1/orders", token=T3, js={"planId": buy[0]}).json()
        code, amount = ow.get("transferContent"), ow.get("amountVnd")
        def hook(label, payload, key=secret, quiet=False):
            raw = json.dumps(payload).encode()
            return S.call(label, "POST", "/api/v1/payments/webhook", data=raw, headers={"Content-Type": "application/json", "X-Signature": sign(key, raw)}, quiet=quiet)
        c("webhook bad sig", "POST", "/api/v1/payments/webhook", data=b'{"txnId":"a","amountVnd":1,"content":"x"}', headers={"X-Signature": "00", "Content-Type": "application/json"})
        hook("webhook malformed", {"foo": 1})
        hook("webhook unmatched", {"txnId": f"U{RUN}", "amountVnd": 1000, "content": "khong co ma"})
        hook("webhook amount mismatch", {"txnId": f"M{RUN}", "amountVnd": (amount or 0) + 1, "content": f"CK {code}"})
        hook("webhook matched", {"txnId": f"T{RUN}", "amountVnd": amount, "content": f"CK {code} cam on"})
        hook("webhook duplicate", {"txnId": f"T{RUN}", "amountVnd": amount, "content": f"CK {code} cam on"})
        hook("webhook paid-order again (new txn)", {"txnId": f"T2{RUN}", "amountVnd": amount, "content": f"CK {code}"})
        c("order get (paid)", "GET", f"/api/v1/orders/{ow.get('id')}", token=T3)
        # webhook đồng thời cùng txn
        T4 = tok(c("register#4", "POST", "/api/v1/auth/register", js={"email": f"rev4.{RUN}@example.com", "password": "Passw0rd!x", "fullName": "R4"}))
        o4 = c("order for concurrent webhook", "POST", "/api/v1/orders", token=T4, js={"planId": buy[0]}).json()
        with ThreadPoolExecutor(8) as ex:
            res = list(ex.map(lambda i: hook("x", {"txnId": f"C{RUN}", "amountVnd": o4.get("amountVnd"), "content": f"CK {o4.get('transferContent')}"}, quiet=True), range(8)))
        S.rec("concurrent same webhook x8: statuses", sorted(r.status_code for r in res if r is not None))
        S.rec("concurrent same webhook x8: results", sorted((r.json().get("result"), r.json().get("duplicate")) for r in res if r is not None and r.status_code == 200))
        c("me (webhook-entitled)", "GET", "/api/v1/me", token=T4)
        # hai đơn của cùng user, hai webhook cùng lúc (gia hạn nối tiếp)
        if len(buy) > 1:
            T5 = tok(c("register#5", "POST", "/api/v1/auth/register", js={"email": f"rev5.{RUN}@example.com", "password": "Passw0rd!x", "fullName": "R5"}))
            oa = c("order A", "POST", "/api/v1/orders", token=T5, js={"planId": buy[0]}).json()
            ob = c("order B", "POST", "/api/v1/orders", token=T5, js={"planId": buy[1]}).json()
            S.rec("order A/B ok", [bool(oa.get("id")), bool(ob.get("id"))] if isinstance(oa, dict) and isinstance(ob, dict) else [oa, ob])
            if isinstance(oa, dict) and isinstance(ob, dict) and oa.get("id") and ob.get("id"):
                with ThreadPoolExecutor(2) as ex:
                    res = list(ex.map(lambda o: hook("x", {"txnId": f"P{o['id'][:6]}{RUN}", "amountVnd": o["amountVnd"], "content": f"CK {o['transferContent']}"}, quiet=True), [oa, ob]))
                S.rec("two orders same user, concurrent webhooks: statuses", sorted(r.status_code for r in res if r is not None))
                c("me (two subs)", "GET", "/api/v1/me", token=T5)
        c("dev downgrade", "POST", "/api/v1/dev/me/downgrade", token=T)

    # ---------- admin ----------
    A = tok(c("admin login", "POST", "/api/v1/auth/login", js={"email": "admin@sakura.vn", "password": "admin12345"}))
    c("admin as student: stats", "GET", "/api/v1/admin/stats", token=T)
    c("admin anon: stats", "GET", "/api/v1/admin/stats")
    c("admin stats", "GET", "/api/v1/admin/stats", token=A)
    c("admin skills", "GET", "/api/v1/admin/skills", token=A)
    c("admin list", "GET", "/api/v1/admin/lessons", token=A, params={"page": 0, "size": 20})
    c("admin list N5", "GET", "/api/v1/admin/lessons", token=A, params={"level": "N5", "page": 0, "size": 3})
    c("admin list page 2", "GET", "/api/v1/admin/lessons", token=A, params={"page": 1, "size": 3})
    c("admin list q accent", "GET", "/api/v1/admin/lessons", token=A, params={"q": "Bài 12"})
    c("admin list q no-accent", "GET", "/api/v1/admin/lessons", token=A, params={"q": "so sanh"})
    c("admin list q grammar", "GET", "/api/v1/admin/lessons", token=A, params={"q": "より"})
    c("admin list q percent", "GET", "/api/v1/admin/lessons", token=A, params={"q": "%"})
    c("admin list status", "GET", "/api/v1/admin/lessons", token=A, params={"status": "draft"})
    c("admin list bad level", "GET", "/api/v1/admin/lessons", token=A, params={"level": "N9"})
    c("admin list bad status", "GET", "/api/v1/admin/lessons", token=A, params={"status": "zzz"})
    c("admin list size huge", "GET", "/api/v1/admin/lessons", token=A, params={"size": 100000})
    sk = c("admin create skill", "POST", "/api/v1/admin/skills", token=A, js={"name": f"Kỹ năng {RUN}"}).json()
    sk2 = c("admin create skill (dup, case)", "POST", "/api/v1/admin/skills", token=A, js={"name": f"KỸ NĂNG {RUN}"}).json()
    S.rec("skill dup returns same id", sk.get("id") == sk2.get("id") and sk.get("id") is not None)
    skid = sk.get("id") or c("(fallback skills)", "GET", "/api/v1/admin/skills", token=A, quiet=True).json()[0]["id"]
    body = {"level": "N5", "skillId": skid, "title": f"Bài thử {RUN}", "description": "mô tả", "durationMinutes": 20, "accessTier": "free", "status": "draft",
            "vocab": [{"kanji": "猫", "furigana": "ねこ", "meaning": "mèo"}, {"kanji": "犬", "furigana": "いぬ", "meaning": "chó"}],
            "grammars": [{"pattern": "〜です", "structure": "N です", "meaning": "là"}],
            "quizzes": [{"question": "猫 là gì?", "options": ["mèo", "chó", "chim", "cá"], "correctIndex": 0, "explanation": "neko"}]}
    cr = c("admin create lesson", "POST", "/api/v1/admin/lessons", token=A, js=body)
    L = cr.json() if cr is not None and cr.status_code in (200, 201) else {}
    lid = L.get("id")
    if lid:
        c("admin get", "GET", f"/api/v1/admin/lessons/{lid}", token=A)
        c("admin create invalid", "POST", "/api/v1/admin/lessons", token=A, js={**body, "title": "", "quizzes": [{"question": "q", "options": ["a"], "correctIndex": 5}]})
        c("learner sees draft?", "GET", f"/api/v1/lessons/{lid}", token=T)
        c("admin put no version", "PUT", f"/api/v1/admin/lessons/{lid}", token=A, js=body)
        upd = {**body, "id": lid, "version": L.get("version"), "title": f"Bài thử sửa {RUN}",
               "vocab": [{**L["vocab"][0], "meaning": "con mèo"}, {"kanji": "鳥", "furigana": "とり", "meaning": "chim"}],
               "grammars": L.get("grammars", []), "quizzes": L.get("quizzes", [])}
        pu = c("admin put", "PUT", f"/api/v1/admin/lessons/{lid}", token=A, js=upd)
        c("admin put stale version", "PUT", f"/api/v1/admin/lessons/{lid}", token=A, js=upd)
        cur = pu.json() if pu is not None and pu.status_code == 200 else L
        c("admin patch publish", "PATCH", f"/api/v1/admin/lessons/{lid}", token=A, js={"status": "published"})
        c("admin patch tier pro", "PATCH", f"/api/v1/admin/lessons/{lid}", token=A, js={"accessTier": "pro"})
        c("admin patch tier free", "PATCH", f"/api/v1/admin/lessons/{lid}", token=A, js={"accessTier": "free"})
        c("admin patch bad", "PATCH", f"/api/v1/admin/lessons/{lid}", token=A, js={"status": "zzz"})
        c("learner sees published", "GET", f"/api/v1/lessons/{lid}", token=T)
        ll = c("learner list N5 (after publish)", "GET", "/api/v1/levels/N5/lessons", token=T)
        nv = [v["id"] for v in c("admin get (vocab ids)", "GET", f"/api/v1/admin/lessons/{lid}", token=A, quiet=True).json()["vocab"]]
        c("learner marks new vocab", "PUT", f"/api/v1/cards/{nv[0]}/progress", token=T, js={"status": "mastered"})
        ids = [x["id"] for x in ll.json()] if ll is not None and ll.status_code == 200 else []
        if len(ids) > 1:
            c("admin reorder", "PUT", "/api/v1/admin/lessons/reorder", token=A, js={"level": "N5", "orderedIds": list(reversed(ids))})
            c("learner list N5 (reordered)", "GET", "/api/v1/levels/N5/lessons", token=T)
            c("admin reorder bad", "PUT", "/api/v1/admin/lessons/reorder", token=A, js={"level": "N5", "orderedIds": ids[:1]})
            c("admin reorder restore", "PUT", "/api/v1/admin/lessons/reorder", token=A, js={"level": "N5", "orderedIds": ids})
        ex = c("admin export", "GET", "/api/v1/admin/lessons/export", token=A)
        if ex is not None and ex.status_code == 200:
            for mode in ("merge", "replace"):
                for dry in ("true", "false") if mode == "merge" else ("true",):
                    r = S.call(f"admin import {mode} dryRun={dry}", "POST", f"/api/v1/admin/lessons/import?mode={mode}&dryRun={dry}", token=A,
                               data=None) if False else None
            import io
            def imp(label, mode, dry, content):
                return S.call(label, "POST", f"/api/v1/admin/lessons/import?mode={mode}&dryRun={dry}", token=A, headers=None,
                              data=None, params=None) if False else _upload(S, label, mode, dry, content, A)
            imp("admin import merge dry", "merge", "true", ex.content)
            imp("admin import replace dry", "replace", "true", ex.content)
            imp("admin import invalid", "merge", "true", b'{"lessons":[{"title":""}]}')
            imp("admin import garbage", "merge", "true", b"not json")
            imp("admin import merge real", "merge", "false", ex.content)
        # xóa mềm rồi kiểm các đường đọc
        c("admin delete", "DELETE", f"/api/v1/admin/lessons/{lid}", token=A)
        c("admin delete again", "DELETE", f"/api/v1/admin/lessons/{lid}", token=A)
        c("admin get deleted", "GET", f"/api/v1/admin/lessons/{lid}", token=A)
        c("learner detail deleted", "GET", f"/api/v1/lessons/{lid}", token=T)
        c("learner progress on deleted lesson", "PUT", f"/api/v1/lessons/{lid}/progress", token=T, js={"completed": True})
        c("learner card of deleted lesson", "PUT", f"/api/v1/cards/{nv[0]}/progress", token=T, js={"status": "review"})
        c("learner list N5 (after delete)", "GET", "/api/v1/levels/N5/lessons", token=T)
        c("admin stats (after)", "GET", "/api/v1/admin/stats", token=A)
        c("me stats (final)", "GET", "/api/v1/me/stats", token=T)


def _upload(S, label, mode, dry, content, A):
    r = requests.post(S.base + f"/api/v1/admin/lessons/import?mode={mode}&dryRun={dry}", headers={"Authorization": f"Bearer {A}"},
                      files={"file": ("l.json", content, "application/json")}, timeout=30)
    try: body = norm(r.json())
    except Exception: body = norm_str(r.text[:300])
    S.out.append((label, r.status_code, {}, body)); return r


def main():
    a, b = Srv("backend", sys.argv[1]), Srv("monolith", sys.argv[2])
    for s in (a, b): run(s)
    json.dump({'backend':[(l,st,b) for l,st,h,b in a.out],'monolith':[(l,st,b) for l,st,h,b in b.out]}, open(sys.argv[3] if len(sys.argv)>3 else '/dev/null','w'), ensure_ascii=False, default=str)
    diffs = 0
    for (la, sa, ha, ba), (lb, sb, hb, bb) in zip(a.out, b.out):
        same = sa == sb and ha == hb and ba == bb
        if not same:
            diffs += 1
            print(f"\n✗ {la}")
            if sa != sb: print(f"    status  backend={sa}  monolith={sb}")
            if ha != hb: print(f"    headers backend={ha}\n            monolith={hb}")
            if ba != bb:
                print(f"    body    backend ={json.dumps(ba, ensure_ascii=False)[:600]}\n            monolith={json.dumps(bb, ensure_ascii=False)[:600]}")
    print(f"\n==== {len(a.out)} bước, {len(a.out) - diffs} khớp, {diffs} khác ====")
    if len(a.out) != len(b.out): print("CẢNH BÁO: số bước khác nhau", len(a.out), len(b.out))


if __name__ == "__main__":
    main()
