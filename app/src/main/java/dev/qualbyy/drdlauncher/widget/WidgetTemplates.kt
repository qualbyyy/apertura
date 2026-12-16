package dev.qualbyy.drdlauncher.widget

object WidgetTemplates {

    val SWISS_CLOCK = """
<!DOCTYPE html>
<html lang="ru">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no" />
<style>
  body {
    height: 100vh; width: 100vw; overflow: hidden;
    display: flex; flex-direction: column; justify-content: space-between;
    padding: calc(var(--drd-safe-top, 0px) + clamp(8px, 4vh, 22px)) clamp(10px, 6vw, 28px) calc(var(--drd-safe-bottom, 0px) + clamp(8px, 4vh, 28px));
  }
  .top { display: flex; justify-content: space-between; font-size: clamp(9px, 3vmin, 11px); letter-spacing: 0.14em; text-transform: uppercase; color: var(--drd-ink-3); }
  .clock { font-family: var(--drd-font-display); font-size: clamp(22px, 18vmin, 88px); font-weight: 300; letter-spacing: -0.04em; line-height: 0.94; color: var(--drd-ink); }
  .date { margin-top: clamp(4px, 2vh, 14px); font-size: clamp(11px, 3.5vmin, 15px); color: var(--drd-ink-2); }
  .track { height: 1px; background: var(--drd-border); margin-top: clamp(6px, 3vh, 26px); overflow: hidden; }
  .fill { height: 100%; background: var(--drd-accent); width: 0%; transition: width .5s linear; }
  @media (max-height: 150px) { .top, .track { display: none; } }
</style>
</head>
<body>
  <div class="top">
    <span id="mode">focus</span>
    <span id="bat">--%</span>
  </div>
  <div>
    <div class="clock" id="time">00:00</div>
    <div class="date" id="date">...</div>
    <div class="track"><div class="fill" id="sec"></div></div>
  </div>
  <div></div>
<script>
  function tick() {
    const d = new Date();
    document.getElementById('time').textContent =
      String(d.getHours()).padStart(2,'0') + ':' + String(d.getMinutes()).padStart(2,'0');
    document.getElementById('date').textContent =
      d.toLocaleDateString(navigator.language || 'ru-RU', { weekday: 'long', day: 'numeric', month: 'long' }).toLowerCase();
    document.getElementById('sec').style.width = ((d.getSeconds() / 59) * 100) + '%';
    if (window.DRD) {
      try {
        const b = JSON.parse(DRD.getBattery());
        document.getElementById('bat').textContent = b.level + '%' + (b.charging ? ' · +' : '');
        document.getElementById('mode').textContent = DRD.getMode().toLowerCase();
      } catch (e) {}
    }
  }
  tick();
  setInterval(tick, 1000);
</script>
</body>
</html>
    """.trimIndent()

    val BRAUN_ANALOG = """
<!DOCTYPE html>
<html lang="ru">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no" />
<style>
  body {
    height: 100vh; width: 100vw; overflow: hidden;
    display: flex; flex-direction: column; align-items: center; justify-content: space-between;
    padding: calc(var(--drd-safe-top, 0px) + clamp(6px, 3vh, 20px)) clamp(8px, 5vw, 24px) calc(var(--drd-safe-bottom, 0px) + clamp(6px, 3vh, 28px));
  }
  .label { font-size: 11px; letter-spacing: 0.16em; text-transform: uppercase; color: var(--drd-ink-3); }
  svg { width: min(74vmin, 310px); height: min(74vmin, 310px); }
  .date { font-family: var(--drd-font-display); font-size: clamp(11px, 3.5vmin, 16px); color: var(--drd-ink-2); letter-spacing: -0.02em; }
  @media (max-height: 150px) { .date { display: none; } svg { width: 88vmin; height: 88vmin; } }
</style>
</head>
<body>
  <div></div>
  <svg viewBox="0 0 200 200">
    <circle cx="100" cy="100" r="94" fill="var(--drd-surface)" stroke="var(--drd-border)" stroke-width="1"/>
    <g id="ticks" stroke="var(--drd-ink-3)" stroke-width="1.2"></g>
    <line id="hr" x1="100" y1="106" x2="100" y2="52" stroke="var(--drd-ink)" stroke-width="3.2" stroke-linecap="round"/>
    <line id="mn" x1="100" y1="108" x2="100" y2="30" stroke="var(--drd-ink)" stroke-width="2" stroke-linecap="round"/>
    <line id="sc" x1="100" y1="116" x2="100" y2="24" stroke="var(--drd-accent)" stroke-width="1.2" stroke-linecap="round"/>
    <circle cx="100" cy="100" r="3.2" fill="var(--drd-ink)"/>
  </svg>
  <div class="date" id="date"></div>
<script>
  const ticks = document.getElementById('ticks');
  for (let i = 0; i < 60; i++) {
    const a = (i * 6) * Math.PI / 180;
    const r1 = i % 5 === 0 ? 82 : 87;
    const l = document.createElementNS('http://www.w3.org/2000/svg', 'line');
    l.setAttribute('x1', 100 + r1 * Math.sin(a));
    l.setAttribute('y1', 100 - r1 * Math.cos(a));
    l.setAttribute('x2', 100 + 91 * Math.sin(a));
    l.setAttribute('y2', 100 - 91 * Math.cos(a));
    if (i % 5 === 0) l.setAttribute('stroke', 'var(--drd-ink-2)');
    ticks.appendChild(l);
  }
  function update() {
    const d = new Date();
    const s = d.getSeconds();
    const m = d.getMinutes() + s / 60;
    const h = (d.getHours() % 12) + m / 60;
    document.getElementById('hr').setAttribute('transform', 'rotate(' + (h * 30) + ' 100 100)');
    document.getElementById('mn').setAttribute('transform', 'rotate(' + (m * 6) + ' 100 100)');
    document.getElementById('sc').setAttribute('transform', 'rotate(' + (s * 6) + ' 100 100)');
    document.getElementById('date').textContent = d.toLocaleDateString(navigator.language || 'ru-RU', { day: 'numeric', month: 'long' }).toLowerCase();
  }
  update();
  setInterval(update, 1000);
</script>
</body>
</html>
    """.trimIndent()

