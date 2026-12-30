// CallShield Web Client — Vanilla ES Module (offline-ready, SSE live feed, draggable floating overlay)

const state = {
  lang: "en",
  settings: {
    language: "en",
    discreet_mode: true,
    auto_suggest_alert: true,
    audio_cue_enabled: true,
    on_device_only: true,
    enable_optional_llm: false,
  },
  contacts: [],
  scenarios: [],
  quickChips: [],
  resources: [],
  legalFacts: [],
  researchStats: [],
  androidNotes: {},
  llmConfigured: false,
  activeScenario: null,
  scenarioTurnIndex: 0,
  playbackTimer: null,
  callSeconds: 0,
  callTimerHandle: null,
  sessionId: null,
  latestAnalysis: null,
  alerts: [],
  sessions: [],
  muted: false,
  bankingOpen: false,
  frictionHandle: null,
  goldenSec: 3600,
  goldenHandle: null,
  audioCtx: null,
  lastTier: "safe",
};

// -------------------- Utilities --------------------
const $ = (sel) => document.querySelector(sel);
const $$ = (sel) => Array.from(document.querySelectorAll(sel));

function esc(str) {
  return String(str ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

async function api(url, opts = {}) {
  const res = await fetch(url, {
    headers: { "Content-Type": "application/json", ...(opts.headers || {}) },
    ...opts,
  });
  if (!res.ok) {
    let msg = `Request failed (${res.status})`;
    try {
      const err = await res.json();
      if (err.detail) msg = typeof err.detail === "string" ? err.detail : JSON.stringify(err.detail);
    } catch { /* ignore */ }
    throw new Error(msg);
  }
  return res.json();
}

function toast(message, kind = "info") {
  const wrap = $("#toastContainer");
  const el = document.createElement("div");
  el.className = `toast ${kind}`;
  el.textContent = message;
  wrap.appendChild(el);
  setTimeout(() => {
    el.style.opacity = "0";
    el.style.transition = "opacity 0.25s";
    setTimeout(() => el.remove(), 260);
  }, 3600);
}

function discreetToast(msg) {
  const el = $("#discreetToast");
  el.textContent = msg;
  el.hidden = false;
  clearTimeout(el._timer);
  el._timer = setTimeout(() => { el.hidden = true; }, 2600);
}

function playGentleChime(level) {
  if (!state.settings.audio_cue_enabled) return;
  try {
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) return;
    if (!state.audioCtx) state.audioCtx = new AudioCtx();
    const ctx = state.audioCtx;
    if (ctx.state === "suspended") ctx.resume().catch(() => {});
    const now = ctx.currentTime;
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.type = "sine";
    const freq = level === "critical" ? 660 : level === "high" ? 540 : 440;
    osc.frequency.setValueAtTime(freq, now);
    osc.frequency.exponentialRampToValueAtTime(freq * 0.82, now + 0.16);
    gain.gain.setValueAtTime(0.001, now);
    gain.gain.exponentialRampToValueAtTime(0.055, now + 0.025);
    gain.gain.exponentialRampToValueAtTime(0.001, now + 0.26);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start(now);
    osc.stop(now + 0.28);
    if (navigator.vibrate) {
      navigator.vibrate(level === "critical" ? [90, 50, 90] : [60]);
    }
  } catch { /* silent fallback */ }
}

function pickLang(analysis, fieldBase) {
  if (!analysis) return "";
  if (state.lang === "hi") return analysis[`${fieldBase}_hi`] || analysis[fieldBase];
  if (state.lang === "hinglish") return analysis[`${fieldBase}_hinglish`] || analysis[fieldBase];
  return analysis[fieldBase];
}

function pickFact(fact) {
  if (state.lang === "hi") return fact.fact_hi || fact.fact;
  if (state.lang === "hinglish") return fact.fact_hinglish || fact.fact;
  return fact.fact;
}

function fmtMMSS(sec) {
  const m = String(Math.floor(sec / 60)).padStart(2, "0");
  const s = String(sec % 60).padStart(2, "0");
  return `${m}:${s}`;
}

function fmtTime(iso) {
  if (!iso) return "—";
  try {
    return new Date(iso).toLocaleString([], { month: "short", day: "numeric", hour: "2-digit", minute: "2-digit" });
  } catch {
    return iso;
  }
}

function initials(name) {
  return (name || "CS")
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((w) => w[0].toUpperCase())
    .join("");
}

function updateStatsUI(stats) {
  if (!stats) return;
  $("#statCalls").textContent = stats.total_calls ?? 0;
  $("#statHighRisk").textContent = stats.high_risk_calls ?? 0;
  $("#statAlerts").textContent = stats.total_alerts ?? 0;
  const badge = $("#familyBadge");
  const unack = stats.unacknowledged_alerts ?? 0;
  badge.textContent = unack;
  badge.hidden = unack === 0;
}

// -------------------- Tabs --------------------
function switchTab(tabId) {
  $$(".nav-tab").forEach((btn) => {
    const active = btn.dataset.tab === tabId;
    btn.classList.toggle("is-active", active);
    btn.setAttribute("aria-selected", String(active));
  });
  $$(".tab-panel").forEach((panel) => {
    panel.hidden = panel.id !== `tab-${tabId}`;
  });
  if (tabId === "family") loadAlerts();
  if (tabId === "vault") loadSessions();
}

// -------------------- Renderers --------------------
function renderScenarios() {
  const container = $("#scenarioList");
  container.innerHTML = state.scenarios
    .map((sc) => {
      const badgeClass =
        sc.risk_preview === "critical"
          ? 'data-level="critical"'
          : sc.risk_preview === "high"
          ? 'data-level="high"'
          : 'data-level="safe"';
      const active = state.activeScenario?.id === sc.id ? "is-active" : "";
      return `
        <button type="button" class="scenario-btn ${active}" data-scenario-id="${esc(sc.id)}">
          <span class="scenario-btn-title">${esc(sc.title)}</span>
          <span class="scenario-btn-meta">
            <span>${esc(sc.channel)}</span>
            <span class="badge" ${badgeClass}>${esc(sc.category)}</span>
          </span>
        </button>
      `;
    })
    .join("");

  container.querySelectorAll(".scenario-btn").forEach((btn) => {
    btn.addEventListener("click", () => startScenario(btn.dataset.scenarioId));
  });
}

function renderQuickChips() {
  const grid = $("#quickChipGrid");
  grid.innerHTML = state.quickChips
    .map(
      (c) =>
        `<button type="button" class="quick-chip" data-phrase="${esc(c.phrase)}">${esc(c.label)}</button>`
    )
    .join("");
  grid.querySelectorAll(".quick-chip").forEach((btn) => {
    btn.addEventListener("click", () => submitAnalysis(btn.dataset.phrase, "quick_chip"));
  });
}

function renderContacts() {
  const list = $("#contactsList");
  const primary = state.contacts.find((c) => c.is_primary) || state.contacts[0];
  $("#sheetPrimaryContact").textContent = primary ? `${primary.name} (${primary.relation})` : "None configured";

  if (!state.contacts.length) {
    list.innerHTML = `<div class="muted small">No trusted contacts yet. Add at least one family member below.</div>`;
    return;
  }
  list.innerHTML = state.contacts
    .map(
      (c) => `
      <div class="contact-item">
        <div>
          <strong>${esc(c.name)} ${c.is_primary ? '<span class="badge badge-indigo">Primary</span>' : ""}</strong>
          <div class="contact-meta">${esc(c.relation)} · ${esc(c.phone)} · Alert ≥ ${c.notify_threshold}</div>
        </div>
        <div class="row-gap">
          ${c.is_primary ? "" : `<button class="btn-mini" data-primary-id="${esc(c.id)}">Make Primary</button>`}
          <button class="btn-mini" data-del-id="${esc(c.id)}">Remove</button>
        </div>
      </div>`
    )
    .join("");

  list.querySelectorAll("[data-primary-id]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      await api(`/api/contacts/${btn.dataset.primaryId}`, {
        method: "PATCH",
        body: JSON.stringify({ is_primary: true }),
      });
      await refreshContacts();
      toast("Primary trusted contact updated.", "success");
    });
  });

  list.querySelectorAll("[data-del-id]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      await api(`/api/contacts/${btn.dataset.delId}`, { method: "DELETE" });
      await refreshContacts();
      toast("Contact removed.");
    });
  });
}

