/*
 * <hexa-chart>: disegna con Chart.js il ChartSpec (JSON) che il server mette in un <script type="application/json"> figlio. Il server decide cosa mostrare;
 * qui non ci sono dati, colori o testi: i colori si leggono dagli span `data-tone` del fragment (classi dei token, chiaro e scuro), i testi stanno nella spec.
 * Chart.js (chart.umd.js, MIT, accanto a questo file) si carica al primo grafico: le pagine senza grafici non lo scaricano.
 */
const LIB = new URL('chart.umd.js', import.meta.url).href;
let loading = null;

function loadChartJs() {
  if (window.Chart) return Promise.resolve();
  if (!loading) {
    loading = new Promise((resolve, reject) => {
      const s = document.createElement('script');
      s.src = LIB;
      s.onload = resolve;
      s.onerror = () => { loading = null; reject(new Error('chart.js')); };
      document.head.append(s);
    });
  }
  return loading;
}

/** Le linee di riferimento (tratteggiate, con l'etichetta): opzioni in plugins.hexaReference, una lista. L'obiettivo ha l'etichetta a destra sopra la linea, la media a sinistra sotto. */
const referencePlugin = {
  id: 'hexaReference',
  afterDatasetsDraw(chart, _args, opts) {
    if (!opts) return;
    const { ctx, chartArea: { left, right }, scales: { y } } = chart;
    for (const r of opts.lines) {
      const py = y.getPixelForValue(r.value);
      ctx.save();
      ctx.strokeStyle = r.color;
      ctx.fillStyle = r.color;
      ctx.lineWidth = 1.5;
      ctx.setLineDash(r.dash);
      ctx.beginPath();
      ctx.moveTo(left, py);
      ctx.lineTo(right, py);
      ctx.stroke();
      ctx.setLineDash([]);
      ctx.font = '12px ' + opts.font;
      ctx.textAlign = r.side;
      ctx.fillText(r.label, r.side === 'right' ? right : left, r.side === 'right' ? py - 4 : py + 13);
      ctx.restore();
    }
  },
};

class HexaChart extends HTMLElement {
  #chart = null;
  #spec = null;
  #observer = null;
  #redraw = 0;
  #dark = null;

