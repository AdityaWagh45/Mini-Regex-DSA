import { useEffect, useId, useMemo, useState } from 'react'
import { layoutNfa } from './nfaLayout'

export default function NfaDiagram({ nfa, trace, pattern }) {
  const layout = useMemo(() => layoutNfa(nfa), [nfa])
  const rawId = useId()
  const uid = `nfa-${rawId.replace(/[^a-zA-Z0-9_-]/g, '') || 'diagram'}`
  const [stageIndex, setStageIndex] = useState(() => defaultStage(trace))

  useEffect(() => {
    setStageIndex(defaultStage(trace))
  }, [trace])

  const stages = useMemo(() => buildStages(trace), [trace])
  const safeIndex = Math.min(stageIndex, Math.max(0, stages.length - 1))
  const stage = stages[safeIndex]
  const stateLabels = useMemo(
    () => new Map((nfa?.states ?? []).map((state) => [state.index, state.label])),
    [nfa],
  )

  const activeStates = new Set(stage?.states ?? [])
  const consumedEdges = new Set(stage?.consumedEdges ?? [])
  const epsilonEdges = new Set(stage?.epsilonEdges ?? [])
  const hasHighlightedEdges = Boolean(stage?.dead) || consumedEdges.size > 0 || epsilonEdges.size > 0
  const startNode = layout.nodes.find((node) => node.index === nfa.start)
  const activeLabels = (stage?.states ?? [])
    .map((index) => stateLabels.get(index) ?? `q${index}`)
    .join(', ')

  function edgeState(edge) {
    if (consumedEdges.has(edge.id)) {
      return 'consumed'
    }
    if (epsilonEdges.has(edge.id)) {
      return 'epsilon'
    }
    return hasHighlightedEdges ? 'dimmed' : ''
  }

  function markerFor(state) {
    if (state === 'consumed') {
      return `${uid}-arrow-consumed`
    }
    if (state === 'epsilon') {
      return `${uid}-arrow-epsilon`
    }
    return `${uid}-arrow`
  }

  function moveStage(delta) {
    setStageIndex((index) => {
      const next = index + delta
      return Math.min(Math.max(next, 0), stages.length - 1)
    })
  }

  if (!nfa || stages.length === 0) {
    return null
  }

  return (
    <section className="nfa-panel">
      <div className="panel-heading">
        <h2>NFA diagram</h2>
        <span>
          Thompson construction · {nfa.stateCount} states · {nfa.edges.length} links
        </span>
        <span className={`result-badge ${trace.failure ? 'bad' : 'good'}`}>
          {trace.failure ? 'simulation failed' : 'accepted'}
        </span>
      </div>

      <div className="diagram-legend" aria-label="Diagram legend">
        <span className="legend-item">
          <span className="legend-swatch literal" /> literal
        </span>
        <span className="legend-item">
          <span className="legend-swatch any" /> any character
        </span>
        <span className="legend-item">
          <span className="legend-swatch epsilon" /> ε (no input)
        </span>
        <span className="legend-item">
          <span className="legend-node active" /> active state
        </span>
        <span className="legend-item">
          <span className="legend-node accept" /> accept state
        </span>
      </div>

      <p className="diagram-help">
        Each step follows matching literal or <code>.</code> links to consume one
        character, then follows ε links for free. Use the timeline to watch the
        active set change.
      </p>

      <div className="stage-controls">
        <button
          type="button"
          className="stage-nav"
          onClick={() => moveStage(-1)}
          disabled={safeIndex === 0}
          aria-label="Previous simulation step"
        >
          ←
        </button>
        <input
          className="stage-slider"
          type="range"
          min="0"
          max={Math.max(0, stages.length - 1)}
          value={safeIndex}
          onChange={(event) => setStageIndex(Number(event.target.value))}
          aria-label="Simulation step"
        />
        <button
          type="button"
          className="stage-nav"
          onClick={() => moveStage(1)}
          disabled={safeIndex === stages.length - 1}
          aria-label="Next simulation step"
        >
          →
        </button>
        <span className="stage-count">
          stage {safeIndex} / {stages.length - 1}
        </span>
      </div>

      {stages.length <= 80 && (
        <div className="stage-chips" aria-label="Simulation stages">
          {stages.map((item, index) => (
            <button
              key={item.key}
              type="button"
              className={`stage-chip ${index === safeIndex ? 'current' : ''} ${
                item.dead ? 'dead' : ''
              }`}
              onClick={() => setStageIndex(index)}
              aria-pressed={index === safeIndex}
              title={item.label}
            >
              {item.short}
            </button>
          ))}
        </div>
      )}

      <div className="diagram-scroll">
        <svg
          className="nfa-svg"
          viewBox={`0 0 ${layout.width} ${layout.height}`}
          role="img"
          aria-labelledby={`${uid}-title ${uid}-desc`}
        >
          <title id={`${uid}-title`}>
            NFA diagram {pattern ? `for ${pattern}` : ''}
          </title>
          <desc id={`${uid}-desc`}>
            {nfa.stateCount} states and {nfa.edges.length} labeled transitions.
            Dashed edges are epsilon transitions. The selected simulation stage is
            highlighted.
          </desc>

          <defs>
            <marker
              id={`${uid}-arrow`}
              viewBox="0 0 10 10"
              refX="9"
              refY="5"
              markerWidth="6.5"
              markerHeight="6.5"
              orient="auto-start-reverse"
            >
              <path d="M 0 0 L 10 5 L 0 10 z" className="arrow-base" />
            </marker>
            <marker
              id={`${uid}-arrow-consumed`}
              viewBox="0 0 10 10"
              refX="9"
              refY="5"
              markerWidth="7"
              markerHeight="7"
              orient="auto-start-reverse"
            >
              <path d="M 0 0 L 10 5 L 0 10 z" className="arrow-consumed" />
            </marker>
            <marker
              id={`${uid}-arrow-epsilon`}
              viewBox="0 0 10 10"
              refX="9"
              refY="5"
              markerWidth="7"
              markerHeight="7"
              orient="auto-start-reverse"
            >
              <path d="M 0 0 L 10 5 L 0 10 z" className="arrow-epsilon" />
            </marker>
          </defs>

          {layout.edges.map((edge) => {
            const state = edgeState(edge)
            const marker = markerFor(state === 'dimmed' ? '' : state)
            return (
              <g
                key={edge.id}
                className={`nfa-edge-group kind-${edge.kind} ${state ? `is-${state}` : ''}`}
              >
                <path
                  className="nfa-edge"
                  d={edge.path}
                  markerEnd={`url(#${marker})`}
                >
                  <title>
                    {edge.fromLabel} → {edge.toLabel}: {edge.label}
                  </title>
                </path>
                <g
                  className={`edge-label ${state ? `is-${state}` : ''}`}
                  transform={`translate(${edge.labelX}, ${edge.labelY})`}
                  aria-hidden="true"
                >
                  <rect
                    x={-edge.labelWidth / 2}
                    y="-10"
                    width={edge.labelWidth}
                    height="20"
                    rx="5"
                  />
                  <text y="4" textAnchor="middle">
                    {edge.label}
                  </text>
                </g>
              </g>
            )
          })}

          {startNode && (
            <g className="start-arrow" aria-hidden="true">
              <line
                x1={startNode.x - startNode.radius - 48}
                y1={startNode.y}
                x2={startNode.x - startNode.radius - 6}
                y2={startNode.y}
                markerEnd={`url(#${uid}-arrow)`}
              />
              <text x={startNode.x - startNode.radius - 50} y={startNode.y + 4} textAnchor="end">
                start
              </text>
            </g>
          )}

          {layout.nodes.map((node) => {
            const isStart = node.index === nfa.start
            const isAccept = node.index === nfa.accept
            const classes = [
              'nfa-node',
              activeStates.has(node.index) ? 'is-active' : '',
              isStart ? 'is-start' : '',
              isAccept ? 'is-accept' : '',
            ]
              .filter(Boolean)
              .join(' ')

            return (
              <g
                key={node.index}
                className={classes}
                transform={`translate(${node.x}, ${node.y})`}
              >
                <title>
                  {node.label}
                  {isStart ? ' · start' : ''}
                  {isAccept ? ' · accept' : ''}
                  {activeStates.has(node.index) ? ' · active' : ''}
                </title>
                <circle className="node-halo" r={node.radius + 8} />
                <circle className="node-circle" r={node.radius} />
                {isAccept && <circle className="node-accept" r={node.radius - 5} />}
                <text className="node-label" textAnchor="middle" dominantBaseline="central">
                  {node.label}
                </text>
                {isAccept && (
                  <text
                    className="node-role accept-role"
                    textAnchor="middle"
                    y={node.radius + 19}
                  >
                    accept
                  </text>
                )}
              </g>
            )
          })}
        </svg>
      </div>

      <p className="scroll-hint">Scroll horizontally to see the whole diagram →</p>

      <div className="diagram-readout">
        <span className="readout-stage">{stage.label}</span>
        <span className={`readout-states ${activeStates.size === 0 ? 'empty' : ''}`}>
          Active: {activeLabels || '∅'}
        </span>
      </div>

      {stage.dead && (
        <p className="diagram-dead">
          The active-state set is empty. The NFA simulation stops before reading the
          rest of the input.
        </p>
      )}

      {!trace.agreesWithEngine && (
        <p className="trace-warning">
          The diagnostic trace disagrees with the Java matcher result. Treat the match
          result as authoritative and check the trace implementation.
        </p>
      )}
    </section>
  )
}

function defaultStage(trace) {
  if (!trace) {
    return 0
  }
  if (trace.failure?.kind === 'empty-state-set') {
    return trace.failure.index
  }
  return trace.steps?.length ?? 0
}

function buildStages(trace) {
  if (!trace) {
    return []
  }

  const stages = [
    {
      key: 'start',
      short: 'start',
      label: 'start · initial ε-closure',
      states: trace.initialStates ?? [],
      consumedEdges: [],
      epsilonEdges: trace.initialEpsilonEdges ?? [],
      dead: false,
    },
  ]

  for (const step of trace.steps ?? []) {
    stages.push({
      key: `step-${step.index}`,
      short: step.alive ? step.display : `✕${step.display}`,
      label: step.alive
        ? `after "${step.display}" · character ${step.index + 1}`
        : `blocked on "${step.display}" · character ${step.index + 1}`,
      states: step.after ?? [],
      consumedEdges: step.consumedEdges ?? [],
      epsilonEdges: step.epsilonEdges ?? [],
      dead: !step.alive,
    })
  }

  return stages
}