function renderComplianceAndResources() {
  // Android compliance notes
  const box = $("#androidNotesBox");
  box.innerHTML = Object.entries(state.androidNotes)
    .map(
      ([k, v]) => `
        <div class="compliance-item">
          <strong>${esc(k.replace(/_/g, " "))}</strong>
          <span>${esc(v)}</span>
        </div>`
    )
    .join("");

  $("#llmConfigNote").textContent = state.llmConfigured
    ? "External LLM endpoint is configured. Disable 'Strict On-Device Only Mode' to blend redacted transcript reasoning with the local engine."
    : "No external LLM endpoint configured — CallShield is running 100% locally with zero API keys required (Hybrid Ontology + NumPy TF-IDF + Kill-Chain Graph). Set CALLSHIELD_LLM_URL & CALLSHIELD_LLM_API_KEY to enable optional cloud refinement.";

  // Official Resources
  $("#resourcesList").innerHTML = state.resources
    .map(
      (r) => `
      <div class="resource-card">
        <div>
          <h4>${esc(r.name)} <span class="badge badge-indigo">${esc(r.badge)}</span></h4>
          <p>${esc(r.description)}</p>
        </div>
        <a class="btn ${r.action_type === "tel" ? "btn-danger" : "btn-secondary"}" href="${esc(r.url)}" ${r.action_type === "url" ? 'target="_blank" rel="noopener noreferrer"' : ""}>
          ${esc(r.action)}
        </a>
      </div>`
    )
    .join("");

  // SVG Bar Chart for MHA/I4C Statistics
  const stats = state.researchStats;
  const maxLoss = Math.max(...stats.map((s) => s.loss_crore), 1);
  const barW = 54;
  const gap = 36;
  const chartW = stats.length * (barW + gap) + 56;
  const chartH = 210;
  const baseLine = 165;
  const bars = stats
    .map((s, i) => {
      const h = Math.max(8, Math.round((s.loss_crore / maxLoss) * 130));
      const x = 36 + i * (barW + gap);
      const y = baseLine - h;
      const fill = s.year === "2024" ? "#dc2626" : "#1d4ed8";
      return `
        <rect x="${x}" y="${y}" width="${barW}" height="${h}" rx="7" fill="${fill}" opacity="0.9"></rect>
        <text x="${x + barW / 2}" y="${y - 6}" text-anchor="middle" font-size="11" font-weight="700" fill="#0f172a">₹${Number(s.loss_crore).toLocaleString("en-IN")}</text>
        <text x="${x + barW / 2}" y="${baseLine + 16}" text-anchor="middle" font-size="11" font-weight="600" fill="#475569">${esc(s.year)}</text>
      `;
    })
    .join("");

  $("#statsChartWrap").innerHTML = `
    <svg viewBox="0 0 ${chartW} ${chartH}" width="100%" style="max-width: ${chartW}px" role="img" aria-label="Digital arrest reported losses in India from 2022 to 2026 in crore rupees">
      <line x1="24" y1="${baseLine}" x2="${chartW - 16}" y2="${baseLine}" stroke="#cbd5e1" stroke-width="1.5"/>
      ${bars}
    </svg>
  `;

  $("#statsTableWrap").innerHTML = `
    <table class="data-table">
      <thead><tr><th>Year</th><th>Reported Cases</th><th>Losses (₹ Cr)</th><th>Context</th></tr></thead>
      <tbody>
        ${stats
          .map(
            (s) => `
          <tr>
            <td><strong>${esc(s.year)}</strong></td>
            <td>${Number(s.cases).toLocaleString()}</td>
            <td>₹${s.loss_crore}</td>
            <td class="muted">${esc(s.note)}</td>
          </tr>`
          )
          .join("")}
      </tbody>
    </table>
  `;

  renderLegalFacts();
}

