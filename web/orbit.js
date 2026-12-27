// Orbit with depth: the far half of every ring passes behind the logo disc, the near half in front.
(function () {
  var canvas = document.getElementById('orbita');
  if (!canvas || !canvas.getContext) return;
  var ctx = canvas.getContext('2d');
  var logo = new Image();
  var still = window.matchMedia('(prefers-reduced-motion: reduce)');
  var orbits = [
    { r: 1.00, flat: 0.30, tilt: -16, speed: 1, phase: 0.0, color: '--orbit-1' },
    { r: 0.80, flat: 0.46, tilt: 26, speed: -1.4, phase: 2.1, color: '--orbit-2' },
    { r: 0.62, flat: 0.68, tilt: -50, speed: 2, phase: 4.2, color: '--orbit-3' }
  ];
  var size = 0, time = 1.3, previous = null, frame = 0, visible = true, colors = {};

  function readColors() {
    var style = getComputedStyle(document.documentElement);
    ['--orbit-1', '--orbit-2', '--orbit-3', '--orbit-disc', '--orbit-glow'].forEach(function (name) {
      colors[name] = style.getPropertyValue(name).trim();
    });
  }

  function resize() {
    var ratio = Math.min(window.devicePixelRatio || 1, 2);
    size = canvas.clientWidth;
    canvas.width = canvas.height = Math.round(size * ratio);
    ctx.setTransform(ratio, 0, 0, ratio, 0, 0);
    draw();
  }

  function rings(far) {
    var c = size / 2;
    orbits.forEach(function (o) {
      var rx = c * 0.94 * o.r, ry = rx * o.flat;
      ctx.save();
      ctx.translate(c, c);
      ctx.rotate(o.tilt * Math.PI / 180);
      ctx.strokeStyle = ctx.fillStyle = colors[o.color];
      ctx.globalAlpha = far ? 0.28 : 0.65;
      ctx.lineWidth = far ? 1 : 1.8;
      ctx.beginPath();
      ctx.ellipse(0, 0, rx, ry, 0, far ? Math.PI : 0, far ? Math.PI * 2 : Math.PI);
      ctx.stroke();
      for (var trail = 6; trail >= 0; trail--) {
        var angle = time * o.speed + o.phase - trail * 0.09 * Math.sign(o.speed);
        var depth = Math.sin(angle);
        if ((depth < 0) !== far) continue;
        ctx.globalAlpha = (0.68 + 0.32 * depth) * (1 - trail * 0.14);
        ctx.beginPath();
        ctx.arc(rx * Math.cos(angle), ry * depth, (5 + 2.5 * depth) * (size / 300) * (1 - trail * 0.11), 0, Math.PI * 2);
        ctx.fill();
      }
      ctx.restore();
    });
  }

  function core() {
    var c = size / 2, radius = size * 0.23, beat = (Math.sin(time * 4) + 1) / 2;
    var glow = ctx.createRadialGradient(c, c, radius * 0.8, c, c, radius * (1.6 + 0.2 * beat));
    glow.addColorStop(0, colors['--orbit-glow']);
    glow.addColorStop(1, 'transparent');
    ctx.fillStyle = glow;
    ctx.fillRect(0, 0, size, size);
    ctx.fillStyle = colors['--orbit-disc'];
    ctx.beginPath();
    ctx.arc(c, c, radius, 0, Math.PI * 2);
    ctx.fill();
    if (logo.complete && logo.naturalWidth) {
      var box = radius * 1.45, scale = box / Math.max(logo.naturalWidth, logo.naturalHeight);
      var w = logo.naturalWidth * scale, h = logo.naturalHeight * scale;
      ctx.drawImage(logo, c - w / 2, c - h / 2, w, h);
    }
  }

  function draw() {
    if (!size) return;
    ctx.clearRect(0, 0, size, size);
    rings(true);
    core();
    rings(false);
  }

  function tick(now) {
    if (previous !== null) time += Math.min(now - previous, 50) / 1400;
    previous = now;
    draw();
    frame = requestAnimationFrame(tick);
  }

  function update() {
    cancelAnimationFrame(frame);
    previous = null;
    if (!still.matches && visible && !document.hidden) frame = requestAnimationFrame(tick);
    else draw();
  }

  logo.onload = draw;
  logo.src = '/logo.png';
  document.addEventListener('themechange', function () { readColors(); draw(); });
  document.addEventListener('visibilitychange', update);
  still.addEventListener('change', update);
  window.addEventListener('resize', resize);
  if (window.IntersectionObserver) {
    new IntersectionObserver(function (entries) { visible = entries[0].isIntersecting; update(); }).observe(canvas);
  }
  readColors();
  resize();
  update();
})();
