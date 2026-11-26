#!/usr/bin/env node
/**
 * Build docs/feature-diagrams.html from docs/feature-diagrams.md.
 *
 * The Markdown file is the single source of truth; this script extracts its
 * headings and ```mermaid blocks and wraps them in a small viewer that renders
 * with Mermaid from a CDN. Each diagram is rendered sequentially with its own
 * id, otherwise Mermaid can emit duplicate SVG ids and the graphs bleed into
 * each other.
 *
 *   node docs/render-diagrams.mjs
 */
import { readFileSync, writeFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const here = dirname(fileURLToPath(import.meta.url))
const source = join(here, 'feature-diagrams.md')
const target = join(here, 'feature-diagrams.html')

const markdown = readFileSync(source, 'utf8')

const escapeHtml = (value) =>
  value
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')

const sections = []
let current = null
let inMermaid = false
let buffer = []

for (const line of markdown.split('\n')) {
  if (inMermaid) {
    if (line.trim() === '```') {
      current.diagrams.push(buffer.join('\n').trim())
      buffer = []
      inMermaid = false
    } else {
      buffer.push(line)
    }
    continue
  }
  if (line.trim().startsWith('```mermaid')) {
    if (!current) {
      current = { title: 'Sơ đồ', id: `section-${sections.length}`, diagrams: [] }
      sections.push(current)
    }
    inMermaid = true
    continue
  }
  const heading = /^##\s+(.+?)\s*$/.exec(line)
  if (heading) {
    current = { title: heading[1], id: `section-${sections.length}`, diagrams: [] }
    sections.push(current)
  }
}

const visible = sections.filter((section) => section.diagrams.length > 0)
const total = visible.reduce((sum, section) => sum + section.diagrams.length, 0)

const nav = visible
  .map((section) => `<li><a href="#${section.id}">${escapeHtml(section.title)}</a></li>`)
  .join('\n        ')

let diagramIndex = 0
const body = visible
  .map(
    (section) => `
      <section id="${section.id}">
        <h2>${escapeHtml(section.title)}</h2>
${section.diagrams
  .map(() => {
    const index = diagramIndex++
    return `        <figure class="diagram">
          <div class="canvas" id="diagram-${index}" data-diagram="${index}"></div>
          <figcaption>${escapeHtml(section.title)}${section.diagrams.length > 1 ? ` · ${index + 1}` : ''}</figcaption>
        </figure>`
  })
  .join('\n')}
      </section>`,
  )
  .join('\n')

const diagrams = visible.flatMap((section) => section.diagrams)

const html = `<!doctype html>
<html lang="vi">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1" />
<title>Nova Bank — Sơ đồ chức năng</title>
<style>
  :root {
    color-scheme: light;
    --ink: #16211f;
    --muted: #5c6b68;
    --line: #d9e2df;
    --paper: #ffffff;
    --bg: #f4f7f6;
    --accent: #0f766e;
  }
  * { box-sizing: border-box; }
  body {
    margin: 0;
    background: var(--bg);
    color: var(--ink);
    font: 15px/1.55 ui-sans-serif, system-ui, -apple-system, "Segoe UI", sans-serif;
  }
  header {
    padding: 32px clamp(20px, 5vw, 56px) 24px;
    background: var(--paper);
    border-bottom: 1px solid var(--line);
  }
  header h1 { margin: 0 0 6px; font-size: 26px; letter-spacing: -0.02em; }
  header p { margin: 0; color: var(--muted); max-width: 72ch; }
  #status { margin-top: 10px; font-size: 13px; color: var(--muted); }
  #status[data-error="true"] { color: #b42318; }
  .layout {
    display: grid;
    grid-template-columns: 260px minmax(0, 1fr);
    gap: 32px;
    align-items: start;
    padding: 28px clamp(20px, 5vw, 56px) 80px;
  }
  nav {
    position: sticky;
    top: 20px;
    max-height: calc(100vh - 40px);
    overflow: auto;
    background: var(--paper);
    border: 1px solid var(--line);
    border-radius: 12px;
    padding: 14px;
  }
  nav p { margin: 0 0 8px; font-size: 12px; text-transform: uppercase; letter-spacing: .08em; color: var(--muted); }
  nav ol { margin: 0; padding-left: 18px; display: grid; gap: 4px; }
  nav a { color: var(--ink); text-decoration: none; }
  nav a:hover { color: var(--accent); }
  main { display: grid; gap: 22px; min-width: 0; }
  section {
    background: var(--paper);
    border: 1px solid var(--line);
    border-radius: 14px;
    padding: 20px;
    scroll-margin-top: 16px;
  }
  section h2 { margin: 0 0 14px; font-size: 18px; }
  .diagram { margin: 0 0 14px; }
  .diagram:last-child { margin-bottom: 0; }
  .canvas { display: flex; justify-content: center; overflow-x: auto; min-height: 40px; }
  .canvas > svg { max-width: 100%; height: auto; }
  figcaption { margin-top: 8px; font-size: 12px; color: var(--muted); text-align: center; }
  .canvas--error {
    display: block;
    padding: 12px 14px;
    border: 1px dashed #d92d20;
    border-radius: 10px;
    color: #b42318;
    background: #fef3f2;
    font: 13px/1.5 ui-monospace, SFMono-Regular, Menlo, monospace;
    white-space: pre-wrap;
  }
  @media (max-width: 900px) {
    .layout { grid-template-columns: 1fr; }
    nav { position: static; max-height: none; }
  }
  @media print {
    body { background: #fff; }
    nav { display: none; }
    .layout { display: block; padding: 0; }
    section { break-inside: avoid; border: none; padding: 8px 0; }
  }
</style>
</head>
<body>
<header>
  <h1>Nova Bank — Sơ đồ từng chức năng</h1>
  <p>Sinh từ <code>docs/feature-diagrams.md</code>. Sơ đồ bám theo code hiện tại; mỗi hình cho biết màn hình, API và nhánh lỗi.</p>
  <p id="status">Đang render ${total} sơ đồ…</p>
</header>
<div class="layout">
  <nav>
    <p>Mục lục</p>
    <ol>
        ${nav}
    </ol>
  </nav>
  <main>
${body}
  </main>
</div>
<script id="diagram-sources" type="application/json">${JSON.stringify(diagrams).replaceAll('<', '\\u003c')}</script>
<script type="module">
  import mermaid from 'https://cdn.jsdelivr.net/npm/mermaid@11/dist/mermaid.esm.min.mjs'

  mermaid.initialize({
    startOnLoad: false,
    theme: 'base',
    themeVariables: {
      fontFamily: 'ui-sans-serif, system-ui, -apple-system, "Segoe UI", sans-serif',
      primaryColor: '#e6f4f1',
      primaryTextColor: '#16211f',
      primaryBorderColor: '#0f766e',
      lineColor: '#5c6b68',
      secondaryColor: '#f4f7f6',
      tertiaryColor: '#ffffff',
      noteBkgColor: '#fff7e6',
      noteBorderColor: '#d9b26a',
      noteTextColor: '#4a3a16',
      actorBkg: '#e6f4f1',
      actorBorder: '#0f766e',
      signalColor: '#16211f',
      labelBackground: '#ffffff',
    },
    flowchart: { htmlLabels: true, curve: 'basis', padding: 12 },
    sequence: { useMaxWidth: true, wrap: true, width: 160 },
  })

  const sources = JSON.parse(document.getElementById('diagram-sources').textContent)
  const status = document.getElementById('status')
  const failures = []

  // Sequential rendering keeps every SVG id unique; parallel runs can collide.
  for (let index = 0; index < sources.length; index += 1) {
    const container = document.getElementById('diagram-' + index)
    try {
      const { svg } = await mermaid.render('nova-diagram-' + index, sources[index])
      container.innerHTML = svg
    } catch (error) {
      failures.push({ index, message: String(error?.message ?? error) })
      container.classList.add('canvas--error')
      container.textContent = 'Lỗi cú pháp sơ đồ ' + index + ': ' + (error?.message ?? error)
      console.error('Diagram ' + index + ' failed', error)
    }
  }

  status.textContent = failures.length
    ? \`Render \${sources.length - failures.length}/\${sources.length} sơ đồ — \${failures.length} lỗi (xem khung đỏ).\`
    : \`Đã render đủ \${sources.length}/\${sources.length} sơ đồ.\`
  status.dataset.error = failures.length ? 'true' : 'false'
</script>
</body>
</html>
`

writeFileSync(target, html)
console.log(`Rendered ${visible.length} sections / ${total} diagrams → ${target}`)
