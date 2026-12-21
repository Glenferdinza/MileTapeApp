"""Simulasi lari di emulator jejak_test: kirim GPS palsu (posisi + kecepatan Doppler) tiap detik
sambil membaca teks di layar lewat uiautomator. Hasil: build/sim.tsv (detik, fase, pace asli, teks layar).
Pakai: python tools/sim_lari.py [lintang bujur]   (bawaan: GBK Senayan, Jakarta)
Skenario (detik, m/s): berdiri, 6:00/km, 4:30/km, berhenti, 5:30/km."""
import math, os, random, re, socket, subprocess, sys, threading, time

PHASES = [("berdiri", 30, 0.0), ("6:00", 120, 1000 / 360), ("4:30", 90, 1000 / 270), ("berhenti", 25, 0.0), ("5:30", 60, 1000 / 330)]
ADB = os.path.join(os.environ["LOCALAPPDATA"], "Android", "Sdk", "platform-tools", "adb.exe")
LA, LO = (float(sys.argv[1]), float(sys.argv[2])) if len(sys.argv) > 2 else (-6.2185, 106.8021)
ML = 111195; MO = ML * math.cos(math.radians(LA))
R = 90.0  # lintasan melingkar jari-jari 90 m, sekitar 565 m sekeliling

k = socket.create_connection(("127.0.0.1", 5580)); k.settimeout(2); k.recv(4096)
k.sendall(("auth " + open(os.path.expanduser("~/.emulator_console_auth_token")).read().strip() + "\n").encode()); time.sleep(.3); k.recv(4096)

random.seed(4)
state = {"phase": "berdiri", "truth": 0.0, "t": 0}
rows = []
done = False

def sampler():
    while not done:
        t, ph, v = state["t"], state["phase"], state["truth"]
        try:
            x = subprocess.run([ADB, "-s", "emulator-5580", "exec-out", "uiautomator", "dump", "/dev/tty"], capture_output=True, timeout=10).stdout.decode("utf8", "ignore")
            texts = [m for m in re.findall(r'text="([^"]*)"', x) if m]
            rows.append((t, ph, v, " | ".join(texts)))
        except subprocess.TimeoutExpired:
            pass
        time.sleep(0.5)

threading.Thread(target=sampler, daemon=True).start()
s = 0.0; nx = ny = 0.0; rho = 0.9; t0 = time.time(); i = 0
for name, dur, v in PHASES:
    state["phase"] = name; state["truth"] = v
    for _ in range(dur):
        s += v
        a = s / R
        nx = rho * nx + math.sqrt(1 - rho * rho) * 2.5 * random.gauss(0, 1)
        ny = rho * ny + math.sqrt(1 - rho * rho) * 2.5 * random.gauss(0, 1)
        x, y = R * math.sin(a) + nx, R - R * math.cos(a) + ny
        sp = max(0.0, v + random.gauss(0, 0.2)) if v > 0 else abs(random.gauss(0, 0.05))
        k.sendall(f"geo fix {LO + x / MO:.7f} {LA + y / ML:.7f} 120 10 {sp * 1.94384:.3f}\n".encode())
        i += 1; state["t"] = i
        time.sleep(max(0, t0 + i - time.time()))
        if i % 30 == 0: print(f"{i} dtk, fase {name}, {s:.0f} m", flush=True)
done = True; time.sleep(1)
os.makedirs("build", exist_ok=True)
with open("build/sim.tsv", "w", encoding="utf8") as f:
    for r in rows: f.write(f"{r[0]}\t{r[1]}\t{r[2]:.3f}\t{r[3]}\n")
print("selesai,", len(rows), "sampel layar, jarak asli", round(s), "m")
