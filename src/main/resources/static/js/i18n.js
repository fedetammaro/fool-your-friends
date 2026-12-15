/**
 * Texts in the language of whoever is looking at the screen, shared by the game
 * and the admin page; each page passes its own dictionary to init().
 *
 * set() remembers which text an element shows, so switching language rewrites
 * everything in place. Reloading instead would lose a half-written answer, the
 * voice setting and the final standings (a finished game leaves the server).
 */
window.I18n = (function () {
  "use strict";

  const STORAGE_KEY = "fyf_lang";

  let dictionary = {};
  let current = null;
  let onChange = () => {};

  /** Values for the {placeholders} of each element's text. */
  const valuesOf = new WeakMap();

  function initialLanguage() {
    const saved = localStorage.getItem(STORAGE_KEY);
    if (saved in dictionary) {
      return saved;
    }
    return navigator.language.toLowerCase().startsWith("it") ? "it" : "en";
  }

  function has(key) {
    return key in dictionary[current];
  }

  /** A value can be a function of the language, for dates. */
  function t(key, values) {
    if (!has(key)) {
      console.warn("Missing text:", current, key);
      return key;
    }
    return dictionary[current][key].replace(/\{(\w+)\}/g, (placeholder, name) => {
      const value = values[name];
      return typeof value === "function" ? value(current) : value;
    });
  }

  function set(element, key, values) {
    element.dataset.i18n = key;
    valuesOf.set(element, values);
    element.textContent = t(key, values);
  }

  function clear(element) {
    delete element.dataset.i18n;
    element.textContent = "";
  }

  function apply() {
    document.documentElement.lang = current;
    document.querySelectorAll("[data-i18n]").forEach((el) => (el.textContent = t(el.dataset.i18n, valuesOf.get(el))));
    document.querySelectorAll("[data-i18n-placeholder]").forEach((el) => (el.placeholder = t(el.dataset.i18nPlaceholder)));
    document.querySelectorAll("[data-i18n-title]").forEach((el) => (el.title = t(el.dataset.i18nTitle)));
    onChange(current);
  }

  /** The button names the other language, so it can be found by who does not read the current one. */
  function toggle() {
    current = current === "it" ? "en" : "it";
    localStorage.setItem(STORAGE_KEY, current);
    apply();
  }

  function init(texts, changed) {
    dictionary = texts;
    onChange = changed || onChange;
    current = initialLanguage();
    document.querySelectorAll(".lang-toggle").forEach((b) => b.addEventListener("click", toggle));
    apply();
  }

  return { init, t, has, set, clear };
})();