    val DAY_MATRIX = """
<!DOCTYPE html>
<html lang="ru">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no" />
<style>
  body {
    height: 100vh; width: 100vw; overflow: hidden;
    display: flex; flex-direction: column; justify-content: space-between;
    padding: calc(var(--drd-safe-top, 0px) + clamp(8px, 3vh, 20px)) clamp(10px, 6vw, 28px) calc(var(--drd-safe-bottom, 0px) + clamp(8px, 3vh, 32px));
  }
  .head { display: flex; justify-content: space-between; font-size: clamp(9px, 3vmin, 11px); letter-spacing: 0.14em; text-transform: uppercase; color: var(--drd-ink-3); }
  .pct { font-family: var(--drd-font-display); font-size: clamp(22px, 14vmin, 52px); font-weight: 300; letter-spacing: -0.04em; color: var(--drd-ink); }
  .grid { display: grid; grid-template-columns: repeat(6, 1fr); gap: clamp(4px, 2.5vmin, 14px); margin-top: clamp(6px, 3vh, 24px); }
  .dot { aspect-ratio: 1; border-radius: 50%; background: var(--drd-border); transition: background .3s; }
  .dot.done { background: var(--drd-ink-2); }
  .dot.now { background: var(--drd-accent); transform: scale(1.25); }
  .sub { font-size: clamp(10px, 3vmin, 13px); color: var(--drd-ink-2); }
  @media (max-height: 160px) { .head, .sub { display: none; } }
</style>
</head>
<body>
  <div class="head"><span>ритм дня</span><span id="hrs">-- / 24</span></div>
  <div>
    <div class="pct" id="pct">0%</div>
    <div class="grid" id="grid"></div>
  </div>
  <div class="sub" id="sub">...</div>
<script>
  function render() {
    const d = new Date();
    const h = d.getHours();
    const pct = Math.round(((h * 60 + d.getMinutes()) / 1440) * 100);
    document.getElementById('pct').textContent = pct + '%';
    document.getElementById('hrs').textContent = h + ' / 24 ч';
    document.getElementById('sub').textContent = 'осталось ' + (23 - h) + ' ч ' + (59 - d.getMinutes()) + ' мин';
    const g = document.getElementById('grid');
    g.innerHTML = '';
    for (let i = 0; i < 24; i++) {
      const el = document.createElement('div');
      el.className = 'dot' + (i < h ? ' done' : i === h ? ' now' : '');
      g.appendChild(el);
    }
  }
  render();
  setInterval(render, 60000);
</script>
</body>
</html>
    """.trimIndent()