function renderLegalFacts() {
  $("#legalFactsGrid").innerHTML = state.legalFacts
    .map(
      (f) => `
      <div class="fact-card">
        <div class="fact-myth">✕ Myth: “${esc(f.myth)}”</div>
        <div class="fact-truth">✓ ${esc(pickFact(f))}</div>
        <div class="fact-auth">Source: ${esc(f.authority)}</div>
      </div>`
    )
    .join("");
}

function renderAnalysis(analysis) {
  state.latestAnalysis = analysis;
  const level = analysis.risk_level || "safe";
  const score = analysis.risk_score ?? 0;

  // Floating icon aura & score pill
  const shield = $("#floatingShield");
  shield.dataset.level = level;
  $("#floatingScorePill").textContent = score;

  // Ambient strip on phone screen
  const strip = $("#ambientStrip");
  strip.dataset.level = level;
  const discreet = $("#discreetToggle").checked;
  $("#ambientStripText").textContent =
    discreet && (level === "high" || level === "critical")
      ? `Shield check active · Tap icon discreetly (${score})`
      : pickLang(analysis, "headline");

  // Sheet updates
  $("#sheetHeadline").textContent = pickLang(analysis, "headline");
  $("#sheetRiskBanner").dataset.level = level;
  $("#sheetRiskScore").textContent = score;
  $("#sheetRiskTier").textContent = level.toUpperCase();
  $("#sheetSummary").textContent = pickLang(analysis, "summary");
  const recs = pickLang(analysis, "recommendations") || [];
  $("#sheetRecs").innerHTML = recs.map((r) => `<li>${esc(r)}</li>`).join("");

  // Right Panel updates
  const gauge = $("#riskGaugeCard");
  gauge.dataset.level = level;
  const tierBadge = $("#intelTierBadge");
  tierBadge.dataset.level = level;
  tierBadge.textContent = analysis.intervention_tier.replace(/_/g, " ").toUpperCase();

  $("#intelScore").textContent = score;
  $("#intelHeadline").textContent = pickLang(analysis, "headline");
  $("#intelMlProb").textContent = `${Math.round((analysis.ml_scam_probability || 0) * 100)}%`;
  $("#intelConf").textContent = `${Math.round((analysis.confidence || 0) * 100)}%`;
  $("#riskMeterFill").style.width = `${score}%`;
  $("#intelSummary").textContent = pickLang(analysis, "summary");
  $("#exitScriptText").textContent = pickLang(analysis, "disconnect_script");

  // Kill-chain phases
  const activePhases = new Set(analysis.kill_chain_phases || []);
  $$("#phasePills .phase-pill").forEach((pill) => {
    pill.classList.toggle("is-active", activePhases.has(pill.dataset.phase));
  });

  // Signals list
  const sigWrap = $("#signalsContainer");
  const sigs = analysis.detected_signals || [];
  const metaFlags = analysis.metadata_flags || [];
  if (!sigs.length && !metaFlags.length) {
    sigWrap.innerHTML = `<div class="muted small">No red-flag manipulation tactics detected.</div>`;
  } else {
    sigWrap.innerHTML =
      sigs
        .map(
          (s) => `
          <div class="signal-card">
            <div class="signal-top">
              <span>${esc(state.lang === "hi" ? s.label_hi : s.label)}</span>
              <span>+${s.score_contribution}</span>
            </div>
            <div class="signal-phrases">Matched: ${esc((s.matched_phrases || []).join(" · "))}</div>
          </div>`
        )
        .join("") +
      metaFlags
        .map(
          (m) => `
          <div class="signal-card" style="border-left-color: #1d4ed8">
            <div class="signal-top"><span>Context Signal</span></div>
            <div class="signal-phrases">${esc(m)}</div>
          </div>`
        )
        .join("");
  }

  // Legal facts
  const facts = analysis.matched_legal_facts || [];
  const factsWrap = $("#intelFactsWrap");
  if (facts.length) {
    factsWrap.hidden = false;
    $("#intelFactsList").innerHTML = facts
      .map(
        (f) => `
        <div class="mini-fact-item">
          <div><strong>Fact (${esc(f.authority)}):</strong> ${esc(pickFact(f))}</div>
        </div>`
      )
      .join("");
  } else {
    factsWrap.hidden = true;
  }

  // PII redaction notice
  const piiNotice = $("#piiRedactedNotice");
  if (analysis.redacted_pii_types?.length) {
    piiNotice.hidden = false;
    piiNotice.textContent = `Privacy Shield redacted sensitive data (${analysis.redacted_pii_types.join(", ")}) before saving.`;
  } else {
    piiNotice.hidden = true;
  }

  // Play gentle escalation chime on upward tier jump
  const rank = { safe: 0, caution: 1, high: 2, critical: 3 };
  if (rank[level] > rank[state.lastTier]) {
    playGentleChime(level);
    if (discreet) {
      discreetToast(`Shield updated · Risk ${score}/100`);
    } else if (level === "critical") {
      toast("Critical digital arrest scam pattern detected!", "danger");
    }
  }
  state.lastTier = level;
  $("#exportCurrentEvidenceBtn").disabled = !state.sessionId;
}

