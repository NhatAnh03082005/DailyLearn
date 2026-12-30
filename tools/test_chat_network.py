"""Disconnect a test emulator from Firestore and verify outbox retry.

Start Firebase Auth/Firestore emulators and install the debug and androidTest APKs
first. Select an Android device with ANDROID_SERIAL if more than one is attached.
This clears that emulator's logcat and temporarily changes its adb reverse for 8080.
"""
import os
import queue
import select
import socket
import socketserver
import subprocess
import sys
import threading
import time


class Proxy(socketserver.BaseRequestHandler):
    def handle(self):
        upstream = socket.create_connection(("127.0.0.1", 8080), timeout=5)
        upstream.settimeout(None)
        peers = [self.request, upstream]
        try:
            while True:
                readable, _, _ = select.select(peers, [], [], 10)
                for source in readable:
                    data = source.recv(65536)
                    if not data:
                        return
                    (upstream if source is self.request else self.request).sendall(data)
        finally:
            upstream.close()


class Server(socketserver.ThreadingTCPServer):
    allow_reuse_address = True
    daemon_threads = True


def main():
    if "--proxy" in sys.argv:
        with Server(("127.0.0.1", 18080), Proxy) as server:
            server.serve_forever()
        return 0
    adb = os.path.join(os.environ.get("ANDROID_HOME", ""), "platform-tools", "adb")
    if os.name == "nt":
        adb += ".exe"
    if not os.path.isfile(adb):
        raise SystemExit("Set ANDROID_HOME to your Android SDK directory.")
    def run(*args):
        subprocess.run([adb, *args], check=True, stdout=subprocess.DEVNULL)
    def start_proxy():
        child = subprocess.Popen([sys.executable, __file__, "--proxy"])
        time.sleep(0.5)
        if child.poll() is not None:
            raise RuntimeError("The test proxy could not start; is port 18080 available?")
        return child
    existing = subprocess.check_output([adb, "reverse", "--list"], text=True)
    previous = next((parts[-1] for line in existing.splitlines() if len(parts := line.split()) >= 3
                     and parts[-2] == "tcp:8080"), None)
    proxy = logcat = test = None
    reverse_set = False
    try:
        proxy = start_proxy()
        run("reverse", "tcp:8080", "tcp:18080")
        reverse_set = True
        run("logcat", "-c")
        logcat = subprocess.Popen([adb, "logcat", "-s", "ChatNetworkTest:I", "*:S"], stdout=subprocess.PIPE,
                                  stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace")
        lines = queue.Queue()
        threading.Thread(target=lambda: [lines.put(line) for line in logcat.stdout], daemon=True).start()
        test = subprocess.Popen([adb, "shell", "am", "instrument", "-w", "-e", "chatNetworkCut", "true", "-e",
            "class", "com.example.dailylearn.feature.groupchat.GroupChatIntegrationTest#networkDisconnectKeepsTheSameMessageForRetry",
            "com.example.dailylearn.test/androidx.test.runner.AndroidJUnitRunner"], stdout=subprocess.PIPE,
            stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace")
        deadline = time.monotonic() + 110
        cut = restored = False
        while test.poll() is None and time.monotonic() < deadline:
            try:
                line = lines.get(timeout=0.5)
            except queue.Empty:
                continue
            if "CUT_REVERSE" in line and not cut:
                proxy.terminate()
                proxy.wait(timeout=5)
                cut = True
                print("Disconnected Firestore proxy.", flush=True)
            elif "RESTORE_REVERSE" in line and cut and not restored:
                proxy = start_proxy()
                restored = True
                print("Reconnected Firestore proxy.", flush=True)
        if test.poll() is None:
            test.kill()
            raise RuntimeError("Network test timed out.")
        output = test.communicate()[0]
        print(output)
        return 0 if cut and restored and "OK (1 test)" in output else 1
    finally:
        for process in (proxy, logcat, test):
            if process and process.poll() is None:
                process.terminate()
                process.wait(timeout=5)
        if reverse_set:
            if previous is None:
                run("reverse", "--remove", "tcp:8080")
            else:
                run("reverse", "tcp:8080", previous)


if __name__ == "__main__":
    sys.exit(main())
