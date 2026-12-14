# Grid Game One

A two-player hex strategy game. Earn points over five turns by holding opposing cities and winning battles.

[Main menu](docs/menu.webp) · [Battlefield](docs/battle.webp)

## Play locally

Use JDK 21. Start the server from the repository root.

```sh
./mvnw -Plocal spring-boot:run -Dspring-boot.run.profiles=local
```

Open [localhost:8080](http://localhost:8080). The local profile uses an in-memory H2 database and disables outbound email and disk snapshots. No API credentials are required. Matches are kept in server memory for up to 24 hours and disappear on restart. The main menu can resume the last active game in this browser.

- **Tutorial** walks through one turn.
- **Play vs AI** starts a match against the built-in opponent.
- **Multiplayer** lists live public games. Host one and share its invite link. To test on one machine, use a separate browser profile for the second player.
- **Field manual** explains scoring, the five units and the four orders.

## Configured server

The standard `./mvnw spring-boot:run` command uses the existing MariaDB and SMTP configuration. Enable email only with a configured mail service. The lobby shows email play and game alerts when `email-disabled=false`.

The built-in opponent is the default in both profiles. To use the existing hosted AI strategy, set `APP_USE_CHATGPT=true` and supply `OPENAI_API_KEY` to the server. This sends game state to the provider and can incur API charges.

## Tests

`./mvnw test` runs the Java and Jasmine suites. The latter uses PhantomJS and opens a local test server.

[Artwork sources and prompts](docs/artwork.md) · [WebSocket protocol](websocket-comm.md)