function appendTranscript(source, text, riskScore, riskLevel) {
  const box = $("#transcriptBox");
  const empty = box.querySelector(".transcript-empty");
  if (empty) empty.remove();
  const item = document.createElement("div");
  item.className = `transcript-msg ${esc(source)} ${esc(riskLevel)}`;
  const who = source === "caller" ? "Caller" : source === "quick_chip" ? "Quick Report" : "You Reported";
  item.innerHTML = `
    <div class="transcript-meta">
      <span>${esc(who)}</span>
      <span>Risk ${riskScore}/100</span>
    </div>
    <div>${esc(text)}</div>
  `;
  box.appendChild(item);
  box.scrollTop = box.scrollHeight;
}

// -------------------- Call Simulation & Analysis --------------------
function stopTimers() {
  if (state.playbackTimer) {
    clearInterval(state.playbackTimer);
    state.playbackTimer = null;
  }
  if (state.callTimerHandle) {
    clearInterval(state.callTimerHandle);
    state.callTimerHandle = null;
  }
}

async function ensureSession() {
  if (state.sessionId) return state.sessionId;
  const sc = state.activeScenario;
  const session = await api("/api/calls/start", {
    method: "POST",
    body: JSON.stringify({
      caller_name: sc ? sc.caller_name : "Unknown Caller",
      caller_number: sc ? sc.caller_number : "Hidden / VoIP",
      channel: sc ? sc.channel : "Phone Call",
      scenario_id: sc ? sc.id : null,
      metadata: {
        is_unknown: true,
        is_international_or_voip: $("#spoofMetaToggle").checked,
        caller_id_spoof_flag: $("#spoofMetaToggle").checked,
        is_video_call: $("#videoMetaToggle").checked,
      },
    }),
  });
  state.sessionId = session.id;
  $("#exportCurrentEvidenceBtn").disabled = false;
  if (!state.callTimerHandle) {
    state.callSeconds = 0;
    state.callTimerHandle = setInterval(() => {
      state.callSeconds += 1;
      $("#callTimer").textContent = fmtMMSS(state.callSeconds);
    }, 1000);
  }
  $("#callWaveform").classList.add("is-active");
  return session.id;
}

async function startScenario(scenarioId) {
  stopTimers();
  const sc = state.scenarios.find((s) => s.id === scenarioId);
  if (!sc) return;

  state.activeScenario = sc;
  state.scenarioTurnIndex = 0;
  state.sessionId = null;
  state.lastTier = "safe";
  state.callSeconds = 0;
  closeBankOverlay();

  $("#callerAvatar").textContent = initials(sc.caller_name);
  $("#callerName").textContent = sc.caller_name;
  $("#callerNumber").textContent = sc.caller_number;
  $("#callChannelChip").textContent = sc.channel;
  $("#callTimer").textContent = "00:00";
  $("#transcriptBox").innerHTML = "";

  $("#spoofMetaToggle").checked = Boolean(sc.metadata?.caller_id_spoof_flag);
  $("#videoMetaToggle").checked = Boolean(sc.metadata?.is_video_call);
  $("#nextTurnBtn").disabled = false;

  renderScenarios();
  await ensureSession();
  await playNextTurn();
}

async function playNextTurn() {
  const sc = state.activeScenario;
  if (!sc || state.scenarioTurnIndex >= sc.turns.length) {
    if (state.playbackTimer) {
      clearInterval(state.playbackTimer);
      state.playbackTimer = null;
    }
    $("#nextTurnBtn").disabled = true;
    return;
  }
  const turn = sc.turns[state.scenarioTurnIndex];
  state.scenarioTurnIndex += 1;
  await submitAnalysis(turn.text, "caller");
  if (state.scenarioTurnIndex >= sc.turns.length) {
    $("#nextTurnBtn").disabled = true;
    if (state.playbackTimer) {
      clearInterval(state.playbackTimer);
      state.playbackTimer = null;
    }
  }
}

async function startAutoPlayback() {
  if (!state.activeScenario) {
    await startScenario(state.scenarios[0]?.id);
  } else if (state.scenarioTurnIndex >= state.activeScenario.turns.length) {
    await startScenario(state.activeScenario.id);
  }
  if (state.playbackTimer) clearInterval(state.playbackTimer);
  state.playbackTimer = setInterval(() => {
    playNextTurn().catch((err) => toast(err.message, "danger"));
  }, 3600);
}

