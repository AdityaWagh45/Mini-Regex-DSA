# React UI guide

This app is intentionally small. The goal is to practice React without touching
the Java engine and without reimplementing matching in JavaScript.

## Architecture

```text
React component
  App.jsx
      |
      | fetch POST /api/match
      | Content-Type: application/x-www-form-urlencoded
      v
Vite dev server :5173
      |
      | proxy /api -> :8080
      v
Java controller
  server.ApiServer
      |
      | Regex.compile(pattern).matches(text)
      | NfaTrace observes the compiled NFA
      v
Your engine
  miniregex.*
```

`ApiServer` is an **adapter/controller**:

- parse an HTTP form body
- call the engine facade
- serialize `matched`, `postfix`, `nfa`, `trace`, `error`, and `position`

It does not implement tokens, postfix conversion, NFAs, or matching. The match
result is still decided only by `Regex.matches(text)`.

`NfaTrace` is a diagnostic observer in the server package. It reads the public
`Nfa`, `State`, and `Transition` objects, walks the same active-state algorithm
as `NfaMatcher`, and records edge ids for the UI. It reports
`agreesWithEngine` so a trace/engine mismatch is visible instead of silently
changing the verdict.

## React concepts used

### 1. State

```jsx
const [pattern, setPattern] = useState('a(b|c)*d')
const [text, setText] = useState('abcd')
const [result, setResult] = useState(null)
const [loading, setLoading] = useState(false)
```

`useState` gives the component a value and a setter. Calling a setter schedules
a re-render. `result` starts as `null` because no request has completed yet.

### 2. Controlled inputs

```jsx
<input
  value={pattern}
  onChange={(event) => setPattern(event.target.value)}
/>
```

The input's displayed value always comes from React state. This makes the
pattern easy to reset when the user clicks an example.

### 3. Form submission

```jsx
<form onSubmit={handleSubmit}>
```

`handleSubmit` receives the browser event. `event.preventDefault()` stops the
normal page reload. We then use `fetch` to call the Java API.

### 4. Async request

```jsx
const response = await fetch('/api/match', {
  method: 'POST',
  headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
  body: new URLSearchParams({ pattern, text }),
})

const data = await response.json()
setResult(data)
```

`URLSearchParams` percent-encodes the pattern and text, including spaces, `|`,
and newlines. Java's `URLDecoder` reverses this on the API side.

A syntax error returns HTTP 400, but the body is still JSON, so we can parse it
the same way as a successful response.

### 5. Conditional rendering

```jsx
{result?.error && <ErrorPanel error={result.error} />}
{result && !result.error && <Verdict matched={result.matched} />}
{!result && !requestError && <EmptyState />}
```

The `?.` operator avoids reading properties from `null`. The `&&` expression
renders the right side only when the left side is truthy.

### 6. Rendering a list

```jsx
{result.postfix.split(' ').map((token, index) => (
  <span key={`${token}-${index}`}>{token}</span>
))}
```

Each postfix token becomes one chip. React needs a stable `key` for list items;
using the index is acceptable for this read-only list.

### 7. Component split for the visualization

```text
App.jsx
  NfaDiagram.jsx   SVG + timeline + active edge highlighting
    nfaLayout.js   pure layout math (BFS layers, curves, labels)
  TracePanel.jsx   failure explanation + trace table
```

`NfaDiagram` does not decide matches or follow edges itself. It receives:

- `nfa`: complete states/edges from Java
- `trace`: per-character active sets and edge ids
- `pattern`: display text for the SVG title

The selected stage is local `useState`. A `useEffect` resets it whenever a new
trace arrives: matches open at the final stage, early failures open at the last
live set. The `✕` stage shows the empty set.

`nfaLayout.js` is pure and easy to test or replace:

1. BFS assigns each state to a left-to-right layer.
2. A few barycenter sweeps reorder states within a layer to reduce crossings.
3. Forward edges get cubic curves, self-loops arc above a node, and cycle edges
   are routed below the graph.
4. Each edge gets a label position and a small background rectangle so the ε
   and literal labels stay readable.

### 8. Failure explanation

The failure panel is data-driven, not a second matcher:

```jsx
if (trace.failure?.kind === 'empty-state-set') {
  // no active state consumed this character
}
if (trace.failure?.kind === 'accept-not-active') {
  // input ended outside the accept state
}
```

The first case means the simulation stopped at a character. The second means the
NFA is still alive but the text ended in a non-accepting state. That distinction
is useful when learning Thompson simulation.

## Exercise ideas

1. **Split components further.** Move the form into `PatternForm.jsx` and the
   verdict into `Verdict.jsx`. Pass props.
2. **History.** Keep a `history` array in state. On each successful match, add
   `{ pattern, text, matched }` and render the last five entries.
3. **Keyboard shortcuts.** Focus the textarea with `useRef` and a `keydown`
   handler. Or submit with `Ctrl+Enter`.
4. **Copy button.** Copy the postfix string with `navigator.clipboard.writeText`.
5. **Explain the error.** Show the caret line already in `App.jsx`, then add a
   short human-readable explanation for each error message.
6. **Trace controls.** Let a trace-table row select the corresponding stage in
   the diagram, or add play/pause with `setInterval` and a cleanup function.
7. **Focus mode.** Add a button that opens the diagram in a larger modal while
   keeping the same SVG component.

## Rules of thumb

- The UI displays engine results; it does not decide matches.
- Keep HTTP details in one small function (`handleSubmit` here). If the app grows,
  move it to `src/api.js`.
- Keep engine classes independent of React and HTTP.
- Run `.\test.ps1` in the Java project after engine changes.
- Run `java -cp out server.NfaTraceTest` after changing the trace adapter.
