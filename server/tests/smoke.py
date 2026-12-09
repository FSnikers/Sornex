import json
import os
import pathlib
import subprocess
import tempfile
import time
import urllib.error
import urllib.request


root = pathlib.Path(__file__).resolve().parents[1]
port = 50882


def request(path, method="GET", token=None, body=None):
    headers = {}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    if body is not None:
        body = json.dumps(body).encode()
        headers["Content-Type"] = "application/json"
    req = urllib.request.Request(f"http://127.0.0.1:{port}{path}",
                                 data=body, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=10) as response:
            return response.status, response.read(), response.headers
    except urllib.error.HTTPError as error:
        return error.code, error.read(), error.headers


with tempfile.TemporaryDirectory() as temp:
    env = os.environ.copy()
    env["ASPNETCORE_URLS"] = f"http://127.0.0.1:{port}"
    env["SORNEX_DB_PATH"] = str(pathlib.Path(temp) / "smoke.sqlite")
    process = subprocess.Popen(
        ["dotnet", str(root / "Sornex.Server" / "bin" / "Debug" / "net8.0" / "Sornex.Server.dll")],
        env=env, cwd=root / "Sornex.Server", stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
    )
    try:
        for _ in range(100):
            try:
                status, raw, _ = request("/api/healthz")
                if status == 200 and json.loads(raw)["status"] == "ok":
                    break
            except urllib.error.URLError:
                time.sleep(0.1)
        else:
            raise AssertionError("Server did not start")

        status, raw, _ = request("/api/v1/config")
        assert status == 200
        config = json.loads(raw)
        assert not config["playBilling"] and not config["externalCheckout"]

        status, raw, _ = request("/api/v1/entitlement")
        assert status == 401
        status, raw, _ = request("/api/v1/installations", "POST")
        assert status == 200
        install = json.loads(raw)
        assert install["token"].startswith("snx_")
        assert "snx_" not in pathlib.Path(env["SORNEX_DB_PATH"]).read_bytes().decode(errors="ignore")
        status, raw, _ = request("/api/v1/entitlement", token=install["token"])
        assert status == 200 and json.loads(raw) == {"active": False, "source": None}

        status, _, _ = request("/api/v1/play/verify", "POST", install["token"],
                               {"purchaseToken": "not-a-real-purchase"})
        assert status == 503
        status, _, _ = request("/api/v1/yoo/checkout", "POST", install["token"],
                               {"email": "tester@example.com"})
        assert status == 503

        for path in ("/", "/privacy.html", "/style.css", "/site.js"):
            status, raw, headers = request(path)
            assert status == 200 and raw, (path, status)
            assert headers["X-Content-Type-Options"] == "nosniff"
        print("Sornex server smoke OK")
    finally:
        process.terminate()
        try:
            process.wait(timeout=5)
        except subprocess.TimeoutExpired:
            process.kill()
