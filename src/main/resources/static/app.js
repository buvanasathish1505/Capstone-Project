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

async function loadSample() {
  const txt = await (await fetch('samples/' + $('#sample').value)).text();
  $('#intake').value = txt;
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

function render(v) {
  const c = v.fraudCase, a = v.latestAnalysis, r = a?.recommendation?.recommendation;
  const tx = v.transactions.map(t => `<tr><td>${esc(t.transactionRef)}</td><td>${esc(t.amount)} ${esc(t.currency)}</td><td>${esc(t.merchant)}</td><td>${esc(t.channel)}</td><td>${esc(t.status)}</td></tr>`).join('');
  let html = `<div class="card"><h2>${esc(c.caseId)} <span class="badge">${esc(c.state)}</span></h2>
    <div class="small">Channel ${esc(c.channel)} &middot; customer <b>${esc(c.customerRef)}</b> (masked) &middot; ${esc(c.accountAgeBand)} &middot; issue ${esc(c.claimedIssue)} &middot; recognises merchant ${esc(c.recognisesMerchant)} &middot; card in possession ${esc(c.cardPossession)}</div>
    <p class="small"><b>Customer statement (untrusted data):</b> ${esc(c.statement)}</p>
    <table><tr><th>Transaction</th><th>Amount</th><th>Merchant</th><th>Channel</th><th>Status</th></tr>${tx}</table>
    <h3>2. Analysis</h3>
    <label class="small">Processor mode <select id="mode" style="width:auto"><option value="LLM">LLM-assisted (Spring AI + Ollama)</option><option value="RULES">Deterministic rules (no model)</option></select></label>
    <button id="analyze">Run analysis</button><span id="analyzeMsg" class="msg"></span></div>`;
  if (a) {
    const cites = a.recommendation.policyCitations.map(p => `<tr><td>${esc(p.chunkId)}</td><td>${esc(p.source)}</td><td>${esc(p.section)}</td><td>${esc(p.score)}</td></tr>`).join('');
    html += `<div class="card rec"><h2>Recommendation (advisory) - ${esc(r.mode)} mode</h2>
      <div><span class="badge">${esc(r.classification)}</span> &rarr; <span class="badge">${esc(r.route)}</span> <span class="badge ${esc(r.risk)}">risk ${esc(r.risk)}</span>
      <span class="badge">confidence ${esc(r.confidence)}</span> <span class="badge ${r.humanReviewRequired ? 'MEDIUM' : ''}">humanReviewRequired=${esc(r.humanReviewRequired)}</span>
      <span class="badge ${r.schemaValid ? 'LOW' : 'HIGH'}">schema ${r.schemaValid ? 'valid' : 'invalid - fallback'}</span></div>
      <p>${esc(r.rationale)}</p>
      <div class="grid2"><div><h3>Evidence summary</h3>${list(r.evidenceSummary)}</div>
      <div><h3>Missing information</h3>${list(r.missingInformation)}<h3>Contradictions</h3>${list(r.contradictions)}</div></div>
      <h3>Policy citations</h3>${cites ? `<table><tr><th>chunkId</th><th>source</th><th>section</th><th>score</th></tr>${cites}</table>` : '<span class="bad">No policy evidence above threshold - manual review</span>'}
      <div class="grid2"><div><h3>Rules fired</h3>${list(r.rulesFired)}<h3>Rule input facts</h3>${list(r.ruleInputFacts)}</div>
      <div><h3>Guardrails applied</h3>${list(r.guardrailsApplied)}<h3>Validation</h3>${list(r.validationErrors)}</div></div>
      <p class="small">SLA: <b>${esc(r.slaQueue)}</b> target ${esc(r.slaTargetAt)} &middot; model ${esc(r.modelName)} &middot; prompt ${esc(r.promptVersion)} &middot; config ${esc(r.configVersion)}</p>
      <div class="blocked"><h3>Automatic actions (out of scope - permanently blocked)</h3>${v.blockedAutomaticActions.map(b => `<button disabled title="Not available: advisory system only">${esc(b)}</button>`).join('')}</div></div>
      <div class="card"><h2>Plan / act / observe trace</h2><h3>Plan</h3><ol class="small">${a.plan.map(s => `<li>${esc(s)}</li>`).join('')}</ol>
      <h3>Tool calls</h3><table><tr><th>trace</th><th>tool</th><th>invoked by</th><th>status</th><th>ms</th><th>request hash</th><th>result</th></tr>
      ${a.toolTraces.map(t => `<tr><td class="mono">${esc(t.traceId)}</td><td>${esc(t.toolName)}</td><td>${esc(t.invokedBy)}</td><td class="${t.status === 'SUCCESS' ? 'ok' : 'bad'}">${esc(t.status)}</td><td>${esc(t.durationMs)}</td><td class="mono">${esc((t.requestHash || '').slice(0, 12))}</td><td>${esc(t.resultSummary)}</td></tr>`).join('')}</table>
      <h3>Evidence signals</h3><table><tr><th>type</th><th>severity</th><th>value</th><th>source</th></tr>
      ${a.evidence.map(e => `<tr><td>${esc(e.type)}</td><td><span class="badge ${esc(e.severity)}">${esc(e.severity)}</span></td><td>${esc(e.value)}</td><td>${esc(e.source)}</td></tr>`).join('')}</table>
      <h3>Retrieved policy chunks</h3><table><tr><th>chunk</th><th>score</th><th>section</th><th>by</th><th>excerpt</th></tr>
      ${a.retrievedChunks.map(k => `<tr><td>${esc(k.chunkId)}</td><td>${esc(k.score)}</td><td>${esc(k.source)} &sect;${esc(k.section)} ${esc(k.sectionTitle)}</td><td>${esc(k.retrievedBy)}</td><td class="small">${esc((k.excerpt || '').slice(0, 220))}...</td></tr>`).join('')}</table></div>
      <div class="grid2"><div class="card"><h2>3. Case-scoped chat (memory id = ${esc(c.caseId)})</h2>
      <div class="chat">${v.conversation.map(m => `<div class="${m.messageType === 'USER' ? 'u' : 'a'}">${m.messageType === 'USER' ? 'Q: ' : ''}${esc(m.content)}</div>`).join('') || '<span class="empty">No messages</span>'}</div>
      <input id="question" placeholder="Ask a follow-up about this case"><button id="ask">Ask</button><span id="chatMsg" class="msg"></span></div>
      <div class="card"><h2>4. Human review</h2>
      <label class="small">Reviewer<input id="reviewer" value="investigator.a"></label>
      <label class="small">Disposition<select id="disposition"><option>ACCEPT_RECOMMENDATION</option><option>OVERRIDE_ROUTE</option><option>REQUEST_MORE_INFORMATION</option><option>CLOSE_INSUFFICIENT_EVIDENCE</option></select></label>
      <label class="small">Final route (override only)<select id="finalRoute"><option value="">-</option><option>FRAUD_INVESTIGATION</option><option>MERCHANT_DISPUTE</option><option>PAYMENT_OPERATIONS</option><option>SERVICE_RESOLUTION</option><option>MANUAL_REVIEW</option></select></label>
      <label class="small">Reason<input id="reason" value="Evidence reviewed against cited policy"></label>
      <button id="review">Record disposition</button><span id="reviewMsg" class="msg"></span>
      <h3>Reviews (original recommendation preserved)</h3><table><tr><th>reviewer</th><th>disposition</th><th>recommended</th><th>final</th><th>reason</th></tr>
      ${v.reviews.map(x => `<tr><td>${esc(x.reviewer)}</td><td>${esc(x.disposition)}</td><td>${esc(x.recommendedRoute)}</td><td>${esc(x.finalRoute)}</td><td>${esc(x.reason)}</td></tr>`).join('')}</table></div></div>`;
  }
  html += `<div class="card"><h2>Audit trail (append-only, hash-chained)</h2><table><tr><th>#</th><th>time</th><th>event</th><th>actor</th><th>summary</th><th>chain hash</th></tr>
    ${v.auditTrail.map(e => `<tr><td>${esc(e.sequenceNo)}</td><td class="mono">${esc(e.occurredAt)}</td><td>${esc(e.eventType)}</td><td>${esc(e.actorType)}:${esc(e.actorId)}</td><td>${esc(e.summary)}</td><td class="mono">${esc(e.chainHash.slice(0, 12))}</td></tr>`).join('')}</table></div>`;
  $('#detail').innerHTML = html;
  $('#analyze').onclick = async () => {
    $('#analyze').disabled = true; $('#analyzeMsg').innerHTML = '<span class="spinner">Analysing... (LLM mode on a CPU model can take about a minute)</span>';
    try { render(await api('POST', `/api/cases/${c.caseId}/analyze`, {mode: $('#mode').value}, {'Idempotency-Key': crypto.randomUUID()})); listCases(); }
    catch (e) { $('#analyzeMsg').textContent = e.message; $('#analyze').disabled = false; }
  };
  if ($('#ask')) $('#ask').onclick = async () => {
    $('#ask').disabled = true; $('#chatMsg').innerHTML = '<span class="spinner">Thinking...</span>';
    try { await api('POST', `/api/cases/${c.caseId}/chat`, {question: $('#question').value, mode: $('#mode').value}); openCase(c.caseId); }
    catch (e) { $('#chatMsg').textContent = e.message; $('#ask').disabled = false; }
  };
  if ($('#review')) $('#review').onclick = async () => {
    try {
      await api('POST', `/api/cases/${c.caseId}/review`, {reviewer: $('#reviewer').value, disposition: $('#disposition').value,
        finalRoute: $('#finalRoute').value || null, reason: $('#reason').value});
      openCase(c.caseId); listCases();
    } catch (e) { $('#reviewMsg').textContent = e.message; }
  };
}

$('#sample').onchange = loadSample;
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
