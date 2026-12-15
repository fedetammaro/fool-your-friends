(function () {
  "use strict";

  // Admin page, separate from the game: players never download this code.
  // The password stays only in sessionStorage (forgotten when the tab closes) and travels
  // in the X-Admin-Password header, never in the URL.

  const PASSWORD_KEY = "fyf_admin_password";
  const API = "/api/admin/questions";

  /** Texts of the page, by language: see i18n.js. The keys "error.CODE" are the codes sent by the server. */
  const TEXTS = {
    it: {
      "language.switch": "English",
      "admin.disabled": "Pagina admin disattivata: imposta FYF_ADMIN_PASSWORD (almeno 12 caratteri) e riavvia.",
      "admin.password": "Password admin",
      "admin.enter": "Entra",
      "admin.passwordMissing": "Inserisci la password",
      "admin.bank": "Banca domande",
      "admin.logout": "Esci",
      "add.heading": "Aggiungi una domanda",
      "add.question": "Domanda",
      "add.questionHint": "(usa ___ per lo spazio vuoto)",
      "add.answer": "Risposta corretta",
      "add.button": "Aggiungi",
      "add.done": "Domanda aggiunta",
      "common.language": "Lingua",
      "upload.heading": "Carica un file",
      "upload.file": "File di testo UTF-8, una riga per domanda:",
      "upload.format": "domanda @@ risposta",
      "upload.comments": "(righe che iniziano con # ignorate)",
      "upload.language": "Lingua delle domande nel file",
      "upload.button": "Carica",
      "upload.missing": "Scegli un file",
      "upload.done": "{added} aggiunte · {duplicates} duplicate saltate",
      "upload.doneInvalid": "{added} aggiunte · {duplicates} duplicate saltate · {invalid} righe non valide ({lines})",
      "list.count": "Domande ({count})",
      "list.search": "Cerca nel testo",
      "list.searchExample": "es. vulcano",
      "list.all": "Tutte",
      "list.delete": "Elimina",
      "list.confirm": "Eliminare la domanda?\n\n{text}",
      "list.deleted": "Domanda eliminata",
      "list.previous": "Precedenti",
      "list.next": "Successive",
      "list.page": "Pagina {page} di {total}",
      "error.ADMIN_OFF": "Pagina admin disattivata",
      "error.ADMIN_PASSWORD_WRONG": "Password errata",
      "error.QUESTION_EMPTY": "Domanda e risposta non possono essere vuote",
      "error.QUESTION_TOO_LONG": "La domanda può avere al massimo 500 caratteri",
      "error.QUESTION_DUPLICATE": "Questa domanda esiste già",
      "error.QUESTION_NOT_FOUND": "Domanda non trovata",
      "error.FILE_NOT_UTF8": "Il file deve essere in UTF-8",
      "error.FILE_TOO_LARGE": "Il file supera 1 MB",
      "error.ANSWER_TOO_LONG": "La risposta può avere al massimo 200 caratteri",
      "error.LANGUAGE_REQUIRED": "Scegli la lingua delle domande",
      "error.INVALID_REQUEST": "Richiesta non valida",
      "error.INTERNAL": "Qualcosa è andato storto: controlla la connessione e riprova",
    },
    en: {
      "language.switch": "Italiano",
      "admin.disabled": "The admin page is off: set FYF_ADMIN_PASSWORD (at least 12 characters) and restart.",
      "admin.password": "Admin password",
      "admin.enter": "Log in",
      "admin.passwordMissing": "Enter the password",
      "admin.bank": "Question bank",
      "admin.logout": "Log out",
      "add.heading": "Add a question",
      "add.question": "Question",
      "add.questionHint": "(use ___ for the blank)",
      "add.answer": "Correct answer",
      "add.button": "Add",
      "add.done": "Question added",
      "common.language": "Language",
      "upload.heading": "Upload a file",
      "upload.file": "UTF-8 text file, one question per line:",
      "upload.format": "question @@ answer",
      "upload.comments": "(lines starting with # are ignored)",
      "upload.language": "Language of the questions in the file",
      "upload.button": "Upload",
      "upload.missing": "Choose a file",
      "upload.done": "{added} added · {duplicates} duplicates skipped",
      "upload.doneInvalid": "{added} added · {duplicates} duplicates skipped · {invalid} invalid lines ({lines})",
      "list.count": "Questions ({count})",
      "list.search": "Search the text",
      "list.searchExample": "e.g. volcano",
      "list.all": "All",
      "list.delete": "Delete",
      "list.confirm": "Delete this question?\n\n{text}",
      "list.deleted": "Question deleted",
      "list.previous": "Previous",
      "list.next": "Next",
      "list.page": "Page {page} of {total}",
      "error.ADMIN_OFF": "The admin page is off",
      "error.ADMIN_PASSWORD_WRONG": "Wrong password",
      "error.QUESTION_EMPTY": "The question and the answer can't be empty",
      "error.QUESTION_TOO_LONG": "The question can have at most 500 characters",
      "error.QUESTION_DUPLICATE": "This question already exists",
      "error.QUESTION_NOT_FOUND": "Question not found",
      "error.FILE_NOT_UTF8": "The file must be in UTF-8",
      "error.FILE_TOO_LARGE": "The file is larger than 1 MB",
      "error.ANSWER_TOO_LONG": "The answer can have at most 200 characters",
      "error.LANGUAGE_REQUIRED": "Choose the language of the questions",
      "error.INVALID_REQUEST": "Invalid request",
      "error.INTERNAL": "Something went wrong: check your connection and try again",
    },
  };

  let currentPage = 0;
  let totalPages = 0;
  let searchTimer = null;

  // ---------------------------------------------------------------------
  // Helpers
  // ---------------------------------------------------------------------

  function $(id) {
    return document.getElementById(id);
  }

  function showToast(key, isError) {
    const toast = $("toast");
    I18n.set(toast, key);
    toast.classList.toggle("is-error", !!isError);
    toast.hidden = false;
    clearTimeout(showToast._t);
    showToast._t = setTimeout(() => (toast.hidden = true), 3500);
  }

  function setFeedback(id, key, kind, values) {
    const el = $(id);
    if (key) {
      I18n.set(el, key, values);
    } else {
      I18n.clear(el);
    }
    el.className = "feedback" + (kind ? " is-" + kind : "");
  }

  /** Error carrying the server's code and the HTTP status. */
  class ApiError extends Error {
    constructor(status, code) {
      super(`HTTP ${status}`);
      this.status = status;
      this.code = code;
    }
  }

  /** Text for a failed request; without a known code (network down, server error) a generic one. */
  function errorKey(err) {
    const key = "error." + err.code;
    return I18n.has(key) ? key : "error.INTERNAL";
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
      throw new ApiError(res.status, body.code);
    }
    return body;
  }

  /** Admin off and 401 change the screen; other errors stay where they happened. */
  function handleAccessError(err) {
    if (err.code === "ADMIN_OFF") {
      showOnly("admin-disabled");
      return true;
    }
    if (err.status === 401) {
      const hadPassword = !!sessionStorage.getItem(PASSWORD_KEY);
      sessionStorage.removeItem(PASSWORD_KEY);
      showOnly("admin-login");
      setFeedback("admin-login-feedback", hadPassword ? errorKey(err) : null, "error");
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
    I18n.set($("admin-count"), "list.count", { count: data.totalItems });
    if (data.totalPages > 1) {
      I18n.set($("admin-page-info"), "list.page", { page: data.page + 1, total: data.totalPages });
    } else {
      I18n.clear($("admin-page-info"));
    }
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
      I18n.set(del, "list.delete");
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
        showToast(errorKey(err), true);
      }
    }
  }

  // ---------------------------------------------------------------------
  // Actions
  // ---------------------------------------------------------------------

  async function login() {
    const password = $("admin-password").value;
    if (!password) {
      setFeedback("admin-login-feedback", "admin.passwordMissing", "error");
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
      setFeedback("admin-login-feedback", null);
    } catch (err) {
      if (!handleAccessError(err)) {
        showOnly("admin-login");
        setFeedback("admin-login-feedback", errorKey(err), "error");
      }
    }
  }

  function logout() {
    sessionStorage.removeItem(PASSWORD_KEY);
    showOnly("admin-login");
    setFeedback("admin-login-feedback", null);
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
      setFeedback("admin-add-feedback", "add.done", "ok");
      currentPage = 0;
      await loadList();
    } catch (err) {
      if (!handleAccessError(err)) {
        setFeedback("admin-add-feedback", errorKey(err), "error");
      }
    }
  }

  async function uploadFile() {
    const file = $("admin-file").files[0];
    if (!file) {
      setFeedback("admin-upload-feedback", "upload.missing", "error");
      return;
    }
    const form = new FormData();
    form.append("file", file);
    form.append("language", $("admin-file-language").value);
    try {
      const r = await api("/upload", { method: "POST", body: form });
      const invalid = r.invalidLines.length;
      setFeedback("admin-upload-feedback", invalid ? "upload.doneInvalid" : "upload.done", invalid ? "error" : "ok",
        { added: r.added, duplicates: r.duplicates, invalid, lines: r.invalidLines.join(", ") });
      $("admin-file").value = "";
      currentPage = 0;
      await loadList();
    } catch (err) {
      if (!handleAccessError(err)) {
        setFeedback("admin-upload-feedback", errorKey(err), "error");
      }
    }
  }

  async function deleteQuestion(item) {
    if (!confirm(I18n.t("list.confirm", { text: item.text }))) {
      return;
    }
    try {
      await api(`/${item.id}`, { method: "DELETE" });
      showToast("list.deleted");
      // If it was the last one on the page, go back to the previous page.
      if ($("admin-list").children.length === 1 && currentPage > 0) {
        currentPage--;
      }
      await loadList();
    } catch (err) {
      if (!handleAccessError(err)) {
        showToast(errorKey(err), true);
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

  I18n.init(TEXTS);
  bindEvents();
  // Ask the API right away, even without a saved password: if the admin is off it says so
  // (404), otherwise show the login (401) or enter with the session's password.
  enter();
})();
