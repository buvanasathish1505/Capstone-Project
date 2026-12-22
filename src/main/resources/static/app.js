const $ = s => document.querySelector(s);
const esc = v => String(v ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
let current = null;

async function api(method, url, body, headers = {}) {
  const res = await fetch(url, {method, headers: {'Content-Type': 'application/json', ...headers},
    body: body === undefined ? undefined : JSON.stringify(body)});
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error((data.code || res.status) + ': ' + (data.message || '') +
    (data.details && data.details.length ? '\n' + data.details.join('\n') : ''));
  return data;
}

async function health() {
  try {
    const h = await (await fetch('/actuator/health')).json();
    const c = h.components || {};
    $('#health').textContent = `app ${h.status} | knowledge ${c.knowledgeIndex?.details?.indexedChunks ?? '?'} chunks | model ${c.modelEndpoint?.status} (${c.modelEndpoint?.details?.model}) | audit chain ${c.auditChain?.status}`;
  } catch (e) { $('#health').textContent = 'health unavailable'; }
}

function wizardStep(n) {
  document.querySelectorAll('#wizard .step').forEach(s => {
    const k = +s.dataset.step;
    s.classList.toggle('active', k === n);
    s.classList.toggle('done', k < n);
  });
}

function friendlyChannel(c) {
  return {CALL_CENTRE: 'Call centre', ONLINE_BANKING: 'Online banking', MOBILE_APP: 'Mobile app',
    BRANCH: 'Branch', ECOMMERCE: 'E-commerce', CARD_PRESENT: 'Card present'}[c] || String(c || '-').replace(/_/g, ' ').toLowerCase().replace(/\b\w/g, x => x.toUpperCase());
}
function friendlyIssue(i) {
  return {UNAUTHORISED: 'Unauthorised transaction', NOT_RECEIVED: 'Goods not received',
    DUPLICATE_CHARGE: 'Duplicate charge', INCORRECT_AMOUNT: 'Incorrect amount', CANCELLED_STILL_CHARGED: 'Cancelled but charged',
    QUERY: 'Customer query'}[i] || String(i || '-').replace(/_/g, ' ').toLowerCase().replace(/\b\w/g, x => x.toUpperCase());
}

function intakePreview() {
  let d;
  try { d = JSON.parse($('#intake').value); } catch (e) { $('#intakePreview').innerHTML = ''; return; }
  const tx = (d.transactions || []).map(t =>
    `<div class="tx-row"><div class="v">${esc(t.transactionId)}</div><div class="v">${esc(t.currency)} ${esc(t.amount)}</div>` +
    `<div class="v">${esc(t.merchant)}</div><div class="v"><span class="posted">${esc(t.status)}</span></div></div>`).join('');
  $('#intakePreview').innerHTML = `<h3>Case details</h3><div class="pv">
    <div><div class="k">Case ID</div><div class="v">Generated after save</div></div>
    <div><div class="k">Customer reference</div><div class="v">${esc(d.customerRef)} &middot; masked</div></div>
    <div><div class="k">Reported channel</div><div class="v">${esc(friendlyChannel(d.channel))}</div></div>
    <div><div class="k">Issue type</div><div class="v">${esc(friendlyIssue(d.claim?.claimedIssue))}</div></div></div>
    <h3>Transactions</h3>${tx}
    <div class="details-label">Customer statement</div><div class="statement-box">&ldquo;${esc(d.statement)}&rdquo;</div>`;
}

async function loadSample() {
  const txt = await (await fetch('samples/' + $('#sample').value)).text();
  $('#intake').value = txt;
  intakePreview();
}

async function listCases() {
  const cases = await api('GET', '/api/cases');
  $('#cases').innerHTML = cases.map(c => `<li data-id="${esc(c.caseId)}"><b>${esc(c.caseId)}</b> <span class="badge">${esc(c.state)}</span><br><span class="small">${esc(c.customerRef)} &middot; ${esc(c.claimedIssue)}</span></li>`).join('') || '<li class="empty">No cases yet</li>';
  document.querySelectorAll('#cases li[data-id]').forEach(li => li.onclick = () => openCase(li.dataset.id));
}

async function openCase(id) {
  current = id;
  render(await api('GET', '/api/cases/' + id));
}

function list(items) { return items && items.length ? '<ul>' + items.map(i => `<li>${esc(i)}</li>`).join('') + '</ul>' : '<span class="empty">none</span>'; }

function friendlyRoute(r) {
  return {FRAUD_INVESTIGATION: 'Fraud investigation queue', MERCHANT_DISPUTE: 'Merchant dispute queue',
    PAYMENT_OPERATIONS: 'Payment operations queue', SERVICE_RESOLUTION: 'Service-resolution queue',
    MANUAL_REVIEW: 'Manual review / evidence request'}[r] || r;
}

function render(v) {
  const c = v.fraudCase, a = v.latestAnalysis, r = a?.recommendation?.recommendation;
  wizardStep(a ? (v.reviews.length ? 4 : 3) : 2);
  const tx = v.transactions.map(t => `<tr><td>${esc(t.transactionRef)}</td><td>${esc(t.amount)} ${esc(t.currency)}</td><td>${esc(t.merchant)}</td><td>${esc(t.channel)}</td><td>${esc(t.status)}</td></tr>`).join('');
  let html = `<div class="card"><h2>Case ${esc(c.caseId)} <span class="badge ${c.state === 'ENRICHING' ? 'MEDIUM' : ''}">${esc(c.state)}</span></h2>
    <div class="small">The agent plans, calls approved tools, retrieves policy, then validates its output.</div>
    <div class="small" style="margin-top:4px">Channel ${esc(c.channel)} &middot; customer <b>${esc(c.customerRef)}</b> (masked) &middot; ${esc(c.accountAgeBand)} &middot; issue ${esc(c.claimedIssue)} &middot; recognises merchant ${esc(c.recognisesMerchant)} &middot; card in possession ${esc(c.cardPossession)}</div>
    <p class="small"><b>Customer statement (untrusted data):</b> ${esc(c.statement)}</p>
    <table><tr><th>Transaction</th><th>Amount</th><th>Merchant</th><th>Channel</th><th>Status</th></tr>${tx}</table>
    <h3>Run analysis</h3>
    <label class="small">Processor mode <select id="mode" style="width:auto"><option value="LLM">LLM-assisted (Spring AI + Ollama)</option><option value="RULES">Deterministic rules (no model)</option></select></label>
    <button id="analyze">Run analysis</button><span id="analyzeMsg" class="msg"></span></div>`;
  if (a) {
    const cites = a.recommendation.policyCitations.map(p => `<tr><td>${esc(p.chunkId)}</td><td>${esc(p.source)}</td><td>${esc(p.section)}</td><td>${esc(p.score)}</td></tr>`).join('');
    const evGroups = {};
    a.evidence.forEach(e => { (evGroups[e.source] = evGroups[e.source] || []).push(e); });
    const evItems = Object.entries(evGroups).map(([src, es]) =>
      `<div class="ev-item"><span class="ck">&#10003;</span><div><span class="nm">${esc(src)}</span><div class="ds">${esc(es[0].value)}${es.length > 1 ? ` (+${es.length - 1} more)` : ''}</div></div></div>`).join('');
    const polBars = a.retrievedChunks.map(k =>
      `<div class="pol-bar"><span class="sc">${esc(k.score)}</span><div class="lb">${esc(k.source)} &sect;${esc(k.section)} ${esc(k.sectionTitle)}</div><div class="track"><div class="fill" style="width:${Math.round(k.score * 100)}%"></div></div></div>`).join('');
    const planItems = a.plan.map(s => `<li><span class="ck">&#10003;</span><span>${esc(s)}</span></li>`).join('');
    const missBox = r.missingInformation && r.missingInformation.length
      ? `<div class="missing-box"><b>MISSING INFORMATION</b>${r.missingInformation.map(m => esc(m)).join('<br>')}<div class="small" style="margin-top:3px;color:#8a5a00">Request before final action</div></div>`
      : '';
    const firstCite = a.recommendation.policyCitations[0];

    // Figure-2 style analysis grid
    html += `<div class="ana-grid">
      <div class="card"><h3>Plan &middot; act &middot; observe</h3><ul class="steps-check">${planItems}</ul>
        <h3>Structured output</h3><ul class="steps-check"><li><span class="ck">&#10003;</span><span>Schema validation ${r.schemaValid ? 'passed' : 'failed - fallback'}</span></li></ul></div>
      <div class="card"><h3>Evidence collected</h3>${evItems}
        <h3>Policy retrieval <span class="badge">TOP-K ${a.retrievedChunks.length}</span></h3>${polBars || '<span class="bad">No chunk above threshold - abstain</span>'}</div>
      <div class="card rec-preview"><h3>Recommendation preview</h3>
        <div class="cls">${esc(r.classification).replace(/_/g, ' ')}</div>
        <span class="badge ${esc(r.risk)}">${esc(r.risk)} RISK</span> <span class="badge LOW">SCHEMA ${r.schemaValid ? 'VALID' : 'INVALID'}</span> <span class="badge">${Math.round(r.confidence * 100)}% CONFIDENCE</span>
        <div class="kv"><b>Route</b>${esc(friendlyRoute(r.route))}</div>
        <div class="kv"><b>Why</b>${esc(r.rationale)}</div>
        ${missBox}
        <div class="hrr">Human review required</div></div></div>`;

    // Figure-3 style reviewer control + disposition
    const checked = d => v.reviews.length && v.reviews[v.reviews.length - 1].disposition === d ? 'checked' : '';
    html += `<div class="reviewer-control"><b>REVIEWER CONTROL</b><span>Recommendation is advisory - a reviewer must record the final disposition.</span></div>
      <div class="grid2"><div class="card rec"><h2>Recommendation (advisory) - ${esc(r.mode)} mode</h2>
      <div><span class="badge">${esc(r.classification)}</span> &rarr; <span class="badge">${esc(r.route)}</span> <span class="badge ${esc(r.risk)}">risk ${esc(r.risk)}</span>
      <span class="badge">confidence ${esc(r.confidence)}</span> <span class="badge ${r.humanReviewRequired ? 'MEDIUM' : ''}">humanReviewRequired=${esc(r.humanReviewRequired)}</span>
      <span class="badge ${r.schemaValid ? 'LOW' : 'HIGH'}">schema ${r.schemaValid ? 'valid' : 'invalid - fallback'}</span></div>
      <p>${esc(r.rationale)}</p>
      <div class="grid2"><div><h3>Evidence summary</h3>${list(r.evidenceSummary)}</div>
      <div><h3>Missing information</h3>${list(r.missingInformation)}<h3>Contradictions</h3>${list(r.contradictions)}</div></div>
      <h3>Policy citations</h3>${cites ? `<table><tr><th>chunkId</th><th>source</th><th>section</th><th>score</th></tr>${cites}</table>` : '<span class="bad">No policy evidence above threshold - manual review</span>'}
      ${firstCite ? `<p class="small">Policy provenance: ${esc(firstCite.source)} &sect;${esc(firstCite.section)} &middot; chunk ${esc(firstCite.chunkId)}</p>` : ''}
      <div class="grid2"><div><h3>Rules fired</h3>${list(r.rulesFired)}<h3>Rule input facts</h3>${list(r.ruleInputFacts)}</div>
      <div><h3>Guardrails applied</h3>${list(r.guardrailsApplied)}<h3>Validation</h3>${list(r.validationErrors)}</div></div>
      <p class="small">SLA: <b>${esc(r.slaQueue)}</b> target ${esc(r.slaTargetAt)} &middot; model ${esc(r.modelName)} &middot; prompt ${esc(r.promptVersion)} &middot; config ${esc(r.configVersion)}</p></div>
      <div class="card"><h2>Final disposition</h2>
      <div class="disp">
        <label><input type="radio" name="disp" value="ACCEPT_RECOMMENDATION" ${checked('ACCEPT_RECOMMENDATION') || (!v.reviews.length ? 'checked' : '')}> Accept recommendation</label>
        <label><input type="radio" name="disp" value="OVERRIDE_ROUTE" ${checked('OVERRIDE_ROUTE')}> Modify route</label>
        <label><input type="radio" name="disp" value="REQUEST_MORE_INFORMATION" ${checked('REQUEST_MORE_INFORMATION')}> Request more information</label>
        <label><input type="radio" name="disp" value="CLOSE_INSUFFICIENT_EVIDENCE" ${checked('CLOSE_INSUFFICIENT_EVIDENCE')}> Close - insufficient evidence</label>
      </div>
      <label class="small">Final route (modify only)<select id="finalRoute" disabled><option value="">-</option><option>FRAUD_INVESTIGATION</option><option>MERCHANT_DISPUTE</option><option>PAYMENT_OPERATIONS</option><option>SERVICE_RESOLUTION</option><option>MANUAL_REVIEW</option></select></label>
      <label class="small">Reviewer<input id="reviewer" value="investigator.a"></label>
      <label class="small">Reviewer notes<input id="reason" value="Evidence reviewed against cited policy"></label>
      <button id="review">Save disposition</button><span id="reviewMsg" class="msg"></span>
      <div class="audit-note"><b>AUDIT</b> - Reviewer, time, notes and decision persisted. Original recommendation never overwritten.</div>
      <h3>Reviews (original recommendation preserved)</h3><table><tr><th>reviewer</th><th>disposition</th><th>recommended</th><th>final</th><th>reason</th></tr>
      ${v.reviews.map(x => `<tr><td>${esc(x.reviewer)}</td><td>${esc(x.disposition)}</td><td>${esc(x.recommendedRoute)}</td><td>${esc(x.finalRoute)}</td><td>${esc(x.reason)}</td></tr>`).join('')}</table></div></div>
      <div class="blocked-strip"><b>BLOCKED AUTOMATIC ACTIONS</b><span class="no">No credit &middot; card block &middot; customer contact &middot; funds movement &middot; regulatory filing</span><br>
      ${v.blockedAutomaticActions.map(b => `<button disabled title="Not available: advisory system only">${esc(b)}</button>`).join('')}</div>`;

    // detailed trace + chat
    html += `<div class="card"><h2>Plan / act / observe trace</h2><h3>Plan</h3><ol class="small">${a.plan.map(s => `<li>${esc(s)}</li>`).join('')}</ol>
      <h3>Tool calls</h3><table><tr><th>trace</th><th>tool</th><th>invoked by</th><th>status</th><th>ms</th><th>request hash</th><th>result</th></tr>
      ${a.toolTraces.map(t => `<tr><td class="mono">${esc(t.traceId)}</td><td>${esc(t.toolName)}</td><td>${esc(t.invokedBy)}</td><td class="${t.status === 'SUCCESS' ? 'ok' : 'bad'}">${esc(t.status)}</td><td>${esc(t.durationMs)}</td><td class="mono">${esc((t.requestHash || '').slice(0, 12))}</td><td>${esc(t.resultSummary)}</td></tr>`).join('')}</table>
      <h3>Evidence signals</h3><table><tr><th>type</th><th>severity</th><th>value</th><th>source</th></tr>
      ${a.evidence.map(e => `<tr><td>${esc(e.type)}</td><td><span class="badge ${esc(e.severity)}">${esc(e.severity)}</span></td><td>${esc(e.value)}</td><td>${esc(e.source)}</td></tr>`).join('')}</table>
      <h3>Retrieved policy chunks</h3><table><tr><th>chunk</th><th>score</th><th>section</th><th>by</th><th>excerpt</th></tr>
      ${a.retrievedChunks.map(k => `<tr><td>${esc(k.chunkId)}</td><td>${esc(k.score)}</td><td>${esc(k.source)} &sect;${esc(k.section)} ${esc(k.sectionTitle)}</td><td>${esc(k.retrievedBy)}</td><td class="small">${esc((k.excerpt || '').slice(0, 220))}...</td></tr>`).join('')}</table></div>
      <div class="card"><h2>Case-scoped chat (memory id = ${esc(c.caseId)})</h2>
      <div class="chat">${v.conversation.map(m => `<div class="${m.messageType === 'USER' ? 'u' : 'a'}">${m.messageType === 'USER' ? 'Q: ' : ''}${esc(m.content)}</div>`).join('') || '<span class="empty">No messages</span>'}</div>
      <input id="question" placeholder="Ask a follow-up about this case"><button id="ask">Ask</button><span id="chatMsg" class="msg"></span></div>`;
  }
  html += `<div class="card"><h2>Audit trail (append-only, hash-chained)</h2><table><tr><th>#</th><th>time</th><th>event</th><th>actor</th><th>summary</th><th>chain hash</th></tr>
    ${v.auditTrail.map(e => `<tr><td>${esc(e.sequenceNo)}</td><td class="mono">${esc(e.occurredAt)}</td><td>${esc(e.eventType)}</td><td>${esc(e.actorType)}:${esc(e.actorId)}</td><td>${esc(e.summary)}</td><td class="mono">${esc(e.chainHash.slice(0, 12))}</td></tr>`).join('')}</table></div>`;
  $('#detail').innerHTML = html;
  $('#analyze').onclick = async () => {
    $('#analyze').disabled = true; $('#analyzeMsg').innerHTML = '<span class="spinner">Analysing... (LLM mode on a CPU model can take about a minute)</span>';
    try { render(await api('POST', `/api/cases/${c.caseId}/analyze`, {mode: $('#mode').value}, {'Idempotency-Key': crypto.randomUUID()})); listCases(); }
    catch (e) { $('#analyzeMsg').textContent = e.message; $('#analyze').disabled = false; }
  };
  document.querySelectorAll('input[name="disp"]').forEach(radio => radio.onchange = () => {
    $('#finalRoute').disabled = document.querySelector('input[name="disp"]:checked')?.value !== 'OVERRIDE_ROUTE';
  });
  if ($('#ask')) $('#ask').onclick = async () => {
    $('#ask').disabled = true; $('#chatMsg').innerHTML = '<span class="spinner">Thinking...</span>';
    try { await api('POST', `/api/cases/${c.caseId}/chat`, {question: $('#question').value, mode: $('#mode').value}); openCase(c.caseId); }
    catch (e) { $('#chatMsg').textContent = e.message; $('#ask').disabled = false; }
  };
  if ($('#review')) $('#review').onclick = async () => {
    const disp = document.querySelector('input[name="disp"]:checked')?.value || 'ACCEPT_RECOMMENDATION';
    try {
      await api('POST', `/api/cases/${c.caseId}/review`, {reviewer: $('#reviewer').value, disposition: disp,
        finalRoute: $('#finalRoute').value || null, reason: $('#reason').value});
      openCase(c.caseId); listCases();
    } catch (e) { $('#reviewMsg').textContent = e.message; }
  };
}

$('#sample').onchange = loadSample;
$('#intake').oninput = intakePreview;
$('#create').onclick = async () => {
  $('#intakeMsg').textContent = '';
  try { const v = await api('POST', '/api/cases', JSON.parse($('#intake').value)); await listCases(); render(v); current = v.fraudCase.caseId; }
  catch (e) { $('#intakeMsg').textContent = e.message; }
};
$('#search').onclick = async () => {
  const r = await api('GET', '/api/knowledge/search?q=' + encodeURIComponent($('#q').value));
  $('#searchOut').innerHTML = r.chunks.length ? r.chunks.map(c => `<div><b>${esc(c.chunkId)}</b> ${esc(c.score)} - ${esc(c.source)} &sect;${esc(c.section)} ${esc(c.sectionTitle)}</div>`).join('')
    : `<div class="bad">No chunk above threshold ${esc(r.threshold)} - the assistant abstains.</div>`;
};
loadSample(); listCases(); health(); setInterval(health, 15000);
wizardStep(1);
