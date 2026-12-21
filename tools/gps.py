"""Kirim GPS palsu ke emulator jejak_test. Pakai: gps.py detik kecepatan_m/s [awal_m]"""
import math, os, random, socket, sys, time
sec, v = int(sys.argv[1]), float(sys.argv[2]); s = float(sys.argv[3]) if len(sys.argv) > 3 else 0
k = socket.create_connection(("127.0.0.1", 5580)); k.settimeout(2); k.recv(4096)
k.sendall(("auth " + open(os.path.expanduser("~/.emulator_console_auth_token")).read().strip() + "\n").encode()); time.sleep(.3); k.recv(4096)
LA, LO = -7.5560, 110.8310; ML = 111195; MO = ML * math.cos(math.radians(LA)); t0 = time.time()
random.seed(1)
def pos(d):  # rute kota: ruas lurus bersudut
    x = y = 0
    for dx, dy, n in [(1, .1, 260), (.1, 1, 180), (-.8, .6, 220), (-1, -.2, 200), (0, -1, 160), (.7, -.7, 150)] * 9:
        h = math.hypot(dx, dy); m = min(d, n); x += dx / h * m; y += dy / h * m; d -= m
        if d <= 0: break
    return x, y
for i in range(sec):
    x, y = pos(s); s += v
    k.sendall(f"geo fix {LO + (x + random.gauss(0, .7)) / MO:.7f} {LA + (y + random.gauss(0, .7)) / ML:.7f} 95 9 {v * 1.94384:.2f}\n".encode())
    time.sleep(max(0, t0 + i + 1 - time.time()))
print(k.recv(65536)[-60:], "terakhir", s)