    val EXIF_FRAME = """
<!DOCTYPE html>
<html lang="ru">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no" />
<style>
  body {
    height: 100vh; width: 100vw; overflow: hidden;
    display: flex; flex-direction: column; justify-content: space-between;
    padding: calc(var(--drd-safe-top, 0px) + clamp(8px, 3vh, 20px)) clamp(10px, 6vw, 28px) calc(var(--drd-safe-bottom, 0px) + clamp(8px, 3vh, 32px));
  }
  .meta { font-family: var(--drd-font-mono); font-size: clamp(9px, 3vmin, 11px); letter-spacing: 0.1em; color: var(--drd-ink-3); text-transform: uppercase; }
  .quote {
    font-family: var(--drd-font-display); font-size: clamp(14px, 7vmin, 30px); line-height: 1.25;
    letter-spacing: -0.02em; color: var(--drd-ink); font-weight: 300;
    outline: none; user-select: text; -webkit-user-select: text;
  }
  .edit { margin-top: clamp(6px, 2vh, 18px); font-size: clamp(10px, 2.8vmin, 12px); color: var(--drd-ink-3); }
  @media (max-height: 150px) { .edit { display: none; } }
</style>
</head>
<body>
  <div class="meta" id="stamp">заметка</div>
  <div>
    <div class="quote" id="note" contenteditable="true" spellcheck="false">тапни, чтобы оставить мысль дня</div>
    <div class="edit" id="hint">тапни на текст для правки</div>
  </div>
  <div></div>
<script>
  const noteEl = document.getElementById('note');
  const hintEl = document.getElementById('hint');
  function load() {
    document.getElementById('stamp').textContent = new Date().toLocaleDateString(navigator.language || 'ru-RU', { day: '2-digit', month: '2-digit', year: 'numeric' });
    if (window.DRD) {
      const saved = DRD.getStorage('thought');
      if (saved) noteEl.textContent = saved;
    }
  }
  noteEl.addEventListener('focus', () => {
    if (noteEl.textContent.trim() === 'тапни, чтобы оставить мысль дня') noteEl.textContent = '';
    hintEl.textContent = 'сохраняется автоматически';
  });
  noteEl.addEventListener('input', () => {
    if (window.DRD) DRD.setStorage('thought', noteEl.textContent.trim());
  });
  noteEl.addEventListener('blur', () => {
    const val = noteEl.textContent.trim();
    if (!val) noteEl.textContent = 'тапни, чтобы оставить мысль дня';
    hintEl.textContent = 'тапни на текст для правки';
  });
  load();
</script>
</body>
</html>
    """.trimIndent()

    val AI_BRIEF = """
<!DOCTYPE html>
<html lang="ru">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no" />
<style>
  body {
    height: 100vh; width: 100vw; overflow: hidden;
    display: flex; flex-direction: column; justify-content: space-between;
    padding: calc(var(--drd-safe-top, 0px) + clamp(8px, 3vh, 20px)) clamp(10px, 6vw, 28px) calc(var(--drd-safe-bottom, 0px) + clamp(8px, 3vh, 32px));
  }
  .top { font-size: clamp(9px, 3vmin, 11px); letter-spacing: 0.14em; text-transform: uppercase; color: var(--drd-ink-3); }
  .text { font-family: var(--drd-font-display); font-size: clamp(13px, 5.5vmin, 24px); line-height: 1.35; letter-spacing: -0.02em; color: var(--drd-ink); font-weight: 300; }
  .btn { font-size: clamp(10px, 3vmin, 13px); color: var(--drd-ink-2); border-bottom: 1px solid var(--drd-border); padding-bottom: 4px; align-self: flex-start; }
</style>
</head>
<body>
  <div class="top">ai · фокус</div>
  <div class="text" id="out">нажми обновить, чтобы получить короткий фокус на сейчас</div>
  <div class="btn" onclick="ask()">обновить через ai</div>
<script>
  window.onBrief = function(txt, err) {
    document.getElementById('out').textContent = err ? ('ошибка: ' + err) : txt;
    if (txt && window.DRD) DRD.setStorage('brief', txt);
  };
  function ask() {
    if (!window.DRD) return;
    document.getElementById('out').textContent = '...';
    const mode = DRD.getMode();
    DRD.askAI('Дай 1 очень короткую практичную мысль для режима ' + mode + ' (максимум 16 слов, без кавычек).', 'onBrief');
  }
  if (window.DRD) {
    const cached = DRD.getStorage('brief');
    if (cached) document.getElementById('out').textContent = cached;
  }
</script>
</body>
</html>
    """.trimIndent()

    val ALL: List<Pair<String, String>> = listOf(
        "Швейцарские часы" to SWISS_CLOCK,
        "Циферблат Braun" to BRAUN_ANALOG,
        "Матрица дня" to DAY_MATRIX,
        "Мысль дня" to EXIF_FRAME,
        "AI-фокус" to AI_BRIEF
    )
}
