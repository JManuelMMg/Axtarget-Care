// Runs before the page paints so the saved theme never flashes.
(function () {
  var saved = null;
  try { saved = localStorage.getItem('tema'); } catch (e) { /* storage blocked */ }
  var dark = window.matchMedia('(prefers-color-scheme: dark)');
  var root = document.documentElement;
  function apply(theme) {
    root.dataset.theme = theme || (dark.matches ? 'dark' : 'light');
    var button = document.getElementById('tema');
    if (button) {
      var next = root.dataset.theme === 'dark' ? 'claro' : 'oscuro';
      button.textContent = 'Tema ' + next;
      button.setAttribute('aria-label', 'Cambiar a tema ' + next);
    }
    document.dispatchEvent(new Event('themechange'));
  }
  apply(saved);
  dark.addEventListener('change', function () { if (!saved) apply(null); });
  document.addEventListener('DOMContentLoaded', function () {
    apply(saved);
    var button = document.getElementById('tema');
    if (!button) return;
    button.hidden = false;
    button.addEventListener('click', function () {
      saved = root.dataset.theme === 'dark' ? 'light' : 'dark';
      try { localStorage.setItem('tema', saved); } catch (e) { /* keep it for this visit */ }
      apply(saved);
    });
  });
})();
