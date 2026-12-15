# Contributing to FYF

Thanks for helping! For anything bigger than a small fix, please open an issue
first, so we can agree on the approach before you spend time on it.

Found a security problem? Do not open an issue: see [SECURITY.md](SECURITY.md).

Contributions are released under the project's [MIT licence](LICENSE).

## Build, run, test

You need JDK 17+ and Maven.

```bash
mvn spring-boot:run   # http://localhost:8080, data in memory
mvn verify            # build and tests, the same check CI runs
```

To simulate several players on one computer, use separate browser profiles or
different browsers: the login is stored per browser, so two normal tabs are the
same player.

## Project rules

- **Lies stay secret.** Who wrote which lie is never sent to any client before
  the round ends: not in a REST response, a WebSocket event or the spectator
  view.
- `GameEngine` holds the game rules and does not depend on Spring.
- The frontend is plain HTML, CSS and JavaScript with no build step: the game is
  in `index.html` and `js/app.js`, the admin page in `admin.html` and
  `js/admin.js`.
- Every text on the screens has a key, with its Italian and English versions in
  the `TEXTS` object at the top of `js/app.js` or `js/admin.js`. In HTML use
  `data-i18n="key"`, in JavaScript `I18n.set(element, "key")`, so that the text
  changes when someone switches language (see `js/i18n.js`).
- The server sends error codes, not sentences. A new code needs an
  `"error.CODE"` text in both languages: `ErrorCodeTest` checks it.
- Discuss new dependencies in an issue first.
- Code, comments and documentation are in English.
- Some comments say where the code follows or differs from the original Telegram
  bot. Keep them when you change that code.

## Adding a language

1. A constant in `Language.java`, named with the language's two-letter code, and
   a `questions-seed-<code>.txt` file with sample questions.
2. The texts in `TEXTS`, in both `js/app.js` and `js/admin.js`, plus a
   `voice.missing.<code>` text in every language.
3. An entry in `LANGUAGES` in `js/app.js` (name and voice) and an `<option>` in
   the language selectors of `index.html` and `admin.html`.
4. `js/i18n.js`: the button and the choice of the first language only know
   Italian and English, so they need to change too.

## Questions

Questions must not come from a copyrighted source.

The format is one question per line:

```
question @@ correct answer
```

## Pull requests

- One logical change per pull request, on its own branch, against `main`.
- A bug fix comes with a test that fails without the fix.
- A feature comes with tests for the normal case, edge cases and errors.
- UI changes include before and after screenshots.
- Update the README when behaviour changes.
- CI must be green. The maintainer reviews and merges.
