# UI and API plan

> **Status:** implemented with React + Vite. The NFA diagram and simulation
> trace are also implemented. See `web/README.md` and `REACT-UI.md`. The vanilla
> option below is kept as the original plan.

## Principle

The engine stays pure Java and UI-agnostic:

```java
Regex regex = Regex.compile(pattern);
boolean ok = regex.matches(text);
String postfix = regex.getPostfixString();
Nfa nfa = regex.getNfa();
```

The UI calls this through a thin HTTP layer. Do **not** implement a second regex engine
in JavaScript. One source of truth.

---

## M4: CLI first

Before any browser code, add a small `Main.java`:

```text
> pattern: a(b|c)*d
> text: abcd
match
postfix: a b c | · d ·
```

Useful commands:

```text
:postfix <pattern>   show the postfix form
:mode full|find      switch semantics later
:quit
```

The CLI is the fastest way to debug the engine and gives you a demo even if the UI work
is unfinished.

---

## M4: HTTP API

Use the JDK's built-in server, no framework:

```java
HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
```

### Endpoint

```text
POST /api/match
Content-Type: application/x-www-form-urlencoded

pattern=a(b%7Cc)*d&text=abcd
```

Form encoding is deliberate for v1: it avoids writing or adding a JSON parser just to
read two fields. `URLDecoder` handles it.

Response:

```json
{
  "matched": true,
  "postfix": "a b c | * · d ·",
  "error": null,
  "position": -1
}
```

On a syntax error:

```json
{
  "matched": false,
  "postfix": null,
  "error": "Unmatched '('",
  "position": 3
}
```

The `position` is what lets the UI draw a caret under the bad character.

### Static files

Serve `web/` from the same server:

```text
GET /            -> web/index.html
GET /styles.css  -> web/styles.css
GET /app.js      -> web/app.js
```

This means one command starts the whole demo. No CORS, no second process.

---

## M5: Frontend choice

### Recommended for this project

**Vanilla HTML + CSS + JavaScript served by Java.**

Why:

- no Node/npm install
- no Vite dev server or proxy
- no CORS issues
- one process to run and demo
- the UI is only forms, fetch calls, and result rendering
- more time for the engine and trace visualization

A clean split-pane layout with a match badge and postfix chips looks professional without
React.

### If you want React + Vite

That is still a good learning goal, but treat it as an optional layer:

```text
web/                 React app (Vite)
  src/App.jsx
  vite.config.js     proxy /api -> http://localhost:8080
```

`vite.config.js`:

```js
export default {
  server: {
    proxy: {
      '/api': 'http://localhost:8080'
    }
  }
}
```

Run the Java server and `npm run dev` in two terminals. For a production demo, run
`npm run build` and serve `web/dist` from the Java static handler.

Do this **after** M3 passes and the CLI works. React is UI practice, not engine progress.

---

## UI features, in priority order

1. Pattern input and text input.
2. Match / no-match badge.
3. Postfix chips: `a`, `b`, `c`, `|`, `*`, `·`, `d`, `·`.
4. Syntax error message with position and a caret line.
5. Example patterns you can click.
6. "Trace" panel: for each input character, show the set of active NFA state ids.
7. Optional NFA graph rendered with SVG.

The trace panel is the standout feature. It turns the project from "a black box that says
true" into a visual explanation of Thompson simulation.

---

## Trace API (after core works)

Add a method to the engine:

```java
public List<Set<Integer>> trace(Nfa nfa, String text)
```

or a small `MatchTrace` object containing:

- active state ids before each character
- active state ids after each character
- whether accept was reached

The UI can render this as a table:

```text
char   active states
--     {0, 1, 2}
a      {0, 1, 2}
b      {0, 3}
...
```

Do not add this until `matches` is correct and tested. It is an observation tool, not a
replacement for the core algorithm.

---

## Suggested order

```text
M2 NFA compiler
M3 NFA matcher + Regex facade
M4 CLI
M4 HTTP API + vanilla UI
M5 React/Vite (optional)
M6 trace view / classes / anchors
```

Do not start the UI until `.\test.ps1 regex` is green. Debugging a regex engine through a
browser is much slower than debugging it with a test suite.
