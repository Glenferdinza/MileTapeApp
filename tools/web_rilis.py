"""Tulis data rilis APK ke web/index.html: versi, ukuran, tanggal, link unduh, SHA-256, dan QR.

Halaman web tidak pernah memanggil API GitHub. Data dicetak sekali di sini, saat ada rilis baru,
jadi pengunjung hanya mengambil file statis.

Pakai:
  python tools/web_rilis.py --github                 rilis terbaru dari API GitHub (dipakai GitHub Action)
  python tools/web_rilis.py --apk Jejak-1.8.3.apk --tag v1.8.3 --date 2026-12-22
                                                     dari APK lokal, sebelum rilisnya diunggah
Butuh: segno (pip install segno).
"""
import argparse, datetime, hashlib, html, json, os, re, sys, urllib.request

import segno

REPO = os.environ.get("GITHUB_REPOSITORY", "Glenferdinza/MileTapeApp")
# Aplikasi 1.9.3 menolak data pembaruan yang alamatnya bukan JejakApp. GitHub mengalihkan nama lama ke repo ini,
# selama tidak ada repo baru bernama JejakApp. Jadi rilis.json tetap memakai nama lama.
LAMA = "Glenferdinza/JejakApp"
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PAGE = os.path.join(ROOT, "web", "index.html")
VERCEL = os.path.join(ROOT, "web", "vercel.json")  # alamat tetap /unduh, dipakai tombol di portofolio
BULAN = ["Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember"]


def get(url, token=None, raw=False):
    req = urllib.request.Request(url, headers={"User-Agent": "jejak-web-rilis", "Accept": "application/octet-stream" if raw else "application/vnd.github+json"})
    if token:
        req.add_header("Authorization", "Bearer " + token)
    with urllib.request.urlopen(req, timeout=60) as r:
        return r.read()


def from_github():
    token = os.environ.get("GITHUB_TOKEN")
    rel = json.loads(get(f"https://api.github.com/repos/{REPO}/releases/latest", token))
    apks = [a for a in rel["assets"] if a["name"].lower().endswith(".apk")]
    if not apks:
        sys.exit("rilis " + rel["tag_name"] + " tidak punya file .apk")
    a = apks[0]
    data = get(a["url"], token, raw=True)  # unduh untuk menghitung SHA-256 sendiri, jangan percaya angka orang lain
    return {"tag": rel["tag_name"], "name": a["name"], "url": a["browser_download_url"], "bytes": data,
            "date": a["updated_at"][:10], "page": rel["html_url"]}


def from_local(apk, tag, date):
    name = os.path.basename(apk)
    return {"tag": tag, "name": name, "url": f"https://github.com/{REPO}/releases/download/{tag}/{name}",
            "bytes": open(apk, "rb").read(), "date": date, "page": f"https://github.com/{REPO}/releases/tag/{tag}"}


def tanggal(iso):
    d = datetime.date.fromisoformat(iso)
    return f"{d.day} {BULAN[d.month - 1]} {d.year}"


def ukuran(n):
    return f"{n / 1_000_000:.1f} MB".replace(".", ",")


def qr_svg(url):
    # Modul gelap di atas putih: kontras tertinggi supaya kamera HP murah pun cepat membaca.
    q = segno.make(url, error="m")
    svg = q.svg_inline(scale=1, border=2, dark="#0E1412", light="#F4F6F3", omitsize=True)
    return svg.replace("<svg ", '<svg role="img" aria-label="Kode QR untuk mengunduh APK Miletape" ', 1)


def stamp(page, r):
    v = r["tag"].lstrip("v")
    sha = hashlib.sha256(r["bytes"]).hexdigest()
    text = {"versi": v, "ukuran": ukuran(len(r["bytes"])), "tanggal": tanggal(r["date"]), "sha": sha, "berkas": r["name"]}
    for k, val in text.items():
        page, n = re.subn(r'(<[^>]*\bdata-r="%s"[^>]*>)[^<]*(</)' % k, lambda m: m.group(1) + html.escape(val) + m.group(2), page)
        if n == 0:
            sys.exit("penanda data-r=" + k + " tidak ada di halaman")
    for k, val in {"apk": r["url"], "rilis": r["page"]}.items():
        page, n = re.subn(r'(<a[^>]*\bdata-href="%s"[^>]*\bhref=")[^"]*(")' % k, lambda m: m.group(1) + html.escape(val) + m.group(2), page)
        if n == 0:
            sys.exit("penanda data-href=" + k + " tidak ada di halaman")
    page, n = re.subn(r'(<div[^>]*\bdata-r="qr"[^>]*>).*?(</div>)', lambda m: m.group(1) + qr_svg(r["url"]) + m.group(2), page, flags=re.S)
    if n == 0:
        sys.exit("penanda data-r=qr tidak ada di halaman")
    return page, {"versi": v, "berkas": r["name"], "url": r["url"].replace(f"github.com/{REPO}/", f"github.com/{LAMA}/"), "sha256": sha, "ukuran": len(r["bytes"]), "tanggal": r["date"]}


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--github", action="store_true")
    p.add_argument("--apk"); p.add_argument("--tag"); p.add_argument("--date", default=datetime.date.today().isoformat())
    a = p.parse_args()
    r = from_github() if a.github else from_local(a.apk, a.tag, a.date)
    page, info = stamp(open(PAGE, encoding="utf-8").read(), r)
    open(PAGE, "w", encoding="utf-8", newline="\n").write(page)
    with open(os.path.join(ROOT, "web", "rilis.json"), "w", encoding="utf-8", newline="\n") as f:
        json.dump(info, f, indent=2); f.write("\n")
    v, n = re.subn(r'("source": "/unduh", "destination": ")[^"]*', lambda m: m.group(1) + r["url"], open(VERCEL, encoding="utf-8").read())
    if n != 1:
        sys.exit("pengalihan /unduh tidak ada di vercel.json")
    open(VERCEL, "w", encoding="utf-8", newline="\n").write(v)
    print("halaman diperbarui:", info["versi"], info["berkas"], info["sha256"][:12])
    if os.environ.get("GITHUB_OUTPUT"):
        with open(os.environ["GITHUB_OUTPUT"], "a") as f:
            f.write("versi=" + info["versi"] + "\n")


if __name__ == "__main__":
    main()
