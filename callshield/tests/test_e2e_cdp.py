"""Zero-Playwright E2E browser verification & visual screenshot capture via Chrome DevTools Protocol (CDP)."""

from __future__ import annotations

import asyncio
import base64
import json
import os
import subprocess
import sys
import tempfile
import time
import urllib.request
from pathlib import Path
from typing import Any

import websockets

ROOT = Path(__file__).resolve().parent.parent
SHOT_DIR = Path(
    os.environ.get(
        "CALLSHIELD_SHOT_DIR",
        "/home/mani/.gemini/antigravity-cli/brain/ea559559-be28-4730-88f3-9e3941ee5d2a/scratch/shots",
    )
)
SHOT_DIR.mkdir(parents=True, exist_ok=True)


def wait_for_http(url: str, timeout: float = 12.0) -> str:
    deadline = time.time() + timeout
    while time.time() < deadline:
        try:
            with urllib.request.urlopen(url, timeout=1.5) as resp:
                if resp.status == 200:
                    return resp.read().decode("utf-8")
        except Exception:
            time.sleep(0.2)
    raise RuntimeError(f"Service did not start at {url}")


class CDPClient:
    def __init__(self, ws_url: str) -> None:
        self.ws_url = ws_url
        self.ws = None
        self.seq = 0
        self.console_errors: list[str] = []
        self.page_errors: list[str] = []

    async def __aenter__(self) -> "CDPClient":
        self.ws = await websockets.connect(self.ws_url, max_size=25 * 1024 * 1024)
        await self.send("Page.enable")
        await self.send("Runtime.enable")
        await self.send("DOM.enable")
        return self

    async def __aexit__(self, *args: Any) -> None:
        if self.ws:
            await self.ws.close()

    async def send(self, method: str, params: dict[str, Any] | None = None) -> dict[str, Any]:
        self.seq += 1
        msg_id = self.seq
        await self.ws.send(json.dumps({"id": msg_id, "method": method, "params": params or {}}))
        while True:
            raw = await asyncio.wait_for(self.ws.recv(), timeout=15.0)
            msg = json.loads(raw)
            if msg.get("id") == msg_id:
                if "error" in msg:
                    raise RuntimeError(f"CDP error in {method}: {msg['error']}")
                return msg.get("result", {})
            ev_method = msg.get("method")
            if ev_method == "Runtime.exceptionThrown":
                self.page_errors.append(str(msg.get("params", {}).get("exceptionDetails", {}).get("text")))
            elif ev_method == "Runtime.consoleAPICalled" and msg.get("params", {}).get("type") == "error":
                args = [str(a.get("value") or a.get("description") or "") for a in msg["params"].get("args", [])]
                self.console_errors.append(" ".join(args))

    async def eval(self, expr: str) -> Any:
        res = await self.send("Runtime.evaluate", {"expression": expr, "returnByValue": True, "awaitPromise": True})
        if res.get("exceptionDetails"):
            raise RuntimeError(f"JS exception: {res['exceptionDetails']}")
        return res.get("result", {}).get("value")

    async def wait_for(self, js_cond: str, timeout: float = 8.0) -> None:
        deadline = time.time() + timeout
        while time.time() < deadline:
            if await self.eval(js_cond):
                return
            await asyncio.sleep(0.15)
        raise AssertionError(f"Timed out waiting for: {js_cond}")

    async def screenshot(self, filename: str, full_page: bool = False) -> None:
        params: dict[str, Any] = {"format": "png"}
        if full_page:
            metrics = await self.send("Page.getLayoutMetrics")
            cs = metrics["cssContentSize"]
            params["clip"] = {"x": 0, "y": 0, "width": cs["width"], "height": cs["height"], "scale": 1}
            params["captureBeyondViewport"] = True
        res = await self.send("Page.captureScreenshot", params)
        (SHOT_DIR / filename).write_bytes(base64.b64decode(res["data"]))


