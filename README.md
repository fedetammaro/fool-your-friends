# FYF — Fool Your Friends

A bluffing party game for the browser. Everyone plays from their own phone:
make up a believable lie, then try to spot the truth among everyone else's.

FYF started as a web conversion of a Telegram bot: same game engine, served
over REST + WebSocket instead of private chats.

> The screens and the questions can each be in Italian or English.

## How a game works

- One player creates a game, choosing whether its questions are in Italian or
  English, and gets a 5-character code; at least two players are needed to
  start.
- The others join from their own phones with that code.
- There are 9 rounds in 3 phases. Each round shows a question, everyone writes
  a believable lie, then everyone votes for the answer they think is true among
  the shuffled ones (lies + truth).
- Points grow with each phase:

  | Phase | Finding the truth | Each player fooled by your lie |
  |---|---|---|
  | 1 | 500 | 100 |
  | 2 | 1000 | 250 |
  | 3 | 1500 | 400 |

- If someone disappears mid-round (dead phone, closed page), the creator can
  press "Vai avanti senza aspettare" (go on without waiting) to close the
  answer or voting phase with whoever has already acted. This has to be
  repeated at every phase while the missing player is still in the game.
- At the end: final standings, best detective, best liar, most gullible
  player, and for each player who they fooled and who fooled them the most.
- Games live only in memory: a restart ends them, and a game with no activity
  for more than 2 hours is removed the next time someone creates one.

## Run it

Requires JDK 17+ and Maven. No external database needed.

```bash
mvn spring-boot:run
```

The app is at http://localhost:8080 on the computer running it. To play from
phones on the same network, open `http://<that computer's IP address>:8080` on
every device, including the spectator screen: its QR code reuses the address of
the page showing it, so a page opened at `localhost` gives phones a link that
does not work.

Where the data goes depends on how you start the app:

| Start command | Profile | Database |
|---|---|---|
| `mvn spring-boot:run` | `dev` | In-memory H2, lost when the app stops (for development; tests use it too) |
| `java -jar target/fyf-webapp.jar` | `local` (default) | H2 file in `./data`, kept across restarts (`FYF_DATA_DIR` to move it) |
| `docker compose up` | `docker` | MariaDB |

`mvn package` runs the tests and builds the jar.

## Run it with Docker

