"""Disconnect a test emulator from Firestore and verify outbox retry.

Start Firebase Auth/Firestore emulators and install the debug and androidTest APKs
first. Select an Android device with ANDROID_SERIAL if more than one is attached.
This clears that emulator's logcat and temporarily changes adb reverse for 8080 or 9199.
Pass --attachments to test the F-CD08 file and deck outboxes instead of chat text.
Pass --storage to test interrupted Storage connectivity for a queued file.
Pass --mid-upload to cut the Storage proxy after upload bytes have started flowing.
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
        upstream = socket.create_connection(("127.0.0.1", self.server.target_port), timeout=5)
        upstream.settimeout(None)
        peers = [self.request, upstream]
        bytes_from_client = 0
        try:
            while True:
                readable, _, _ = select.select(peers, [], [], 10)
                for source in readable:
                    data = source.recv(65536)
                    if not data:
                        return
                    if source is self.request and self.server.cut_upload:
                        bytes_from_client += len(data)
                        if bytes_from_client >= 65536:
                            # A metadata request is much smaller; this is a file upload body.
                            os._exit(42)
                    (upstream if source is self.request else self.request).sendall(data)
        finally:
            upstream.close()


class Server(socketserver.ThreadingTCPServer):
    allow_reuse_address = True
    daemon_threads = True


def main():
    using_storage = "--storage" in sys.argv or "--mid-upload" in sys.argv
    target_port = 9199 if using_storage else 8080
    proxy_port = 19199 if using_storage else 18080
    if "--proxy" in sys.argv:
        with Server(("127.0.0.1", proxy_port), Proxy) as server:
            server.target_port = target_port
            server.cut_upload = "--cut-upload" in sys.argv
            server.serve_forever()
        return 0
    adb = os.path.join(os.environ.get("ANDROID_HOME", ""), "platform-tools", "adb")
    if os.name == "nt":
        adb += ".exe"
    if not os.path.isfile(adb):
        raise SystemExit("Set ANDROID_HOME to your Android SDK directory.")
    def run(*args):
        subprocess.run([adb, *args], check=True, stdout=subprocess.DEVNULL)
    def start_proxy(cut_upload=False):
        child = subprocess.Popen([sys.executable, __file__, "--proxy", *(["--storage"] if using_storage else []),
                                  *(["--cut-upload"] if cut_upload else [])])
        time.sleep(0.5)
        if child.poll() is not None:
            raise RuntimeError(f"The test proxy could not start; is port {proxy_port} available?")
        return child
    existing = subprocess.check_output([adb, "reverse", "--list"], text=True)
    previous = next((parts[-1] for line in existing.splitlines() if len(parts := line.split()) >= 3
                     and parts[-2] == f"tcp:{target_port}"), None)
    proxy = logcat = test = None
    reverse_set = False
    try:
        proxy = start_proxy(cut_upload="--mid-upload" in sys.argv)
        run("reverse", f"tcp:{target_port}", f"tcp:{proxy_port}")
        reverse_set = True
        run("logcat", "-c")
        logcat = subprocess.Popen([adb, "logcat", "-s", "ChatNetworkTest:I", "*:S"], stdout=subprocess.PIPE,
                                  stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace")
        lines = queue.Queue()
        threading.Thread(target=lambda: [lines.put(line) for line in logcat.stdout], daemon=True).start()
        test_class = ("com.example.dailylearn.feature.groupchat.ChatAttachmentNetworkTest#storageDisconnectKeepsTheQueuedFile"
                      if using_storage else
                      "com.example.dailylearn.feature.groupchat.ChatAttachmentNetworkTest#uploadedFileAndDeckKeepTheirIdsAcrossDisconnect"
                      if "--attachments" in sys.argv else
                      "com.example.dailylearn.feature.groupchat.GroupChatIntegrationTest#networkDisconnectKeepsTheSameMessageForRetry")
        test = subprocess.Popen([adb, "shell", "am", "instrument", "-w", "-e", "chatNetworkCut", "true",
            *(["-e", "chatNetworkMidUpload", "true"] if "--mid-upload" in sys.argv else []), "-e", "class", test_class,
            "com.example.dailylearn.test/androidx.test.runner.AndroidJUnitRunner"], stdout=subprocess.PIPE,
            stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace")
        deadline = time.monotonic() + 110
        cut = restored = False
        while test.poll() is None and time.monotonic() < deadline:
            if "--mid-upload" in sys.argv and not cut and proxy.poll() is not None:
                if proxy.returncode != 42:
                    raise RuntimeError(f"Upload proxy exited unexpectedly: {proxy.returncode}")
                cut = True
                print("Disconnected Storage after upload bytes started flowing.", flush=True)
            try:
                line = lines.get(timeout=0.5)
            except queue.Empty:
                continue
            if "CUT_REVERSE" in line and not cut:
                proxy.terminate()
                proxy.wait(timeout=5)
                cut = True
                print(f"Disconnected proxy for port {target_port}.", flush=True)
            elif "RESTORE_REVERSE" in line and cut and not restored:
                proxy = start_proxy()
                restored = True
                print(f"Reconnected proxy for port {target_port}.", flush=True)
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
                run("reverse", "--remove", f"tcp:{target_port}")
            else:
                run("reverse", f"tcp:{target_port}", previous)


if __name__ == "__main__":
    sys.exit(main())
