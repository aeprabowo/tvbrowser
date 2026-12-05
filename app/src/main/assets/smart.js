/* Pemblokir iklan "pintar" untuk iklan yang tidak bisa diblokir lewat daftar domain:
   banner judi online, banner lebar yang menuju situs lain, dan iklan melayang di pojok layar. */
(function () {
  if (window.__tvsmart) return;
  window.__tvsmart = 1;

  var RX = /(^|[^a-z])(qq\d{2,}|slot\w*|gacor|maxwin|togel|toto\d*|judi|casino|kasino|poker|bandar|jackpot|scatter|sbobet|pragmatic|pgsoft|pg-soft|bonus[\s_-]*\d+|new[\s_-]*member|deposit|depo\d+|rtp[\s_-]*live|link[\s_-]*alternatif|daftar[\s_-]*sekarang|\d+[\s_-]*bet|bet\d+|win\d{2,}|vip\d{2,}|hoki\w*|cuan\w*|zeus|olympus|mahjong|wd[\s_-]*cepat)([^a-z]|$)/i;

  function base(h) {
    var p = (h || '').toLowerCase().split('.');
    var n = (p.length > 2 && p[p.length - 1].length === 2 && p[p.length - 2].length <= 3) ? 3 : 2;
    return p.slice(-n).join('.');
  }
  var ME = base(location.hostname);

  function external(href) {
    try {
      var u = new URL(href, location.href);
      if (!/^https?:$/.test(u.protocol)) return false;
      return base(u.hostname) !== ME;
    } catch (e) { return false; }
  }

  /* Jangan pernah menyembunyikan verifikasi (Cloudflare, reCAPTCHA, hCaptcha). */
  var SAFE = /challenges\.cloudflare\.com|turnstile|recaptcha|hcaptcha|captcha/i;
  function isSafe(el) {
    if (SAFE.test((el.id || '') + ' ' + (typeof el.className === 'string' ? el.className : ''))) return true;
    var fr = el.tagName === 'IFRAME' ? [el] : el.querySelectorAll('iframe,script');
    for (var i = 0; i < fr.length; i++) if (SAFE.test(fr[i].src || '')) return true;
    return !!el.querySelector('.cf-turnstile,[data-sitekey],input[name="cf-turnstile-response"]');
  }

  function hide(el) {
    if (!el || el.__tvh || el === document.body || el === document.documentElement) return;
    if (isSafe(el)) { el.__tvok = 1; return; }
    el.__tvh = 1;
    el.style.setProperty('display', 'none', 'important');
  }

  /* Naik ke pembungkus yang posisinya melayang (fixed/sticky), jika ada & ukurannya kecil. */
  function floatingWrapper(el) {
    var cur = el, vw = innerWidth, vh = innerHeight;
    for (var i = 0; i < 6 && cur && cur !== document.body; i++) {
      var cs = getComputedStyle(cur);
      if (cs.position === 'fixed' || cs.position === 'sticky') {
        var r = cur.getBoundingClientRect();
        if (r.width * r.height < vw * vh * 0.35) return cur;
        return null;
      }
      cur = cur.parentElement;
    }
    return null;
  }

  function mediaText(m) {
    if (!m) return '';
    var t = (m.getAttribute('src') || '') + ' ' + (m.getAttribute('data-src') || '') + ' ' + (m.alt || '') + ' ' + (m.title || '');
    return t;
  }

  function hasMedia(el) {
    if (el.querySelector('img,video,iframe,canvas,picture,svg image')) return true;
    var list = [el].concat([].slice.call(el.querySelectorAll('div,span,a,i')).slice(0, 30));
    for (var i = 0; i < list.length; i++) {
      var bg = getComputedStyle(list[i]).backgroundImage;
      if (bg && bg !== 'none' && bg.indexOf('url(') >= 0) return true;
    }
    return false;
  }

  /* Iklan kecil yang melayang di pojok/tepi layar (gif bulat, banner mengambang, dll.). */
  function floatingAd(el) {
    var r = el.getBoundingClientRect();
    var vw = innerWidth, vh = innerHeight;
    if (r.width < 24 || r.height < 24) return false;
    var small = r.width <= vw * 0.35 && r.height <= vh * 0.45 && r.width * r.height <= vw * vh * 0.09;
    if (!small) return false;
    var nearEdge = r.bottom >= vh * 0.55 || r.right >= vw * 0.8 || r.left <= vw * 0.2;
    var inHeader = r.top < vh * 0.15;
    if (!nearEdge || inHeader) return false;
    if (el.querySelector('input,textarea,select,nav,video[controls]')) return false;
    if (el.querySelectorAll('a').length > 3) return false; // menu navigasi situs
    return hasMedia(el);
  }

  function scanFloating() {
    var els = document.querySelectorAll('body div, body a, body aside, body section, body span, body ins');
    for (var i = 0; i < els.length && i < 5000; i++) {
      var el = els[i];
      if (el.__tvh || el.__tvfx) continue;
      var pos = el.style.position || '';
      if (pos !== 'fixed' && pos !== 'sticky') {
        var cs = getComputedStyle(el);
        pos = cs.position;
        if (pos !== 'fixed' && pos !== 'sticky') continue;
      }
      el.__tvfx = 1; // sudah diperiksa
      if (floatingAd(el)) hide(el);
      else el.__tvfx = 0; // ukuran bisa berubah, periksa lagi nanti
    }
  }

  function scan() {
    // Pemeriksaan iklan melayang lebih berat, jadi paling sering tiap 3 detik.
    var now = Date.now();
    if (!window.__tvfloatT || now - window.__tvfloatT > 3000) {
      window.__tvfloatT = now;
      try { scanFloating(); } catch (e) {}
    }
    try {
      var links = document.querySelectorAll('a[href]');
      for (var i = 0; i < links.length && i < 3000; i++) {
        var a = links[i];
        if (a.__tvh || a.__tvok) continue;
        var media = a.querySelector('img,picture,video,iframe,svg,canvas');
        var ext = external(a.href);
        var text = a.href + ' ' + (a.title || '') + ' ' + mediaText(media) + ' ' + (a.textContent || '').slice(0, 120);
        var target = null;
        if (RX.test(text) && (ext || media)) {
          target = a;
        } else if (ext && media) {
          var r = a.getBoundingClientRect();
          // Banner lebar yang mengarah ke situs lain
          if (r.height >= 28 && r.width >= r.height * 2.8) target = a;
          // Gambar kecil melayang di pojok (mis. gif bulat dengan tombol x)
          var fw = floatingWrapper(a);
          if (fw) target = fw;
        } else {
          a.__tvok = 1;
        }
        if (target) {
          var fw2 = floatingWrapper(target);
          hide(fw2 || target);
        }
      }

      var media2 = document.querySelectorAll('img,iframe');
      for (var j = 0; j < media2.length && j < 3000; j++) {
        var m = media2[j];
        if (m.__tvh || m.__tvok) continue;
        if (RX.test(mediaText(m))) {
          var wrap = floatingWrapper(m) || m.closest('a') || m;
          hide(wrap);
        } else if (m.tagName === 'IFRAME' && external(m.src || '')) {
          var fw3 = floatingWrapper(m);
          if (fw3) hide(fw3);
          else m.__tvok = 1;
        } else {
          m.__tvok = 1;
        }
      }
    } catch (e) {}
  }

  var pending = false;
  function later() {
    if (pending) return;
    pending = true;
    setTimeout(function () { pending = false; scan(); }, 700);
  }

  scan();
  try {
    new MutationObserver(later).observe(document.documentElement, { childList: true, subtree: true });
  } catch (e) {}
  var n = 0;
  var t = setInterval(function () { scan(); if (++n > 10) clearInterval(t); }, 2000);
})();