1. Put a database password in a `.env` file next to `docker-compose.yml`:

   ```
   FYF_DB_PASSWORD=a-real-password
   ```

   Add `FYF_ADMIN_PASSWORD` too if you want the [admin page](#admin-page).
2. Start the app and its MariaDB database:

   ```bash
   docker compose up -d --build
   ```

3. Open http://localhost:8080, or use the computer's IP address to play from
   phones, as explained above.

On the very first start the app may restart once while MariaDB is still
getting ready.

To play over the internet, put the app behind any HTTPS reverse proxy that
supports WebSocket upgrades. Static files are sent with
`Cache-Control: no-cache`, so a new version reaches players right away: do not
let a proxy or CDN override that header.

## Question bank

`questions-seed-it.txt` and `questions-seed-en.txt` (in `src/main/resources/`)
contain 25 sample questions each. At startup, each language with no questions at
all gets its sample file, so if you delete *all* the questions of a language the
samples come back at the next restart. Until then, games in that language cannot
be created. To add your own questions, use the admin page.

## Admin page

`/admin` lets whoever runs the app manage the question bank. Nothing in the
game links to it: open it directly.

- **Turning it on:** set the environment variable `FYF_ADMIN_PASSWORD` to at
  least 12 characters and restart. Without it, or with a shorter password
  (there is a warning in the logs), the page says that the admin is off and
  every `/api/admin/**` endpoint answers 404.
- **Access:** the password stays only in the browser tab (`sessionStorage`,
  forgotten when the tab closes) and travels in the `X-Admin-Password` header,
  never in the URL. The server checks it on every call.
- **Adding a question:** question (up to 500 characters, `___` for the blank),
  correct answer (up to 200) and language.
- **Uploading a file:** choose the language of its questions. UTF-8, at most
  1 MB, one question per line:

  ```
  # Lines starting with # and empty lines are ignored
  What is the capital of Australia? @@ Canberra
  ```

  Questions already in the bank are skipped (same language and same text,
  ignoring case and surrounding spaces), including repetitions within the file. Invalid lines
  (no `@@`, more than one `@@`, an empty or too long part) are reported by line
  number, and the rest of the file is still loaded. A file that is not UTF-8 is
  refused.
- **List:** 20 questions per page, newest first, with text search and a language filter. Deleting a
  question does not affect a game in progress that still has it in its deck.

## Accounts and statistics

Creating or joining a game needs an account (username + password, stored as a
BCrypt hash). An account takes one seat per game: joining again from another
tab or device while the game is in the lobby gives the same seat back.

Questions an account has already seen are left out of its next games. When the
unseen ones run out, seen ones are used again.

The statistics page shows games played, victories, win rate, correct answers,
total, average and best score, how much of the question bank you have seen, and
who you fooled and believed the most. A tie for first place counts as a victory
for everyone tied.

There is no rate limiting on login and registration: keep that in mind before
exposing the app to strangers.

## Spectator mode

From the login screen, "Guarda una partita come spettatore" (watch a game as a
spectator) only asks for the game code, with no account. The screen is designed
for a TV or a landscape monitor: it shows the question, who has already
answered or voted, the shuffled answers during the vote, and then the results
and standings. Spectators do not take up a seat, and several can watch the same
game.

In the lobby it also shows a QR code that takes players straight into the game,
after logging in if needed.

Neither players nor spectators are ever sent the author of a lie before the
round ends.

## Languages

The screens follow the browser's language: Italian if the browser is in Italian,
English otherwise. The "English" / "Italiano" button switches language at any
time, also in the middle of a game, and the choice is remembered on that device.
Everyone picks their own, so an Italian phone and an English phone can play the
same game. The language of the questions is separate: whoever creates the game
chooses it for everybody.

## Voice

The "Voice" button in the top bar reads each new question aloud, in a randomly
chosen style, in the language of the game. It uses the browser's speech
synthesis, so it depends on the device having a voice for that language. It is
off by default and has to be turned on again after a page reload, because
browsers only let a page speak after a tap. It works best turned on only on the
TV.

## CI and releases

- Every pull request and every push to `main` runs `mvn -B verify` on Java 17
  (`.github/workflows/ci.yml`).
- Pushing a `vX.Y.Z` tag runs `.github/workflows/release.yml`, which builds and
  tests the app with the version taken from the tag, then publishes:
  - the jar `fyf-webapp-X.Y.Z.jar` on GitHub Releases, with notes generated
    from the pull requests;
  - the image `ghcr.io/fedetammaro/fool-your-friends:X.Y.Z` (and `:latest`) for
    `linux/amd64` and `linux/arm64`.

  Only the workflow's own `GITHUB_TOKEN` is used: there are no secrets to
  configure, and no version to edit in `pom.xml`.

## Project structure

```
src/main/java/io/github/fedetammaro/fyf/
  engine/      – GameEngine: rounds, scoring and phases, with no Spring dependency
  service/     – games and WebSocket broadcasts, accounts, statistics, question bank
  web/         – REST controllers, admin password check, error handling
  model/       – Game, Player, answers, and the JPA entities Account and Question
  repository/  – Spring Data JPA repositories
  dto/         – REST and WebSocket payloads
  config/      – WebSocket and web configuration
src/main/resources/
  static/      – frontend: vanilla HTML/CSS/JS with no build step
  application.yml, questions-seed-it.txt, questions-seed-en.txt
src/test/java/ – tests, run with `mvn test`
```

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). To report a security problem, see
[SECURITY.md](SECURITY.md).

## Licence

[MIT](LICENSE)
