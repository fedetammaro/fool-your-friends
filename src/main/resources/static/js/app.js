(function () {
  "use strict";

  const STORAGE_KEY = "fyf_session";
  const AUTH_KEY = "fyf_auth";
  const SPECTATE_KEY = "fyf_spectator_code";

  /** @type {{code:string, playerId:string, playerName:string, isOwner:boolean, yourAnswerText:string|null}} */
  let session = { code: null, playerId: null, playerName: null, isOwner: false, yourAnswerText: null };

  /** @type {{token:string, username:string}} */
  let auth = { token: null, username: null };

  /** @type {{code:string, players:Array, answeredNames:Set, votedNames:Set, phaseKind:string|null}} */
  let spectator = { code: null, players: [], answeredNames: new Set(), votedNames: new Set(), phaseKind: null };

  /** Game code from ?join=CODE in the URL (spectator QR link), to be consumed after login/registration. */
  let pendingJoinCode = null;

  /** Name of each language, and how the voice reads a question in it. */
  const LANGUAGES = {
    it: { name: "Italiano", speech: "it-IT", voiceMissing: "Nessuna voce italiana su questo dispositivo", voiceOn: "Voce attivata!" },
    en: { name: "English", speech: "en-US", voiceMissing: "Nessuna voce inglese su questo dispositivo", voiceOn: "Voice on!" },
  };

  /** Language of the questions in the current game: the voice follows it. */
  let gameLanguage = "it";

  let stompClient = null;

  // ---------------------------------------------------------------------
  // Generic helpers
  // ---------------------------------------------------------------------

  function $(id) {
    return document.getElementById(id);
  }

  function showScreen(id) {
    document.querySelectorAll(".screen").forEach((el) => (el.hidden = el.id !== id));
    updateEndGameButton(id);
    // Only the creator can close the phase without waiting for whoever is missing.
    document.querySelectorAll(".owner-skip").forEach((b) => (b.hidden = !session.isOwner));
  }

  function updateEndGameButton(screenId) {
    const btn = $("btn-end-game");
    if (!btn) {
      return;
    }
    const gameScreens = screenId !== "screen-home" && screenId !== "screen-end"
      && screenId !== "screen-login" && screenId !== "screen-stats" && screenId !== "screen-spectator";
    btn.hidden = !(session.isOwner && gameScreens);
  }

  function showToast(message, isError) {
    const toast = $("toast");
    toast.textContent = message;
    toast.classList.toggle("is-error", !!isError);
    toast.hidden = false;
    clearTimeout(showToast._t);
    showToast._t = setTimeout(() => (toast.hidden = true), 3500);
  }

  function saveSession() {
    localStorage.setItem(STORAGE_KEY, JSON.stringify({
      code: session.code,
      playerId: session.playerId,
      playerName: session.playerName,
    }));
  }

  function clearSession() {
    localStorage.removeItem(STORAGE_KEY);
    session = { code: null, playerId: null, playerName: null, isOwner: false, yourAnswerText: null };
  }

  function saveAuth() {
    localStorage.setItem(AUTH_KEY, JSON.stringify({ token: auth.token, username: auth.username }));
  }

  function clearAuth() {
    localStorage.removeItem(AUTH_KEY);
    auth = { token: null, username: null };
  }

  function updateTopbar() {
    const topbar = $("topbar");
    if (!session.code) {
      topbar.hidden = true;
      return;
    }
    topbar.hidden = false;
    $("topbar-code").textContent = session.code;
  }

  function setRoundInfo(round, totalRounds, phase) {
    $("topbar-round").textContent = round ? `Round ${round}/${totalRounds} · fase ${phase}` : "";
  }

  async function api(method, path, body, token) {
    const headers = {};
    if (body) {
      headers["Content-Type"] = "application/json";
    }
    if (token) {
      // In a header, not in the URL: URLs end up in proxy logs.
      headers["X-Auth-Token"] = token;
    }
    const res = await fetch(path, {
      method,
      headers,
      body: body ? JSON.stringify(body) : undefined,
    });

    if (!res.ok) {
      let message = "Errore imprevisto";
      try {
        const err = await res.json();
        message = err.message || message;
      } catch (ignored) {
        // response without a JSON body
      }
      throw new Error(message);
    }

    if (res.status === 204) {
      return null;
    }
    const text = await res.text();
    return text ? JSON.parse(text) : null;
  }

  // ---------------------------------------------------------------------
  // WebSocket
  // ---------------------------------------------------------------------

  function connectWebSocket(code, handler) {
    const eventHandler = handler || handleGameEvent;

    if (stompClient) {
      try {
        stompClient.disconnect();
      } catch (ignored) {
        // already disconnected
      }
    }

    const socket = new SockJS("/ws");
    stompClient = Stomp.over(socket);
    stompClient.debug = null; // silence stomp.js's verbose console log

    stompClient.connect({}, () => {
      stompClient.subscribe(`/topic/games/${code}`, (message) => {
        const event = JSON.parse(message.body);
        eventHandler(event.type, event.payload);
      });
    });
  }

  function handleGameEvent(type, payload) {
    switch (type) {
      case "LOBBY_UPDATE":
        renderLobby(payload);
        break;
      case "ROUND_STARTED":
        renderRoundStarted(payload);
        speakQuestion(payload.questionText); // here and not in the render: a reconnection does not read the question again
        break;
      case "ANSWER_PROGRESS":
        renderAnswerProgress(payload);
        break;
      case "CHOICES_READY":
        renderChoicesReady(payload);
        break;
      case "VOTE_PROGRESS":
        renderVoteProgress(payload);
        break;
      case "ROUND_RESULTS":
        renderRoundResults(payload);
        break;
      case "GAME_END":
        renderGameEnd(payload);
        break;
      case "GAME_CANCELLED":
        showToast(payload.message || "Partita annullata", true);
        clearSession();
        updateTopbar();
        showScreen("screen-home");
        break;
      default:
        console.warn("Evento sconosciuto:", type, payload);
    }
  }

  // ---------------------------------------------------------------------
  // Voice: reads the question aloud at the start of a round.
  // New compared with the original bot (Telegram read nothing). It uses the browser's
  // speech synthesis, so there is no load on the server or the network.
  // Off by default and not remembered across page loads: browsers only let a page speak
  // after the user taps it, and the tap on the "Voce" button is exactly that.
  // ---------------------------------------------------------------------

  const VOICE_STYLES = [
    { pitch: 2, rate: 1.3 },   // squirrel
    { pitch: 0.3, rate: 0.8 }, // gloomy announcer
    { pitch: 1.7, rate: 0.7 }, // sing-song
    { pitch: 0.8, rate: 1.6 }, // infomercial
  ];

  let voiceOn = false;

  function gameVoice() {
    return speechSynthesis.getVoices().find((v) => v.lang.toLowerCase().startsWith(gameLanguage));
  }

  function speakQuestion(text) {
    if (!voiceOn) {
      return;
    }
    // Questions contain a blank "___": read like this it is more fun than "underscore".
    const utterance = new SpeechSynthesisUtterance(text.replace(/_{2,}/g, "biiip"));
    const style = VOICE_STYLES[Math.floor(Math.random() * VOICE_STYLES.length)];
    utterance.voice = gameVoice() || null;
    utterance.lang = LANGUAGES[gameLanguage].speech;
    utterance.pitch = style.pitch;
    utterance.rate = style.rate;
    speechSynthesis.cancel(); // a new question interrupts the old one
    speechSynthesis.speak(utterance);
  }

  function toggleVoice() {
    if (!voiceOn && !gameVoice()) {
      showToast(LANGUAGES[gameLanguage].voiceMissing, true);
      return;
    }
    voiceOn = !voiceOn;
    document.querySelectorAll(".voice-toggle").forEach((b) => {
      b.textContent = voiceOn ? "🔊 Voce" : "🔇 Voce";
      b.setAttribute("aria-pressed", String(voiceOn));
    });
    if (voiceOn) {
      speakQuestion(LANGUAGES[gameLanguage].voiceOn);
    } else {
      speechSynthesis.cancel();
    }
  }

  // ---------------------------------------------------------------------
  // Spectator mode: no account, no part in the rounds.
  // It reuses the players' WebSocket connection (connectWebSocket accepts a different
  // handler), but with its own event dispatch and its own rendering functions, designed
  // for a landscape/TV layout.
  // ---------------------------------------------------------------------

  function showSpectatorView(id) {
    document.querySelectorAll(".spectator-view").forEach((el) => (el.hidden = el.id !== id));
  }

  function setSpectatorRoundInfo(round, totalRounds, phase) {
    $("spectator-round").textContent = round ? `Round ${round}/${totalRounds} · fase ${phase}` : "";
  }

  async function enterSpectator(code, options) {
    const silent = options && options.silent;
    try {
      const snap = await api("GET", `/api/games/${code}/spectate`);
      spectator.code = code;
      spectator.answeredNames = new Set();
      spectator.votedNames = new Set();
      spectator.phaseKind = null;
      localStorage.setItem(SPECTATE_KEY, code);
      $("spectator-code").textContent = code;
      renderSpectatorQrCode(code);
      connectWebSocket(code, handleSpectatorEvent);
      renderSpectatorSnapshot(snap);
      showScreen("screen-spectator");
      return true;
    } catch (e) {
      localStorage.removeItem(SPECTATE_KEY);
      if (!silent) {
        showToast(e.message, true);
      }
      return false;
    }
  }

  /**
   * The QR points to this same page with ?join=CODE: if whoever scans it is
   * already logged in it takes them straight into the game, otherwise to
   * login/registration first (see how pendingJoinCode is handled below) and then
   * into the game, without having to type the code by hand.
   */
  /**
   * Version 1.0.3 of qrcode-generator (the one on cdnjs) does not support
   * typeNumber=0 for auto-detection — a feature only added in later versions of
   * the library. With 0 it builds an invalid matrix and fails with a cryptic
   * message ("can't access property length, r is undefined") instead of a
   * readable error. So an explicit, increasing type number is tried until the
   * data fits (the library throws a clean "code length overflow" when it does
   * not).
   */
  function buildQrCode(text) {
    for (let typeNumber = 1; typeNumber <= 40; typeNumber++) {
      try {
        const qr = qrcode(typeNumber, "M");
        qr.addData(text);
        qr.make();
        return qr;
      } catch (ignored) {
        // data too long for this type number, try the next one
      }
    }
    return null;
  }

  function renderSpectatorQrCode(code) {
    const container = $("spectator-qr");
    if (!container || typeof qrcode === "undefined") {
      return;
    }
    const url = `${window.location.origin}${window.location.pathname}?join=${code}`;
    const qr = buildQrCode(url);
    if (!qr) {
      return;
    }
    // createSvgTag(cellSize, margin) takes positional arguments: this version does not
    // support the {cellSize, margin} object signature yet.
    container.innerHTML = qr.createSvgTag(6, 2);
  }

  function exitSpectator() {
    localStorage.removeItem(SPECTATE_KEY);
    spectator = { code: null, players: [], answeredNames: new Set(), votedNames: new Set(), phaseKind: null };
    if (stompClient) {
      try {
        stompClient.disconnect();
      } catch (ignored) {
        // already disconnected
      }
    }
    showScreen("screen-login");
  }

  function handleSpectatorEvent(type, payload) {
    switch (type) {
      case "LOBBY_UPDATE":
        spectator.players = payload.players;
        renderSpectatorLobby(payload);
        break;
      case "ROUND_STARTED":
        spectator.answeredNames = new Set();
        spectator.votedNames = new Set();
        spectator.phaseKind = "answers";
        setSpectatorRoundInfo(payload.round, payload.totalRounds, payload.phase);
        renderSpectatorRoundBanner(payload);
        speakQuestion(payload.questionText);
        $("spectator-choices").innerHTML = "";
        renderSpectatorRoster();
        showSpectatorView("spectator-round-view");
        break;
      case "ANSWER_PROGRESS":
        spectator.answeredNames = new Set(payload.answeredNames);
        renderSpectatorRoster();
        break;
      case "CHOICES_READY":
        spectator.phaseKind = "choices";
        spectator.votedNames = new Set();
        $("spectator-instruction").textContent = "In attesa dei voti...";
        renderSpectatorChoices(payload);
        renderSpectatorRoster();
        break;
      case "VOTE_PROGRESS":
        spectator.votedNames = new Set(payload.votedNames);
        renderSpectatorRoster();
        break;
      case "ROUND_RESULTS":
        renderSpectatorResults(payload);
        showSpectatorView("spectator-results-view");
        break;
      case "GAME_END":
        renderSpectatorEnd(payload);
        showSpectatorView("spectator-end-view");
        break;
      case "GAME_CANCELLED":
        showToast(payload.message || "Partita annullata", true);
        exitSpectator();
        break;
      default:
        console.warn("Evento sconosciuto:", type, payload);
    }
  }

  function renderSpectatorSnapshot(snap) {
    gameLanguage = snap.lobby.language;
    spectator.players = snap.lobby.players;
    setSpectatorRoundInfo(snap.round, snap.totalRounds, snap.phase);

    switch (snap.status) {
      case "JOINING":
        renderSpectatorLobby(snap.lobby);
        break;
      case "AWAIT_ANSWERS":
        spectator.phaseKind = "answers";
        spectator.answeredNames = new Set(snap.answerProgress ? snap.answerProgress.answeredNames : []);
        $("spectator-phase-banner").textContent = "";
        $("spectator-question").textContent = snap.questionText;
        $("spectator-instruction").textContent = "I giocatori stanno scrivendo la loro bugia...";
        $("spectator-choices").innerHTML = "";
        renderSpectatorRoster();
        showSpectatorView("spectator-round-view");
        break;
      case "AWAIT_CHOICES":
        spectator.phaseKind = "choices";
        spectator.votedNames = new Set(snap.voteProgress ? snap.voteProgress.votedNames : []);
        $("spectator-phase-banner").textContent = "";
        $("spectator-question").textContent = snap.questionText;
        $("spectator-instruction").textContent = "In attesa dei voti...";
        if (snap.choices) {
          renderSpectatorChoices(snap.choices);
        }
        renderSpectatorRoster();
        showSpectatorView("spectator-round-view");
        break;
      case "RESULTS":
        renderSpectatorResults(snap.lastResults);
        showSpectatorView("spectator-results-view");
        break;
      case "END":
        renderSpectatorEnd(snap.gameEnd);
        showSpectatorView("spectator-end-view");
        break;
      default:
        renderSpectatorLobby(snap.lobby);
    }
  }

  function renderSpectatorLobby(lobby) {
    $("spectator-language").textContent = `Domande in: ${LANGUAGES[lobby.language].name}`;
    spectator.players = lobby.players;
    const ul = $("spectator-lobby-players");
    ul.innerHTML = "";
    lobby.players.forEach((p) => {
      const li = document.createElement("li");
      li.className = "roster-pill";
      li.textContent = p.name + (p.name === lobby.ownerName ? " · creatore" : "");
      ul.appendChild(li);
    });
    showSpectatorView("spectator-lobby");
  }

  function renderSpectatorRoundBanner(dto) {
    $("spectator-phase-banner").textContent = dto.newPhase
      ? `Nuova fase ${dto.phase}! Verità: ${dto.truthPoints} punti · Bugie: ${dto.liePoints} punti`
      : `Verità: ${dto.truthPoints} punti · Bugie: ${dto.liePoints} punti`;
    $("spectator-question").textContent = dto.questionText;
    $("spectator-instruction").textContent = "I giocatori stanno scrivendo la loro bugia...";
  }

  function renderSpectatorRoster() {
    const ul = $("spectator-roster");
    ul.innerHTML = "";
    const doneSet = spectator.phaseKind === "choices" ? spectator.votedNames : spectator.answeredNames;
    (spectator.players || []).forEach((p) => {
      const li = document.createElement("li");
      li.className = "roster-pill" + (doneSet.has(p.name) ? " is-done" : "");
      li.textContent = p.name;
      ul.appendChild(li);
    });
  }

  /**
   * Shows all the answers (truth + lies) shuffled during the vote, without ever
   * knowing or showing who wrote them — the same payload the players get to fill
   * their voting buttons (see ChoiceOptionDto).
   */
  function renderSpectatorChoices(dto) {
    const ul = $("spectator-choices");
    ul.innerHTML = "";
    dto.options.forEach((option) => {
      const li = document.createElement("li");
      li.textContent = option.text;
      ul.appendChild(li);
    });
  }

  function renderSpectatorResults(dto) {
    $("spectator-results-correct").textContent = dto.correctAnswer;

    const list = $("spectator-results-list");
    list.innerHTML = "";
    dto.entries.forEach((entry) => {
      const li = document.createElement("li");
      if (entry.guessedCorrectly) {
        li.className = "correct";
        li.textContent = `${entry.voterName} ha indovinato la verità (+${entry.pointsAwarded})`;
      } else {
        li.className = "fooled";
        li.textContent = `${entry.voterName} è cascato/a nella bugia di ${entry.deceivedByName} ("${entry.chosenText}") · +${entry.pointsAwarded} a ${entry.deceivedByName}`;
      }
      list.appendChild(li);
    });

    renderStandings("spectator-results-standings", dto.standings);
  }

  function renderSpectatorEnd(dto) {
    renderStandings("spectator-end-standings", dto.finalStandings);
    $("spectator-end-detective").textContent = dto.bestDetective;
    $("spectator-end-liar").textContent = dto.bestLiar;
    $("spectator-end-gullible").textContent = dto.mostGullible;
  }

  // ---------------------------------------------------------------------
  // Rendering by phase
  // ---------------------------------------------------------------------

  function renderLobby(lobby) {
    session.code = lobby.code;
    gameLanguage = lobby.language;
    $("lobby-language").textContent = `Domande in: ${LANGUAGES[lobby.language].name}`;
    updateTopbar();

    $("lobby-code").textContent = lobby.code;

    const list = $("lobby-players");
    list.innerHTML = "";
    lobby.players.forEach((p) => {
      const li = document.createElement("li");
      li.textContent = p.name;
      if (p.name === lobby.ownerName) {
        li.classList.add("is-owner");
      }
      list.appendChild(li);
    });

    session.isOwner = lobby.ownerName === session.playerName;
    $("btn-start").hidden = !session.isOwner;
    $("lobby-wait-msg").hidden = session.isOwner;

    showScreen("screen-lobby");
  }

  function renderRoundStarted(dto) {
    session.yourAnswerText = null;
    setRoundInfo(dto.round, dto.totalRounds, dto.phase);

    $("answer-phase-banner").textContent = dto.newPhase
      ? `Nuova fase ${dto.phase}! Verità: ${dto.truthPoints} punti · Bugie: ${dto.liePoints} punti`
      : `Verità: ${dto.truthPoints} punti · Bugie: ${dto.liePoints} punti`;
    $("answer-question").textContent = dto.questionText;
    $("answer-input").value = "";
    $("answer-feedback").textContent = "";
    $("answer-feedback").className = "feedback";
    $("answer-progress").textContent = "";

    showScreen("screen-answer");
  }

  function renderAnswerProgress(dto) {
    $("answer-progress").textContent = `Hanno risposto ${dto.answered}/${dto.total}: ${dto.answeredNames.join(", ")}`;
  }

  function renderChoicesReady(dto) {
    $("vote-phase-banner").textContent = $("answer-phase-banner").textContent;
    $("vote-question").textContent = $("answer-question").textContent;
    $("vote-progress").textContent = "";

    const list = $("vote-options");
    list.innerHTML = "";

    dto.options.forEach((option) => {
      const li = document.createElement("li");
      li.textContent = option.text;
      li.dataset.index = String(option.index);

      const isOwn = session.yourAnswerText &&
        option.text.trim().toLowerCase() === session.yourAnswerText.trim().toLowerCase();
      if (isOwn) {
        li.classList.add("is-own");
      } else {
        li.addEventListener("click", () => submitChoice(option.index, li));
      }

      list.appendChild(li);
    });

    showScreen("screen-vote");
  }

  function renderVoteProgress(dto) {
    $("vote-progress").textContent = `Hanno votato ${dto.voted}/${dto.total}`;
  }

  function renderRoundResults(dto) {
    $("results-correct").textContent = dto.correctAnswer;

    const list = $("results-list");
    list.innerHTML = "";
    dto.entries.forEach((entry) => {
      const li = document.createElement("li");
      if (entry.guessedCorrectly) {
        li.className = "correct";
        li.textContent = `${entry.voterName} ha indovinato la verità (+${entry.pointsAwarded} a lui/lei)`;
      } else {
        li.className = "fooled";
        li.textContent = `${entry.voterName} è cascato/a nella bugia di ${entry.deceivedByName} ("${entry.chosenText}") · +${entry.pointsAwarded} a ${entry.deceivedByName}`;
      }
      list.appendChild(li);
    });

    renderStandings("results-standings", dto.standings);

    $("btn-next-round").hidden = !session.isOwner;
    $("results-wait-msg").hidden = session.isOwner;

    showScreen("screen-results");
  }

  function renderStandings(elementId, standings) {
    const ol = $(elementId);
    ol.innerHTML = "";
    [...standings]
      .sort((a, b) => b.score - a.score)
      .forEach((s) => {
        const li = document.createElement("li");
        // textContent, not innerHTML: usernames are free text (stored XSS otherwise)
        for (const value of [s.name, s.score]) {
          const span = document.createElement("span");
          span.textContent = value;
          li.appendChild(span);
        }
        ol.appendChild(li);
      });
  }

  function renderGameEnd(dto) {
    renderStandings("end-standings", dto.finalStandings);
    $("end-detective").textContent = dto.bestDetective;
    $("end-liar").textContent = dto.bestLiar;
    $("end-gullible").textContent = dto.mostGullible;

    const stats = dto.personalStatsByPlayerId[session.playerId];
    const box = $("end-personal-stats");
    box.innerHTML = "";

    if (stats) {
      const fooledEntries = Object.entries(stats.fooledOthers);
      const fooledByEntries = Object.entries(stats.fooledByOthers);

      const title1 = document.createElement("p");
      title1.innerHTML = "<strong>Chi hai ingannato di più:</strong>";
      box.appendChild(title1);
      appendStatLines(box, fooledEntries, "Nessuno per ora!");

      const title2 = document.createElement("p");
      title2.innerHTML = "<strong>A chi hai creduto di più:</strong>";
      box.appendChild(title2);
      appendStatLines(box, fooledByEntries, "Non ti sei fatto/a fregare!");
    }

    showScreen("screen-end");
  }

  function appendStatLines(container, entries, emptyMessage) {
    if (entries.length === 0) {
      const p = document.createElement("p");
      p.className = "hint";
      p.textContent = emptyMessage;
      container.appendChild(p);
      return;
    }
    entries
      .sort((a, b) => b[1] - a[1])
      .forEach(([name, count]) => {
        const p = document.createElement("p");
        p.className = "hint";
        p.textContent = `${name} — ${count}`;
        container.appendChild(p);
      });
  }

  // ---------------------------------------------------------------------
  // User actions
  // ---------------------------------------------------------------------

  async function createGame() {
    const language = $("home-language").value;
    const feedback = $("home-feedback");
    feedback.textContent = "";
    try {
      const res = await api("POST", "/api/games", { token: auth.token, language });
      session.code = res.code;
      session.playerId = res.playerId;
      session.playerName = res.playerName;
      session.isOwner = true;
      saveSession();
      updateTopbar();
      connectWebSocket(res.code);
      renderLobby({ code: res.code, players: [{ name: res.playerName }], ownerName: res.playerName, language });
    } catch (e) {
      feedback.textContent = e.message;
      feedback.className = "feedback is-error";
    }
  }

  async function joinGame(codeOverride) {
    const code = (codeOverride || $("home-code").value.trim()).toUpperCase();
    if (!code) {
      showToast("Inserisci il codice partita", true);
      return false;
    }
    try {
      const res = await api("POST", `/api/games/${code}/join`, { token: auth.token });
      session.code = code;
      session.playerId = res.playerId;
      session.playerName = res.playerName;
      session.isOwner = res.lobby.ownerName === res.playerName;
      saveSession();
      updateTopbar();
      connectWebSocket(code);
      renderLobby(res.lobby);
      return true;
    } catch (e) {
      showToast(e.message, true);
      return false;
    }
  }

  async function startGame() {
    try {
      await api("POST", `/api/games/${session.code}/start`, { playerId: session.playerId });
    } catch (e) {
      showToast(e.message, true);
    }
  }

  async function cancelGame() {
    if (!confirm("Annullare la partita per tutti?")) {
      return;
    }
    try {
      await api("POST", `/api/games/${session.code}/cancel`, { playerId: session.playerId });
    } catch (e) {
      showToast(e.message, true);
    }
  }

  async function submitAnswer() {
    const text = $("answer-input").value.trim();
    if (!text) {
      return;
    }
    // Set before the request: if this is the last answer, CHOICES_READY can
    // arrive over WebSocket before the REST response, and renderChoicesReady
    // needs it to mark (and disable) the player's own option.
    const previous = session.yourAnswerText;
    session.yourAnswerText = text;
    try {
      const res = await api("POST", `/api/games/${session.code}/answer`, { playerId: session.playerId, text });
      const feedback = $("answer-feedback");
      feedback.textContent = res.message;
      if (res.type === "NEW" || res.type === "EDIT") {
        feedback.className = "feedback is-ok";
      } else {
        feedback.className = "feedback is-error";
        session.yourAnswerText = previous;
      }
    } catch (e) {
      session.yourAnswerText = previous;
      showToast(e.message, true);
    }
  }

  async function submitChoice(index, listItem) {
    try {
      document.querySelectorAll("#vote-options li").forEach((li) => li.classList.remove("is-selected"));
      listItem.classList.add("is-selected");
      await api("POST", `/api/games/${session.code}/choice`, { playerId: session.playerId, index });
    } catch (e) {
      showToast(e.message, true);
    }
  }

  async function skipWaiting() {
    try {
      await api("POST", `/api/games/${session.code}/skip`, { playerId: session.playerId });
    } catch (e) {
      showToast(e.message, true);
    }
  }

  async function nextRound() {
    try {
      await api("POST", `/api/games/${session.code}/next`, { playerId: session.playerId });
    } catch (e) {
      showToast(e.message, true);
    }
  }

  function backToHome() {
    clearSession();
    updateTopbar();
    if (stompClient) {
      try {
        stompClient.disconnect();
      } catch (ignored) {
        // already disconnected
      }
    }
    showScreen("screen-home");
  }

  function showHome() {
    $("home-username").textContent = auth.username;
    showScreen("screen-home");
  }

  async function loadStats() {
    try {
      const stats = await api("GET", "/api/auth/stats", null, auth.token);
      renderStats(stats);
      showScreen("screen-stats");
    } catch (e) {
      showToast(e.message, true);
    }
  }

  function renderStats(s) {
    $("stat-games").textContent = s.gamesPlayed;
    $("stat-victories").textContent = s.victories;
    $("stat-winrate").textContent = `${s.winRatePercent}%`;
    $("stat-correct").textContent = s.correctAnswers;
    $("stat-total-points").textContent = s.totalPointsScored;
    $("stat-avg-points").textContent = s.averagePointsPerGame;
    $("stat-best-score").textContent = s.bestGameScore;
    $("stat-questions-seen").textContent = `${s.questionsSeenCount}/${s.totalQuestionsInBank}`;

    $("stat-most-fooled").textContent = s.mostFooledOpponent
      ? `Chi hai ingannato di più: ${s.mostFooledOpponent} (${s.mostFooledOpponentCount} volte)`
      : "Non hai ancora ingannato nessuno!";
    $("stat-most-believer").textContent = s.mostBelievedLiar
      ? `A chi hai creduto di più: ${s.mostBelievedLiar} (${s.mostBelievedLiarCount} volte)`
      : "Non ti sei ancora fatto/a fregare!";
    $("stat-total-fooled").textContent = `Totale volte in cui hai ingannato qualcuno: ${s.totalTimesFooledOthers}`;
    $("stat-total-believed").textContent = `Totale volte in cui sei cascato/a in una bugia: ${s.totalTimesBelievedLies}`;
    $("stat-last-played").textContent = s.lastPlayedAt
      ? `Ultima partita: ${new Date(s.lastPlayedAt).toLocaleString("it-IT")}`
      : "Non hai ancora giocato nessuna partita";
  }

  async function login() {
    await authenticate("/api/auth/login");
  }

  async function register() {
    await authenticate("/api/auth/register");
  }

  async function authenticate(path) {
    const username = $("login-username").value.trim();
    const password = $("login-password").value;
    const feedback = $("login-feedback");

    if (!username || !password) {
      feedback.textContent = "Inserisci nome utente e password";
      feedback.className = "feedback is-error";
      return;
    }

    try {
      const res = await api("POST", path, { username, password });
      auth.token = res.token;
      auth.username = res.username;
      saveAuth();
      feedback.textContent = "";
      $("login-password").value = "";
      await afterAuthResume();
    } catch (e) {
      feedback.textContent = e.message;
      feedback.className = "feedback is-error";
    }
  }

  function logout() {
    clearAuth();
    clearSession();
    updateTopbar();
    if (stompClient) {
      try {
        stompClient.disconnect();
      } catch (ignored) {
        // already disconnected
      }
    }
    showScreen("screen-login");
  }

  // ---------------------------------------------------------------------
  // Reconnection from localStorage
  // ---------------------------------------------------------------------

  async function tryResumeSession() {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) {
      showHome();
      return;
    }

    const stored = JSON.parse(raw);
    session.code = stored.code;
    session.playerId = stored.playerId;
    session.playerName = stored.playerName;

    try {
      const snap = await api("GET", `/api/games/${session.code}/state?playerId=${encodeURIComponent(session.playerId)}`);
      session.isOwner = snap.isOwner;
      gameLanguage = snap.lobby.language;
      updateTopbar();
      setRoundInfo(snap.round, snap.totalRounds, snap.phase);
      connectWebSocket(session.code);

      switch (snap.status) {
        case "JOINING":
          renderLobby(snap.lobby);
          break;
        case "AWAIT_ANSWERS":
          renderRoundStarted({
            round: snap.round, totalRounds: snap.totalRounds, phase: snap.phase,
            truthPoints: 0, liePoints: 0, questionText: snap.questionText, newPhase: false,
          });
          if (snap.yourAnswerText) {
            $("answer-input").value = snap.yourAnswerText;
            session.yourAnswerText = snap.yourAnswerText;
          }
          if (snap.answerProgress) {
            renderAnswerProgress(snap.answerProgress);
          }
          break;
        case "AWAIT_CHOICES":
          session.yourAnswerText = snap.yourAnswerText;
          $("answer-question").textContent = snap.questionText;
          $("answer-phase-banner").textContent = "";
          renderChoicesReady(snap.choices);
          if (snap.voteProgress) {
            renderVoteProgress(snap.voteProgress);
          }
          break;
        case "RESULTS":
          renderRoundResults(snap.lastResults);
          break;
        case "END":
          renderGameEnd(snap.gameEnd);
          break;
        default:
          showHome();
      }
    } catch (e) {
      // The game no longer exists (finished, cancelled, or never existed): start over.
      clearSession();
      showHome();
    }
  }

  // ---------------------------------------------------------------------
  // Bootstrap
  // ---------------------------------------------------------------------

  function bindEvents() {
    $("home-language").value = navigator.language.toLowerCase().startsWith("it") ? "it" : "en";

    $("btn-login").addEventListener("click", login);
    $("btn-register").addEventListener("click", register);
    $("btn-logout").addEventListener("click", logout);
    $("btn-stats").addEventListener("click", loadStats);
    $("btn-stats-back").addEventListener("click", showHome);
    $("btn-create").addEventListener("click", createGame);
    $("btn-join").addEventListener("click", () => joinGame());
    $("btn-start").addEventListener("click", startGame);
    $("btn-end-game").addEventListener("click", cancelGame);
    $("btn-submit-answer").addEventListener("click", submitAnswer);
    $("btn-next-round").addEventListener("click", nextRound);
    $("btn-skip-answers").addEventListener("click", skipWaiting);
    $("btn-skip-votes").addEventListener("click", skipWaiting);
    $("btn-back-home").addEventListener("click", backToHome);

    $("answer-input").addEventListener("keydown", (e) => {
      if (e.key === "Enter") submitAnswer();
    });
    $("home-code").addEventListener("input", (e) => {
      e.target.value = e.target.value.toUpperCase();
    });
    $("login-password").addEventListener("keydown", (e) => {
      if (e.key === "Enter") login();
    });

    $("btn-show-spectate").addEventListener("click", () => {
      $("spectate-box").hidden = !$("spectate-box").hidden;
    });
    $("btn-spectate").addEventListener("click", () => {
      const code = $("spectate-code").value.trim().toUpperCase();
      if (!code) {
        showToast("Inserisci il codice partita", true);
        return;
      }
      enterSpectator(code);
    });
    $("spectate-code").addEventListener("input", (e) => {
      e.target.value = e.target.value.toUpperCase();
    });
    $("btn-spectator-exit").addEventListener("click", exitSpectator);

    document.querySelectorAll(".voice-toggle").forEach((b) => {
      if ("speechSynthesis" in window) {
        b.addEventListener("click", toggleVoice);
      } else {
        b.hidden = true;
      }
    });
    if ("speechSynthesis" in window) {
      speechSynthesis.getVoices(); // in Chrome this starts loading the voices, which arrive asynchronously
    }
  }

  /**
   * After a successful login/registration, or after checking an already saved
   * token: if there is a pending game code (from ?join=CODE, typically by
   * scanning the QR on the spectator screen) join that game directly, otherwise
   * resume the normal game session (or go to the home screen).
   */
  async function afterAuthResume() {
    if (pendingJoinCode) {
      const code = pendingJoinCode;
      pendingJoinCode = null;
      const joined = await joinGame(code);
      if (!joined) {
        showHome();
      }
      return;
    }
    await tryResumeSession();
  }

  function extractJoinCodeFromUrl() {
    const params = new URLSearchParams(window.location.search);
    const code = params.get("join");
    if (!code) {
      return null;
    }
    const url = new URL(window.location.href);
    url.searchParams.delete("join");
    window.history.replaceState({}, "", url);
    return code.toUpperCase();
  }

  async function checkAuthAndBoot() {
    const raw = localStorage.getItem(AUTH_KEY);
    if (!raw) {
      showScreen("screen-login");
      if (pendingJoinCode) {
        $("login-feedback").textContent = `Accedi o registrati per unirti alla partita ${pendingJoinCode}`;
      }
      return;
    }

    const stored = JSON.parse(raw);
    try {
      const res = await api("GET", "/api/auth/me", null, stored.token);
      auth.token = res.token;
      auth.username = res.username;
      await afterAuthResume();
    } catch (e) {
      // Token no longer valid: back to the login.
      clearAuth();
      showScreen("screen-login");
      if (pendingJoinCode) {
        $("login-feedback").textContent = `Accedi o registrati per unirti alla partita ${pendingJoinCode}`;
      }
    }
  }

  /**
   * If the URL carries a ?join=CODE (from the spectator QR) it takes priority,
   * skipping any resume of the spectator mode: whoever scans the QR wants to
   * play, not watch. Otherwise, if the browser has a saved spectator code,
   * resume from there (meant for a monitor/TV that always stays on the same
   * page) — spectator mode does not need an account, so it takes priority over
   * any login saved in the same browser.
   */
  async function boot() {
    pendingJoinCode = extractJoinCodeFromUrl();

    if (pendingJoinCode) {
      await checkAuthAndBoot();
      return;
    }

    const spectatorCode = localStorage.getItem(SPECTATE_KEY);
    if (spectatorCode) {
      const resumed = await enterSpectator(spectatorCode, { silent: true });
      if (resumed) {
        return;
      }
    }
    await checkAuthAndBoot();
  }

  document.addEventListener("DOMContentLoaded", () => {
    bindEvents();
    boot();
  });
})();
