const NODE_RADIUS = 25
const X_GAP = 172
const Y_GAP = 98
const MARGIN_LEFT = 110
const MARGIN_TOP = 112
const MARGIN_RIGHT = 64
const MARGIN_BOTTOM = 86

/**
 * Turns the serialized NFA from the Java API into SVG positions.
 *
 * States are placed in left-to-right BFS layers. Forward edges are gentle
 * curves; cycles and self-loops are routed around the outside so the diagram
 * stays readable.
 */
export function layoutNfa(nfa) {
  const states = Array.isArray(nfa?.states) ? nfa.states : []
  const edges = Array.isArray(nfa?.edges) ? nfa.edges : []
  const nodesByIndex = new Map(states.map((state) => [state.index, state]))
  const outgoing = new Map(states.map((state) => [state.index, []]))
  const incoming = new Map(states.map((state) => [state.index, []]))

  for (const edge of edges) {
    if (!nodesByIndex.has(edge.from) || !nodesByIndex.has(edge.to)) {
      continue
    }
    outgoing.get(edge.from).push(edge)
    incoming.get(edge.to).push(edge)
  }

  const layers = assignLayers(states, outgoing, nfa.start)
  orderLayers(layers, incoming, outgoing)

  const maxRows = Math.max(1, ...layers.map((layer) => layer.length))
  const centerY = MARGIN_TOP + ((maxRows - 1) * Y_GAP) / 2
  const nodesByLayer = []
  const nodes = new Map()

  layers.forEach((layer, layerIndex) => {
    const layerHeight = (layer.length - 1) * Y_GAP
    const top = centerY - layerHeight / 2
    const placed = layer.map((state, row) => {
      const node = {
        ...state,
        layer: layerIndex,
        row,
        x: MARGIN_LEFT + layerIndex * X_GAP,
        y: top + row * Y_GAP,
        radius: NODE_RADIUS,
      }
      nodes.set(node.index, node)
      return node
    })
    nodesByLayer.push(placed)
  })

  const maxLayer = Math.max(0, layers.length - 1)
  const maxNodeY = Math.max(...Array.from(nodes.values(), (node) => node.y + node.radius), 0)
  const baseHeight = Math.max(260, maxNodeY + MARGIN_BOTTOM)
  const width = Math.max(340, MARGIN_LEFT + maxLayer * X_GAP + MARGIN_RIGHT)

  const backEdges = []
  const pairCounts = new Map()
  for (const edge of edges) {
    const from = nodes.get(edge.from)
    const to = nodes.get(edge.to)
    if (!from || !to) {
      continue
    }
    if (edge.from === edge.to) {
      continue
    }
    if (to.layer <= from.layer) {
      backEdges.push(edge)
    } else {
      const key = `${edge.from}-${edge.to}`
      pairCounts.set(key, (pairCounts.get(key) ?? 0) + 1)
    }
  }

  const laneSpacing = 18
  const backBaseY = maxNodeY + 54
  const backLane = new Map()
  backEdges.forEach((edge, index) => {
    backLane.set(edge.id, backBaseY + index * laneSpacing)
  })
  const height = backEdges.length
    ? Math.max(
        baseHeight,
        backBaseY + (backEdges.length - 1) * laneSpacing + 54,
      )
    : baseHeight

  const pairSeen = new Map()
  const laidOutEdges = edges
    .map((edge) => {
      const from = nodes.get(edge.from)
      const to = nodes.get(edge.to)
      if (!from || !to) {
        return null
      }

      if (edge.from === edge.to) {
        return layoutSelfLoop(edge, from)
      }
      if (to.layer <= from.layer) {
        return layoutBackEdge(edge, from, to, backLane.get(edge.id) ?? backBaseY)
      }

      const key = `${edge.from}-${edge.to}`
      const total = pairCounts.get(key) ?? 1
      const seen = pairSeen.get(key) ?? 0
      pairSeen.set(key, seen + 1)
      const offset = total > 1 ? (seen - (total - 1) / 2) * 16 : 0
      return layoutForwardEdge(edge, from, to, offset)
    })
    .filter(Boolean)

  return {
    width,
    height,
    nodes: Array.from(nodes.values()),
    edges: laidOutEdges,
  }
}

function assignLayers(states, outgoing, startIndex) {
  const layerByIndex = new Map()
  const visit = (root) => {
    if (!states.some((state) => state.index === root)) {
      return
    }
    layerByIndex.set(root, 0)
    const queue = [root]
    while (queue.length > 0) {
      const current = queue.shift()
      const nextLayer = layerByIndex.get(current) + 1
      for (const edge of outgoing.get(current) ?? []) {
        if (layerByIndex.has(edge.to)) {
          continue
        }
        layerByIndex.set(edge.to, nextLayer)
        queue.push(edge.to)
      }
    }
  }

  visit(startIndex)
  // Defensive: a malformed NFA could contain a state that is not reachable
  // from start. Render it instead of silently dropping it.
  for (const state of states) {
    if (!layerByIndex.has(state.index)) {
      visit(state.index)
    }
  }

  const maxLayer = Math.max(0, ...layerByIndex.values())
  const layers = Array.from({ length: maxLayer + 1 }, () => [])
  for (const state of states) {
    layers[layerByIndex.get(state.index)].push(state)
  }
  for (const layer of layers) {
    layer.sort((a, b) => a.index - b.index)
  }
  return layers
}

