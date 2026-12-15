(function () {
  "use strict";

  // Admin page, separate from the game: players never download this code.
  // The password stays only in sessionStorage (forgotten when the tab closes) and travels
  // in the X-Admin-Password header, never in the URL.

  const PASSWORD_KEY = "fyf_admin_password";
  const API = "/api/admin/questions";

  let currentPage = 0;
  let totalPages = 0;
  let searchTimer = null;

  // ---------------------------------------------------------------------
  // Helpers
  // ---------------------------------------------------------------------

  function $(id) {
    return document.getElementById(id);
  }

  function showToast(message, isError) {
    const toast = $("toast");
    toast.textContent = message;
    toast.classList.toggle("is-error", !!isError);
    toast.hidden = false;
    clearTimeout(showToast._t);
    showToast._t = setTimeout(() => (toast.hidden = true), 3500);
  }

  function setFeedback(id, message, kind) {
    const el = $(id);
    el.textContent = message;
    el.className = "feedback" + (kind ? " is-" + kind : "");
  }

  /** Error carrying the HTTP status, to tell admin off (404) from wrong password (401). */
  class ApiError extends Error {
    constructor(status, message) {
      super(message);
      this.status = status;
    }
  }

  async function api(path, options) {
    const headers = Object.assign({ "X-Admin-Password": sessionStorage.getItem(PASSWORD_KEY) || "" },
      (options && options.headers) || {});
    const res = await fetch(API + path, Object.assign({}, options, { headers }));
    if (res.status === 204) {
      return null;
    }
    const body = await res.json().catch(() => ({}));
    if (!res.ok) {
      throw new ApiError(res.status, body.message || `Errore ${res.status}`);
    }
    return body;
  }

  /** 404 for admin off and 401 change the screen; other errors stay where they happened. */
  function handleAccessError(err) {
    if (err.status === 404 && err.message === "Pagina non trovata") {
      showOnly("admin-disabled");
      return true;
    }
    if (err.status === 401) {
      const hadPassword = !!sessionStorage.getItem(PASSWORD_KEY);
      sessionStorage.removeItem(PASSWORD_KEY);
      showOnly("admin-login");
      setFeedback("admin-login-feedback", hadPassword ? "Password errata" : "", hadPassword ? "error" : "");
      return true;
    }
    return false;
  }

  function showOnly(id) {
    ["admin-disabled", "admin-login", "admin-main"].forEach((s) => ($(s).hidden = s !== id));
  }

  // ---------------------------------------------------------------------
  // List, search, pages
  // ---------------------------------------------------------------------

  async function loadList() {
    const q = encodeURIComponent($("admin-search").value.trim());
    const language = $("admin-filter-language").value;
    const data = await api(`?q=${q}&page=${currentPage}` + (language ? `&language=${language}` : ""));
    totalPages = data.totalPages;
    $("admin-count").textContent = `Domande (${data.totalItems})`;
    $("admin-page-info").textContent = data.totalPages > 1 ? `Pagina ${data.page + 1} di ${data.totalPages}` : "";
    $("btn-admin-prev").disabled = data.page <= 0;
    $("btn-admin-next").disabled = data.page >= data.totalPages - 1;

    const list = $("admin-list");
    list.innerHTML = "";
    data.items.forEach((item) => {
      const li = document.createElement("li");
      const text = document.createElement("div");
      const question = document.createElement("div");
      question.textContent = item.text;
      const answer = document.createElement("div");
      answer.className = "admin-answer";
      answer.textContent = `→ ${item.correctAnswer} · ${item.language.toUpperCase()}`;
      text.append(question, answer);

      const del = document.createElement("button");
      del.className = "link-btn admin-delete";
      del.textContent = "Elimina";
      del.addEventListener("click", () => deleteQuestion(item));

      li.append(text, del);
      list.appendChild(li);
    });
  }

  async function refreshList() {
    try {
      await loadList();
    } catch (err) {
      if (!handleAccessError(err)) {
        showToast(err.message, true);
      }
    }
  }

  // ---------------------------------------------------------------------
  // Actions
  // ---------------------------------------------------------------------

  async function login() {
    const password = $("admin-password").value;
    if (!password) {
      setFeedback("admin-login-feedback", "Inserisci la password", "error");
      return;
    }
    sessionStorage.setItem(PASSWORD_KEY, password);
    $("admin-password").value = "";
    await enter();
  }

  async function enter() {
    try {
      currentPage = 0;
      await loadList();
      showOnly("admin-main");
      setFeedback("admin-login-feedback", "");
    } catch (err) {
      if (!handleAccessError(err)) {
        showOnly("admin-login");
        setFeedback("admin-login-feedback", err.message, "error");
      }
    }
  }

  function logout() {
    sessionStorage.removeItem(PASSWORD_KEY);
    showOnly("admin-login");
    setFeedback("admin-login-feedback", "");
  }

  async function addQuestion() {
    try {
      await api("", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          text: $("admin-question").value,
          correctAnswer: $("admin-answer").value,
          language: $("admin-language").value,
        }),
      });
      $("admin-question").value = "";
      $("admin-answer").value = "";
      setFeedback("admin-add-feedback", "Domanda aggiunta", "ok");
      currentPage = 0;
      await loadList();
    } catch (err) {
      if (!handleAccessError(err)) {
        setFeedback("admin-add-feedback", err.message, "error");
      }
    }
  }

  async function uploadFile() {
    const file = $("admin-file").files[0];
    if (!file) {
      setFeedback("admin-upload-feedback", "Scegli un file", "error");
      return;
    }
    const form = new FormData();
    form.append("file", file);
    form.append("language", $("admin-file-language").value);
    try {
      const r = await api("/upload", { method: "POST", body: form });
      let message = `${r.added} aggiunte · ${r.duplicates} duplicate saltate`;
      if (r.invalidLines.length) {
        message += ` · ${r.invalidLines.length} righe non valide (${r.invalidLines.join(", ")})`;
      }
      setFeedback("admin-upload-feedback", message, r.invalidLines.length ? "error" : "ok");
      $("admin-file").value = "";
      currentPage = 0;
      await loadList();
    } catch (err) {
      if (!handleAccessError(err)) {
        setFeedback("admin-upload-feedback", err.message, "error");
      }
    }
  }

  async function deleteQuestion(item) {
    if (!confirm(`Eliminare la domanda?\n\n${item.text}`)) {
      return;
    }
    try {
      await api(`/${item.id}`, { method: "DELETE" });
      showToast("Domanda eliminata");
      // If it was the last one on the page, go back to the previous page.
      if ($("admin-list").children.length === 1 && currentPage > 0) {
        currentPage--;
      }
      await loadList();
    } catch (err) {
      if (!handleAccessError(err)) {
        showToast(err.message, true);
      }
    }
  }

  // ---------------------------------------------------------------------
  // Bootstrap
  // ---------------------------------------------------------------------

  function bindEvents() {
    $("btn-admin-login").addEventListener("click", login);
    $("admin-password").addEventListener("keydown", (e) => {
      if (e.key === "Enter") login();
    });
    $("btn-admin-logout").addEventListener("click", logout);
    $("btn-admin-add").addEventListener("click", addQuestion);
    $("btn-admin-upload").addEventListener("click", uploadFile);
    $("btn-admin-prev").addEventListener("click", () => {
      currentPage = Math.max(0, currentPage - 1);
      refreshList();
    });
    $("btn-admin-next").addEventListener("click", () => {
      currentPage = Math.min(totalPages - 1, currentPage + 1);
      refreshList();
    });
    $("admin-filter-language").addEventListener("change", () => {
      currentPage = 0;
      refreshList();
    });
    $("admin-search").addEventListener("input", () => {
      clearTimeout(searchTimer);
      searchTimer = setTimeout(() => {
        currentPage = 0;
        refreshList();
      }, 300);
    });
  }

  bindEvents();
  // Ask the API right away, even without a saved password: if the admin is off it says so
  // (404), otherwise show the login (401) or enter with the session's password.
  enter();
})();