async function submitAnalysis(text, source = "user_report", extraMeta = {}) {
  const trimmed = (text || "").trim();
  if (!trimmed && !Object.keys(extraMeta).length) return;
  try {
    const sid = await ensureSession();
    const res = await api(`/api/calls/${sid}/analyze`, {
      method: "POST",
      body: JSON.stringify({
        text: trimmed,
        source,
        language: state.lang,
        metadata: {
          is_international_or_voip: $("#spoofMetaToggle").checked,
          caller_id_spoof_flag: $("#spoofMetaToggle").checked,
          is_video_call: $("#videoMetaToggle").checked,
          call_duration_sec: state.callSeconds,
          banking_app_opened: state.bankingOpen,
          ...extraMeta,
        },
      }),
    });
    if (trimmed) {
      appendTranscript(source, res.event.redacted_text, res.analysis.risk_score, res.analysis.risk_level);
    }
    renderAnalysis(res.analysis);
    updateStatsUI(res.stats);
  } catch (err) {
    toast(err.message, "danger");
  }
}

async function endActiveCall() {
  stopTimers();
  $("#callWaveform").classList.remove("is-active");
  closeBankOverlay();
  if (state.sessionId) {
    try {
      await api(`/api/calls/${state.sessionId}/end`, { method: "POST" });
      toast("Call ended. Evidence remains saved in Incident Vault.", "success");
    } catch { /* ignore */ }
  }
  $("#nextTurnBtn").disabled = true;
}

// -------------------- Banking App Good-Friction Shield --------------------
function openBankOverlay() {
  state.bankingOpen = true;
  $("#bankSimOverlay").hidden = false;
  submitAnalysis("", "metadata_check", { banking_app_opened: true });

  const risk = state.latestAnalysis?.risk_score ?? 0;
  const fBox = $("#frictionBox");
  const contBtn = $("#frictionContinueBtn");
  const fill = $("#frictionFill");
  const cdText = $("#frictionCountdown");

  if (state.frictionHandle) clearInterval(state.frictionHandle);

  if (risk >= 35 || $("#spoofMetaToggle").checked) {
    fBox.classList.remove("is-safe");
    let left = 10;
    contBtn.disabled = true;
    contBtn.textContent = `Wait ${left}s before continuing…`;
    cdText.textContent = `Pause remaining: ${left}s`;
    fill.style.width = "0%";
    state.frictionHandle = setInterval(() => {
      left -= 1;
      const pct = Math.min(100, ((10 - left) / 10) * 100);
      fill.style.width = `${pct}%`;
      if (left <= 0) {
        clearInterval(state.frictionHandle);
        state.frictionHandle = null;
        cdText.textContent = "Pause complete — verify offline before any transfer.";
        contBtn.disabled = false;
        contBtn.textContent = "I Understand the Risk (Close Demo)";
      } else {
        cdText.textContent = `Pause remaining: ${left}s`;
        contBtn.textContent = `Wait ${left}s before continuing…`;
      }
    }, 1000);
  } else {
    fBox.classList.add("is-safe");
    cdText.textContent = "No high-risk call signals right now, still double-check recipients.";
    fill.style.width = "100%";
    contBtn.disabled = false;
    contBtn.textContent = "Close UPI Demo";
  }
}

function closeBankOverlay() {
  state.bankingOpen = false;
  $("#bankSimOverlay").hidden = true;
  if (state.frictionHandle) {
    clearInterval(state.frictionHandle);
    state.frictionHandle = null;
  }
}

// -------------------- Trusted Family Alerts --------------------
async function sendFamilyAlert(alertAll = false) {
  try {
    const sid = await ensureSession();
    const discreet = $("#discreetToggle").checked;
    const note = $("#familyNoteInput").value.trim();
    const res = await api(`/api/calls/${sid}/alert`, {
      method: "POST",
      body: JSON.stringify({ discreet, note, alert_all: alertAll }),
    });
    updateStatsUI(res.stats);
    const names = res.alerts.map((a) => a.contact_name).join(", ");
    if (discreet) {
      discreetToast(`✓ Quiet check sent to ${names}`);
    } else {
      toast(`Urgent safety alert delivered to ${names}!`, "success");
    }
    $("#familyNoteInput").value = "";
    loadAlerts();
  } catch (err) {
    toast(err.message, "danger");
  }
}

