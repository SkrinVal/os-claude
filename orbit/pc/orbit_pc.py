"""
Orbit PC: nimmt Befehle von der Orbit-App (Galaxy) im WLAN an.
Maus, Klicks, Scrollen, Tasten, Text, Medien, Sperren, Herunterfahren.

Nur Windows. Ohne Zusatzpakete: Python 3.9+ reicht.
Verbindung nur mit dem Kopplungscode, den dieses Fenster anzeigt.
"""
import base64
import ctypes
import ctypes.wintypes as wt
import json
import os
import secrets
import socket
import socketserver
import subprocess
import threading

PORT = 47110
DISCOVERY_PORT = 47111
CONFIG_DIR = os.path.join(os.environ.get("APPDATA", "."), "OrbitPC")
CONFIG = os.path.join(CONFIG_DIR, "config.json")

user32 = ctypes.WinDLL("user32", use_last_error=True)

INPUT_MOUSE, INPUT_KEYBOARD = 0, 1
KEYEVENTF_EXTENDEDKEY, KEYEVENTF_KEYUP, KEYEVENTF_UNICODE = 0x1, 0x2, 0x4
M_MOVE, M_LDOWN, M_LUP, M_RDOWN, M_RUP, M_MDOWN, M_MUP, M_WHEEL = 0x1, 0x2, 0x4, 0x8, 0x10, 0x20, 0x40, 0x800
ULONG_PTR = ctypes.c_size_t


class MOUSEINPUT(ctypes.Structure):
    _fields_ = [("dx", wt.LONG), ("dy", wt.LONG), ("mouseData", wt.DWORD),
                ("dwFlags", wt.DWORD), ("time", wt.DWORD), ("dwExtraInfo", ULONG_PTR)]


class KEYBDINPUT(ctypes.Structure):
    _fields_ = [("wVk", wt.WORD), ("wScan", wt.WORD), ("dwFlags", wt.DWORD),
                ("time", wt.DWORD), ("dwExtraInfo", ULONG_PTR)]


class HARDWAREINPUT(ctypes.Structure):
    _fields_ = [("uMsg", wt.DWORD), ("wParamL", wt.WORD), ("wParamH", wt.WORD)]


class _U(ctypes.Union):
    _fields_ = [("mi", MOUSEINPUT), ("ki", KEYBDINPUT), ("hi", HARDWAREINPUT)]


class INPUT(ctypes.Structure):
    _anonymous_ = ("u",)
    _fields_ = [("type", wt.DWORD), ("u", _U)]


def send(*inputs):
    arr = (INPUT * len(inputs))(*inputs)
    user32.SendInput(len(inputs), arr, ctypes.sizeof(INPUT))


def mouse(flags, dx=0, dy=0, data=0):
    return INPUT(type=INPUT_MOUSE, mi=MOUSEINPUT(dx, dy, data & 0xFFFFFFFF, flags, 0, 0))


EXTENDED = {0x21, 0x22, 0x23, 0x24, 0x25, 0x26, 0x27, 0x28, 0x2D, 0x2E, 0x5B}


def key(vk, up=False):
    fl = (KEYEVENTF_KEYUP if up else 0) | (KEYEVENTF_EXTENDEDKEY if vk in EXTENDED else 0)
    return INPUT(type=INPUT_KEYBOARD, ki=KEYBDINPUT(vk, 0, fl, 0, 0))


VK = {
    "enter": 0x0D, "backspace": 0x08, "tab": 0x09, "esc": 0x1B, "space": 0x20,
    "left": 0x25, "up": 0x26, "right": 0x27, "down": 0x28, "pageup": 0x21, "pagedown": 0x22,
    "home": 0x24, "end": 0x23, "delete": 0x2E, "win": 0x5B, "alt": 0x12, "ctrl": 0x11, "shift": 0x10,
    "f4": 0x73, "f5": 0x74, "f11": 0x7A,
    "playpause": 0xB3, "nexttrack": 0xB0, "prevtrack": 0xB1, "volup": 0xAF, "voldown": 0xAE, "mute": 0xAD,
}


def press(combo):
    """'alt+tab', 'right', 'ctrl+c' usw."""
    codes = []
    for part in combo.lower().split("+"):
        if part in VK:
            codes.append(VK[part])
        elif len(part) == 1 and part.isalnum():
            codes.append(ord(part.upper()))
        else:
            raise ValueError("unbekannte Taste " + part)
    send(*[key(c) for c in codes], *[key(c, True) for c in reversed(codes)])


def type_text(text):
    seq = []
    for ch in text:
        if ch == "\n":
            seq += [key(0x0D), key(0x0D, True)]
            continue
        code = ord(ch)
        units = [code] if code < 0x10000 else [0xD800 + ((code - 0x10000) >> 10), 0xDC00 + ((code - 0x10000) & 0x3FF)]
        for u in units:
            seq.append(INPUT(type=INPUT_KEYBOARD, ki=KEYBDINPUT(0, u, KEYEVENTF_UNICODE, 0, 0)))
            seq.append(INPUT(type=INPUT_KEYBOARD, ki=KEYBDINPUT(0, u, KEYEVENTF_UNICODE | KEYEVENTF_KEYUP, 0, 0)))
    if seq:
        send(*seq)


