export const VIEWER_HTML = `<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8" />
<title>Wound Vision — Live</title>
<meta name="viewport" content="width=device-width, initial-scale=1" />
<style>
  *, *::before, *::after { box-sizing: border-box; margin: 0; padding: 0; }
  body {
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    background: #0b0f14;
    color: #e5e7eb;
    min-height: 100vh;
    padding: 32px 24px;
    font-size: 15px;
    line-height: 1.5;
  }
  .wrap { max-width: 1100px; margin: 0 auto; display: grid; grid-template-columns: 1fr 1fr; gap: 20px; }
  @media (max-width: 760px) { .wrap { grid-template-columns: 1fr; } }
  .col { display: flex; flex-direction: column; gap: 14px; }
  .card {
    background: #111827;
    border: 0.5px solid rgba(255,255,255,0.08);
    border-radius: 14px;
    padding: 18px 20px;
  }
  .status-bar {
    display: flex; align-items: center; gap: 12px;
    margin-bottom: 16px;
    grid-column: 1 / -1;
  }
  .title { font-size: 22px; font-weight: 600; letter-spacing: -0.01em; }
  .live-dot {
    width: 8px; height: 8px; border-radius: 999px;
    background: #10b981; box-shadow: 0 0 0 4px rgba(16,185,129,0.18);
    animation: pulse 2s infinite;
  }
  @keyframes pulse { 0%,100% { opacity: 1 } 50% { opacity: 0.45 } }
  .session-id { color: #6b7280; font-size: 12px; font-family: monospace; margin-left: auto; }
  .pat-row { display: flex; align-items: center; justify-content: space-between; }
  .pat-name { font-weight: 600; font-size: 16px; }
  .pat-sub { color: #9ca3af; font-size: 12px; margin-top: 2px; }
  .chip {
    font-size: 11px; padding: 4px 10px; border-radius: 999px; font-weight: 500;
    background: rgba(16,185,129,0.15); color: #6ee7b7;
  }
  .stage-badge {
    display: inline-flex; align-items: center; gap: 10px;
    padding: 10px 18px; border-radius: 999px;
    font-weight: 700; font-size: 20px;
  }
  .stage-1 { background: #fef3c7; color: #92400e; }
  .stage-2 { background: #fed7aa; color: #9a3412; }
  .stage-3 { background: #fca5a5; color: #7f1d1d; }
  .stage-4 { background: #dc2626; color: white; }
  .stage-unstageable { background: #e5e7eb; color: #1f2937; }
  .stage-dti { background: #ddd6fe; color: #5b21b6; }
  .stage-unknown { background: #1f2937; color: #9ca3af; }
  .confidence { color: #9ca3af; font-size: 13px; font-weight: 400; }
  .facts { display: grid; grid-template-columns: repeat(3, 1fr); gap: 16px; margin-top: 16px; }
  .fact-label { font-size: 10px; color: #6b7280; font-weight: 600; letter-spacing: 0.06em; }
  .fact-value { font-size: 15px; margin-top: 3px; font-weight: 500; }
  .fact-empty { color: #4b5563; font-weight: 400; }
  .section-label { font-size: 10px; color: #6b7280; font-weight: 600; letter-spacing: 0.06em; margin-bottom: 6px; }
  .note-text { font-size: 15px; line-height: 1.6; color: #d1d5db; }
  .note-empty { color: #6b7280; font-style: italic; }
  .bullet { display: flex; align-items: flex-start; gap: 8px; padding: 3px 0; font-size: 14px; color: #d1d5db; }
  .bullet-dot { color: #6b7280; }
  .esc-banner {
    background: rgba(220,38,38,0.15); color: #fca5a5;
    border: 0.5px solid rgba(220,38,38,0.4);
    padding: 12px 14px; border-radius: 10px; font-weight: 500;
  }
  .consult-card {
    background: #1f2937;
    border: 1px solid rgba(252,165,165,0.35);
    border-radius: 14px; padding: 18px 20px;
  }
  .consult-head {
    display: flex; align-items: center; gap: 10px; margin-bottom: 4px;
  }
  .consult-title { font-size: 16px; font-weight: 700; color: white; }
  .consult-pulse {
    width: 8px; height: 8px; border-radius: 999px; background: #fca5a5;
    box-shadow: 0 0 0 4px rgba(252,165,165,0.2);
    animation: pulse 1.2s infinite;
  }
  .consult-sub { color: #d1d5db; font-size: 13px; margin-bottom: 14px; }
  .consult-btns { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; }
  .btn {
    font-family: inherit; font-weight: 500; font-size: 14px;
    padding: 10px 14px; border-radius: 10px; cursor: pointer;
    border: 0.5px solid transparent; transition: transform 0.1s;
  }
  .btn:hover { transform: translateY(-1px); }
  .btn-primary { background: #15803d; color: white; }
  .btn-primary:hover { background: #166534; }
  .btn-secondary { background: #374151; color: #e5e7eb; border-color: rgba(255,255,255,0.1); }
  .btn-secondary:hover { background: #4b5563; }
  .response-shown {
    background: rgba(34,197,94,0.15); color: #bbf7d0;
    border: 0.5px solid rgba(34,197,94,0.4);
    padding: 12px 14px; border-radius: 10px; margin-top: 10px;
  }
  .signed {
    background: rgba(34,197,94,0.2); color: #bbf7d0;
    border: 0.5px solid rgba(34,197,94,0.45);
    padding: 14px; border-radius: 10px; margin-top: 10px;
    font-weight: 500;
  }
  .signed-sub { color: #86efac; font-size: 12px; margin-top: 4px; font-weight: 400; }
  .photos { display: grid; grid-template-columns: repeat(2, 1fr); gap: 10px; }
  .photos img { width: 100%; aspect-ratio: 4/3; object-fit: cover; border-radius: 10px; border: 0.5px solid rgba(255,255,255,0.08); }
  .photos-empty { color: #6b7280; font-size: 13px; padding: 24px; text-align: center; border: 1px dashed rgba(255,255,255,0.12); border-radius: 10px; }
  .plan-list {
    list-style: none; padding: 0; display: flex; flex-direction: column; gap: 8px;
    counter-reset: plan-step;
  }
  .plan-list li {
    counter-increment: plan-step;
    display: flex; align-items: flex-start; gap: 10px;
    font-size: 14px; color: #d1d5db; line-height: 1.45;
  }
  .plan-list li::before {
    content: counter(plan-step);
    flex: 0 0 22px; height: 22px; border-radius: 999px;
    background: rgba(110,231,183,0.18); color: #6ee7b7;
    font-size: 11px; font-weight: 700;
    display: inline-flex; align-items: center; justify-content: center;
    margin-top: 1px;
  }
  .transcript-list {
    display: flex; flex-direction: column; gap: 6px;
    max-height: 200px; overflow-y: auto;
  }
  .transcript-line {
    font-size: 14px; color: #d1d5db; line-height: 1.45;
    padding: 6px 10px; border-radius: 8px;
    background: rgba(255,255,255,0.03);
    border-left: 2px solid rgba(110,231,183,0.35);
  }
  .transcript-line.just-in {
    background: rgba(110,231,183,0.10);
    animation: flashIn 1.2s ease-out;
  }
  @keyframes flashIn {
    0% { background: rgba(110,231,183,0.35); }
    100% { background: rgba(110,231,183,0.10); }
  }
  .transcript-empty { color: #6b7280; font-size: 13px; font-style: italic; }
  .btn-clear {
    font-family: inherit; font-size: 12px; font-weight: 500;
    padding: 6px 12px; border-radius: 999px; cursor: pointer;
    background: rgba(255,255,255,0.06);
    color: #d1d5db;
    border: 0.5px solid rgba(255,255,255,0.15);
    transition: background 0.15s, color 0.15s;
  }
  .btn-clear:hover { background: rgba(239,68,68,0.15); color: #fca5a5; border-color: rgba(239,68,68,0.35); }
  .btn-clear:active { transform: translateY(1px); }
  .disconnected .live-dot { background: #ef4444; box-shadow: 0 0 0 4px rgba(239,68,68,0.18); }
</style>
</head>
<body>
  <div class="wrap">
    <div class="status-bar">
      <div class="live-dot" id="dot"></div>
      <div class="title">Wound Vision — Live</div>
      <div class="session-id" id="session-id">waiting for session…</div>
      <button class="btn btn-clear" id="btn-clear" title="Wipe chart note, transcript, and photos for the current session">Clear</button>
    </div>

    <div class="col">
      <div class="card">
        <div class="pat-row">
          <div>
            <div class="pat-name">Homer Simpson</div>
            <div class="pat-sub">Rm 214 · MRN 10482</div>
          </div>
          <div class="chip">Wound assessment</div>
        </div>
      </div>

      <div class="card">
        <span id="stage" class="stage-badge stage-unknown">Listening…</span>
        <div class="facts">
          <div><div class="fact-label">LOCATION</div><div class="fact-value" id="loc">—</div></div>
          <div><div class="fact-label">SIZE</div><div class="fact-value" id="size">—</div></div>
          <div><div class="fact-label">EXUDATE</div><div class="fact-value" id="exudate">—</div></div>
        </div>
      </div>

      <div class="card">
        <div class="section-label">NOTE</div>
        <div class="note-text" id="note">Listening… keep describing what you see and the note will update.</div>
      </div>

      <div class="card" id="transcript-card">
        <div class="section-label" style="margin-bottom: 8px;">LIVE TRANSCRIPT</div>
        <div class="transcript-empty" id="transcript-empty">Waiting for the nurse to speak…</div>
        <div class="transcript-list" id="transcript-list" style="display:none;"></div>
      </div>

      <div class="card" id="narrative-card" style="display:none;">
        <div class="section-label">CAPTURED</div>
        <div id="narrative"></div>
      </div>
    </div>

    <div class="col">
      <div class="card">
        <div class="section-label" style="margin-bottom: 10px;">PHOTOS FROM GLASSES</div>
        <div class="photos-empty" id="photos-empty">No photos captured yet.</div>
        <div class="photos" id="photos"></div>
      </div>

      <div class="card" id="plan-card">
        <div class="section-label" style="margin-bottom: 10px;">RECOMMENDATION</div>
        <div class="note-empty" id="plan-empty">Cleaning and dressing steps will populate once staging lands.</div>
        <ol id="plan-list" class="plan-list" style="display:none;"></ol>
      </div>

      <div class="esc-banner" id="esc" style="display:none;"></div>

      <div class="consult-card" id="consult" style="display:none;">
        <div class="consult-head">
          <div class="consult-pulse"></div>
          <div class="consult-title">Wound Care Consult — incoming</div>
        </div>
        <div class="consult-sub" id="consult-reason"></div>
        <div id="consult-actions">
          <div class="consult-btns">
            <button class="btn btn-primary" id="btn-ack">Acknowledge &amp; sign</button>
            <button class="btn btn-secondary" id="btn-more">Request more info</button>
          </div>
        </div>
        <div class="response-shown" id="response-shown" style="display:none;"></div>
        <div class="signed" id="signed-box" style="display:none;">
          <div>✓ Assessment acknowledged and signed</div>
          <div class="signed-sub" id="signed-sub"></div>
        </div>
      </div>
    </div>
  </div>

<script>
(function() {
  const state = { sessionId: null, es: null, photoCount: 0 };

  function stageClass(s) {
    return 'stage-' + ({'1':'1','2':'2','3':'3','4':'4','unstageable':'unstageable','dti':'dti'}[s] || 'unknown');
  }
  function stageLabel(s) {
    return ({
      '1':'Stage 1','2':'Stage 2','3':'Stage 3','4':'Stage 4',
      'unstageable':'Unstageable','dti':'Deep Tissue Injury'
    }[s] || 'Listening…');
  }
  function fmt(n){ return n === null || n === undefined ? null : (n % 1 === 0 ? n : n.toFixed(1)); }
  function sizeText(d) {
    const parts = [d.lengthCm, d.widthCm, d.depthCm].map(fmt).filter(v => v !== null);
    if (parts.length < 2) return null;
    return parts.join(' × ') + ' cm';
  }
  function exudateText(e) {
    const amt = e.amount ? e.amount[0].toUpperCase() + e.amount.slice(1) : null;
    const type = e.type || null;
    if (amt && type) return amt + ' ' + type;
    return amt || (type ? type[0].toUpperCase() + type.slice(1) : null);
  }
  function setField(id, val, emptyCls) {
    const el = document.getElementById(id);
    if (val) { el.textContent = val; el.classList.remove(emptyCls); }
    else     { el.textContent = '—'; el.classList.add(emptyCls); }
  }

  function render(note) {
    const stageEl = document.getElementById('stage');
    stageEl.className = 'stage-badge ' + stageClass(note.stage);
    const conf = note.stageConfidence != null
      ? ' <span class="confidence">· ' + Math.round(note.stageConfidence * 100) + '% confidence</span>'
      : '';
    stageEl.innerHTML = stageLabel(note.stage) + conf;

    setField('loc', note.location ? note.location[0].toUpperCase() + note.location.slice(1) : null, 'fact-empty');
    setField('size', sizeText(note.dimensions), 'fact-empty');
    setField('exudate', exudateText(note.exudate), 'fact-empty');

    const noteEl = document.getElementById('note');
    if (note.summary) { noteEl.textContent = note.summary; noteEl.classList.remove('note-empty'); }
    else { noteEl.textContent = 'Listening… keep describing what you see and the note will update.'; noteEl.classList.add('note-empty'); }

    const narr = document.getElementById('narrative');
    const narrCard = document.getElementById('narrative-card');
    if (note.narrativeNotes && note.narrativeNotes.length) {
      narrCard.style.display = 'block';
      narr.innerHTML = note.narrativeNotes.map(n =>
        '<div class="bullet"><span class="bullet-dot">•</span><span>' + escapeHtml(n) + '</span></div>'
      ).join('');
    } else {
      narrCard.style.display = 'none';
    }

    const planList = document.getElementById('plan-list');
    const planEmpty = document.getElementById('plan-empty');
    if (note.cleaningPlan && note.cleaningPlan.length) {
      planList.style.display = 'flex';
      planEmpty.style.display = 'none';
      planList.innerHTML = note.cleaningPlan.map(step =>
        '<li>' + escapeHtml(step) + '</li>'
      ).join('');
    } else {
      planList.style.display = 'none';
      planEmpty.style.display = 'block';
    }

    const esc = document.getElementById('esc');
    const consult = document.getElementById('consult');
    if (note.escalated) {
      esc.style.display = 'block';
      esc.textContent = 'Consult requested — ' + (note.escalationReason || 'reason pending');
      consult.style.display = 'block';
      document.getElementById('consult-reason').textContent =
        'Bedside RN requested consult — ' + (note.escalationReason || 'reason pending') + '. Review photos and chart, then sign.';

      const actions = document.getElementById('consult-actions');
      const responseBox = document.getElementById('response-shown');
      const signedBox = document.getElementById('signed-box');

      if (note.signedOff) {
        actions.style.display = 'none';
        responseBox.style.display = 'none';
        signedBox.style.display = 'block';
        const stage = note.stage && note.stage !== 'unknown' ? stageLabel(note.stage) : 'proposed stage';
        document.getElementById('signed-sub').textContent =
          'Wound Care Consult — ' + stage + ' · Note added to patient chart';
      } else if (note.specialistResponse) {
        actions.style.display = 'none';
        responseBox.style.display = 'block';
        responseBox.textContent = note.specialistResponse;
        signedBox.style.display = 'none';
      } else {
        actions.style.display = 'block';
        responseBox.style.display = 'none';
        signedBox.style.display = 'none';
      }
    } else {
      esc.style.display = 'none';
      consult.style.display = 'none';
    }
  }

  async function postSpecialistResponse(response, signed) {
    if (!state.sessionId) return;
    try {
      await fetch('/session/' + state.sessionId + '/specialist-response', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ response, signed }),
      });
    } catch (e) { console.warn('specialist-response failed', e); }
  }

  document.getElementById('btn-ack').addEventListener('click', () => {
    postSpecialistResponse('Agree with proposed stage. Will round this afternoon.', true);
  });
  document.getElementById('btn-more').addEventListener('click', () => {
    postSpecialistResponse('Please capture a side-profile view and confirm pain score before I stage.', false);
  });
  document.getElementById('btn-clear').addEventListener('click', async () => {
    if (!state.sessionId) return;
    const btn = document.getElementById('btn-clear');
    btn.disabled = true; btn.textContent = 'Clearing…';
    try {
      await fetch('/session/' + state.sessionId + '/reset', { method: 'POST' });
      // Reset applies locally too in case our own SSE event is racing.
      clearDashboardUI();
    } catch (err) {
      console.warn('reset failed', err);
    } finally {
      btn.disabled = false; btn.textContent = 'Clear';
    }
  });

  function escapeHtml(s) {
    const d = document.createElement('div'); d.textContent = s; return d.innerHTML;
  }

  function appendTranscript(text) {
    const list = document.getElementById('transcript-list');
    const empty = document.getElementById('transcript-empty');
    empty.style.display = 'none';
    list.style.display = 'flex';

    const line = document.createElement('div');
    line.className = 'transcript-line just-in';
    line.textContent = text;
    list.appendChild(line);
    // Drop oldest so the card stays compact; keep last 12 lines.
    while (list.children.length > 12) list.removeChild(list.firstChild);
    list.scrollTop = list.scrollHeight;
    setTimeout(() => line.classList.remove('just-in'), 1300);
  }

  // Wipe transcript + photos DOM immediately on reset. The chart note card
  // re-renders from the server's follow-up EMPTY_CHART_NOTE push, so don't
  // need to zero it manually here.
  function clearDashboardUI() {
    const list = document.getElementById('transcript-list');
    const empty = document.getElementById('transcript-empty');
    list.innerHTML = '';
    list.style.display = 'none';
    empty.style.display = 'block';

    const photosEl = document.getElementById('photos');
    const photosEmpty = document.getElementById('photos-empty');
    photosEl.innerHTML = '';
    photosEmpty.style.display = 'block';
    state.photoCount = 0;
  }

  async function fetchPhotos(sessionId) {
    try {
      const r = await fetch('/session/' + sessionId + '/photos');
      if (!r.ok) return;
      const data = await r.json();
      if (data.photos.length === state.photoCount) return;
      state.photoCount = data.photos.length;
      const container = document.getElementById('photos');
      const empty = document.getElementById('photos-empty');
      if (data.photos.length === 0) {
        empty.style.display = 'block';
        container.innerHTML = '';
      } else {
        empty.style.display = 'none';
        container.innerHTML = data.photos
          .slice().reverse()
          .map(p => '<img src="' + p.dataUri + '" alt="capture" />')
          .join('');
      }
    } catch (e) { /* ignore */ }
  }

  async function findSession() {
    try {
      const r = await fetch('/session/latest');
      if (!r.ok) return null;
      const data = await r.json();
      return data.sessionId;
    } catch (e) { return null; }
  }

  async function attach(sessionId) {
    if (state.sessionId === sessionId) return;
    if (state.es) state.es.close();
    state.sessionId = sessionId;
    state.photoCount = 0;
    document.getElementById('session-id').textContent = 'session ' + sessionId.slice(0, 8);
    document.body.classList.remove('disconnected');

    state.es = new EventSource('/session/' + sessionId + '/stream');
    state.es.onmessage = (e) => {
      try {
        const note = JSON.parse(e.data);
        render(note);
        fetchPhotos(sessionId);
      } catch (err) { console.warn('bad payload', err); }
    };
    state.es.addEventListener('transcript', (e) => {
      try {
        const line = JSON.parse(e.data);
        if (line && typeof line.text === 'string') appendTranscript(line.text);
      } catch (err) { console.warn('bad transcript payload', err); }
    });
    state.es.addEventListener('reset', () => {
      clearDashboardUI();
      fetchPhotos(sessionId);
    });
    state.es.onerror = () => {
      document.body.classList.add('disconnected');
    };

    // Also poll photos every 2s since they arrive via separate path.
    setInterval(() => fetchPhotos(sessionId), 2000);
  }

  async function tick() {
    if (!state.sessionId) {
      const id = await findSession();
      if (id) attach(id);
    } else {
      // Check if a newer session started — switch if so.
      const id = await findSession();
      if (id && id !== state.sessionId) attach(id);
    }
  }

  setInterval(tick, 1500);
  tick();
})();
</script>
</body>
</html>`;
