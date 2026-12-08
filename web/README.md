# Mini-Regex Web UI

React + Vite frontend for the Java Mini-Regex engine.

The engine lives in `../src/miniregex` and is **not modified** by this app.
The browser talks to a small Java HTTP adapter in `../src/server/ApiServer.java`.

## Prerequisites

- JDK 17 or newer
- Node.js 20.19+ (Node 22.12+ or 24 LTS recommended)

## Run it

Open two terminals.

### Terminal 1: Java API

From the `mini-regex` folder:

```powershell
.\run-api.ps1
```

This builds the project and starts:

```text
http://localhost:8080
```

### Terminal 2: React app

From this `web` folder:

```powershell
npm install
npm run dev
```

Open:

```text
http://localhost:5173
```

The Vite dev server proxies `/api` requests to `http://localhost:8080`, so the
browser does not need CORS handling.

## API contract

### `POST /api/match`

Content type: `application/x-www-form-urlencoded`

Fields:

| Field | Meaning |
|---|---|
| `pattern` | regex source, e.g. `a(b|c)*d` |
| `text` | full text to match |

Success response:

```json
{
  "matched": true,
  "postfix": "a b c | * \u00b7 d \u00b7",
  "pattern": "a(b|c)*d",
  "text": "abcd",
  "error": null,
  "position": -1,
  "nfa": {
    "start": 0,
    "accept": 6,
    "stateCount": 7,
    "states": [
      { "index": 0, "id": 0, "label": "q0" }
    ],
    "edges": [
      { "id": 0, "from": 0, "to": 1, "kind": "literal", "label": "a" },
      { "id": 1, "from": 1, "to": 2, "kind": "epsilon", "label": "\u03b5" }
    ]
  },
  "trace": {
    "initialStates": [0],
    "initialEpsilonEdges": [],
    "steps": [
      {
        "index": 0,
        "character": "a",
        "display": "a",
        "before": [0],
        "after": [1],
        "consumedEdges": [0],
        "epsilonEdges": [1],
        "alive": true
      }
    ],
    "finalStates": [6],
    "accepted": true,
    "agreesWithEngine": true,
    "failure": null
  }
}
```

The example abbreviates the `states` / `edges` arrays. Both arrays are complete
in a real response.

### `nfa`

| Field | Meaning |
|---|---|
| `start` / `accept` | indexes into `states` |
| `states[]` | `{index, id, label}`, where `label` is `q0`, `q1`, ... |
| `edges[]` | `{id, from, to, kind, label}` |
| `kind` | `literal`, `any` (the `.` operator), or `epsilon` |
| `label` | display label, e.g. `a`, `.`, or `ε` |

### `trace`

| Field | Meaning |
|---|---|
| `initialStates` | ε-closure of the start state before reading input |
| `initialEpsilonEdges` | edge ids used to build that closure |
| `steps[]` | one entry per input character |
| `steps[].before` | active set before consuming the character |
| `steps[].consumedEdges` | literal/any edge ids that matched the character |
| `steps[].after` | active set after consuming and taking the ε-closure |
| `steps[].epsilonEdges` | ε edge ids followed during the closure |
| `steps[].alive` | false when the active set became empty |
| `finalStates` | active set after all input was consumed |
| `accepted` | whether the observer's final set contains `accept` |
| `agreesWithEngine` | safety check against `Regex.matches(text)` |
| `failure` | `null` on a match, otherwise the failure explanation |

Failure shape:

```json
"failure": {
  "kind": "empty-state-set",
  "index": 2,
  "character": "x",
  "display": "x",
  "states": [1, 2, 3, 4, 5]
}
```

`kind` is either:

- `empty-state-set` — no active state could consume the character at `index`;
  simulation stopped immediately.
- `accept-not-active` — all input was consumed, but the accept state is not in
  the final active set. In this case `index` equals `text.length`.

`matched` still comes from `Regex.matches(text)`. The NFA/trace data is a
diagnostic observer used by the UI; it never overrides the engine's answer.

Syntax error response (HTTP 400):

```json
{
  "matched": false,
  "postfix": null,
  "pattern": "a(",
  "text": "",
  "error": "Parenthesis Not Closed",
  "position": 1,
  "nfa": null,
  "trace": null
}
```

`position` is the character index in `pattern` that should be highlighted.

## Trace and diagram behavior

- The diagram is a complete SVG of the compiled NFA, including every ε edge.
- The timeline starts at the initial ε-closure and advances one input character
  at a time.
- Consumed edges and the ε links used by the closure are highlighted.
- On failure, the timeline opens on the last live state set. A dead `✕`
  stage shows the empty set, and the failure panel explains whether the machine
  died on a character or simply ended outside the accept state.
- The trace table shows `before`, consumed edges, and the ε-closed `after` set
  for each character. It is hidden for very long inputs; the timeline still
  works.
- On narrow screens, the diagram and trace table stay at a readable size and
  scroll horizontally, with a short hint above each scroll area.

## Files

```text
web/
  index.html
  package.json
  vite.config.js       /api proxy to localhost:8080
  src/
    main.jsx           React entry point
    App.jsx            form, fetch, result orchestration
    NfaDiagram.jsx     SVG diagram, stage timeline, active-edge highlighting
    nfaLayout.js       BFS layered graph layout and edge routing
    TracePanel.jsx     failure explanation and per-character trace table
    styles.css         page styling
```

## Why an API instead of calling Java from React?

Browsers cannot execute Java classes directly. React calls the HTTP controller;
the controller calls `Regex.compile(...).matches(...)` and returns JSON. All
matching logic stays in Java.

See `../docs/REACT-UI.md` for a guided tour of the React concepts used here.
