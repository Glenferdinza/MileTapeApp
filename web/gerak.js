// Gerak halaman unduh Miletape: bagian muncul sekali saat masuk layar, lewat transform/opacity. Kurangi gerak diatur di CSS. Tanpa skrip pun halaman tetap utuh (kelas .js dipasang di <head>).
(function () {
  "use strict";

  // Muncul saat masuk layar, bertahap 50 ms antar saudara dalam satu induk (maks 5 langkah).
  var muncul = document.querySelectorAll(".muncul");
  muncul.forEach(function (el) {
    var i = 0, s = el.previousElementSibling;
    while (s) { if (s.classList.contains("muncul")) i++; s = s.previousElementSibling; }
    el.style.setProperty("--tunda", Math.min(i, 5) * 50 + "ms");
  });
  // Cadangan kalau observer telat (lompat scroll jauh, tab di latar): cek posisi tiap frame scroll.
  var tertunda = Array.prototype.slice.call(muncul);
  function ungkap(el) { el.classList.add("tampak"); }
  function cekTertunda(vh) {
    if (!tertunda.length) return;
    tertunda = tertunda.filter(function (el) {
      if (el.classList.contains("tampak")) return false;
      if (el.getBoundingClientRect().top < vh * 0.92) { ungkap(el); return false; }
      return true;
    });
  }
  if ("IntersectionObserver" in window) {
    var io = new IntersectionObserver(function (es) {
      es.forEach(function (e) { if (e.isIntersecting) { e.target.classList.add("tampak"); io.unobserve(e.target); } });
    }, { rootMargin: "0px 0px -8% 0px" });
    muncul.forEach(function (el) { io.observe(el); });
  } else {
    muncul.forEach(function (el) { el.classList.add("tampak"); });
  }

  // ---------- Gerak yang terikat scroll ----------
  // Scroll tetap milik browser. Di browser yang punya ScrollTimeline geraknya jalan di compositor, jadi tetap mulus
  // walau halaman sibuk. Di browser lain, animasi yang sama digeser manual tiap frame scroll.
  var id = function (x) { return document.getElementById(x); };
  var bar = id("bar"), daftar = id("daftar"), kolom = id("fiturHp"), hpJalan = id("hpJalan"), hpDepan = id("hpDepan"),
      akhir = id("akhir"), lingkar = id("lingkar"), rute = id("rute"), garis = id("ruteGaris"), sisa = id("ruteSisa"), pelari = id("pelari");
  var items = Array.prototype.slice.call(document.querySelectorAll(".item"));
  var layar = Array.prototype.slice.call(document.querySelectorAll("#layar img"));
  var diam = matchMedia("(prefers-reduced-motion: reduce)"), lebar = matchMedia("(min-width: 960px)");
  var root = document.documentElement, bisa = "animate" in Element.prototype;
  var garisWaktu = "ScrollTimeline" in window ? new ScrollTimeline({ source: root, axis: "block" }) : null;
  var animasi = [], maks = 1, titikRute = [], tengahItem = [], atasDaftar = 0, aktif = -1;

  // Lapisan terang di atas tiap baris lirik. Hanya hiasan, jadi disembunyikan dari pembaca layar.
  var lirik = Array.prototype.slice.call(document.querySelectorAll("#lirik p")).map(function (p) {
    var luar = document.createElement("span"), dalam = document.createElement("span");
    luar.className = "sapu"; luar.setAttribute("aria-hidden", "true"); dalam.textContent = p.textContent;
    luar.appendChild(dalam); p.appendChild(luar);
    return { p: p, luar: luar, dalam: dalam };
  });

  // Posisi di dokumen tanpa ikut transform yang sedang berjalan.
  function letak(el) {
    var x = 0, y = 0, w = el.offsetWidth, h = el.offsetHeight;
    while (el) { x += el.offsetLeft; y += el.offsetTop; el = el.offsetParent; }
    return { x: x, y: y, w: w, h: h };
  }

  // Dari keadaan "dari" ke "ke" selama scroll berada di antara a dan b (px).
  function ikat(el, dari, ke, a, b) {
    b = Math.max(1, Math.min(b, maks)); a = Math.max(0, Math.min(a, b - 1));
    var kf = [{ transform: dari, offset: 0 }, { transform: dari, offset: a / maks }, { transform: ke, offset: b / maks }, { transform: ke, offset: 1 }];
    var an = garisWaktu ? el.animate(kf, { timeline: garisWaktu, fill: "both" }) : el.animate(kf, { duration: 1000, fill: "both" });
    if (!garisWaktu) an.pause();
    animasi.push(an);
  }

  // Rute berkelok di kiri daftar fitur, lewat satu penanda di tiap fitur.
  function bangunRute() {
    var h = daftar.offsetHeight, y, n = 0, d = "";
    titikRute = [];
    for (y = 0; y <= h; y += 8) {
      var x = 28 + 17 * Math.sin(y / 118) + 7 * Math.sin(y / 47), s = titikRute[titikRute.length - 1];
      if (s) n += Math.hypot(x - s.x, y - s.y);
      titikRute.push({ x: x, y: y, n: n });
      d += (y ? "L" : "M") + x.toFixed(1) + "," + y;
    }
    garis.setAttribute("d", d); sisa.setAttribute("d", d);
    garis.style.strokeDasharray = n + " " + n;
    rute.querySelectorAll("circle").forEach(function (c) { c.remove(); });
    tengahItem.forEach(function (t) {
      var c = document.createElementNS("http://www.w3.org/2000/svg", "circle"), p = titikRute[Math.min(titikRute.length - 1, Math.round(t / 8))];
      c.setAttribute("cx", p.x); c.setAttribute("cy", p.y); c.setAttribute("r", 8); rute.appendChild(c);
    });
  }

  function susun() {
    animasi.forEach(function (a) { a.cancel(); }); animasi = [];
    var vh = innerHeight, gerak = bisa && !diam.matches;
    root.classList.toggle("gerak", gerak);
    maks = Math.max(1, root.scrollHeight - vh);

    if (lebar.matches) {
      atasDaftar = letak(daftar).y;
      tengahItem = items.map(function (el) { return el.offsetTop + el.offsetHeight / 2; });
      bangunRute();
    }
    if (gerak) {
      ikat(id("kemajuan"), "scaleX(0)", "scaleX(1)", 0, maks);
      ikat(id("hpBelakang"), "rotate(-4deg)", "translate3d(-6%,-7%,0) rotate(-11deg)", 0, vh * 0.9);

      if (lebar.matches) {
        // HP hero turun bersama scroll lalu mendarat di tempat menempelnya di bagian fitur.
        var t = letak(hpDepan), k = letak(kolom), w = hpJalan.offsetWidth, s = t.w / w;
        var dx = t.x + t.w / 2 - (k.x + k.w - w / 2), dy = t.y + t.h / 2 - (k.y + hpJalan.offsetHeight / 2);
        ikat(hpJalan, "translate3d(" + dx.toFixed(1) + "px," + dy.toFixed(1) + "px,0) scale(" + s.toFixed(4) + ") rotate(3deg)",
          "translate3d(0px,0px,0) scale(1) rotate(0deg)", 0, k.y - parseFloat(getComputedStyle(hpJalan).top));
      } else {
        ikat(hpDepan, "rotate(3deg)", "translate3d(4%,0,0) rotate(7deg)", 0, vh * 0.9);
        // HP di tiap fitur bangun dari rebah saat masuk layar.
        document.querySelectorAll(".hp-sisip").forEach(function (el) {
          var p = letak(el);
          ikat(el, "perspective(1000px) rotateX(15deg) scale(.88)", "perspective(1000px) rotateX(0deg) scale(1)", p.y - vh, p.y - vh * 0.45);
        });
      }

      // Lirik menyala baris demi baris: baris berikutnya mulai begitu baris ini selesai.
      var l0 = letak(id("lirik")), mulai = l0.y - vh * 0.85, langkah = Math.max(90, vh * 0.48 / lirik.length);
      lirik.forEach(function (b, i) {
        ikat(b.luar, "translateX(-101%)", "translateX(0%)", mulai + i * langkah, mulai + (i + 0.92) * langkah);
        ikat(b.dalam, "translateX(101%)", "translateX(0%)", mulai + i * langkah, mulai + (i + 0.92) * langkah);
      });
      var mh = letak(id("musikHp"));
      ikat(id("musikHp"), "translate3d(0,9%,0) rotate(5deg)", "translate3d(0,0,0) rotate(0deg)", mh.y - vh, mh.y - vh * 0.3);

      var u = letak(akhir), g = Math.ceil(Math.hypot(u.w, u.h)) + 4;
      lingkar.style.width = lingkar.style.height = g + "px";
      lingkar.style.margin = -g / 2 + "px 0 0 " + -g / 2 + "px";
      ikat(lingkar, "scale(" + (20 / g).toFixed(4) + ")", "scale(1)", u.y + u.h * 0.3 - vh, u.y + u.h * 0.95 - vh);
    }
    bingkai();
  }

  function pilih(n) {
    if (n === aktif) return;
    aktif = n;
    items.forEach(function (el, i) { el.classList.toggle("aktif", i === n); });
    layar.forEach(function (el, i) { el.classList.toggle("aktif", i === n); el.classList.toggle("lewat", i < n); });
  }

  var jadwal = false;
  function bingkai() {
    jadwal = false;
    var sy = scrollY, vh = innerHeight;
    bar.classList.toggle("garis", sy > 8);
    cekTertunda(vh);
    if (!garisWaktu) animasi.forEach(function (a) { a.currentTime = Math.max(0, Math.min(1, sy / maks)) * 1000; });
    if (!lebar.matches || !titikRute.length) return;

    var y = sy + vh / 2 + 32 - atasDaftar, best = 0;
    tengahItem.forEach(function (t, i) { if (Math.abs(t - y) < Math.abs(tengahItem[best] - y)) best = i; });
    pilih(best);
    var ujung = titikRute.length - 1, p = diam.matches ? titikRute[ujung] : titikRute[Math.max(0, Math.min(ujung, Math.round(y / 8)))];
    garis.style.strokeDashoffset = (titikRute[ujung].n - p.n).toFixed(1);
    pelari.style.transform = "translate3d(" + p.x.toFixed(1) + "px," + p.y + "px,0)";
    rute.querySelectorAll("circle").forEach(function (c, i) { c.classList.toggle("sampai", p.y >= tengahItem[i] - 8); });
  }
  function minta() { if (!jadwal) { jadwal = true; requestAnimationFrame(bingkai); } }
  addEventListener("scroll", minta, { passive: true });
  diam.addEventListener("change", susun);
  // Ukuran jendela berubah, huruf selesai dimuat, atau lipatan dibuka: ukur ulang sekali per frame.
  var ukur = false;
  function ukurUlang() { if (!ukur) { ukur = true; requestAnimationFrame(function () { ukur = false; susun(); }); } }
  addEventListener("resize", ukurUlang);
  if ("ResizeObserver" in window) new ResizeObserver(ukurUlang).observe(document.body);
  susun();

  // Jumlah unduhan dari /api/unduhan. Baru tampil setelah 100, dan kalau gagal diambil tidak ada yang muncul.
  if (window.fetch) fetch("/api/unduhan").then(function (r) { return r.ok ? r.json() : null; }).then(function (d) {
    if (!d || !d.tampil) return;
    var el = id("unduhan");
    el.textContent = d.total.toLocaleString("id-ID") + " kali diunduh";
    el.hidden = false;
  }).catch(function () { /* angka hanya pelengkap */ });

  // Tombol salin sidik: label berubah jadi "Tersalin" 1,6 detik, tanpa memindahkan apa pun.
  document.querySelectorAll(".salin").forEach(function (b) {
    var label = b.querySelector("span"), asli = label.textContent, t;
    b.addEventListener("click", function () {
      var teks = document.getElementById(b.dataset.salin).textContent.trim();
      var selesai = function () {
        b.classList.add("ok"); label.textContent = "Tersalin";
        document.getElementById("umum").textContent = b.getAttribute("aria-label").replace("Salin", "Tersalin:");
        clearTimeout(t); t = setTimeout(function () { b.classList.remove("ok"); label.textContent = asli; }, 1600);
      };
      if (navigator.clipboard && window.isSecureContext) navigator.clipboard.writeText(teks).then(selesai, pilihTeks);
      else pilihTeks();
      function pilihTeks() {
        var rg = document.createRange(); rg.selectNodeContents(document.getElementById(b.dataset.salin));
        var s = getSelection(); s.removeAllRanges(); s.addRange(rg);
        try { document.execCommand("copy"); selesai(); } catch (e) { /* teks sudah terpilih, pengguna bisa salin manual */ }
      }
    });
  });
})();