async function loadAlerts() {
  try {
    const alerts = await api("/api/alerts");
    state.alerts = alerts;
    const wrap = $("#alertsList");
    if (!alerts.length) {
      wrap.innerHTML = `<div class="empty-state">No family alerts sent yet. Trigger a silent alert from Live Call Shield to see instant delivery here.</div>`;
      return;
    }
    wrap.innerHTML = alerts
      .map((a) => {
        const resolved = a.status !== "delivered";
        return `
        <article class="alert-card ${resolved ? "is-resolved" : ""}">
          <div class="alert-card-head">
            <div>
              <strong>${esc(a.contact_name)}</strong> <span class="muted small">(${esc(a.contact_phone)})</span>
              <div class="muted small">${esc(fmtTime(a.created_at))} · ${a.discreet ? "Discreet Silent Ping" : "Urgent Alert"}</div>
            </div>
            <span class="badge" data-level="${esc(a.risk_level)}">${a.risk_score}/100 · ${esc(a.risk_level.toUpperCase())}</span>
          </div>
          <div class="tactic-tags">
            ${(a.tactics || []).map((t) => `<span class="tactic-tag">${esc(t)}</span>`).join("")}
          </div>
          <div class="alert-msg">${esc(a.message_text)}</div>
          <div class="small muted"><strong>Action for family:</strong> ${esc(a.recommended_action)}</div>
          <div class="row-gap">
            <button class="btn-mini" data-copy-msg="${esc(a.message_text)}">Copy SMS / WhatsApp</button>
            ${
              resolved
                ? `<span class="badge badge-emerald">Status: ${esc(a.status.replace(/_/g, " "))}</span>`
                : `
                <button class="btn btn-primary" style="padding:5px 10px;font-size:0.76rem" data-ack="${esc(a.id)}" data-ack-status="acknowledged">I'm Calling Them</button>
                <button class="btn btn-secondary" style="padding:5px 10px;font-size:0.76rem" data-ack="${esc(a.id)}" data-ack-status="safe_verified">Verified Safe</button>
                <button class="btn btn-danger" style="padding:5px 10px;font-size:0.76rem" data-ack="${esc(a.id)}" data-ack-status="escalated_1930">Escalated 1930</button>
                `
            }
          </div>
        </article>`;
      })
      .join("");

    wrap.querySelectorAll("[data-copy-msg]").forEach((btn) => {
      btn.addEventListener("click", () => {
        navigator.clipboard?.writeText(btn.dataset.copyMsg).then(() => toast("Alert text copied for WhatsApp / SMS.", "success"));
      });
    });

    wrap.querySelectorAll("[data-ack]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        const res = await api(`/api/alerts/${btn.dataset.ack}/acknowledge`, {
          method: "POST",
          body: JSON.stringify({ status: btn.dataset.ackStatus }),
        });
        updateStatsUI(res.stats);
        loadAlerts();
        toast("Alert status updated.", "success");
      });
    });
  } catch (err) {
    toast(err.message, "danger");
  }
}

// -------------------- Incident Vault --------------------
async function loadSessions() {
  try {
    const sessions = await api("/api/calls");
    state.sessions = sessions;
    const wrap = $("#sessionsList");
    if (!sessions.length) {
      wrap.innerHTML = `<div class="empty-state">No recorded call sessions yet.</div>`;
      return;
    }
    wrap.innerHTML = `
      <table class="data-table">
        <thead>
          <tr>
            <th>Caller</th>
            <th>Channel</th>
            <th>Peak Risk</th>
            <th>Events / Alerts</th>
            <th>Feedback</th>
            <th>Actions</th>
          </tr>
        </thead>
        <tbody>
          ${sessions
            .map(
              (s) => `
            <tr>
              <td>
                <strong>${esc(s.caller_name)}</strong>
                <div class="muted small">${esc(s.caller_number)} · ${esc(fmtTime(s.started_at))}</div>
              </td>
              <td>${esc(s.channel)}</td>
              <td><span class="badge" data-level="${esc(s.latest_risk_level)}">${s.max_risk_score}/100</span></td>
              <td>${s.event_count ?? 0} ${s.event_count === 1 ? "check" : "checks"} · ${s.alert_count ?? 0} ${s.alert_count === 1 ? "alert" : "alerts"}</td>
              <td>${s.feedback ? `<span class="badge badge-indigo">${esc(s.feedback.replace(/_/g, " "))}</span>` : `<span class="muted small">None</span>`}</td>
              <td>
                <div class="row-gap">
                  <button class="btn-mini" data-fb-sid="${esc(s.id)}" data-fb="confirmed_scam">Confirm Scam</button>
                  <button class="btn-mini" data-fb-sid="${esc(s.id)}" data-fb="false_positive">Mark Safe</button>
                  <a class="btn-mini" href="/api/calls/${esc(s.id)}/evidence" download>Export JSON</a>
                </div>
              </td>
            </tr>`
            )
            .join("")}
        </tbody>
      </table>`;

    wrap.querySelectorAll("[data-fb-sid]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        await api(`/api/calls/${btn.dataset.fbSid}/feedback`, {
          method: "POST",
          body: JSON.stringify({ feedback: btn.dataset.fb }),
        });
        toast("Feedback recorded — detector gently recalibrated.", "success");
        loadSessions();
      });
    });
  } catch (err) {
    toast(err.message, "danger");
  }
}

async function refreshContacts() {
  state.contacts = await api("/api/contacts");
  renderContacts();
}

