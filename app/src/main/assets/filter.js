// Runs inside Unreel's own Instagram and YouTube, before the page itself.
// `config` is a list of the switches that are on, put in front by BrowserActivity.
(function (config) {
  if (window.top !== window || window.__unreel) return;
  window.__unreel = true;

  const on = (name) => config.includes(name);
  const isYouTube = /(^|\.)youtube\.com$/.test(location.hostname);
  const isInstagram = /(^|\.)instagram\.com$/.test(location.hostname);
  if (!isYouTube && !isInstagram) return;

  const hidden = [];
  if (isInstagram) {
    if (on('web_ig_reels')) hidden.push('a[href="/reels/"]', 'a[href^="/reels/?"]');
    if (on('web_ig_feed')) hidden.push('html[data-unreel-page="home"] main article');
    if (on('web_ig_explore')) {
      hidden.push(...['p', 'reel', 'reels'].map((kind) =>
        `html[data-unreel-page="explore"] main a[href*="/${kind}/"]`));
    }
  }
  if (isYouTube) {
    if (on('web_yt_shorts')) {
      hidden.push(
        'ytm-pivot-bar-item-renderer:has(.pivot-shorts)',
        'ytm-reel-shelf-renderer',
        'ytm-shorts-lockup-view-model',
        'ytm-rich-section-renderer:has(ytm-shorts-lockup-view-model)',
        'grid-shelf-view-model:has(ytm-shorts-lockup-view-model)',
        'ytm-video-with-context-renderer:has(a[href^="/shorts/"])',
        'a[href^="/shorts/"]');
    }
    if (on('web_yt_home')) hidden.push('html[data-unreel-page="home"] ytm-browse ytm-rich-grid-renderer');
    if (on('web_yt_related')) {
      hidden.push('ytm-item-section-renderer[section-identifier="related-items"]', '.related-items-container');
    }
  }

  function addStyle() {
    if (document.getElementById('unreel-style') || !document.documentElement) return;
    const style = document.createElement('style');
    style.id = 'unreel-style';
    // One rule per selector: a selector the WebView doesn't know must not void the others.
    style.textContent = hidden.map((s) => `${s}{display:none!important}`).join('\n') +
      '\n[data-unreel-hidden]{height:0!important;min-height:0!important;overflow:hidden!important;visibility:hidden!important;margin:0!important;padding:0!important;border:0!important}';
    document.documentElement.appendChild(style);
  }

  function pageKind(path) {
    if (path === '/') return 'home';
    if (/^\/explore\/?$/.test(path)) return 'explore';
    return 'other';
  }

  // Where to go instead of the current page, or null to stay.
  function redirect(path) {
    if (isYouTube && on('web_yt_shorts') && /^\/shorts(\/|$)/.test(path)) {
      const id = path.split('/')[2];
      // A Short someone sent you still plays, as a normal video without the endless feed.
      return id ? '/watch?v=' + encodeURIComponent(id) : '/';
    }
    if (isInstagram && on('web_ig_reels') && /^\/reels(\/|$)/.test(path)) {
      const id = path.split('/')[2];
      if (!id) return '/';
      // Same for a Reel: open it as a single post. If Instagram sends us back, give up.
      const seen = sessionStorage.getItem('unreel-reel');
      sessionStorage.setItem('unreel-reel', id);
      return seen === id ? '/' : '/p/' + encodeURIComponent(id) + '/';
    }
    return null;
  }

  const SUGGESTED = new Set([
    'suggested for you', 'suggested posts', 'sponsored', 'ad',
    'voorgesteld voor jou', 'voorgestelde berichten', 'aanbevolen voor jou', 'gesponsord', 'advertentie',
  ]);

  function hideSuggested() {
    document.querySelectorAll('main article:not([data-unreel-hidden])').forEach((article) => {
      for (const node of article.querySelectorAll('span, a, h2, h3')) {
        // Only labels: an element without element children, so captions with these words are safe.
        if (!node.childElementCount && SUGGESTED.has(node.textContent.trim().toLowerCase())) {
          article.setAttribute('data-unreel-hidden', '');
          article.querySelectorAll('video').forEach((video) => { video.muted = true; video.pause(); });
          return;
        }
      }
    });
  }

  let leaving = false;
  function update() {
    if (leaving) return;
    const target = redirect(location.pathname);
    if (target) {
      leaving = true;
      document.querySelectorAll('video').forEach((video) => video.pause());
      location.replace(target);
      return;
    }
    if (document.documentElement) {
      document.documentElement.setAttribute('data-unreel-page', pageKind(location.pathname));
    }
    addStyle();
    if (isInstagram && on('web_ig_suggested') && location.pathname === '/') hideSuggested();
  }

  let pending = false;
  function schedule() {
    if (pending) return;
    pending = true;
    setTimeout(() => { pending = false; update(); }, 100);
  }

  for (const name of ['pushState', 'replaceState']) {
    const original = history[name];
    history[name] = function () {
      const result = original.apply(this, arguments);
      update();
      return result;
    };
  }
  addEventListener('popstate', update);
  new MutationObserver(schedule).observe(document, { childList: true, subtree: true });
  update();
})