def click(kind):
    if kind == "right":
        send(mouse(M_RDOWN), mouse(M_RUP))
    elif kind == "middle":
        send(mouse(M_MDOWN), mouse(M_MUP))
    elif kind == "double":
        send(mouse(M_LDOWN), mouse(M_LUP), mouse(M_LDOWN), mouse(M_LUP))
    else:
        send(mouse(M_LDOWN), mouse(M_LUP))


def load_config():
    os.makedirs(CONFIG_DIR, exist_ok=True)
    try:
        with open(CONFIG, encoding="utf-8") as f:
            return json.load(f)
    except (OSError, ValueError):
        cfg = {"code": f"{secrets.randbelow(1_000_000):06d}"}
        with open(CONFIG, "w", encoding="utf-8") as f:
            json.dump(cfg, f)
        return cfg


CFG = load_config()
LOG_LOCK = threading.Lock()


def log(msg):
    with LOG_LOCK:
        print(msg, flush=True)


def handle(line):
    """Antwort als Text, oder None für Befehle ohne Antwort (Bewegung)."""
    cmd, _, arg = line.partition(" ")
    cmd = cmd.upper()
    if cmd == "MOVE":
        dx, dy = (int(float(v)) for v in arg.split())
        send(mouse(M_MOVE, dx, dy))
        return None
    if cmd == "SCROLL":
        send(mouse(M_WHEEL, data=int(float(arg)) * 120))
        return None
    if cmd == "DOWN":
        send(mouse(M_RDOWN if arg == "right" else M_LDOWN))
        return None
    if cmd == "UP":
        send(mouse(M_RUP if arg == "right" else M_LUP))
        return None
    if cmd == "CLICK":
        click(arg or "left")
    elif cmd == "KEY":
        press(arg)
    elif cmd == "TEXT":
        type_text(base64.b64decode(arg).decode("utf-8"))
    elif cmd == "LOCK":
        user32.LockWorkStation()
        log("Gesperrt")
    elif cmd == "SHUTDOWN":
        subprocess.run(["shutdown", "/s", "/t", "30", "/c", "Orbit: Der PC fährt in 30 Sekunden herunter."], check=False)
        log("Herunterfahren in 30 s (Abbruch: Orbit oder 'shutdown /a')")
    elif cmd == "CANCEL":
        subprocess.run(["shutdown", "/a"], check=False)
        log("Herunterfahren abgebrochen")
    elif cmd == "PING":
        return "PONG " + socket.gethostname()
    else:
        return "ERR unbekannt"
    return "OK"


class Handler(socketserver.StreamRequestHandler):
    def handle(self):
        peer = self.client_address[0]
        first = self.rfile.readline().decode("utf-8", "replace").strip()
        if first != "AUTH " + CFG["code"]:
            self.wfile.write(b"ERR code\n")
            log(f"Abgelehnt: {peer} (falscher Code)")
            return
        self.wfile.write(b"OK\n")
        log(f"Verbunden: {peer}")
        for raw in self.rfile:
            line = raw.decode("utf-8", "replace").strip()
            if not line:
                continue
            try:
                r = handle(line)
            except Exception as e:  # noqa: BLE001 - Fehler an die App melden, Verbindung halten
                r = "ERR " + str(e)
            if r is not None:
                self.wfile.write((r + "\n").encode("utf-8"))
        log(f"Getrennt: {peer}")


class Server(socketserver.ThreadingTCPServer):
    allow_reuse_address = True
    daemon_threads = True


def discovery():
    """Antwortet auf 'ORBIT?' im WLAN, damit die App den PC findet. Der Code wird nicht verraten."""
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    s.bind(("", DISCOVERY_PORT))
    while True:
        data, addr = s.recvfrom(64)
        if data.strip() == b"ORBIT?":
            s.sendto(f"ORBIT {socket.gethostname()} {PORT}".encode("utf-8"), addr)


def local_ips():
    ips = set()
    try:
        u = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        u.connect(("10.255.255.255", 1))
        ips.add(u.getsockname()[0])
        u.close()
    except OSError:
        pass
    try:
        ips.update(ip for ip in socket.gethostbyname_ex(socket.gethostname())[2] if not ip.startswith("127."))
    except OSError:
        pass
    return sorted(ips)


def main():
    os.system("title Orbit PC")
    print("=" * 46)
    print("  Orbit PC läuft")
    print("=" * 46)
    print(f"  Kopplungscode:  {CFG['code']}")
    print(f"  IP-Adresse:     {', '.join(local_ips()) or 'unbekannt'}")
    print(f"  Port:           {PORT}")
    print("-" * 46)
    print("  In Orbit auf dem Handy: Kachel PC -> Suchen,")
    print("  dann den Code eingeben. Fenster offen lassen.")
    print("  Fragt Windows nach der Firewall: 'Private")
    print("  Netzwerke' erlauben.")
    print("=" * 46, flush=True)
    threading.Thread(target=discovery, daemon=True).start()
    with Server(("0.0.0.0", PORT), Handler) as srv:
        srv.serve_forever()


if __name__ == "__main__":
    main()
