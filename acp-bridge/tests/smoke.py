import json
import os
import pathlib
import secrets
import subprocess
import sys
import time
import urllib.error
import urllib.request


root = pathlib.Path(__file__).resolve().parents[1]
port = 51882
token = secrets.token_hex(32)
env = os.environ.copy()
env.update({
    "SORNEX_ACP_TOKEN": token,
    "SORNEX_ACP_COMMAND": sys.executable,
    "SORNEX_ACP_ARGS_JSON": json.dumps([str(root / "tests" / "fake_acp.py")]),
    "SORNEX_ACP_WORKDIR": str(root),
    "SORNEX_ACP_LISTEN": f"http://127.0.0.1:{port}",
    "PYTHONIOENCODING": "utf-8",
})
process = subprocess.Popen(
    ["dotnet", "run", "--no-build", "--project", str(root / "Sornex.AcpBridge")],
    env=env, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
)


def request(path, data=None, auth=True):
    headers = {"Authorization": f"Bearer {token}"} if auth else {}
    if data is not None:
        headers["Content-Type"] = "application/json"
        data = json.dumps(data).encode()
    req = urllib.request.Request(f"http://127.0.0.1:{port}{path}", data=data, headers=headers)
    with urllib.request.urlopen(req, timeout=20) as response:
        return json.load(response)


try:
    for _ in range(100):
        try:
            if request("/v1/models")["data"][0]["id"] == "acp-agent":
                break
        except (urllib.error.URLError, TimeoutError):
            time.sleep(0.1)
    else:
        raise AssertionError("Bridge did not start")

    try:
        request("/v1/models", auth=False)
        raise AssertionError("Unauthenticated request succeeded")
    except urllib.error.HTTPError as error:
        assert error.code == 401

    for number in (1, 2):
        headers = {"Authorization": f"Bearer {token}", "X-Sornex-Session": "chat-1",
                   "Content-Type": "application/json"}
        body = json.dumps({"model": "acp-agent", "messages": [
            {"role": "user", "content": "привет"}]}).encode()
        req = urllib.request.Request(f"http://127.0.0.1:{port}/v1/chat/completions",
                                     data=body, headers=headers)
        try:
            with urllib.request.urlopen(req, timeout=20) as response:
                reply = json.load(response)["choices"][0]["message"]["content"]
        except urllib.error.HTTPError as error:
            raise AssertionError(error.read().decode()) from error
        assert reply == f"{number}: привет", reply
    print("ACP bridge smoke OK")
finally:
    process.terminate()
    try:
        process.wait(timeout=5)
    except subprocess.TimeoutExpired:
        process.kill()
