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

  // ---------- 滚动进入：内容随下滑逐步从下方滑入 ----------
  // 每个元素按自身在视口中的位置计算进度，滚动持续更新，形成“后面不断进来”的效果。
  var revealEls = document.querySelectorAll('.reveal');
  var reduceMotion = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  var rTick = false;
  function updateReveal() {
    var vh = window.innerHeight;
    each(revealEls, function (el) {
      var r = el.getBoundingClientRect();
      if (r.bottom < -80 || r.top > vh + 120) return;
      // 进入点：元素顶部到达视口 90% 处开始；到达 55% 处完成
      var start = vh * 0.90;
      var end = vh * 0.55;
      var p = (start - r.top) / (start - end);
      if (p < 0) p = 0;
      if (p > 1) p = 1;
      var eased = 1 - Math.pow(1 - p, 3);
      el.style.opacity = eased;
      el.style.transform = 'translateY(' + ((1 - eased) * 56).toFixed(1) + 'px)';
      if (p >= 1) el.classList.add('in');
    });
    rTick = false;
  }
  if (reduceMotion) {
    each(revealEls, function (el) { el.className += ' in'; });
  } else {
    window.addEventListener('scroll', function () {
      if (rTick) return;
      rTick = true;
      requestAnimationFrame(updateReveal);
    }, { passive: true });
    window.addEventListener('resize', updateReveal, { passive: true });
    updateReveal();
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

  // ---------- 功能页横向滑动 ----------
  var swipeView = document.getElementById('swipe-viewport');
  var swipeDots = document.getElementById('swipe-dots');
  var swipePrev = document.getElementById('swipe-prev');
  var swipeNext = document.getElementById('swipe-next');
  if (swipeView) {
    var dotEls = swipeDots ? [].slice.call(swipeDots.querySelectorAll('span')) : [];
    function currentSlide() {
      return Math.round(swipeView.scrollLeft / swipeView.clientWidth);
    }
    function syncDots() {
      var idx = currentSlide();
      each(dotEls, function (d, i) { d.className = i === idx ? 'on' : ''; });
    }
    function goSlide(idx) {
      var slides = swipeView.querySelectorAll('.swipe-slide');
      if (idx < 0) idx = 0;
      if (idx > slides.length - 1) idx = slides.length - 1;
      swipeView.scrollTo({ left: idx * swipeView.clientWidth, behavior: 'smooth' });
    }
    if (swipePrev) swipePrev.addEventListener('click', function () { goSlide(currentSlide() - 1); });
    if (swipeNext) swipeNext.addEventListener('click', function () { goSlide(currentSlide() + 1); });
    each(dotEls, function (d, i) { d.addEventListener('click', function () { goSlide(i); }); });
    var swTick = false;
    swipeView.addEventListener('scroll', function () {
      if (swTick) return;
      swTick = true;
      requestAnimationFrame(function () { syncDots(); swTick = false; });
    }, { passive: true });
    window.addEventListener('resize', syncDots, { passive: true });
    syncDots();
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

  // ---------- 设备卡片滚动视差 ----------
  if (!window.matchMedia || !window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
    var phones = document.querySelectorAll('.phone-shell, .theme-shell');
    var pTick = false;
    window.addEventListener('scroll', function () {
      if (pTick || !phones.length) return;
      pTick = true;
      requestAnimationFrame(function () {
        var vh = window.innerHeight;
        each(phones, function (el) {
          var r = el.getBoundingClientRect();
          if (r.bottom < -100 || r.top > vh + 100) return;
          var prog = (vh - r.top) / (vh + r.height);
          var shift = (0.5 - prog) * 34;
          el.style.transform = 'translateY(' + shift.toFixed(1) + 'px)';
        });
        pTick = false;
      });
  }, { passive: true });
  }

  // ---------- 双主题切换（真实应用截图） ----------
  var themeBtns = document.querySelectorAll('.theme-btn');
  var themePreviews = {
    miuix: document.getElementById('theme-preview-miuix'),
    md3: document.getElementById('theme-preview-md3')
  };
  each(themeBtns, function (btn) {
    btn.addEventListener('click', function () {
      each(themeBtns, function (b) { b.className = 'theme-btn'; });
      btn.className = 'theme-btn active';
      var mode = btn.getAttribute('data-theme');
      for (var key in themePreviews) {
        if (themePreviews[key]) {
          if (key === mode) themePreviews[key].classList.add('is-active');
          else themePreviews[key].classList.remove('is-active');
        }
      }
    });
  });

  // ---------- 平滑锚点 ----------
  each(document.querySelectorAll('a[href^="#"]'), function (a) {
    a.addEventListener('click', function (e) {
      var id = a.getAttribute('href');
      var target = id && id !== '#' ? document.querySelector(id) : null;
      if (!target) return;
      e.preventDefault();
      // 目标是横向滑动里的某一页时，切到那一页并滚到滑动区
      if (swipeView && target.classList.contains('swipe-slide')) {
        var slides = [].slice.call(swipeView.querySelectorAll('.swipe-slide'));
        var idx = slides.indexOf(target);
        swipeView.scrollTo({ left: idx * swipeView.clientWidth, behavior: 'smooth' });
        swipeView.scrollIntoView({ behavior: 'smooth', block: 'start' });
      } else {
        target.scrollIntoView({ behavior: 'smooth' });
      }
    });
  });
})();