  connectedCallback() {
    const raw = this.querySelector('script[type="application/json"]');
    try {
      this.#spec = JSON.parse(raw.textContent);
    } catch {
      console.warn('hexa-chart: spec non valida');
      return;
    }
    loadChartJs().then(() => { if (this.isConnected) this.#draw(); }).catch(() => console.warn('hexa-chart: Chart.js non caricato'));
    // Il tema cambia classe o attributo dell'<html>, o la preferenza del sistema: si ridisegna coi nuovi colori.
    this.#observer = new MutationObserver(() => this.#scheduleRedraw());
    this.#observer.observe(document.documentElement, { attributes: true, attributeFilter: ['class', 'data-theme', 'style'] });
    this.#dark = window.matchMedia('(prefers-color-scheme: dark)');
    this.#dark.addEventListener('change', this.#onScheme);
  }

  disconnectedCallback() {
    this.#observer?.disconnect();
    this.#dark?.removeEventListener('change', this.#onScheme);
    clearTimeout(this.#redraw);
    this.#chart?.destroy();
    this.#chart = null;
  }

  #onScheme = () => this.#scheduleRedraw();

  #scheduleRedraw() {
    clearTimeout(this.#redraw);
    this.#redraw = setTimeout(() => { if (window.Chart && this.isConnected) this.#draw(); }, 60);
  }

  #color(tone) {
    const probe = this.querySelector('[data-tone="' + tone + '"]');
    if (!probe) return '#888';
    const style = getComputedStyle(probe);
    return probe.dataset.prop === 'background' ? style.backgroundColor : style.color;
  }

  #draw() {
    const spec = this.#spec;
    const canvas = this.querySelector('canvas');
    const brand = { brand: this.#color('brand'), ink: this.#color('ink'), muted: this.#color('muted'), line: this.#color('line') };
    const font = getComputedStyle(this).fontFamily;
    const nf = (decimals) => new Intl.NumberFormat(spec.locale, { maximumFractionDigits: decimals });
    const links = spec.links || [];
    const base = (this.dataset.base || '/').replace(/\/$/, '');

    // Serie «di contatto»: una barra trasparente a tutta altezza per OGNI punto, su un asse nascosto 0..1. Da' a ogni colonna un elemento da puntare,
    // quindi il tooltip c'e' anche per i giorni senza valore («non registrato») e il click funziona su tutta la colonna.
    const hit = {
      type: 'bar', label: '', data: spec.labels.map(() => 1), yAxisID: 'hit', order: 9, grouped: false,
      backgroundColor: 'transparent', borderWidth: 0, categoryPercentage: 1, barPercentage: 1,
    };
    // Un valore senza vicini (buco a sinistra e a destra) non ha segmenti: senza marcatore sparirebbe. Con spanGaps la linea lo collega, quindi niente.
    const isolated = (s, i) => s.type === 'line' && !s.spanGaps && s.values[i] != null && s.values[i - 1] == null && s.values[i + 1] == null;
    const datasets = [hit, ...spec.series.map((s) => {
      const bar = s.type === 'bar';
      return {
        type: s.type, label: s.label, data: s.values, yAxisID: s.axis === 'right' ? 'right' : 'y',
        order: bar ? 5 : 1, borderColor: brand[s.tone] || brand.brand, backgroundColor: brand[s.tone] || brand.brand,
        borderWidth: bar ? 0 : 2, borderDash: s.dashed ? [5, 4] : [], borderRadius: bar ? 4 : 0, borderSkipped: 'start', grouped: false,
        pointRadius: (c) => (isolated(s, c.dataIndex) ? 3 : 0), pointHoverRadius: (c) => (isolated(s, c.dataIndex) ? 5 : 0), spanGaps: s.spanGaps, tension: 0, maxBarThickness: 24,
      };
    })];

    const axis = (a, side) => {
      const ref = spec.reference && side === 'left' ? Number(spec.reference.value) : null;
      const o = {
        position: side, beginAtZero: a.zeroBased, grace: a.zeroBased ? '8%' : '10%',
        grid: { drawOnChartArea: side === 'left', color: (c) => (c.tick.value === 0 ? brand.muted : brand.line), lineWidth: (c) => (c.tick.value === 0 ? 1.5 : 1) },
        border: { display: false },
        ticks: { color: brand.muted, maxTicksLimit: 5, callback: (v) => nf(a.decimals).format(v) + (a.unit ? ' ' + a.unit : '') },
      };
      // La linea dell'obiettivo conta per la scala (e lascia posto alla sua etichetta sopra la linea).
      if (ref != null) o.suggestedMax = ref + Math.abs(ref) * 0.05;
      return o;
    };
    const scales = {
      x: { grid: { display: false }, border: { color: brand.line }, ticks: { color: brand.muted, maxRotation: 0, autoSkip: true, maxTicksLimit: 6 } },
      y: axis(spec.left, 'left'),
      hit: { display: false, min: 0, max: 1 },
    };
    if (spec.right) scales.right = axis(spec.right, 'right');

    const options = {
      responsive: true, maintainAspectRatio: false, animation: false,
      scales,
      interaction: { mode: 'index', intersect: false },
      font: { family: font, size: 12 },
      onHover: (e, els) => { e.native.target.style.cursor = els.length && links.length ? 'pointer' : 'default'; },
      onClick: (e) => {
        const at = this.#chart.getElementsAtEventForMode(e.native, 'index', { intersect: false }, true);
        const url = at.length ? links[at[0].index] : null;
        if (url) window.location.assign(base + url);
      },
      plugins: {
        legend: {
          display: spec.legend,
          labels: { color: brand.ink, boxWidth: 12, filter: (item) => item.text !== '' },
        },
        tooltip: {
          filter: (item) => item.datasetIndex === 0,
          displayColors: false,
          callbacks: { title: () => '', label: (item) => spec.tips[item.dataIndex] },
        },
        hexaReference: spec.reference || spec.average ? { font, lines: [
          ...(spec.reference ? [{ value: Number(spec.reference.value), label: spec.reference.label, color: brand.ink, dash: [4, 3], side: 'right' }] : []),
          ...(spec.average ? [{ value: Number(spec.average.value), label: spec.average.label, color: brand.brand, dash: [1, 4], side: 'left' }] : []),
        ] } : null,
      },
    };

    this.#chart?.destroy();
    this.#chart = new window.Chart(canvas, { data: { labels: spec.labels, datasets }, options, plugins: [referencePlugin] });
  }
}

if (!customElements.get('hexa-chart')) customElements.define('hexa-chart', HexaChart);
