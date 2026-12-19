"""Actual offline disposable Android-emulator test for local text reading."""
import os
import pathlib
import re
import shlex
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET
import zipfile

apk = pathlib.Path(sys.argv[1])
mode = sys.argv[2]
package = "com.bossxor.scrollbox"
fixture = "/sdcard/Download/reading-progress-synthetic-fixture.txt"
book = "/sdcard/Download/reader-open-synthetic-book.epub"

def require(ok, why):
    if not ok:
        raise AssertionError(why)

online = [line.split()[0] for line in subprocess.check_output(["adb", "devices"], text=True).splitlines() if line.endswith("\tdevice")]
require(len(online) == 1 and re.fullmatch(r"emulator-\d+", online[0]), "Requires exactly one disposable emulator")
serial = online[0]

def adb(*args, check=True):
    return subprocess.run(["adb", "-s", serial, *args], text=True, check=check,
                          stdout=subprocess.PIPE, timeout=40).stdout.strip()

def shell(*argv, check=True):
    return adb("shell", *argv, check=check)

require(mode in {"RED", "GREEN"} and apk.is_file(), "Expected mode and existing debug APK")
require(shell("getprop", "ro.kernel.qemu") == "1" and shell("getprop", "ro.debuggable") == "1", "Non-disposable guest")
require(not shell("pm", "path", package, check=False), "Test requires fresh install")
require(shell("if", "test", "-e", fixture, ";", "then echo present", ";", "else echo absent", ";", "fi") == "absent",
        "Existing fixture; refusing to replace it")
require(shell("if", "test", "-e", book, ";", "then echo present", ";", "else echo absent", ";", "fi") == "absent",
        "Existing book fixture; refusing to replace it")
adb("root")
adb("wait-for-device")
require(shell("getprop", "ro.kernel.qemu") == "1" and shell("id", "-u") == "0", "Guest-only root required")
shell("cmd", "connectivity", "airplane-mode", "enable")
shell("svc", "wifi", "disable")
shell("svc", "data", "disable")

def isolate(check_only=False):
    require(shell("settings", "get", "global", "airplane_mode_on") == "1", "Guest airplane mode failed")
    for tool in ("iptables", "ip6tables"):
        rule = ["!", "-o", "lo", "-j", "REJECT"]
        if not check_only:
            shell(tool, "-w", "5", "-I", "OUTPUT", "1", *rule)
        shell(tool, "-w", "5", "-C", "OUTPUT", *rule)
        first = next((shlex.split(line) for line in shell(tool, "-w", "5", "-S", "OUTPUT").splitlines() if line.startswith("-A OUTPUT ")), [])
        require(first[:len(rule) + 2] == ["-A", "OUTPUT", *rule], "Non-loopback reject not first")
    print("Verified no guest egress (IPv4/IPv6 non-loopback reject)", flush=True)

def nodes():
    shell("uiautomator", "dump", "/data/local/tmp/scrollbox-ux.xml")
    xml = shell("cat", "/data/local/tmp/scrollbox-ux.xml")
    return [n for n in ET.fromstring(xml).iter("node") if n.get("package") == package]

def find(entries, label):
    return next((n for n in entries if n.get("text") == label or n.get("content-desc") == label), None)

def poll(fun, timeout=35, stage="reading"):
    end = time.monotonic() + timeout
    last = []
    while time.monotonic() < end:
        try:
            last = nodes()
            value = fun(last)
            if value is not None and value is not False:
                return value
        except (subprocess.SubprocessError, ET.ParseError):
            pass
        time.sleep(.2)
    hints = ("파일", "최근", "Download", "뒤로", "파일을 열 수 없습니다", "저장소 권한 필요", "TEST-LINE-0000",
             pathlib.PurePosixPath(fixture).name)
    present = [hint for hint in hints if any(hint in n.get("text", "") or hint in n.get("content-desc", "") for n in last)]
    resumed = any(package + "/" in line for line in shell("dumpsys", "activity", "activities", check=False).splitlines()
                  if "ResumedActivity" in line)
    print(f"UI diagnostic {stage}: node_count={len(last)} matched={present} progress={progress(last)} resumed={resumed}", flush=True)
    raise AssertionError("Expected reading UI not reached: " + stage)

