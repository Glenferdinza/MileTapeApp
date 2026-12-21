// Gerak halaman unduh Jejak. Semua gerak lewat transform/opacity, terikat ke scroll, dan berhenti saat
// pengguna memilih kurangi gerak. Tanpa skrip pun halaman tetap utuh (kelas .js dipasang di <head>).
(function () {
  "use strict";
  var diam = matchMedia("(prefers-reduced-motion: reduce)");
  var lebar = matchMedia("(min-width: 960px)");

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

  var bar = document.getElementById("bar");
  var hpHero = document.getElementById("hpHero");
  var daftar = document.querySelector(".fitur-daftar");
  var items = Array.prototype.slice.call(document.querySelectorAll(".item"));
  var layar = Array.prototype.slice.call(document.querySelectorAll("#hpFitur img"));
  var svg = document.getElementById("jejak");
  var garis = document.getElementById("jejakGaris");
  var sisa = document.getElementById("jejakSisa");
  var titik = document.getElementById("jejakTitik");
  var panjang = 0, aktif = -1;

  // Garis rute berkelok di sisi kiri daftar fitur, digambar ulang tiap ukuran berubah.
  function bangunJejak() {
    if (!lebar.matches || !daftar) return;
    var h = daftar.offsetHeight, d = "M14,0", y = 0, kiri = true, step = 150;
    while (y < h) {
      var y2 = Math.min(h, y + step), x = kiri ? 4 : 24;
      d += " C" + x + "," + (y + step * 0.35) + " " + x + "," + (y2 - step * 0.35) + " 14," + y2;
      y = y2; kiri = !kiri;
    }
    svg.setAttribute("viewBox", "0 0 28 " + h);
    svg.style.height = h + "px";
    garis.setAttribute("d", d); sisa.setAttribute("d", d);
    panjang = garis.getTotalLength();
    garis.style.strokeDasharray = panjang + " " + panjang;
  }

  function pilih(n) {
    if (n === aktif) return;
    aktif = n;
    items.forEach(function (el, i) { el.classList.toggle("aktif", i === n); });
    layar.forEach(function (el, i) { el.classList.toggle("aktif", i === n); });
  }

  var jadwal = false;
  function bingkai() {
    jadwal = false;
    var vh = innerHeight, sy = scrollY;
    bar.classList.toggle("garis", sy > 8);
    cekTertunda(vh);

    if (hpHero && lebar.matches && !diam.matches) {
      // Parallax tipis: HP hero turun lebih lambat dari halaman, maksimal 60 px, dan miring sedikit.
      var p = Math.min(1, sy / vh);
      hpHero.style.transform = "translate3d(0," + (p * 60).toFixed(1) + "px,0) rotate(" + (p * -3).toFixed(2) + "deg)";
    }

    if (lebar.matches && daftar && items.length) {
      var r = daftar.getBoundingClientRect(), tengah = vh * 0.5;
      // Item aktif = yang paling dekat dengan tengah layar.
      var best = 0, jarak = 1e9;
      items.forEach(function (el, i) {
        var b = el.getBoundingClientRect(), j = Math.abs(b.top + b.height / 2 - tengah);
        if (j < jarak) { jarak = j; best = i; }
      });
      pilih(best);
      if (panjang) {
        var prog = Math.max(0, Math.min(1, (tengah - r.top) / r.height)), l = prog * panjang;
        garis.style.strokeDashoffset = (panjang - l).toFixed(1);
        var pt = garis.getPointAtLength(l);
        titik.style.transform = "translate3d(" + (pt.x + 6).toFixed(1) + "px," + pt.y.toFixed(1) + "px,0)";
      }
    }
  }
  function minta() { if (!jadwal) { jadwal = true; requestAnimationFrame(bingkai); } }

  addEventListener("scroll", minta, { passive: true });
  addEventListener("resize", function () { bangunJejak(); minta(); });
  function lepas() { if (hpHero && (diam.matches || !lebar.matches)) hpHero.style.transform = ""; }
  diam.addEventListener("change", function () { lepas(); minta(); });
  lebar.addEventListener("change", function () { lepas(); bangunJejak(); minta(); });
  if ("ResizeObserver" in window && daftar) new ResizeObserver(function () { bangunJejak(); minta(); }).observe(daftar);
  bangunJejak(); bingkai();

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