// -------------------- Draggable Floating CallShield Icon --------------------
function initDraggableShield() {
  const shield = $("#floatingShield");
  const phone = $("#phoneViewport");
  const sheet = $("#overlaySheet");

  let dragging = false;
  let moved = false;
  let startX = 0;
  let startY = 0;
  let origLeft = 0;
  let origTop = 0;
  let tapTimes = [];

  shield.addEventListener("pointerdown", (e) => {
    dragging = true;
    moved = false;
    shield.setPointerCapture(e.pointerId);
    const pRect = phone.getBoundingClientRect();
    const sRect = shield.getBoundingClientRect();
    startX = e.clientX;
    startY = e.clientY;
    origLeft = sRect.left - pRect.left;
    origTop = sRect.top - pRect.top;
    shield.style.right = "auto";
    shield.style.left = `${origLeft}px`;
    shield.style.top = `${origTop}px`;
  });

  shield.addEventListener("pointermove", (e) => {
    if (!dragging) return;
    const dx = e.clientX - startX;
    const dy = e.clientY - startY;
    if (Math.hypot(dx, dy) > 6) moved = true;
    if (!moved) return;
    const maxX = phone.clientWidth - shield.offsetWidth - 10;
    const maxY = phone.clientHeight - shield.offsetHeight - 86;
    const nx = Math.max(10, Math.min(maxX, origLeft + dx));
    const ny = Math.max(44, Math.min(maxY, origTop + dy));
    shield.style.left = `${nx}px`;
    shield.style.top = `${ny}px`;
  });

  shield.addEventListener("pointerup", () => {
    if (!dragging) return;
    dragging = false;
    if (moved) {
      // Gentle snap to nearest vertical edge so it stays clear of call center content
      const curLeft = parseFloat(shield.style.left) || 12;
      const mid = (phone.clientWidth - shield.offsetWidth) / 2;
      const snapped = curLeft < mid ? 14 : phone.clientWidth - shield.offsetWidth - 14;
      shield.style.transition = "left 0.2s ease";
      shield.style.left = `${snapped}px`;
      setTimeout(() => { shield.style.transition = ""; }, 220);
      return;
    }

    // Triple-tap detection for discreet silent family ping
    const now = Date.now();
    tapTimes = tapTimes.filter((t) => now - t < 700);
    tapTimes.push(now);
    if (tapTimes.length >= 3) {
      tapTimes = [];
      sendFamilyAlert(false);
      return;
    }

    toggleOverlaySheet(sheet.hidden);
  });
}

function toggleOverlaySheet(open) {
  const sheet = $("#overlaySheet");
  const shield = $("#floatingShield");
  sheet.hidden = !open;
  shield.setAttribute("aria-expanded", String(open));
}

// -------------------- Optional Web Speech Voice Input & Read-Aloud --------------------
function initVoiceFeatures() {
  const micBtn = $("#voiceMicBtn");
  const SpeechRec = window.SpeechRecognition || window.webkitSpeechRecognition;
  if (!SpeechRec) {
    micBtn.title = "Speech recognition unavailable in this browser — type or tap chips.";
    micBtn.style.opacity = "0.45";
    return;
  }
  const rec = new SpeechRec();
  rec.interimResults = false;
  rec.maxAlternatives = 1;
  let active = false;

  micBtn.addEventListener("click", () => {
    if (active) {
      rec.stop();
      return;
    }
    rec.lang = state.lang === "hi" ? "hi-IN" : "en-IN";
    active = true;
    micBtn.classList.add("is-listening");
    rec.start();
  });

  rec.onresult = (e) => {
    const transcript = e.results?.[0]?.[0]?.transcript || "";
    if (transcript) {
      $("#reportInput").value = transcript;
      submitAnalysis(transcript, "user_report");
    }
  };
  rec.onend = () => {
    active = false;
    micBtn.classList.remove("is-listening");
  };
  rec.onerror = () => {
    active = false;
    micBtn.classList.remove("is-listening");
    toast("Microphone input unavailable — please type or tap a quick chip.");
  };
}

function speakGuidance() {
  if (!("speechSynthesis" in window) || !state.latestAnalysis) {
    toast("Read-aloud is unavailable in this browser.");
    return;
  }
  window.speechSynthesis.cancel();
  const txt = `${pickLang(state.latestAnalysis, "headline")}. ${pickLang(state.latestAnalysis, "summary")}`;
  const utter = new SpeechSynthesisUtterance(txt);
  utter.lang = state.lang === "hi" ? "hi-IN" : "en-IN";
  utter.rate = 0.96;
  window.speechSynthesis.speak(utter);
}

// -------------------- SSE Live Connection --------------------
function connectSSE() {
  const pill = $("#sseStatus");
  const es = new EventSource("/api/events/stream");
  es.addEventListener("connected", () => {
    pill.textContent = "Live family link active";
    pill.classList.add("is-live");
  });
  es.addEventListener("family_alert", () => {
    loadAlerts();
    api("/api/bootstrap").then((b) => updateStatsUI(b.stats)).catch(() => {});
  });
  es.addEventListener("alert_updated", () => {
    loadAlerts();
  });
  es.onerror = () => {
    pill.textContent = "Reconnecting…";
    pill.classList.remove("is-live");
  };
}