def tap(node):
    x1,y1,x2,y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
    require(x2 > x1 and y2 > y1, "Target offscreen")
    shell("input", "tap", str((x1+x2)//2), str((y1+y2)//2))

def progress(entries):
    for n in entries:
        for label in (n.get("text", ""), n.get("content-desc", "")):
            match = re.fullmatch(r"(\d+)%", label.strip())
            if match:
                return int(match[1])
    return None

def entry(entries, label):
    return next((n for n in entries if label in n.get("text", "") or label in n.get("content-desc", "")), None)

def browse_to(label, stage):
    for _ in range(8):
        visible = entry(nodes(), label)
        if visible is not None:
            return visible
        shell("input", "swipe", "350", "1270", "350", "700", "360")
        time.sleep(.3)
    return poll(lambda e: entry(e,label), timeout=6, stage=stage)

installed = False
fixture_written = False
book_written = False
isolate()
try:
    shell("wm", "size", "720x1560")
    shell("wm", "density", "360")
    shell("settings", "put", "system", "font_scale", "1.4")
    shell("cmd", "window", "user-rotation", "lock", "0")
    with tempfile.TemporaryDirectory() as tmp:
        path = pathlib.Path(tmp) / "fixture.txt"
        path.write_text("\n".join(f"TEST-LINE-{i:04d}  Synthetic offline text marker" for i in range(400)), encoding="utf-8")
        adb("push", str(path), fixture)
    fixture_written = True
    adb("install", "--user", "0", str(apk))
    installed = True
    # Emulator's fixture storage only; never request this control on a real device.
    shell("cmd", "appops", "set", "--uid", package, "MANAGE_EXTERNAL_STORAGE", "allow")
    appop = shell("cmd", "appops", "get", "--uid", package, "MANAGE_EXTERNAL_STORAGE")
    require("MANAGE_EXTERNAL_STORAGE: allow" in appop, "Fixture all-files app-op was not applied to the isolated UID")
    isolate(check_only=True)
    launched = shell("am", "start", "-W", "--user", "0", "-n", package + "/.MainActivity")
    require("Status: ok" in launched, "Reader activity did not start")
    poll(lambda e: find(e, "최근"), stage="ordinary-home")
    require(entry(nodes(), "저장소 권한 필요") is None, "Emulator fixture storage access did not apply")
    tap(browse_to("Download", "file-browser-downloads"))
    filename = pathlib.PurePosixPath(fixture).name
    tap(browse_to(filename, "file-browser-fixture"))
    poll(lambda e: (progress(e) == 0 and entry(e, filename) is not None and
                     entry(e, "파일을 열 수 없습니다") is None), stage="scrolled-reader-first-open")
    shell("input", "keyevent", "KEYCODE_VOLUME_DOWN")
    measured = poll(lambda e: progress(e) if progress(e) not in (None, 0) else None, stage="volume-down")
    print(f"Progress after one physical key event: {measured}%", flush=True)
    if mode == "RED":
        require(measured >= 70, "Expected original whole-document leap; inconclusive baseline")
        print("SCROLLBOX_EXPECTED_BASELINE_RED: a single key skips near end", flush=True)
    else:
        require(0 < measured <= 20, "One reader key must not skip most of the text")
        shell("input", "keyevent", "KEYCODE_BACK")
        tap(poll(lambda e: find(e, "최근")))
        restored = poll(lambda e: next((int(m[1]) for n in e for m in [re.match(r"(\d+)% · .+reading-progress-synthetic-fixture\.txt", n.get("text", ""))] if m), None))
        require(abs(restored - measured) <= 1, "Recent progress mismatches the reader")
        tap(poll(lambda e: entry(e, pathlib.PurePosixPath(fixture).name), stage="recent-file"))
        poll(lambda e: abs(progress(e) - restored) <= 1 if progress(e) is not None else False)
        print("SCROLLBOX_PROGRESS_PASS: one viewport, Back, Recent, reopened checkpoint", flush=True)
        shell("input", "keyevent", "KEYCODE_BACK")
        tap(poll(lambda e: find(e,"파일"), stage="back-to-file-browser"))
        # Standalone file failure and repair, without any archive credential or network.
        with tempfile.TemporaryDirectory() as tmp:
            generated = pathlib.Path(tmp) / "book.epub"
            marker = "SCROLLBOX-SYNTHETIC-PAGE-RECOVERED"
            with zipfile.ZipFile(generated, "w") as archive:
                archive.writestr("chapter.xhtml", f"<p>{marker}</p>" * 3)
            good = generated.read_bytes()
            generated.write_bytes(good[:53])
            adb("push", str(generated), book)
            book_written = True
            # The browser already has the Downloads folder, or resets to root on Back.
            browser = nodes()
            if entry(browser,"/storage/emulated/0/Download") is None:
                tap(browse_to("Download", "return-to-downloads"))
            book_name = pathlib.PurePosixPath(book).name
            # Refresh normal file listing after the external fixture appears.
            tap(poll(lambda e: find(e,"상위"), stage="reader-parent-folder"))
            tap(browse_to("Download", "refresh-the-download-list"))
            tap(browse_to(book_name, "open-incomplete-ebook"))
            poll(lambda e: find(e,"파일을 열 수 없어요"), stage="ebook-error")
            require(find(nodes(),"뒤로 가기") is not None, "Reader error needs an explicit Back")
            generated.write_bytes(good)
            adb("push", str(generated), book)
            tap(poll(lambda e: find(e,"다시 열기"), stage="ebook-retry"))
            poll(lambda e: entry(e,marker), stage="ebook-repaired")
        print("SCROLLBOX_IO_PASS: ordinary incomplete ebook offers Back and repaired file reopens", flush=True)
finally:
    try:
        isolate(check_only=True)
    finally:
        if installed:
            adb("uninstall", package)
        if fixture_written:
            shell("rm", "-f", fixture)
        if book_written:
            shell("rm", "-f", book)