async def run_browser_checks(base: str, cdp_port: int) -> None:
    targets_raw = wait_for_http(f"http://127.0.0.1:{cdp_port}/json/list")
    targets = json.loads(targets_raw)
    page_target = next(t for t in targets if t.get("type") == "page")

    async with CDPClient(page_target["webSocketDebuggerUrl"]) as cdp:
        await cdp.send("Emulation.setDeviceMetricsOverride", {"width": 1440, "height": 900, "deviceScaleFactor": 1, "mobile": False})
        await cdp.send("Page.navigate", {"url": base})
        await cdp.wait_for("document.querySelectorAll('#scenarioList .scenario-btn').length >= 5")
        await asyncio.sleep(0.35)
        await cdp.screenshot("01_live_home.png")

        # 1. Start CBI Digital Arrest scenario & step through all turns
        await cdp.eval("document.querySelector('#scenarioList .scenario-btn').click()")
        await cdp.wait_for("document.querySelectorAll('.transcript-msg').length >= 1")
        for _ in range(5):
            enabled = await cdp.eval("!document.querySelector('#nextTurnBtn').disabled")
            if not enabled:
                break
            await cdp.eval("document.querySelector('#nextTurnBtn').click()")
            await asyncio.sleep(0.35)

        await cdp.wait_for("Number(document.querySelector('#intelScore').textContent) >= 85")
        crit_score = await cdp.eval("Number(document.querySelector('#intelScore').textContent)")
        await cdp.screenshot("02_live_critical.png")

        # 2. Drag floating CallShield icon via real mouse events
        rect = await cdp.eval(
            "(() => { const r = document.querySelector('#floatingShield').getBoundingClientRect(); "
            "return {x: r.left + r.width/2, y: r.top + r.height/2, left: r.left}; })()"
        )
        cx, cy = rect["x"], rect["y"]
        await cdp.send("Input.dispatchMouseEvent", {"type": "mousePressed", "x": cx, "y": cy, "button": "left", "clickCount": 1})
        for step in range(1, 9):
            await cdp.send("Input.dispatchMouseEvent", {"type": "mouseMoved", "x": cx - 22 * step, "y": cy + 8 * step, "button": "left"})
            await asyncio.sleep(0.02)
        await cdp.send("Input.dispatchMouseEvent", {"type": "mouseReleased", "x": cx - 176, "y": cy + 64, "button": "left", "clickCount": 1})
        await asyncio.sleep(0.35)
        after_left = await cdp.eval("document.querySelector('#floatingShield').getBoundingClientRect().left")
        assert abs(after_left - rect["left"]) > 80, f"Shield failed to drag: before={rect['left']}, after={after_left}"

        # 3. Click floating shield to open non-blocking sheet WITHOUT ending the call
        await asyncio.sleep(0.3)
        pt = await cdp.eval(
            "(() => { const r = document.querySelector('#floatingShield').getBoundingClientRect(); "
            "return {x: r.left + r.width/2, y: r.top + r.height/2}; })()"
        )
        await cdp.send("Input.dispatchMouseEvent", {"type": "mousePressed", "x": pt["x"], "y": pt["y"], "button": "left", "clickCount": 1})
        await cdp.send("Input.dispatchMouseEvent", {"type": "mouseReleased", "x": pt["x"], "y": pt["y"], "button": "left", "clickCount": 1})
        await cdp.wait_for("!document.querySelector('#overlaySheet').hidden")
        await asyncio.sleep(0.2)
        await cdp.screenshot("03_floating_sheet.png")

        # 4. Submit custom PII-containing line inside the floating sheet
        await cdp.eval(
            "document.querySelector('#reportInput').value = 'Caller asked for Aadhaar 1234 5678 9012 and OTP is 556677';"
            "document.querySelector('#reportForm').dispatchEvent(new Event('submit', {cancelable: true, bubbles: true}));"
        )
        await cdp.wait_for("!document.querySelector('#piiRedactedNotice').hidden")

        # 5. Send discreet silent family alert inside floating sheet
        await cdp.eval("document.querySelector('#sheetAlertFamilyBtn').click()")
        await cdp.wait_for("!document.querySelector('#familyBadge').hidden")

        # 6. Close sheet & open UPI / Banking App Good-Friction Shield
        await cdp.eval("document.querySelector('#closeSheetBtn').click(); document.querySelector('#simulateBankBtn').click();")
        await cdp.wait_for("!document.querySelector('#bankSimOverlay').hidden")
        await asyncio.sleep(0.3)
        assert await cdp.eval("document.querySelector('#frictionContinueBtn').disabled") is True, "10s friction pause missing!"
        await cdp.screenshot("04_upi_friction.png")
        await cdp.eval("document.querySelector('#closeBankOverlayBtn').click()")

        # 7. Family Guardian tab
        await cdp.eval("document.querySelector('button[data-tab=\"family\"]').click()")
        await cdp.wait_for("document.querySelectorAll('.alert-card').length >= 1")
        await asyncio.sleep(0.25)
        await cdp.screenshot("05_family_guardian.png")
        await cdp.eval("document.querySelector('[data-ack-status=\"acknowledged\"]').click()")
        await asyncio.sleep(0.35)

        # 8. Incident Vault tab
        await cdp.eval("document.querySelector('button[data-tab=\"vault\"]').click()")
        await cdp.wait_for("document.querySelectorAll('.data-table tbody tr').length >= 1")
        await asyncio.sleep(0.25)
        await cdp.screenshot("06_incident_vault.png")

        # 9. Legal Shield & Research tab
        await cdp.eval("document.querySelector('button[data-tab=\"guide\"]').click()")
        await cdp.wait_for("!!document.querySelector('#statsChartWrap svg')")
        await asyncio.sleep(0.25)
        await cdp.screenshot("07_legal_research.png", full_page=True)

        # 10. Contacts & Settings tab
        await cdp.eval("document.querySelector('button[data-tab=\"contacts\"]').click()")
        await cdp.wait_for("document.querySelectorAll('.contact-item').length >= 2")
        await asyncio.sleep(0.25)
        await cdp.screenshot("08_contacts_settings.png")

        # 11. Benign courier scenario (low false positive) + Hindi switch
        await cdp.eval("document.querySelector('button[data-tab=\"live\"]').click()")
        await cdp.eval("document.querySelector('[data-scenario-id=\"benign_courier_call\"]').click()")
        await asyncio.sleep(0.6)
        benign_score = await cdp.eval("Number(document.querySelector('#intelScore').textContent)")
        assert benign_score < 25, f"Expected benign courier < 25, got {benign_score}"

        await cdp.eval(
            "const sel = document.querySelector('#langSelect'); sel.value = 'hi'; sel.dispatchEvent(new Event('change'));"
        )
        await asyncio.sleep(0.25)
        hi_headline = await cdp.eval("document.querySelector('#intelHeadline').textContent")
        assert "ठगी" in hi_headline or "नहीं" in hi_headline, f"Hindi headline did not update: {hi_headline}"

        # Assert zero JS errors
        assert not cdp.page_errors, f"Page errors: {cdp.page_errors}"
        assert not cdp.console_errors, f"Console errors: {cdp.console_errors}"
        print(f"CDP E2E PASSED! Critical={crit_score}, Benign={benign_score}, Dragged={round(rect['left'])}->{round(after_left)}, Shots={SHOT_DIR}")


