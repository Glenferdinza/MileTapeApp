// Gerak halaman unduh Jejak: bagian muncul sekali saat masuk layar, lewat transform/opacity. Kurangi gerak diatur di CSS. Tanpa skrip pun halaman tetap utuh (kelas .js dipasang di <head>).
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

  var bar = document.getElementById("bar");
  var jadwal = false;
  function bingkai() { jadwal = false; bar.classList.toggle("garis", scrollY > 8); cekTertunda(innerHeight); }
  function minta() { if (!jadwal) { jadwal = true; requestAnimationFrame(bingkai); } }
  addEventListener("scroll", minta, { passive: true });
  addEventListener("resize", minta);
  bingkai();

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
