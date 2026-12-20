// 精准时间官网交互：滚动淡入 / 顶栏变色 / 数字滚动 / 视差 / 平滑锚点
(function () {
  'use strict';

  function each(list, fn) {
    if (!list) return;
    if (Array.prototype.forEach) { Array.prototype.forEach.call(list, fn); }
    else { for (var i = 0; i < list.length; i++) fn(list[i], i); }
  }

  // JS 已就绪：此时才启用 .reveal 初始隐藏，避免 JS 受限时白屏
  if (document.body) document.body.classList.add('js-ready');

  // 兜底：3 秒后强制显示所有 reveal，防止个别浏览器 IntersectionObserver 不触发导致内容永久隐藏
  setTimeout(function () {
    each(document.querySelectorAll('.reveal:not(.in)'), function (el) { el.className += ' in'; });
  }, 2500);

  // ---------- 滚动淡入 ----------
  var revealEls = document.querySelectorAll('.reveal');
  if ('IntersectionObserver' in window) {
    var io = new IntersectionObserver(function (entries) {
      each(entries, function (e) {
        if (e.isIntersecting) { e.target.className += ' in'; io.unobserve(e.target); }
      });
    }, { threshold: 0.08, rootMargin: '0px 0px -40px 0px' });
    each(revealEls, function (el) { io.observe(el); });
  } else {
    each(revealEls, function (el) { el.className += ' in'; });
  }

  // ---------- 顶栏滚动变色 ----------
  var nav = document.getElementById('nav');
  function onScroll() { if (nav) { if (window.scrollY > 24) nav.className = 'nav scrolled'; else nav.className = 'nav'; } }
  window.addEventListener('scroll', onScroll, { passive: true });
  onScroll();

  // ---------- 数字滚动 ----------
  var counted = false;
  function runCounters() {
    if (counted) return;
    counted = true;
    each(document.querySelectorAll('[data-count]'), function (el) {
      var target = parseInt(el.getAttribute('data-count'), 10) || 0;
      var start = (window.performance && performance.now) ? performance.now() : Date.now();
      var dur = 1400;
      function step(now) {
        var p = Math.min((now - start) / dur, 1);
        var eased = 1 - Math.pow(1 - p, 3);
        el.textContent = String(Math.round(target * eased));
        if (p < 1) requestAnimationFrame(step);
      }
      requestAnimationFrame(step);
    });
  }
  var stats = document.querySelector('.stats-section');
  if (stats && 'IntersectionObserver' in window) {
    var so = new IntersectionObserver(function (e) {
      if (e[0].isIntersecting) { runCounters(); so.disconnect(); }
    }, { threshold: 0.2 });
    so.observe(stats);
  }

  // ---------- Hero 光晕视差 ----------
  var glow = document.querySelector('.hero-glow');
  var ticking = false;
  window.addEventListener('scroll', function () {
    if (ticking || !glow) return;
    ticking = true;
    requestAnimationFrame(function () {
      var y = window.scrollY || window.pageYOffset || 0;
      if (y < window.innerHeight) glow.style.transform = 'translateX(-50%) translateY(' + (y * 0.25) + 'px)';
      ticking = false;
    });
  }, { passive: true });

  // ---------- 双主题切换 ----------
  var themeBtns = document.querySelectorAll('.theme-btn');
  var themePreview = document.getElementById('theme-preview');
  each(themeBtns, function (btn) {
    btn.addEventListener('click', function () {
      each(themeBtns, function (b) { b.className = 'theme-btn'; });
      btn.className = 'theme-btn active';
      if (themePreview) themePreview.setAttribute('data-mode', btn.getAttribute('data-theme'));
    });
  });

  // ---------- 平滑锚点 ----------
  each(document.querySelectorAll('a[href^="#"]'), function (a) {
    a.addEventListener('click', function (e) {
      var id = a.getAttribute('href');
      if (id && id !== '#' && document.querySelector(id)) {
        e.preventDefault();
        document.querySelector(id).scrollIntoView({ behavior: 'smooth' });
      }
    });
  });
})();