def main() -> None:
    with tempfile.TemporaryDirectory() as td:
        env = dict(os.environ)
        env["CALLSHIELD_DB_PATH"] = str(Path(td) / "e2e.db")
        env["CALLSHIELD_PORT"] = "8792"

        srv = subprocess.Popen(
            [sys.executable, "-m", "uvicorn", "backend.app:app", "--host", "127.0.0.1", "--port", "8792"],
            cwd=str(ROOT),
            env=env,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
        )
        chr_home = Path(td) / "chr_home"
        chr_home.mkdir(parents=True, exist_ok=True)
        chr_env = dict(os.environ)
        chr_env["HOME"] = str(chr_home)
        chr_env["XDG_CONFIG_HOME"] = str(chr_home / ".config")
        chr_env["XDG_CACHE_HOME"] = str(chr_home / ".cache")
        chrome = subprocess.Popen(
            [
                "/usr/lib/chromium/chromium",
                "--headless=new",
                "--no-sandbox",
                "--disable-zygote",
                "--disable-crash-reporter",
                "--disable-gpu",
                "--disable-dev-shm-usage",
                "--remote-allow-origins=*",
                "--remote-debugging-port=9229",
                f"--user-data-dir={td}/chrome_profile",
                "about:blank",
            ],
            env=chr_env,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
        )
        try:
            wait_for_http("http://127.0.0.1:8792/api/health")
            asyncio.run(run_browser_checks("http://127.0.0.1:8792", 9229))
        finally:
            chrome.terminate()
            srv.terminate()
            for p in (chrome, srv):
                try:
                    p.wait(timeout=5)
                except subprocess.TimeoutExpired:
                    p.kill()


if __name__ == "__main__":
    main()
