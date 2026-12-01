// Runs before every other injected script.
//  1. Creates window.__netex as a NON-enumerable property, so page scripts that list window's keys do not see it.
//  2. Gives the other scripts ns.native(wrapper, original): the wrapper then reports itself exactly like the
//     original built-in (Function.prototype.toString shows "[native code]", same name and length).
//     Cloudflare's challenge (and similar bot checks) test for patched built-ins, and a patched fetch / XHR /
//     console is what made "Verify you are human" loop forever inside the app.
(function () {
  try {
    if (!Object.prototype.hasOwnProperty.call(window, '__netex')) {
      Object.defineProperty(window, '__netex', { value: {}, enumerable: false, configurable: true, writable: true });
    }
    var ns = window.__netex;
    if (ns.native) return;

    var fts = Function.prototype.toString;
    var shown = typeof WeakMap === 'function' ? new WeakMap() : null;
    if (!shown) { ns.native = function (w) { return w; }; return; }

    var patched = {
      toString: function () {
        var s = shown.get(this);
        return s !== undefined ? s : fts.call(this);
      }
    }.toString;
    shown.set(patched, fts.call(fts));
    try { Function.prototype.toString = patched; } catch (e) { /* frozen: wrappers stay visible, nothing breaks */ }

    ns.native = function (wrapper, original) {
      try {
        if (typeof wrapper !== 'function' || typeof original !== 'function') return wrapper;
        shown.set(wrapper, fts.call(original));
        try { Object.defineProperty(wrapper, 'name', { value: original.name, configurable: true }); } catch (e) {}
        try { Object.defineProperty(wrapper, 'length', { value: original.length, configurable: true }); } catch (e) {}
        // Built-in methods have no own "prototype"; a plain function expression does.
        try { if (Object.prototype.hasOwnProperty.call(wrapper, 'prototype')) delete wrapper.prototype; } catch (e) {}
      } catch (e) { /* best effort */ }
      return wrapper;
    };
  } catch (e) { /* never break the page */ }
})();
