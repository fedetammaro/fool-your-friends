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
  press "Go on without waiting" to close the answer or voting phase with
  whoever has already acted. This has to be
  repeated at every phase while the missing player is still in the game.
- At the end: final standings, best detective, best liar, most gullible
  player, and for each player who they fooled and who fooled them the most.
- Games live only in memory: a restart ends them, and a game with no activity
  for more than 2 hours is removed the next time someone creates one.

## Self-hosting

You need a computer that stays on while you play. Everyone else only needs a
browser and an internet connection, also for a game on your home network: the
pages load three small libraries from a public CDN.

The commands below are for a Linux or macOS terminal. On Windows use WSL or Git
Bash: PowerShell can damage the backup file.

### With Docker

You need Docker with Compose v2, on a 64-bit x86 or ARM system (on small ARM
boards, check that the operating system is 64-bit too).

1. In an empty folder, download
   [`docker-compose.yml`](docker-compose.yml):

   ```bash
   curl -O https://raw.githubusercontent.com/fedetammaro/fool-your-friends/main/docker-compose.yml
   ```

2. Next to it, create a file named `.env` with a password for the database:

   ```
   FYF_DB_PASSWORD=a-real-password
   ```

   Add a line with `FYF_ADMIN_PASSWORD` (at least 12 characters) if you want the
   [admin page](#admin-page). Put a value that contains `$` or `#` between
   single quotes.
3. Start the app and its MariaDB database:

   ```bash
   docker compose up -d
   ```

   If it complains about a missing `Dockerfile`, the image could not be
   downloaded: check the connection and try again.
4. Open http://localhost:8080 on that computer. To play from phones on the same
   network, open `http://<that computer's IP address>:8080` on every device,
   including the spectator screen: its QR code reuses the address of the page
   showing it, so a page opened at `localhost` gives phones a link that does not
   work.

### Without Docker

You need Java 17 or later. Download `fyf-webapp-X.Y.Z.jar` from the
[releases](https://github.com/fedetammaro/fool-your-friends/releases) and start
it:

```bash
java -jar fyf-webapp-X.Y.Z.jar
```

Accounts and questions are kept in a `data` folder created where you run the
command, so always run it from the same folder. Then open the page as in step 4
above. Ctrl+C stops the app, and closing the terminal usually does too.

### Settings

With Docker Compose, put them in `.env` and run `docker compose up -d` again
(`docker compose restart` does not read `.env`).
With the jar, set them as environment variables before starting it.

| Variable | Used by | Default | Meaning |
|---|---|---|---|
| `FYF_ADMIN_PASSWORD` | both | none: admin page off | Password of the [admin page](#admin-page), at least 12 characters |
| `FYF_DB_PASSWORD` | Compose | none: required | Password of the MariaDB database |
| `FYF_PORT` | Compose | `8080` | Port the app answers on |
| `FYF_VERSION` | Compose | `latest` | Version to run, such as `1.0.0` |
| `SERVER_PORT` | jar | `8080` | Port the app answers on |
| `FYF_DATA_DIR` | jar | `./data` | Folder of the database: an absolute path, or one that starts with `./` |

Choose `FYF_DB_PASSWORD` before the first start. MariaDB stores it at that
moment, so if you change it in `.env` later, the app can no longer log in to the
database. If that happens, put the old value back and run `docker compose up -d`.

To use a MariaDB server of your own, create an empty database and a user for it,
then run the image without the compose file:

```bash
docker run -d --name fyf-webapp --restart unless-stopped -p 8080:8080 \
  -e DB_HOST=db.example.com -e DB_PORT=3306 -e DB_NAME=fyf \
  -e DB_USER=fyf -e DB_PASSWORD='a-real-password' \
  ghcr.io/fedetammaro/fool-your-friends
```

### Over the internet

Put the app behind an HTTPS reverse proxy that:

- gives it a domain or subdomain of its own: it does not work under a path such
  as `example.com/fyf`;
- supports WebSocket upgrades, on `/ws`;
- leaves the `Cache-Control: no-cache` header alone, so that a new version
  reaches players right away.

Also close the direct way in, or people can still reach the app without HTTPS on
port 8080. Docker opens its ports even when a firewall such as `ufw` blocks them.
If the proxy runs on the same computer, and not in a container, set
`FYF_PORT=127.0.0.1:8080` with Compose or `SERVER_ADDRESS=127.0.0.1` with the
jar: only that computer can then reach the app directly.

There is no rate limit on logins, the admin password included, and anyone who
can open the page can create an account. Use a long random admin password, and
keep this in mind before sharing the address widely.

### Backup and restore

Keep backups private: whoever has one can log in as your players.

With Docker Compose, save the database to a file while the app is running. Use a
new file name each time, and check that the file is not empty: a failed backup
leaves an empty file.

```bash
docker compose exec -T fyf-mariadb sh -c 'exec mariadb-dump -u"$MARIADB_USER" -p"$MARIADB_PASSWORD" "$MARIADB_DATABASE"' > fyf-backup.sql
```

To go back to it:

```bash
docker compose stop fyf-webapp
docker compose exec -T fyf-mariadb sh -c 'exec mariadb -u"$MARIADB_USER" -p"$MARIADB_PASSWORD" "$MARIADB_DATABASE"' < fyf-backup.sql
docker compose start fyf-webapp
```

`docker compose down` keeps the database, `docker compose down -v` deletes it.

With the jar, stop the app and copy the `data` folder (or the one in
`FYF_DATA_DIR`). To go back, stop the app and put the copy in its place.

### Upgrading

Make a backup first, and pick a moment when nobody is playing: games in progress
are lost.

- **Docker Compose:** run `docker compose pull`, then `docker compose up -d`.
- **Jar:** stop the app, then start the new jar from the same folder.

The database is updated automatically at startup. An older version may not work
with an updated database, so to return to one you also need the backup made
before upgrading:

- **Docker Compose:** stop the app and restore the backup with the first two
  commands above, set `FYF_VERSION` in `.env` to the old version, then run
  `docker compose up -d`.
- **Jar:** stop the app, put the copied folder back, then start the old jar.

## Question bank

`questions-seed-it.txt` and `questions-seed-en.txt` (in `src/main/resources/`)
contain 25 sample questions each. At startup, each language with no questions at
all gets its sample file, so if you delete *all* the questions of a language the
samples come back at the next restart. Until then, games in that language cannot
be created. To add your own questions, use the admin page.

## Admin page

`/admin` lets whoever runs the app manage the question bank. Nothing in the
game links to it: open it directly.

- **Turning it on:** set `FYF_ADMIN_PASSWORD` to at least 12 characters, as
  explained in [Settings](#settings). Without it, or with a shorter password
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

## Spectator mode

From the login screen, "Watch a game as a spectator" only asks for the game code, with no account. The screen is designed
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

## Run from source

Requires JDK 17+ and Maven.

```bash
mvn spring-boot:run
```

`mvn package` runs the tests and builds `target/fyf-webapp.jar`. To build and run
the Docker version from the source code, create `.env` as explained in
[Self-hosting](#with-docker), then run `docker compose up -d --build`.

Where the data goes depends on how you start the app:

| Start command | Profile | Database |
|---|---|---|
| `mvn spring-boot:run` | `dev` | In-memory H2, lost when the app stops (the tests use it too) |
| `java -jar target/fyf-webapp.jar` | `local` (default) | H2 file in `./data` |
| `docker compose up -d --build` | `docker` | MariaDB |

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