/**
 * A few barycenter sweeps reduce avoidable crossings. This is intentionally
 * small: the diagrams are Thompson NFAs, not arbitrary large graphs.
 */
function orderLayers(layers, incoming, outgoing) {
  for (let pass = 0; pass < 4; pass++) {
    const downward = pass % 2 === 0
    const indexes = Array.from(
      { length: Math.max(0, layers.length - 1) },
      (_, index) => (downward ? index + 1 : layers.length - 2 - index),
    )

    for (const layerIndex of indexes) {
      const reference = layers[downward ? layerIndex - 1 : layerIndex + 1]
      if (!reference || reference.length === 0) {
        continue
      }
      const referencePosition = new Map(
        reference.map((state, position) => [state.index, position]),
      )
      const currentPosition = new Map(
        layers[layerIndex].map((state, position) => [state.index, position]),
      )

      const scored = layers[layerIndex].map((state) => {
        const neighborEdges = downward
          ? incoming.get(state.index) ?? []
          : outgoing.get(state.index) ?? []
        const positions = neighborEdges
          .map((edge) => referencePosition.get(downward ? edge.from : edge.to))
          .filter((position) => position !== undefined)
        const score =
          positions.length > 0
            ? positions.reduce((sum, position) => sum + position, 0) / positions.length
            : currentPosition.get(state.index)
        return { state, score }
      })

      scored.sort(
        (left, right) => left.score - right.score || left.state.index - right.state.index,
      )
      layers[layerIndex] = scored.map((entry) => entry.state)
    }
  }
}

function layoutForwardEdge(edge, from, to, offset) {
  const dx = to.x - from.x
  const dy = to.y - from.y
  const length = Math.max(1, Math.hypot(dx, dy))
  const ux = dx / length
  const uy = dy / length
  const start = {
    x: from.x + ux * (from.radius + 2),
    y: from.y + uy * (from.radius + 2),
  }
  const end = {
    x: to.x - ux * (to.radius + 5),
    y: to.y - uy * (to.radius + 5),
  }

  let control1
  let control2
  if (Math.abs(dx) >= Math.abs(dy)) {
    control1 = { x: start.x + dx * 0.42, y: start.y + offset }
    control2 = { x: end.x - dx * 0.42, y: end.y + offset }
  } else {
    control1 = { x: start.x + offset, y: start.y + dy * 0.42 }
    control2 = { x: end.x + offset, y: end.y - dy * 0.42 }
  }

  return {
    ...edge,
    path: cubicPath(start, control1, control2, end),
    labelX: cubicPoint(start, control1, control2, end, 0.5).x,
    labelY: cubicPoint(start, control1, control2, end, 0.5).y - 1,
    labelWidth: labelWidth(edge.label),
    fromLabel: from.label,
    toLabel: to.label,
    outside: false,
  }
}

function layoutBackEdge(edge, from, to, laneY) {
  const start = { x: from.x, y: from.y + from.radius }
  const end = { x: to.x, y: to.y + to.radius }
  const control1 = { x: from.x, y: laneY }
  const control2 = { x: to.x, y: laneY }
  const midpoint = cubicPoint(start, control1, control2, end, 0.5)

  return {
    ...edge,
    path: cubicPath(start, control1, control2, end),
    labelX: midpoint.x,
    labelY: midpoint.y,
    labelWidth: labelWidth(edge.label),
    fromLabel: from.label,
    toLabel: to.label,
    outside: true,
  }
}

function layoutSelfLoop(edge, node) {
  const start = { x: node.x - 11, y: node.y - node.radius + 3 }
  const end = { x: node.x + 11, y: node.y - node.radius + 3 }
  const control1 = { x: node.x - 54, y: node.y - node.radius - 48 }
  const control2 = { x: node.x + 54, y: node.y - node.radius - 48 }

  return {
    ...edge,
    path: cubicPath(start, control1, control2, end),
    labelX: node.x,
    labelY: node.y - node.radius - 50,
    labelWidth: labelWidth(edge.label),
    fromLabel: node.label,
    toLabel: node.label,
    outside: true,
  }
}

function cubicPath(start, control1, control2, end) {
  return `M ${round(start.x)} ${round(start.y)} C ${round(control1.x)} ${round(
    control1.y,
  )}, ${round(control2.x)} ${round(control2.y)}, ${round(end.x)} ${round(end.y)}`
}

function cubicPoint(start, control1, control2, end, t) {
  const inverse = 1 - t
  const a = inverse ** 3
  const b = 3 * inverse ** 2 * t
  const c = 3 * inverse * t ** 2
  const d = t ** 3
  return {
    x: a * start.x + b * control1.x + c * control2.x + d * end.x,
    y: a * start.y + b * control1.y + c * control2.y + d * end.y,
  }
}

function labelWidth(label) {
  return Math.max(24, String(label ?? '').length * 7.5 + 10)
}

function round(value) {
  return Math.round(value * 10) / 10
}