// -------------------- Bootstrap & Event Bindings --------------------
async function init() {
  const data = await api("/api/bootstrap");
  state.settings = data.settings;
  state.lang = data.settings.language || "en";
  state.contacts = data.contacts;
  state.scenarios = data.scenarios;
  state.quickChips = data.quick_chips;
  state.resources = data.resources;
  state.legalFacts = data.legal_facts;
  state.researchStats = data.research_stats;
  state.androidNotes = data.android_notes;
  state.llmConfigured = data.llm_configured;

  $("#langSelect").value = state.lang;
  $("#discreetToggle").checked = Boolean(state.settings.discreet_mode);
  $("#settingAudioCue").checked = Boolean(state.settings.audio_cue_enabled);
  $("#settingOnDevice").checked = Boolean(state.settings.on_device_only);
  $("#settingAutoSuggest").checked = Boolean(state.settings.auto_suggest_alert);
  $("#engineStatusLabel").textContent = state.llmConfigured ? "Hybrid AI + Optional LLM" : "On-Device Hybrid AI";

  updateStatsUI(data.stats);
  renderScenarios();
  renderQuickChips();
  renderContacts();
  renderComplianceAndResources();
  initDraggableShield();
  initVoiceFeatures();
  connectSSE();

  // Tab bindings
  $$(".nav-tab").forEach((btn) => btn.addEventListener("click", () => switchTab(btn.dataset.tab)));

  // Language switcher
  $("#langSelect").addEventListener("change", async (e) => {
    state.lang = e.target.value;
    await api("/api/settings", { method: "PATCH", body: JSON.stringify({ language: state.lang }) }).catch(() => {});
    renderLegalFacts();
    if (state.latestAnalysis) renderAnalysis(state.latestAnalysis);
  });

  // Setting switches
  const bindSetting = (id, key) => {
    $(id).addEventListener("change", async (e) => {
      state.settings[key] = e.target.checked;
      await api("/api/settings", { method: "PATCH", body: JSON.stringify({ [key]: e.target.checked }) }).catch(() => {});
      if (key === "discreet_mode" && state.latestAnalysis) renderAnalysis(state.latestAnalysis);
    });
  };
  bindSetting("#discreetToggle", "discreet_mode");
  bindSetting("#settingAudioCue", "audio_cue_enabled");
  bindSetting("#settingOnDevice", "on_device_only");
  bindSetting("#settingAutoSuggest", "auto_suggest_alert");

  // Call controls
  $("#playScenarioBtn").addEventListener("click", startAutoPlayback);
  $("#nextTurnBtn").addEventListener("click", playNextTurn);
  $("#simulateBankBtn").addEventListener("click", openBankOverlay);
  $("#btnOpenBankInline").addEventListener("click", openBankOverlay);
  $("#closeBankOverlayBtn").addEventListener("click", closeBankOverlay);
  $("#frictionContinueBtn").addEventListener("click", closeBankOverlay);
  $("#frictionAlertFamilyBtn").addEventListener("click", () => {
    sendFamilyAlert(false);
    closeBankOverlay();
  });
  $("#btnTapShieldHint").addEventListener("click", () => toggleOverlaySheet($("#overlaySheet").hidden));
  $("#closeSheetBtn").addEventListener("click", () => toggleOverlaySheet(false));
  $("#btnEndCall").addEventListener("click", endActiveCall);
  $("#btnMuteCall").addEventListener("click", () => {
    state.muted = !state.muted;
    toast(state.muted ? "Microphone muted (simulator)." : "Microphone unmuted (simulator).");
  });

  // Report form
  $("#reportForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const input = $("#reportInput");
    const txt = input.value.trim();
    if (!txt) return;
    input.value = "";
    await submitAnalysis(txt, "user_report");
  });

  // Family alert triggers
  $("#sheetAlertFamilyBtn").addEventListener("click", () => sendFamilyAlert(false));
  $("#sheetAlertAllBtn").addEventListener("click", () => sendFamilyAlert(true));
  $("#panelAlertFamilyBtn").addEventListener("click", () => sendFamilyAlert(false));
  $("#speakGuidanceBtn").addEventListener("click", speakGuidance);

  $("#copyScriptBtn").addEventListener("click", () => {
    const txt = $("#exitScriptText").textContent;
    navigator.clipboard?.writeText(txt).then(() => toast("Exit script copied.", "success"));
  });

  $("#exportCurrentEvidenceBtn").addEventListener("click", () => {
    if (!state.sessionId) return;
    window.open(`/api/calls/${state.sessionId}/evidence`, "_blank");
  });

  // Escape closes overlay sheet
  document.addEventListener("keydown", (e) => {
    if (e.key === "Escape" && !$("#overlaySheet").hidden) {
      toggleOverlaySheet(false);
    }
  });

  // Add contact form
  $("#addContactForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    try {
      await api("/api/contacts", {
        method: "POST",
        body: JSON.stringify({
          name: $("#contactName").value.trim(),
          relation: $("#contactRelation").value.trim(),
          phone: $("#contactPhone").value.trim(),
          channel: $("#contactChannel").value,
          notify_threshold: Number($("#contactThreshold").value) || 55,
          is_primary: $("#contactPrimary").checked,
        }),
      });
      e.target.reset();
      $("#contactThreshold").value = 55;
      await refreshContacts();
      toast("Trusted contact added.", "success");
    } catch (err) {
      toast(err.message, "danger");
    }
  });

  // Golden hour timer
  $("#toggleGoldenHourBtn").addEventListener("click", (e) => {
    if (state.goldenHandle) {
      clearInterval(state.goldenHandle);
      state.goldenHandle = null;
      e.target.textContent = "Resume";
      return;
    }
    e.target.textContent = "Pause";
    state.goldenHandle = setInterval(() => {
      state.goldenSec = Math.max(0, state.goldenSec - 1);
      $("#goldenHourDisplay").textContent = fmtMMSS(state.goldenSec);
      if (state.goldenSec === 0) {
        clearInterval(state.goldenHandle);
        state.goldenHandle = null;
      }
    }, 1000);
  });
  $("#resetGoldenHourBtn").addEventListener("click", () => {
    if (state.goldenHandle) {
      clearInterval(state.goldenHandle);
      state.goldenHandle = null;
    }
    state.goldenSec = 3600;
    $("#goldenHourDisplay").textContent = "60:00";
    $("#toggleGoldenHourBtn").textContent = "Start";
  });

  // Update phone status clock every 30s
  const tickClock = () => {
    const d = new Date();
    $("#phoneClock").textContent = d.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit", hour12: false });
  };
  tickClock();
  setInterval(tickClock, 30000);
}

init().catch((err) => {
  toast(`Failed to load CallShield: ${err.message}`, "danger");
});
