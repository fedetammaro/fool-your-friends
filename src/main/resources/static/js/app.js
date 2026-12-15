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
    it: { name: "Italiano", speech: "it-IT", voiceOn: "Voce attivata!" },
    en: { name: "English", speech: "en-US", voiceOn: "Voice on!" },
  };

  /** Language of the questions in the current game: the voice follows it. */
  let gameLanguage = "it";

  /** Until a game language is chosen by hand, the home screen proposes the language of the screens. */
  let gameLanguagePicked = false;

  /** Texts of the screens, by language: see i18n.js. The keys "error.CODE" are the codes sent by the server. */
  const TEXTS = {
    it: {
      "language.switch": "English",
      "voice.title": "Leggi le domande ad alta voce",
      "voice.off": "🔇 Voce",
      "voice.on": "🔊 Voce",
      "voice.missing.it": "Nessuna voce italiana su questo dispositivo",
      "voice.missing.en": "Nessuna voce inglese su questo dispositivo",
      "common.gameCode": "Codice partita",
      "common.exit": "Esci",
      "common.backHome": "Torna alla home",
      "common.standings": "Classifica",
      "common.gameOver": "Partita finita!",
      "common.skip": "Vai avanti senza aspettare",
      "common.questionsIn": "Domande in: {language}",
      "login.tagline": "Accedi o registrati: serve per non farti ricapitare le domande che hai già visto.",
      "login.username": "Nome utente",
      "login.password": "Password",
      "login.login": "Accedi",
      "login.register": "Registrati",
      "login.missing": "Inserisci nome utente e password",
      "login.toJoin": "Accedi o registrati per unirti alla partita {code}",
      "spectate.show": "Guarda una partita come spettatore",
      "spectate.enter": "Entra come spettatore",
      "home.hello": "Ciao, ",
      "home.stats": "Statistiche",
      "home.logout": "Esci",
      "home.tagline": "Inventa una bugia credibile. Scopri quella degli altri. Non cadere nella trappola.",
      "home.codeHint": "(solo per unirti a una partita esistente)",
      "home.questionLanguage": "Lingua delle domande",
      "home.questionLanguageHint": "(solo per creare una partita)",
      "home.create": "Crea partita",
      "home.join": "Unisciti",
      "home.codeMissing": "Inserisci il codice partita",
      "stats.heading": "Le tue statistiche",
      "stats.games": "Partite giocate",
      "stats.victories": "Vittorie",
      "stats.winRate": "% vittorie",
      "stats.correct": "Risposte indovinate",
      "stats.totalPoints": "Punti totali",
      "stats.averagePoints": "Media punti/partita",
      "stats.best": "Miglior punteggio",
      "stats.seen": "Domande viste",
      "stats.mostFooled": "Chi hai ingannato di più: {name} ({count} volte)",
      "stats.nobodyFooled": "Non hai ancora ingannato nessuno!",
      "stats.mostBelieved": "A chi hai creduto di più: {name} ({count} volte)",
      "stats.neverFooled": "Non ti sei ancora fatto/a fregare!",
      "stats.totalFooled": "Totale volte in cui hai ingannato qualcuno: {count}",
      "stats.totalBelieved": "Totale volte in cui sei cascato/a in una bugia: {count}",
      "stats.lastPlayed": "Ultima partita: {date}",
      "stats.neverPlayed": "Non hai ancora giocato nessuna partita",
      "lobby.heading": "In attesa dei giocatori",
      "lobby.hint": "Condividi il codice partita: chi vuole giocare lo inserisce nel campo \"Codice partita\" in home e preme Unisciti.",
      "lobby.start": "Avvia partita",
      "lobby.wait": "In attesa che il creatore avvii la partita...",
      "lobby.creator": " · creatore",
      "round.info": "Round {round}/{total} · fase {phase}",
      "round.points": "Verità: {truth} punti · Bugie: {lie} punti",
      "round.newPhase": "Nuova fase {phase}! Verità: {truth} punti · Bugie: {lie} punti",
      "answer.label": "Scrivi una bugia credibile",
      "answer.placeholder": "La tua risposta...",
      "answer.send": "Invia risposta",
      "answer.progress": "Hanno risposto {count}/{total}: {names}",
      "answer.NEW": "Risposta registrata!",
      "answer.EDIT": "Risposta modificata!",
      "answer.DUPLICATED": "Qualcuno ha già risposto la stessa cosa: cambia risposta!",
      "answer.CORRECT": "Ehm... quella è la risposta corretta! Mettine un'altra e ricordatelo al momento del voto...",
      "vote.hint": "Qual è la risposta vera? Non puoi votare la tua.",
      "vote.progress": "Hanno votato {count}/{total}",
      "results.heading": "Risultati del round",
      "results.correct": "La risposta corretta era: ",
      "results.next": "Prossimo round",
      "results.wait": "In attesa che il creatore avanzi al round successivo...",
      "results.guessed": "{voter} ha indovinato la verità (+{points})",
      "results.fooled": "{voter} è cascato/a nella bugia di {liar} (\"{answer}\") · +{points} a {liar}",
      "end.detective": "🕵️ Miglior detective: ",
      "end.liar": "🎭 Miglior bugiardo/a: ",
      "end.gullible": "🎣 Più boccalone/a: ",
      "end.youFooled": "Chi hai ingannato di più:",
      "end.youFooledNobody": "Nessuno per ora!",
      "end.youBelieved": "A chi hai creduto di più:",
      "end.youBelievedNobody": "Non ti sei fatto/a fregare!",
      "end.button": "Termina partita",
      "end.confirm": "Annullare la partita per tutti?",
      "end.cancelled": "La partita è stata annullata dal creatore",
      "spectator.waitStart": "In attesa che la partita inizi...",
      "spectator.qr": "Inquadra per unirti alla partita",
      "spectator.writing": "I giocatori stanno scrivendo la loro bugia...",
      "spectator.voting": "In attesa dei voti...",
      "error.USERNAME_TAKEN": "Nome utente già in uso, scegline un altro",
      "error.BAD_CREDENTIALS": "Nome utente o password errati",
      "error.LOGIN_REQUIRED": "Devi effettuare l'accesso",
      "error.SESSION_EXPIRED": "Sessione scaduta: rifai l'accesso",
      "error.USERNAME_EMPTY": "Il nome utente non può essere vuoto",
      "error.USERNAME_LENGTH": "Il nome utente deve avere tra 3 e 24 caratteri",
      "error.PASSWORD_TOO_SHORT": "La password deve avere almeno 4 caratteri",
      "error.GAME_NOT_FOUND": "Partita non trovata",
      "error.NOT_IN_GAME": "Non fai parte di questa partita",
      "error.ALREADY_STARTED": "La partita è già iniziata, non puoi più unirti",
      "error.NOT_OWNER": "Solo il creatore della partita può farlo",
      "error.NEED_TWO_PLAYERS": "Servono almeno 2 giocatori per iniziare",
      "error.WRONG_PHASE": "Non è il momento: la partita è in un'altra fase",
      "error.ANSWER_EMPTY": "La risposta non può essere vuota",
      "error.ANSWER_TOO_LONG": "La risposta può avere al massimo 200 caratteri",
      "error.OWN_ANSWER": "Non puoi votare la tua stessa risposta!",
      "error.INVALID_CHOICE": "Questa risposta non esiste",
      "error.NO_QUESTIONS": "Non ci sono domande in questa lingua",
      "error.LANGUAGE_REQUIRED": "Scegli la lingua delle domande",
      "error.INVALID_REQUEST": "Richiesta non valida",
      "error.INTERNAL": "Qualcosa è andato storto: controlla la connessione e riprova",
    },
    en: {
      "language.switch": "Italiano",
      "voice.title": "Read the questions aloud",
      "voice.off": "🔇 Voice",
      "voice.on": "🔊 Voice",
      "voice.missing.it": "No Italian voice on this device",
      "voice.missing.en": "No English voice on this device",
      "common.gameCode": "Game code",
      "common.exit": "Exit",
      "common.backHome": "Back to home",
      "common.standings": "Standings",
      "common.gameOver": "Game over!",
      "common.skip": "Go on without waiting",
      "common.questionsIn": "Questions in: {language}",
      "login.tagline": "Log in or sign up, so you don't get questions you have already seen.",
      "login.username": "Username",
      "login.password": "Password",
      "login.login": "Log in",
      "login.register": "Sign up",
      "login.missing": "Enter your username and password",
      "login.toJoin": "Log in or sign up to join game {code}",
      "spectate.show": "Watch a game as a spectator",
      "spectate.enter": "Watch",
      "home.hello": "Hi, ",
      "home.stats": "Statistics",
      "home.logout": "Log out",
      "home.tagline": "Make up a believable lie. Spot everyone else's. Don't fall into the trap.",
      "home.codeHint": "(only to join an existing game)",
      "home.questionLanguage": "Language of the questions",
      "home.questionLanguageHint": "(only to create a game)",
      "home.create": "Create game",
      "home.join": "Join",
      "home.codeMissing": "Enter the game code",
      "stats.heading": "Your statistics",
      "stats.games": "Games played",
      "stats.victories": "Victories",
      "stats.winRate": "Win rate",
      "stats.correct": "Correct guesses",
      "stats.totalPoints": "Total points",
      "stats.averagePoints": "Average points/game",
      "stats.best": "Best score",
      "stats.seen": "Questions seen",
      "stats.mostFooled": "Who you fooled the most: {name} ({count}×)",
      "stats.nobodyFooled": "You haven't fooled anyone yet!",
      "stats.mostBelieved": "Who you believed the most: {name} ({count}×)",
      "stats.neverFooled": "Nobody has fooled you yet!",
      "stats.totalFooled": "Times you fooled someone: {count}",
      "stats.totalBelieved": "Times you fell for a lie: {count}",
      "stats.lastPlayed": "Last game: {date}",
      "stats.neverPlayed": "You haven't played any games yet",
      "lobby.heading": "Waiting for players",
      "lobby.hint": "Share the game code: to play, enter it under \"Game code\" on the home screen and press Join.",
      "lobby.start": "Start game",
      "lobby.wait": "Waiting for the creator to start the game...",
      "lobby.creator": " · creator",
      "round.info": "Round {round}/{total} · phase {phase}",
      "round.points": "Truth: {truth} points · Lies: {lie} points",
      "round.newPhase": "New phase {phase}! Truth: {truth} points · Lies: {lie} points",
      "answer.label": "Write a believable lie",
      "answer.placeholder": "Your answer...",
      "answer.send": "Send answer",
      "answer.progress": "Answered {count}/{total}: {names}",
      "answer.NEW": "Answer saved!",
      "answer.EDIT": "Answer changed!",
      "answer.DUPLICATED": "Someone already gave the same answer: change yours!",
      "answer.CORRECT": "Um... that's the correct answer! Write another one, and remember this when it's time to vote...",
      "vote.hint": "Which answer is true? You can't vote for your own.",
      "vote.progress": "Voted {count}/{total}",
      "results.heading": "Round results",
      "results.correct": "The correct answer was: ",
      "results.next": "Next round",
      "results.wait": "Waiting for the creator to start the next round...",
      "results.guessed": "{voter} found the truth (+{points})",
      "results.fooled": "{voter} fell for {liar}'s lie (\"{answer}\") · +{points} to {liar}",
      "end.detective": "🕵️ Best detective: ",
      "end.liar": "🎭 Best liar: ",
      "end.gullible": "🎣 Most gullible: ",
      "end.youFooled": "Who you fooled the most:",
      "end.youFooledNobody": "Nobody this time!",
      "end.youBelieved": "Who you believed the most:",
      "end.youBelievedNobody": "Nobody fooled you!",
      "end.button": "End game",
      "end.confirm": "Cancel the game for everyone?",
      "end.cancelled": "The creator cancelled the game",
      "spectator.waitStart": "Waiting for the game to start...",
      "spectator.qr": "Scan to join the game",
      "spectator.writing": "The players are writing their lies...",
      "spectator.voting": "Waiting for the votes...",
      "error.USERNAME_TAKEN": "That username is taken, choose another one",
      "error.BAD_CREDENTIALS": "Wrong username or password",
      "error.LOGIN_REQUIRED": "You need to log in",
      "error.SESSION_EXPIRED": "Session expired: log in again",
      "error.USERNAME_EMPTY": "The username can't be empty",
      "error.USERNAME_LENGTH": "The username must have 3 to 24 characters",
      "error.PASSWORD_TOO_SHORT": "The password must have at least 4 characters",
      "error.GAME_NOT_FOUND": "Game not found",
      "error.NOT_IN_GAME": "You are not in this game",
      "error.ALREADY_STARTED": "The game has already started, you can't join any more",
      "error.NOT_OWNER": "Only the creator of the game can do that",
      "error.NEED_TWO_PLAYERS": "You need at least 2 players to start",
      "error.WRONG_PHASE": "Not now: the game is in another phase",
      "error.ANSWER_EMPTY": "The answer can't be empty",
      "error.ANSWER_TOO_LONG": "The answer can have at most 200 characters",
      "error.OWN_ANSWER": "You can't vote for your own answer!",
      "error.INVALID_CHOICE": "That answer does not exist",
      "error.NO_QUESTIONS": "There are no questions in this language",
      "error.LANGUAGE_REQUIRED": "Choose the language of the questions",
      "error.INVALID_REQUEST": "Invalid request",
      "error.INTERNAL": "Something went wrong: check your connection and try again",
    },
  };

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

  /** Text for a failed request; without a known code (network down, server error) a generic one. */
  function errorKey(e) {
    const key = "error." + e.code;
    return I18n.has(key) ? key : "error.INTERNAL";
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

  function setRoundInfo(elementId, round, total, phase) {
    if (round) {
      I18n.set($(elementId), "round.info", { round, total, phase });
    } else {
      I18n.clear($(elementId));
    }
  }

  function setPhaseBanner(elementId, dto) {
    I18n.set($(elementId), dto.newPhase ? "round.newPhase" : "round.points",
      { phase: dto.phase, truth: dto.truthPoints, lie: dto.liePoints });
  }

  function appendCreatorLabel(li) {
    const label = document.createElement("span");
    label.className = "creator-label";
    I18n.set(label, "lobby.creator");
    li.appendChild(label);
  }

  function renderResultEntries(elementId, entries) {
    const list = $(elementId);
    list.innerHTML = "";
    entries.forEach((entry) => {
      const li = document.createElement("li");
      li.className = entry.guessedCorrectly ? "correct" : "fooled";
      I18n.set(li, entry.guessedCorrectly ? "results.guessed" : "results.fooled", {
        voter: entry.voterName, points: entry.pointsAwarded, liar: entry.deceivedByName, answer: entry.chosenText,
      });
      list.appendChild(li);
    });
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
      const error = new Error(`HTTP ${res.status}`);
      try {
        error.code = (await res.json()).code;
      } catch (ignored) {
        // response without a JSON body
      }
      throw error;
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
        showToast("end.cancelled", true);
        clearSession();
        updateTopbar();
        showHome();
        break;
      default:
        console.warn("Unknown event:", type, payload);
    }
  }

  // ---------------------------------------------------------------------
  // Voice: reads the question aloud at the start of a round.
  // New compared with the original bot (Telegram read nothing). It uses the browser's
  // speech synthesis, so there is no load on the server or the network.
  // Off by default and not remembered across page loads: browsers only let a page speak
  // after the user taps it, and the tap on the voice button is exactly that.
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
      showToast("voice.missing." + gameLanguage, true);
      return;
    }
    voiceOn = !voiceOn;
    document.querySelectorAll(".voice-toggle").forEach((b) => {
      I18n.set(b, voiceOn ? "voice.on" : "voice.off");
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
        showToast(errorKey(e), true);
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
        setRoundInfo("spectator-round", payload.round, payload.totalRounds, payload.phase);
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
        I18n.set($("spectator-instruction"), "spectator.voting");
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
        showToast("end.cancelled", true);
        exitSpectator();
        break;
      default:
        console.warn("Unknown event:", type, payload);
    }
  }

  function renderSpectatorSnapshot(snap) {
    gameLanguage = snap.lobby.language;
    spectator.players = snap.lobby.players;
    setRoundInfo("spectator-round", snap.round, snap.totalRounds, snap.phase);

    switch (snap.status) {
      case "JOINING":
        renderSpectatorLobby(snap.lobby);
        break;
      case "AWAIT_ANSWERS":
        spectator.phaseKind = "answers";
        spectator.answeredNames = new Set(snap.answerProgress ? snap.answerProgress.answeredNames : []);
        setPhaseBanner("spectator-phase-banner", snap);
        $("spectator-question").textContent = snap.questionText;
        I18n.set($("spectator-instruction"), "spectator.writing");
        $("spectator-choices").innerHTML = "";
        renderSpectatorRoster();
        showSpectatorView("spectator-round-view");
        break;
      case "AWAIT_CHOICES":
        spectator.phaseKind = "choices";
        spectator.votedNames = new Set(snap.voteProgress ? snap.voteProgress.votedNames : []);
        setPhaseBanner("spectator-phase-banner", snap);
        $("spectator-question").textContent = snap.questionText;
        I18n.set($("spectator-instruction"), "spectator.voting");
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
    I18n.set($("spectator-language"), "common.questionsIn", { language: LANGUAGES[lobby.language].name });
    spectator.players = lobby.players;
    const ul = $("spectator-lobby-players");
    ul.innerHTML = "";
    lobby.players.forEach((p) => {
      const li = document.createElement("li");
      li.className = "roster-pill";
      li.textContent = p.name;
      if (p.name === lobby.ownerName) {
        appendCreatorLabel(li);
      }
      ul.appendChild(li);
    });
    showSpectatorView("spectator-lobby");
  }

  function renderSpectatorRoundBanner(dto) {
    setPhaseBanner("spectator-phase-banner", dto);
    $("spectator-question").textContent = dto.questionText;
    I18n.set($("spectator-instruction"), "spectator.writing");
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

    renderResultEntries("spectator-results-list", dto.entries);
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
    I18n.set($("lobby-language"), "common.questionsIn", { language: LANGUAGES[lobby.language].name });
    updateTopbar();
    setRoundInfo("topbar-round", null); // the previous game may have left its round there

    $("lobby-code").textContent = lobby.code;

    const list = $("lobby-players");
    list.innerHTML = "";
    lobby.players.forEach((p) => {
      const li = document.createElement("li");
      li.textContent = p.name;
      if (p.name === lobby.ownerName) {
        appendCreatorLabel(li);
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
    setRoundInfo("topbar-round", dto.round, dto.totalRounds, dto.phase);

    setPhaseBanner("answer-phase-banner", dto);
    setPhaseBanner("vote-phase-banner", dto);
    $("answer-question").textContent = dto.questionText;
    $("answer-input").value = "";
    setFeedback("answer-feedback", null);
    I18n.clear($("answer-progress"));

    showScreen("screen-answer");
  }

  function renderAnswerProgress(dto) {
    I18n.set($("answer-progress"), "answer.progress",
      { count: dto.answered, total: dto.total, names: dto.answeredNames.join(", ") });
  }

  function renderChoicesReady(dto) {
    $("vote-question").textContent = $("answer-question").textContent;
    I18n.clear($("vote-progress"));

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
    I18n.set($("vote-progress"), "vote.progress", { count: dto.voted, total: dto.total });
  }

  function renderRoundResults(dto) {
    $("results-correct").textContent = dto.correctAnswer;

    renderResultEntries("results-list", dto.entries);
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
      title1.appendChild(document.createElement("strong"));
      I18n.set(title1.firstChild, "end.youFooled");
      box.appendChild(title1);
      appendStatLines(box, fooledEntries, "end.youFooledNobody");

      const title2 = document.createElement("p");
      title2.appendChild(document.createElement("strong"));
      I18n.set(title2.firstChild, "end.youBelieved");
      box.appendChild(title2);
      appendStatLines(box, fooledByEntries, "end.youBelievedNobody");
    }

    showScreen("screen-end");
  }

  function appendStatLines(container, entries, emptyKey) {
    if (entries.length === 0) {
      const p = document.createElement("p");
      p.className = "hint";
      I18n.set(p, emptyKey);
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
    setFeedback("home-feedback", null);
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
      setFeedback("home-feedback", errorKey(e), "error");
    }
  }

  async function joinGame(codeOverride) {
    const code = (codeOverride || $("home-code").value.trim()).toUpperCase();
    if (!code) {
      showToast("home.codeMissing", true);
      return false;
    }
    try {
      const res = await api("POST", `/api/games/${code}/join`, { token: auth.token });
      setFeedback("home-feedback", null);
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
      showToast(errorKey(e), true);
      return false;
    }
  }

  async function startGame() {
    try {
      await api("POST", `/api/games/${session.code}/start`, { playerId: session.playerId });
    } catch (e) {
      showToast(errorKey(e), true);
    }
  }

  async function cancelGame() {
    if (!confirm(I18n.t("end.confirm"))) {
      return;
    }
    try {
      await api("POST", `/api/games/${session.code}/cancel`, { playerId: session.playerId });
    } catch (e) {
      showToast(errorKey(e), true);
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
      const accepted = res.type === "NEW" || res.type === "EDIT";
      setFeedback("answer-feedback", "answer." + res.type, accepted ? "ok" : "error");
      if (!accepted) {
        session.yourAnswerText = previous;
      }
    } catch (e) {
      session.yourAnswerText = previous;
      showToast(errorKey(e), true);
    }
  }

  async function submitChoice(index, listItem) {
    try {
      document.querySelectorAll("#vote-options li").forEach((li) => li.classList.remove("is-selected"));
      listItem.classList.add("is-selected");
      await api("POST", `/api/games/${session.code}/choice`, { playerId: session.playerId, index });
    } catch (e) {
      showToast(errorKey(e), true);
    }
  }

  async function skipWaiting() {
    try {
      await api("POST", `/api/games/${session.code}/skip`, { playerId: session.playerId });
    } catch (e) {
      showToast(errorKey(e), true);
    }
  }

  async function nextRound() {
    try {
      await api("POST", `/api/games/${session.code}/next`, { playerId: session.playerId });
    } catch (e) {
      showToast(errorKey(e), true);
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
    showHome();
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
      showToast(errorKey(e), true);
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

    if (s.mostFooledOpponent) {
      I18n.set($("stat-most-fooled"), "stats.mostFooled", { name: s.mostFooledOpponent, count: s.mostFooledOpponentCount });
    } else {
      I18n.set($("stat-most-fooled"), "stats.nobodyFooled");
    }
    if (s.mostBelievedLiar) {
      I18n.set($("stat-most-believer"), "stats.mostBelieved", { name: s.mostBelievedLiar, count: s.mostBelievedLiarCount });
    } else {
      I18n.set($("stat-most-believer"), "stats.neverFooled");
    }
    I18n.set($("stat-total-fooled"), "stats.totalFooled", { count: s.totalTimesFooledOthers });
    I18n.set($("stat-total-believed"), "stats.totalBelieved", { count: s.totalTimesBelievedLies });
    if (s.lastPlayedAt) {
      const date = (lang) => new Date(s.lastPlayedAt).toLocaleString(lang, { dateStyle: "medium", timeStyle: "short" });
      I18n.set($("stat-last-played"), "stats.lastPlayed", { date });
    } else {
      I18n.set($("stat-last-played"), "stats.neverPlayed");
    }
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

    if (!username || !password) {
      setFeedback("login-feedback", "login.missing", "error");
      return;
    }

    try {
      const res = await api("POST", path, { username, password });
      auth.token = res.token;
      auth.username = res.username;
      saveAuth();
      setFeedback("login-feedback", null);
      $("login-password").value = "";
      await afterAuthResume();
    } catch (e) {
      setFeedback("login-feedback", errorKey(e), "error");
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
      setRoundInfo("topbar-round", snap.round, snap.totalRounds, snap.phase);
      connectWebSocket(session.code);

      switch (snap.status) {
        case "JOINING":
          renderLobby(snap.lobby);
          break;
        case "AWAIT_ANSWERS":
          renderRoundStarted({
            round: snap.round, totalRounds: snap.totalRounds, phase: snap.phase,
            truthPoints: snap.truthPoints, liePoints: snap.liePoints, questionText: snap.questionText, newPhase: false,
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
          setPhaseBanner("vote-phase-banner", snap);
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
    $("home-language").addEventListener("change", () => {
      gameLanguagePicked = true;
      setFeedback("home-feedback", null);
    });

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
        showToast("home.codeMissing", true);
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
        setFeedback("login-feedback", "login.toJoin", null, { code: pendingJoinCode });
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
        setFeedback("login-feedback", "login.toJoin", null, { code: pendingJoinCode });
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
    I18n.init(TEXTS, (lang) => {
      if (!gameLanguagePicked) {
        $("home-language").value = lang;
        setFeedback("home-feedback", null); // it was about the language proposed before
      }
    });
    bindEvents();
    boot();
  });
})();
