(() => {
  const STORAGE_KEY = "tesoreria_escolar_db_v1";
  const SESSION_KEY = "tesoreria_escolar_session_v1";
  const PIN_KEY = "tesoreria_escolar_pin_v1";
  const PIN_UNLOCK_KEY = "tesoreria_pin_unlocked_v1";
  const PIN_AWAY_MS = 3 * 60 * 1000; // Auto-lock after 3 minutes away
  const MONTHS_ES = ["Ene", "Feb", "Mar", "Abr", "May", "Jun", "Jul", "Ago", "Sep", "Oct", "Nov", "Dic"];
  const FREQ_META = {
    DAILY: { label: "Diario", singular: "día", plural: "días" },
    WEEKLY: { label: "Semanal", singular: "semana", plural: "semanas" },
    MONTHLY: { label: "Mensual", singular: "mes", plural: "meses" },
    ONE_TIME: { label: "Pago único", singular: "cuota", plural: "cuotas" }
  };
  const METHOD_LABEL = {
    CASH: "Efectivo",
    YAPE: "Yape",
    PLIN: "Plin",
    TRANSFER: "Transferencia",
    OTHER: "Otro"
  };

  let supabaseClient = null;
  let deferredInstallPrompt = null;

  const state = {
    view: "welcome",
    activeCardId: null,
    activeTab: "parents",
    search: "",
    filter: "ALL",
    expandedPayments: new Set(),
    session: loadSession(),
    db: loadDb()
  };

  // ---------- STORAGE & UUID ----------
  function emptyDb() {
    return { parents: [], fund_cards: [], card_members: [], member_payments: [], card_transactions: [] };
  }

  function loadDb() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (!raw) return emptyDb();
      return { ...emptyDb(), ...JSON.parse(raw) };
    } catch {
      return emptyDb();
    }
  }

  function saveDb() {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(state.db));
  }

  function loadSession() {
    try {
      const raw = localStorage.getItem(SESSION_KEY);
      if (!raw) return { mode: "UNSET", userId: null, email: null, name: null, lastSync: null };
      return JSON.parse(raw);
    } catch {
      return { mode: "UNSET", userId: null, email: null, name: null, lastSync: null };
    }
  }

  function saveSession() {
    localStorage.setItem(SESSION_KEY, JSON.stringify(state.session));
  }

  function uuid() {
    if (crypto && crypto.randomUUID) return crypto.randomUUID();
    return "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx".replace(/[xy]/g, (c) => {
      const r = (Math.random() * 16) | 0;
      return (c === "x" ? r : (r & 0x3) | 0x8).toString(16);
    });
  }

  function todayIso() {
    const d = new Date();
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, "0");
    const day = String(d.getDate()).padStart(2, "0");
    return `${y}-${m}-${day}`;
  }

  function nowIso() {
    return new Date().toISOString();
  }

  // ---------- MONEY & CALCULATOR ----------
  function formatSoles(cents) {
    const neg = cents < 0;
    const abs = Math.abs(Math.round(cents));
    const whole = Math.floor(abs / 100);
    const dec = String(abs % 100).padStart(2, "0");
    return `${neg ? "-S/ " : "S/ "}${whole}.${dec}`;
  }

  function parseToCents(val) {
    const n = Number(String(val).replace(",", "."));
    if (!Number.isFinite(n) || n <= 0) return 0;
    return Math.round(n * 100);
  }

  function computeMemberAmounts(card, childrenCount, periodsCount) {
    const safeChildren = Math.max(1, Number(childrenCount) || 1);
    const safePeriods = card.frequency === "ONE_TIME" ? 1 : Math.max(1, Number(periodsCount) || card.total_periods);
    const periodAmount = card.multiply_by_children ? card.unit_amount_cents * safeChildren : card.unit_amount_cents;
    return { periodAmount, totalExpected: periodAmount * safePeriods, safePeriods, safeChildren };
  }

  function generatePeriodLabels(frequency, startDateStr, count) {
    const safeCount = Math.max(1, count);
    if (frequency === "ONE_TIME") return ["Cuota única"];
    const [y, m, d] = (startDateStr || todayIso()).split("-").map(Number);
    const labels = [];
    for (let i = 0; i < safeCount; i++) {
      if (frequency === "MONTHLY") {
        const dt = new Date(y, (m - 1) + i, 1);
        labels.push(`${MONTHS_ES[dt.getMonth()]} ${String(dt.getFullYear()).slice(-2)}`);
      } else if (frequency === "WEEKLY") {
        labels.push(`Sem ${i + 1}`);
      } else {
        const dt = new Date(y, m - 1, d + i);
        labels.push(`Día ${i + 1} (${String(dt.getDate()).padStart(2, "0")}/${String(dt.getMonth() + 1).padStart(2, "0")})`);
      }
    }
    return labels;
  }

  function calcMemberLedger(card, member, payments, extraPreviewCents = 0) {
    const sorted = [...payments].sort((a, b) => new Date(b.paid_at) - new Date(a.paid_at));
    const totalPaid = payments.reduce((sum, p) => sum + p.amount_cents, 0) + Math.max(0, extraPreviewCents);
    const labels = generatePeriodLabels(card.frequency, card.start_date, member.periods_count);
    let rem = totalPaid;
    const periods = labels.map((label, idx) => {
      const exp = Math.max(0, member.period_amount_cents);
      const paid = exp === 0 ? 0 : Math.min(rem, exp);
      rem = Math.max(0, rem - paid);
      const st = exp === 0 || paid >= exp ? "PAID" : paid > 0 ? "PARTIAL" : "PENDING";
      return { index: idx, label, expectedCents: exp, paidCents: paid, state: st };
    });
    const completedPeriods = periods.filter((p) => p.state === "PAID").length;
    const remainingCents = Math.max(0, member.total_expected_cents - totalPaid);
    return {
      member,
      payments: sorted,
      totalPaidCents: totalPaid,
      remainingCents,
      completedPeriods,
      periods,
      isFullyPaid: remainingCents === 0 && member.total_expected_cents > 0
    };
  }

  function getCardSnapshot(cardId) {
    const card = state.db.fund_cards.find((c) => c.id === cardId && !c.deleted_at && !c.is_archived);
    if (!card) return null;
    const parentsById = new Map(state.db.parents.filter((p) => !p.deleted_at).map((p) => [p.id, p]));
    const members = state.db.card_members
      .filter((m) => m.card_id === card.id && !m.deleted_at && parentsById.has(m.parent_id))
      .map((m) => ({
        ...m,
        parent_name: parentsById.get(m.parent_id).full_name,
        parent_phone: parentsById.get(m.parent_id).phone || ""
      }))
      .sort((a, b) => a.parent_name.localeCompare(b.parent_name, "es"));

    const ledgers = members.map((m) => {
      const pays = state.db.member_payments.filter((p) => p.card_member_id === m.id && !p.deleted_at);
      return calcMemberLedger(card, m, pays);
    });

    const txs = state.db.card_transactions
      .filter((t) => t.card_id === card.id && !t.deleted_at)
      .sort((a, b) => (b.transaction_date || "").localeCompare(a.transaction_date || ""));

    const expectedTotal = ledgers.reduce((s, l) => s + l.member.total_expected_cents, 0);
    const collected = ledgers.reduce((s, l) => s + l.totalPaidCents, 0);
    const otherIncome = txs.filter((t) => t.type === "INCOME").reduce((s, t) => s + t.amount_cents, 0);
    const expenses = txs.filter((t) => t.type === "EXPENSE").reduce((s, t) => s + t.amount_cents, 0);
    const cashBalance = collected + otherIncome - expenses;
    const pending = ledgers.reduce((s, l) => s + l.remainingCents, 0);

    return {
      card,
      ledgers,
      transactions: txs,
      balance: {
        membersCount: ledgers.length,
        fullyPaid: ledgers.filter((l) => l.isFullyPaid).length,
        partial: ledgers.filter((l) => !l.isFullyPaid && l.totalPaidCents > 0).length,
        unpaid: ledgers.filter((l) => l.totalPaidCents === 0).length,
        expectedTotal,
        collected,
        otherIncome,
        expenses,
        cashBalance,
        pending
      }
    };
  }

  // ---------- SUPABASE AUTH & SYNC ----------
  let isSyncing = false;
  let syncQueued = false;

  async function applyGoogleSession(session, silent = true) {
    if (!session || !session.user) return;
    const user = session.user;
    const prevUserId = state.session.userId;

    // If switching from a different Google account, keep only guest (user_id == null) rows locally
    if (prevUserId && prevUserId !== user.id) {
      const tables = ["parents", "fund_cards", "card_members", "member_payments", "card_transactions"];
      for (const t of tables) {
        state.db[t] = state.db[t].filter((r) => !r.user_id);
      }
      saveDb();
    }

    state.session = {
      mode: "GOOGLE",
      userId: user.id,
      email: user.email,
      name: user.user_metadata?.full_name || user.user_metadata?.name || user.email,
      lastSync: state.session.lastSync
    };
    saveSession();
    if (state.view === "welcome") state.view = "dashboard";
    render();
    await claimGuestDataAndSync(user.id, silent);
  }

  function initSupabase() {
    const cfg = window.TESORERIA_CONFIG || {};
    const anonKey = (cfg.SUPABASE_ANON_KEY || "").trim();
    if (!cfg.SUPABASE_URL || !anonKey || !window.supabase) {
      supabaseClient = null;
      return;
    }
    supabaseClient = window.supabase.createClient(cfg.SUPABASE_URL, anonKey, {
      auth: {
        persistSession: true,
        autoRefreshToken: true,
        detectSessionInUrl: true
      }
    });

    // IMPORTANT: Never await Supabase DB calls directly inside onAuthStateChange
    // (causes an auth lock deadlock in supabase-js v2). Always defer with setTimeout.
    supabaseClient.auth.onAuthStateChange((event, session) => {
      if (session && session.user) {
        const showBanner = event === "SIGNED_IN";
        if (event === "SIGNED_IN" && pendingPinResetFromOAuth) {
          pendingPinResetFromOAuth = false;
          clearStoredPin();
          pinUi.activeMode = null;
          renderPinOverlay();
          showToast("Identidad verificada con Google. Tu PIN fue restablecido.");
        }
        setTimeout(() => {
          applyGoogleSession(session, !showBanner);
        }, 0);
      } else if (event === "SIGNED_OUT") {
        state.session = { mode: "GUEST", userId: null, email: null, name: null, lastSync: null };
        saveSession();
        render();
      }
    });

    // Auto-sync when returning to tab, focusing window, reconnecting, or periodically
    document.addEventListener("visibilitychange", () => {
      if (document.visibilityState === "hidden") {
        pinUi.hiddenAt = Date.now();
      } else if (document.visibilityState === "visible") {
        if (hasPinConfigured() && pinUi.hiddenAt && Date.now() - pinUi.hiddenAt > PIN_AWAY_MS) {
          openPinOverlay("UNLOCK");
        }
        pinUi.hiddenAt = null;
        autoSyncIfOnline();
      }
    });
    window.addEventListener("focus", () => autoSyncIfOnline());
    window.addEventListener("online", () => autoSyncIfOnline());
    setInterval(() => {
      if (document.visibilityState === "visible") autoSyncIfOnline();
    }, 15000);
  }

  async function signInWithGoogle() {
    if (!supabaseClient) {
      showToast("Falta configurar la clave pública de Supabase.");
      state.view = "account";
      render();
      return;
    }
    const redirectTo = window.location.origin + window.location.pathname;
    const { error } = await supabaseClient.auth.signInWithOAuth({
      provider: "google",
      options: { redirectTo }
    });
    if (error) showToast("Error al abrir Google: " + error.message);
  }

  async function claimGuestDataAndSync(userId, silent = false) {
    if (!supabaseClient || !userId) return;
    if (isSyncing) {
      syncQueued = true;
      return;
    }
    isSyncing = true;
    updateSessionSubtitle("Guardando en la nube...");

    try {
      const tables = ["parents", "fund_cards", "card_members", "member_payments", "card_transactions"];
      // Claim guest data (user_id == null) and ensure any unsynced row is marked pending
      for (const t of tables) {
        state.db[t].forEach((row) => {
          if (!row.user_id) {
            row.user_id = userId;
            row._pending = true;
          }
        });
      }
      saveDb();

      // Push pending in FK order
      let pushed = 0;
      for (const t of tables) {
        const pendingRows = state.db[t].filter((r) => r._pending !== false);
        if (pendingRows.length > 0) {
          const payload = pendingRows.map((r) => {
            const copy = { ...r };
            delete copy._pending;
            copy.user_id = userId;
            return copy;
          });
          const { error } = await supabaseClient.from(t).upsert(payload, { onConflict: "id" });
          if (error) throw new Error(`${t}: ${error.message}`);
          pendingRows.forEach((r) => { r._pending = false; });
          pushed += pendingRows.length;
        }
      }

      // Pull from cloud in FK order
      let pulled = 0;
      for (const t of tables) {
        const { data, error } = await supabaseClient.from(t).select("*");
        if (error) throw new Error(`${t}: ${error.message}`);
        if (Array.isArray(data)) {
          const localMap = new Map(state.db[t].map((r) => [r.id, r]));
          data.forEach((remote) => {
            const existing = localMap.get(remote.id);
            if (!existing || !existing._pending) {
              localMap.set(remote.id, { ...remote, _pending: false });
            }
          });
          state.db[t] = Array.from(localMap.values());
          pulled += data.length;
        }
      }

      state.session.lastSync = nowIso();
      saveDb();
      saveSession();
      render();
      if (!silent || pushed > 0) {
        showToast(`Sincronizado con la nube (${pushed} subidos, ${pulled} registros).`);
      }
    } catch (err) {
      console.error("Sync error:", err);
      showToast("Error al sincronizar: " + (err.message || err));
    } finally {
      isSyncing = false;
      updateSessionSubtitle();
      if (syncQueued) {
        syncQueued = false;
        setTimeout(() => claimGuestDataAndSync(userId, true), 300);
      }
    }
  }

  function autoSyncIfOnline() {
    if (state.session.mode === "GOOGLE" && state.session.userId && supabaseClient && navigator.onLine) {
      claimGuestDataAndSync(state.session.userId, true);
    }
  }

  // ---------- PDF EXPORT ----------
  function exportBalancePdf(cardId) {
    const snap = getCardSnapshot(cardId);
    if (!snap) return;
    const { jsPDF } = window.jspdf || {};
    if (!jsPDF) {
      window.print();
      return;
    }

    const doc = new jsPDF({ unit: "pt", format: "a4" });
    const c = snap.card;
    const b = snap.balance;
    const today = todayIso();

    doc.setFont("helvetica", "bold");
    doc.setFontSize(16);
    doc.setTextColor(30, 58, 138);
    doc.text(`BALANCE DE TESORERIA: ${c.title}`, 40, 48);

    doc.setFont("helvetica", "normal");
    doc.setFontSize(10);
    doc.setTextColor(71, 85, 105);
    const meta = `Fecha: ${today}  |  Frecuencia: ${FREQ_META[c.frequency].label}` + (c.group_label ? `  |  Grupo: ${c.group_label}` : "");
    doc.text(meta, 40, 66);
    doc.text(
      `Cuota base: ${formatSoles(c.unit_amount_cents)} x ${c.total_periods} ${FREQ_META[c.frequency].plural}` +
      (c.multiply_by_children ? " (multiplica por hijos)" : " (fija por familia)"),
      40, 80
    );

    doc.autoTable({
      startY: 96,
      head: [["Resumen Financiero", "Monto"]],
      body: [
        [`Total esperado (${b.membersCount} padres)`, formatSoles(b.expectedTotal)],
        ["Recaudado de padres", formatSoles(b.collected)],
        ["Otros ingresos", formatSoles(b.otherIncome)],
        ["Total egresos / gastos", `-${formatSoles(b.expenses)}`],
        ["SALDO ACTUAL EN CAJA", formatSoles(b.cashBalance)],
        ["Pendiente por cobrar", formatSoles(b.pending)]
      ],
      headStyles: { fillColor: [30, 58, 138] },
      columnStyles: { 1: { halign: "right", fontStyle: "bold" } }
    });

    doc.autoTable({
      startY: doc.lastAutoTable.finalY + 18,
      head: [["Padre / Madre", "Hijos", "Avance", "Pagado", "Total", "Falta"]],
      body: snap.ledgers.length
        ? snap.ledgers.map((l) => [
            l.member.parent_name,
            String(l.member.children_count),
            `${l.completedPeriods}/${l.member.periods_count}`,
            formatSoles(l.totalPaidCents),
            formatSoles(l.member.total_expected_cents),
            formatSoles(l.remainingCents)
          ])
        : [["Sin padres registrados", "", "", "", "", ""]],
      headStyles: { fillColor: [30, 58, 138] }
    });

    doc.autoTable({
      startY: doc.lastAutoTable.finalY + 18,
      head: [["Fecha", "Tipo", "Concepto", "Monto"]],
      body: snap.transactions.length
        ? snap.transactions.map((t) => [
            t.transaction_date,
            t.type === "INCOME" ? "Ingreso" : "Egreso",
            t.concept,
            `${t.type === "INCOME" ? "+" : "-"}${formatSoles(t.amount_cents)}`
          ])
        : [["—", "—", "Sin ingresos extras ni egresos", "S/ 0.00"]],
      headStyles: { fillColor: [5, 150, 105] }
    });

    const safeTitle = c.title.replace(/[^a-zA-Z0-9_-]/g, "_").slice(0, 28);
    doc.save(`Balance_${safeTitle}_${today}.pdf`);
    showToast("PDF de balance descargado.");
  }

  // ---------- UI HELPERS ----------
  let toastTimer = null;
  function showToast(msg) {
    const el = document.getElementById("toast");
    el.textContent = msg;
    el.classList.remove("hidden");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.add("hidden"), 3600);
  }

  function openModal(id) {
    document.getElementById(id).classList.remove("hidden");
  }

  function closeModal(id) {
    document.getElementById(id).classList.add("hidden");
  }

  function esc(str) {
    return String(str || "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;");
  }

  // ---------- PIN SECURITY (YAPE STYLE) ----------
  const pinUi = {
    activeMode: null, // "UNLOCK" | "SETUP" | "DISABLE"
    entered: "",
    firstPin: null,
    hiddenAt: null
  };

  function getStoredPin() {
    try {
      const raw = localStorage.getItem(PIN_KEY);
      return raw ? JSON.parse(raw) : null;
    } catch {
      return null;
    }
  }

  function hasPinConfigured() {
    const p = getStoredPin();
    return Boolean(p && p.hash && p.salt);
  }

  async function hashPin(salt, pin) {
    const text = `${salt}:tesoreria-pin:${pin}`;
    if (window.crypto && window.crypto.subtle) {
      const data = new TextEncoder().encode(text);
      const buf = await window.crypto.subtle.digest("SHA-256", data);
      return Array.from(new Uint8Array(buf)).map((b) => b.toString(16).padStart(2, "0")).join("");
    }
    let h = 2166136261;
    for (let i = 0; i < text.length; i++) {
      h ^= text.charCodeAt(i);
      h = Math.imul(h, 16777619);
    }
    return (h >>> 0).toString(16);
  }

  async function saveNewPin(pin) {
    const salt = uuid();
    const hash = await hashPin(salt, pin);
    localStorage.setItem(PIN_KEY, JSON.stringify({ salt, hash }));
    sessionStorage.setItem(PIN_UNLOCK_KEY, "1");
  }

  async function verifyPin(pin) {
    const stored = getStoredPin();
    if (!stored) return false;
    const hash = await hashPin(stored.salt, pin);
    return hash === stored.hash;
  }

  function clearStoredPin() {
    localStorage.removeItem(PIN_KEY);
    sessionStorage.removeItem(PIN_UNLOCK_KEY);
  }

  function renderPinOverlay() {
    const overlay = document.getElementById("pinOverlay");
    if (!overlay) return;
    if (!pinUi.activeMode) {
      overlay.classList.add("hidden");
      return;
    }
    overlay.classList.remove("hidden");

    const titleEl = document.getElementById("pinTitle");
    const subEl = document.getElementById("pinSubtitle");
    const forgotBtn = document.getElementById("btnPinForgotGoogle");
    const cancelBtn = document.getElementById("btnPinCancel");

    if (pinUi.activeMode === "UNLOCK") {
      titleEl.textContent = "Tesorería Escolar";
      subEl.textContent = "Ingresa tu PIN de 4 dígitos";
      forgotBtn.classList.toggle("hidden", state.session.mode !== "GOOGLE" || !supabaseClient);
      cancelBtn.classList.add("hidden");
    } else if (pinUi.activeMode === "SETUP") {
      titleEl.textContent = pinUi.firstPin ? "Confirma tu PIN" : "Crea tu PIN de 4 dígitos";
      subEl.textContent = pinUi.firstPin
        ? "Vuelve a ingresar los mismos 4 dígitos"
        : "Protege el acceso a tu tesorería (estilo Yape)";
      forgotBtn.classList.add("hidden");
      cancelBtn.classList.remove("hidden");
    } else if (pinUi.activeMode === "DISABLE") {
      titleEl.textContent = "Desactivar PIN";
      subEl.textContent = "Ingresa tu PIN actual de 4 dígitos";
      forgotBtn.classList.add("hidden");
      cancelBtn.classList.remove("hidden");
    }

    const dots = document.querySelectorAll("#pinDots .pin-dot");
    dots.forEach((dot, idx) => dot.classList.toggle("filled", idx < pinUi.entered.length));
  }

  function showPinError(msg) {
    const errEl = document.getElementById("pinError");
    const dotsEl = document.getElementById("pinDots");
    errEl.textContent = msg;
    errEl.classList.remove("hidden");
    dotsEl.classList.remove("shake");
    void dotsEl.offsetWidth;
    dotsEl.classList.add("shake");
  }

  function hidePinError() {
    const errEl = document.getElementById("pinError");
    if (errEl) errEl.classList.add("hidden");
  }

  function openPinOverlay(mode) {
    pinUi.activeMode = mode;
    pinUi.entered = "";
    pinUi.firstPin = null;
    hidePinError();
    if (mode === "UNLOCK") sessionStorage.removeItem(PIN_UNLOCK_KEY);
    renderPinOverlay();
  }

  async function handlePinDigit(digit) {
    if (!pinUi.activeMode || pinUi.entered.length >= 4) return;
    hidePinError();
    pinUi.entered += String(digit);
    renderPinOverlay();

    if (pinUi.entered.length < 4) return;
    const code = pinUi.entered;

    if (pinUi.activeMode === "UNLOCK") {
      const ok = await verifyPin(code);
      if (ok) {
        sessionStorage.setItem(PIN_UNLOCK_KEY, "1");
        pinUi.activeMode = null;
        pinUi.entered = "";
        renderPinOverlay();
        render();
      } else {
        pinUi.entered = "";
        renderPinOverlay();
        showPinError("PIN incorrecto. Intenta de nuevo.");
      }
    } else if (pinUi.activeMode === "DISABLE") {
      const ok = await verifyPin(code);
      if (ok) {
        clearStoredPin();
        pinUi.activeMode = null;
        pinUi.entered = "";
        renderPinOverlay();
        showToast("PIN de seguridad desactivado.");
        render();
      } else {
        pinUi.entered = "";
        renderPinOverlay();
        showPinError("PIN actual incorrecto.");
      }
    } else if (pinUi.activeMode === "SETUP") {
      if (!pinUi.firstPin) {
        pinUi.firstPin = code;
        pinUi.entered = "";
        renderPinOverlay();
      } else if (pinUi.firstPin === code) {
        await saveNewPin(code);
        pinUi.activeMode = null;
        pinUi.entered = "";
        pinUi.firstPin = null;
        renderPinOverlay();
        showToast("¡PIN de 4 dígitos activado!");
        render();
      } else {
        pinUi.firstPin = null;
        pinUi.entered = "";
        renderPinOverlay();
        showPinError("Los PIN no coinciden. Vuelve a empezar.");
      }
    }
  }

  function handlePinBackspace() {
    if (!pinUi.activeMode || pinUi.entered.length === 0) return;
    pinUi.entered = pinUi.entered.slice(0, -1);
    hidePinError();
    renderPinOverlay();
  }

  // ---------- RENDER ----------
  function isInstalledAsApp() {
    return (
      window.matchMedia("(display-mode: standalone)").matches ||
      window.matchMedia("(display-mode: minimal-ui)").matches ||
      window.navigator.standalone === true
    );
  }

  function updateDownloadVisibility() {
    const hide = isInstalledAsApp();
    const topBtn = document.getElementById("btnOpenDownload");
    const footerWrap = document.getElementById("footerDownloadWrap");
    if (topBtn) topBtn.classList.toggle("hidden", hide);
    if (footerWrap) footerWrap.classList.toggle("hidden", hide);

    const lockBtn = document.getElementById("btnLockNow");
    if (lockBtn) lockBtn.classList.toggle("hidden", !hasPinConfigured());
  }

  function updateSessionSubtitle(overrideStatus) {
    const sub = document.getElementById("sessionSubtitle");
    if (!sub) return;
    if (state.session.mode === "GOOGLE") {
      const suffix = overrideStatus || "Respaldo automático ✓";
      sub.textContent = `${state.session.email || "Cuenta Google"} · ${suffix}`;
    } else {
      sub.textContent = "Modo Invitado (local)";
    }
  }

  function render() {
    updateSessionSubtitle();
    updateDownloadVisibility();

    ["viewWelcome", "viewDashboard", "viewCardDetail", "viewAccount"].forEach((id) =>
      document.getElementById(id).classList.add("hidden")
    );

    if (state.session.mode === "UNSET") {
      document.getElementById("viewWelcome").classList.remove("hidden");
      return;
    }

    if (state.view === "dashboard") {
      document.getElementById("viewDashboard").classList.remove("hidden");
      renderDashboard();
    } else if (state.view === "detail" && state.activeCardId) {
      document.getElementById("viewCardDetail").classList.remove("hidden");
      renderCardDetail();
    } else if (state.view === "account") {
      document.getElementById("viewAccount").classList.remove("hidden");
      renderAccount();
    } else {
      state.view = "dashboard";
      document.getElementById("viewDashboard").classList.remove("hidden");
      renderDashboard();
    }
  }

  function renderDashboard() {
    const banner = document.getElementById("guestBanner");
    banner.classList.toggle("hidden", state.session.mode === "GOOGLE");

    const activeCards = state.db.fund_cards
      .filter((c) => !c.deleted_at && !c.is_archived)
      .sort((a, b) => new Date(b.updated_at) - new Date(a.updated_at));

    const grid = document.getElementById("cardsGrid");
    if (activeCards.length === 0) {
      grid.innerHTML = `
        <div class="empty-box" style="grid-column: 1 / -1;">
          <h3>Aún no tienes tarjetas creadas</h3>
          <p class="muted small">Crea una tarjeta (ej. <strong>Gas</strong> o <strong>Pago de fichas</strong>) y comienza a agregar padres conforme se acercan a pagar.</p>
          <button class="btn btn-primary" id="btnEmptyNewCard">+ Crear primera tarjeta</button>
        </div>`;
      document.getElementById("btnEmptyNewCard").onclick = openCreateCardModal;
      return;
    }

    grid.innerHTML = activeCards.map((c) => {
      const snap = getCardSnapshot(c.id);
      const b = snap.balance;
      const pct = b.expectedTotal > 0 ? Math.min(100, Math.round((b.collected / b.expectedTotal) * 100)) : 0;
      const freq = FREQ_META[c.frequency];
      const sub = `${freq.label} · ${formatSoles(c.unit_amount_cents)}` +
        (c.frequency !== "ONE_TIME" ? ` × ${c.total_periods} ${freq.plural}` : "") +
        (c.group_label ? ` · ${c.group_label}` : "");

      return `
        <article class="fund-card" data-open-card="${c.id}">
          <div class="fund-card-top">
            <div>
              <h3>${esc(c.title)}</h3>
              <div class="tiny muted">${esc(sub)}</div>
            </div>
            <span class="pill">${b.membersCount} padres</span>
          </div>
          <div class="metrics-row">
            <div><div class="metric-label">En caja</div><div class="metric-val text-green">${formatSoles(b.cashBalance)}</div></div>
            <div><div class="metric-label">Recaudado</div><div class="metric-val" style="color:var(--primary)">${formatSoles(b.collected)}</div></div>
            <div><div class="metric-label">Por cobrar</div><div class="metric-val text-red">${formatSoles(b.pending)}</div></div>
          </div>
          <div class="progress-bar"><div class="progress-fill" style="width:${pct}%"></div></div>
          <div style="display:flex;justify-content:space-between;font-size:0.8rem;" class="muted">
            <span>${b.fullyPaid}/${b.membersCount} padres al día</span>
            <span>Egresos: ${formatSoles(b.expenses)}</span>
          </div>
        </article>`;
    }).join("");

    grid.querySelectorAll("[data-open-card]").forEach((el) => {
      el.onclick = () => {
        state.activeCardId = el.getAttribute("data-open-card");
        state.activeTab = "parents";
        state.search = "";
        state.filter = "ALL";
        state.view = "detail";
        document.getElementById("inputSearchParent").value = "";
        render();
      };
    });
  }

  function renderCardDetail() {
    const snap = getCardSnapshot(state.activeCardId);
    if (!snap) {
      state.view = "dashboard";
      render();
      return;
    }

    const c = snap.card;
    const b = snap.balance;
    const freq = FREQ_META[c.frequency];

    document.getElementById("detailCardTitle").textContent = c.title;
    document.getElementById("detailCardMeta").textContent =
      `${freq.label} · ${formatSoles(c.unit_amount_cents)}` +
      (c.frequency !== "ONE_TIME" ? ` × ${c.total_periods} ${freq.plural}` : "") +
      (c.multiply_by_children ? " · Multiplica por hijos" : " · Cuota fija") +
      (c.group_label ? ` · ${c.group_label}` : "");

    document.getElementById("tabBtnParents").textContent = `Padres (${b.membersCount})`;
    document.querySelectorAll(".tab").forEach((t) =>
      t.classList.toggle("active", t.dataset.tab === state.activeTab)
    );
    document.getElementById("tabParents").classList.toggle("hidden", state.activeTab !== "parents");
    document.getElementById("tabTransactions").classList.toggle("hidden", state.activeTab !== "transactions");
    document.getElementById("tabBalance").classList.toggle("hidden", state.activeTab !== "balance");

    // Filter chips
    document.querySelectorAll("[data-filter]").forEach((ch) =>
      ch.classList.toggle("active", ch.dataset.filter === state.filter)
    );

    // Members list
    const filtered = snap.ledgers.filter((l) => {
      const q = state.search.trim().toLowerCase();
      const matchQ = !q || l.member.parent_name.toLowerCase().includes(q);
      const matchF =
        state.filter === "ALL" ||
        (state.filter === "PAID" && l.isFullyPaid) ||
        (state.filter === "PENDING" && !l.isFullyPaid);
      return matchQ && matchF;
    });

    const mList = document.getElementById("membersList");
    if (filtered.length === 0) {
      mList.innerHTML = `
        <div class="empty-box">
          <strong>${snap.ledgers.length === 0 ? "Aún no hay padres en esta tarjeta" : "Sin resultados"}</strong>
          <p class="tiny muted">Agrégales conforme se acerquen a pagar. Empieza con 1 hijo y cambia a 2 o más en un clic.</p>
        </div>`;
    } else {
      mList.innerHTML = filtered.map((l) => {
        const m = l.member;
        const hijos = m.children_count === 1 ? "1 hijo" : `${m.children_count} hijos`;
        const periodsHtml = l.periods.map((p) => {
          const cls = p.state === "PAID" ? "period-paid" : p.state === "PARTIAL" ? "period-partial" : "period-pending";
          const txt = p.state === "PAID" ? `${p.label} ✓` : p.state === "PARTIAL" ? `${p.label} (${formatSoles(p.paidCents)})` : p.label;
          return `<span class="period-badge ${cls}">${esc(txt)}</span>`;
        }).join("");

        const showHist = state.expandedPayments.has(m.id);
        const histHtml = showHist && l.payments.length > 0
          ? `<div class="payments-history">${l.payments.map((p) => `
              <div class="payment-row">
                <span><strong>${formatSoles(p.amount_cents)}</strong> · ${METHOD_LABEL[p.payment_method] || p.payment_method} · ${p.paid_at.slice(0, 10)}${p.note ? ` · ${esc(p.note)}` : ""}</span>
                <button class="btn btn-ghost btn-sm" data-del-payment="${p.id}" style="color:var(--red)">Anular</button>
              </div>`).join("")}</div>`
          : "";

        return `
          <div class="member-card">
            <div class="member-top">
              <div>
                <div class="member-name">${esc(m.parent_name)}</div>
                <div class="tiny muted">${hijos} · Cuota ${formatSoles(m.period_amount_cents)} · Total ${formatSoles(m.total_expected_cents)}</div>
              </div>
              <button class="btn btn-ghost btn-sm" data-edit-member="${m.id}">✎ Editar</button>
            </div>
            <div class="periods-wrap">${periodsHtml}</div>
            <div class="member-bottom">
              <div>
                <strong class="text-green">Pagado: ${formatSoles(l.totalPaidCents)}</strong>
                <div class="tiny ${l.remainingCents === 0 ? "text-green" : "text-red"}">
                  ${l.remainingCents === 0 ? "Al día ✓" : `Falta: ${formatSoles(l.remainingCents)}`}
                </div>
              </div>
              <div style="display:flex;gap:8px;flex-wrap:wrap;">
                ${l.payments.length > 0 ? `<button class="btn btn-ghost btn-sm" data-toggle-hist="${m.id}">${showHist ? "Ocultar pagos" : `Pagos (${l.payments.length})`}</button>` : ""}
                <button class="btn btn-success btn-sm" data-pay-member="${m.id}">💵 Pagar</button>
              </div>
            </div>
            ${histHtml}
          </div>`;
      }).join("");

      mList.querySelectorAll("[data-pay-member]").forEach((btn) =>
        btn.onclick = () => openRecordPaymentModal(btn.dataset.payMember)
      );
      mList.querySelectorAll("[data-edit-member]").forEach((btn) =>
        btn.onclick = () => openEditMemberModal(btn.dataset.editMember)
      );
      mList.querySelectorAll("[data-toggle-hist]").forEach((btn) =>
        btn.onclick = () => {
          const id = btn.dataset.toggleHist;
          if (state.expandedPayments.has(id)) state.expandedPayments.delete(id);
          else state.expandedPayments.add(id);
          renderCardDetail();
        }
      );
      mList.querySelectorAll("[data-del-payment]").forEach((btn) =>
        btn.onclick = () => {
          const pay = state.db.member_payments.find((p) => p.id === btn.dataset.delPayment);
          if (pay && confirm("¿Anular este pago?")) {
            pay.deleted_at = nowIso();
            pay.updated_at = nowIso();
            pay._pending = true;
            saveDb();
            autoSyncIfOnline();
            showToast("Pago anulado.");
            renderCardDetail();
          }
        }
      );
    }

    // Transactions list
    const txList = document.getElementById("transactionsList");
    if (snap.transactions.length === 0) {
      txList.innerHTML = `<div class="empty-box"><strong>Sin egresos ni ingresos extras</strong><p class="tiny muted">Registra compras (ej. balón de gas) o ingresos adicionales en esta misma tarjeta.</p></div>`;
    } else {
      txList.innerHTML = snap.transactions.map((t) => {
        const isInc = t.type === "INCOME";
        return `
          <div class="tx-card">
            <div>
              <strong>${esc(t.concept)}</strong>
              <div class="tiny muted">${t.transaction_date} · ${isInc ? "Ingreso" : "Egreso"}${t.note ? ` · ${esc(t.note)}` : ""}</div>
            </div>
            <div style="display:flex;align-items:center;gap:10px;">
              <strong class="${isInc ? "text-green" : "text-red"}">${isInc ? "+" : "-"}${formatSoles(t.amount_cents)}</strong>
              <button class="btn btn-ghost btn-sm" data-del-tx="${t.id}">✕</button>
            </div>
          </div>`;
      }).join("");
      txList.querySelectorAll("[data-del-tx]").forEach((btn) => {
        btn.onclick = () => {
          const tx = state.db.card_transactions.find((x) => x.id === btn.dataset.delTx);
          if (tx && confirm("¿Eliminar este movimiento?")) {
            tx.deleted_at = nowIso();
            tx.updated_at = nowIso();
            tx._pending = true;
            saveDb();
            autoSyncIfOnline();
            showToast("Movimiento eliminado.");
            renderCardDetail();
          }
        };
      });
    }

    // Balance
    document.getElementById("balCash").textContent = formatSoles(b.cashBalance);
    document.getElementById("balExpected").textContent = formatSoles(b.expectedTotal);
    document.getElementById("balCollected").textContent = formatSoles(b.collected);
    document.getElementById("balOtherIncome").textContent = formatSoles(b.otherIncome);
    document.getElementById("balExpenses").textContent = `-${formatSoles(b.expenses)}`;
    document.getElementById("balPending").textContent = formatSoles(b.pending);
    document.getElementById("balCountTotal").textContent = String(b.membersCount);
    document.getElementById("balCountPaid").textContent = String(b.fullyPaid);
    document.getElementById("balCountPartial").textContent = String(b.partial);
    document.getElementById("balCountUnpaid").textContent = String(b.unpaid);
  }

  function renderAccount() {
    const el = document.getElementById("accountContent");
    const hasCloud = Boolean(supabaseClient);
    const pinActive = hasPinConfigured();

    const pinSectionHtml = `
      <hr />
      <div>
        <h3 style="margin-bottom:6px;">🔒 Seguridad · PIN de 4 dígitos</h3>
        <p class="muted small" style="margin-bottom:12px;">
          ${pinActive
            ? "PIN activo ✓. Cada vez que se abra la app se pedirá tu clave de 4 dígitos (estilo Yape) para que nadie modifique pagos ni borre tarjetas."
            : "Activa un PIN de 4 dígitos estilo Yape para proteger el acceso a tu tesorería."}
        </p>
        <div style="display:flex;flex-direction:column;gap:8px;">
          <button class="btn btn-primary" id="btnPinSetup">${pinActive ? "Cambiar PIN de 4 dígitos" : "Activar PIN de 4 dígitos"}</button>
          ${pinActive ? `
            <button class="btn btn-ghost" id="btnPinLockFromAcc">🔒 Bloquear app ahora</button>
            <button class="btn btn-danger-outline" id="btnPinDisable">Desactivar PIN</button>
          ` : ""}
        </div>
      </div>`;

    if (state.session.mode === "GOOGLE") {
      el.innerHTML = `
        <div class="preview-box preview-green">
          <strong>✓ Cuenta Google conectada (respaldo automático activo)</strong>
          <div>${esc(state.session.name)} (${esc(state.session.email)})</div>
          ${state.session.lastSync ? `<div class="tiny">Última actualización automática: ${new Date(state.session.lastSync).toLocaleString()}</div>` : ""}
        </div>
        <p class="muted small">Todos tus cambios se guardan automáticamente en tiempo real en la nube. Al abrir tu cuenta en otro celular o PC verás todas tus tarjetas al instante.</p>
        <button class="btn btn-ghost" id="btnAccLogout">Cerrar sesión (volver a Invitado)</button>
        ${pinSectionHtml}`;
      document.getElementById("btnAccLogout").onclick = async () => {
        if (supabaseClient) await supabaseClient.auth.signOut();
        state.session = { mode: "GUEST", userId: null, email: null, name: null, lastSync: null };
        saveSession();
        showToast("Sesión cerrada. Sigues en modo Invitado.");
        render();
      };
    } else {
      el.innerHTML = `
        <h3>Modo Invitado (guardado en este dispositivo)</h3>
        <p class="muted small">Todos tus datos ya están guardados localmente. Al vincular con tu cuenta de Google, subiremos automáticamente todo lo que creaste sin perder ningún dato.</p>
        <button class="btn btn-google btn-lg" id="btnAccGoogle"><span class="g-dot">G</span> Vincular con Google ahora</button>
        ${!hasCloud ? `<p class="tiny muted">El respaldo con Google se activará en automático en cuanto se configure la clave pública de Supabase del proyecto.</p>` : ""}
        ${pinSectionHtml}`;

      document.getElementById("btnAccGoogle").onclick = signInWithGoogle;
    }

    document.getElementById("btnPinSetup").onclick = () => openPinOverlay("SETUP");
    const lockFromAcc = document.getElementById("btnPinLockFromAcc");
    if (lockFromAcc) lockFromAcc.onclick = () => openPinOverlay("UNLOCK");
    const disableBtn = document.getElementById("btnPinDisable");
    if (disableBtn) disableBtn.onclick = () => openPinOverlay("DISABLE");
  }

  // ---------- MODAL FLOWS ----------
  function openCreateCardModal() {
    document.getElementById("formCreateCard").reset();
    document.getElementById("cardStartDate").value = todayIso();
    document.getElementById("cardPeriods").value = "10";
    document.getElementById("cardAmount").value = "3.00";
    document.getElementById("cardMultiplyChildren").checked = true;
    updateCreateCardPreview();
    openModal("modalCreateCard");
  }

  function updateCreateCardPreview() {
    const freq = document.getElementById("cardFrequency").value;
    document.getElementById("wrapCardPeriods").classList.toggle("hidden", freq === "ONE_TIME");
    const periods = freq === "ONE_TIME" ? 1 : Math.max(1, Number(document.getElementById("cardPeriods").value) || 1);
    const cents = parseToCents(document.getElementById("cardAmount").value);
    const mult = document.getElementById("cardMultiplyChildren").checked;
    const box = document.getElementById("cardPreviewBox");
    if (!cents) {
      box.textContent = "Ingresa una cuota mayor a S/ 0.00.";
      return;
    }
    const total1 = cents * periods;
    const period2 = mult ? cents * 2 : cents;
    const total2 = period2 * periods;
    box.innerHTML = `<strong>Vista previa:</strong><br/>1 hijo: ${formatSoles(cents)} × ${periods} = <strong>${formatSoles(total1)}</strong>` +
      (mult ? `<br/>2 hijos: ${formatSoles(period2)} × ${periods} = <strong>${formatSoles(total2)}</strong>` : "");
  }

  let addChildrenCount = 1;
  function openAddParentModal() {
    const snap = getCardSnapshot(state.activeCardId);
    if (!snap) return;
    document.getElementById("formAddParent").reset();
    document.getElementById("existingParentId").value = "";
    document.getElementById("modalAddParentTitle").textContent = `Agregar Padre · ${snap.card.title}`;
    document.getElementById("wrapParentPhone").classList.remove("hidden");
    addChildrenCount = 1;
    document.getElementById("parentChildrenDisplay").textContent = "1";
    document.getElementById("wrapMemberPeriods").classList.toggle("hidden", snap.card.frequency === "ONE_TIME");
    document.getElementById("memberPeriods").value = String(snap.card.total_periods);
    document.getElementById("parentChildrenHint").textContent = snap.card.multiply_by_children
      ? "Multiplica la cuota automáticamente"
      : "Cuota fija por familia";
    updateParentSuggestions();
    updateAddMemberPreview();
    openModal("modalAddParent");
  }

  function updateParentSuggestions() {
    const snap = getCardSnapshot(state.activeCardId);
    if (!snap) return;
    const box = document.getElementById("parentSuggestions");
    if (document.getElementById("existingParentId").value) {
      box.classList.add("hidden");
      return;
    }
    const assignedIds = new Set(snap.ledgers.map((l) => l.member.parent_id));
    const q = document.getElementById("parentName").value.trim().toLowerCase();
    const matches = state.db.parents
      .filter((p) => !p.deleted_at && !assignedIds.has(p.id) && (!q || p.full_name.toLowerCase().includes(q)))
      .slice(0, 6);

    if (matches.length === 0) {
      box.classList.add("hidden");
      return;
    }
    box.classList.remove("hidden");
    box.innerHTML = matches.map((p) =>
      `<button type="button" class="suggestion-chip" data-pick-parent="${p.id}">${esc(p.full_name)} (${p.default_children_count}h)</button>`
    ).join("");
    box.querySelectorAll("[data-pick-parent]").forEach((btn) => {
      btn.onclick = () => {
        const picked = state.db.parents.find((p) => p.id === btn.dataset.pickParent);
        if (!picked) return;
        document.getElementById("existingParentId").value = picked.id;
        document.getElementById("parentName").value = picked.full_name;
        document.getElementById("wrapParentPhone").classList.add("hidden");
        addChildrenCount = Math.max(1, picked.default_children_count || 1);
        document.getElementById("parentChildrenDisplay").textContent = String(addChildrenCount);
        box.classList.add("hidden");
        updateAddMemberPreview();
      };
    });
  }

  function updateAddMemberPreview() {
    const snap = getCardSnapshot(state.activeCardId);
    if (!snap) return;
    const { periodAmount, totalExpected } = computeMemberAmounts(
      snap.card,
      addChildrenCount,
      document.getElementById("memberPeriods").value
    );
    document.getElementById("memberPreviewBox").innerHTML =
      `Cuota por ${FREQ_META[snap.card.frequency].singular}: <strong>${formatSoles(periodAmount)}</strong><br/>Total esperado: <strong>${formatSoles(totalExpected)}</strong>`;
  }

  let editChildrenCount = 1;
  function openEditMemberModal(memberId) {
    const snap = getCardSnapshot(state.activeCardId);
    if (!snap) return;
    const ledger = snap.ledgers.find((l) => l.member.id === memberId);
    if (!ledger) return;
    document.getElementById("editMemberId").value = memberId;
    document.getElementById("editMemberTitle").textContent = `Editar · ${ledger.member.parent_name}`;
    editChildrenCount = ledger.member.children_count;
    document.getElementById("editChildrenDisplay").textContent = String(editChildrenCount);
    document.getElementById("wrapEditPeriods").classList.toggle("hidden", snap.card.frequency === "ONE_TIME");
    document.getElementById("editMemberPeriods").value = String(ledger.member.periods_count);
    updateEditMemberPreview();
    openModal("modalEditMember");
  }

  function updateEditMemberPreview() {
    const snap = getCardSnapshot(state.activeCardId);
    if (!snap) return;
    const { periodAmount, totalExpected } = computeMemberAmounts(
      snap.card,
      editChildrenCount,
      document.getElementById("editMemberPeriods").value
    );
    document.getElementById("editMemberPreview").innerHTML =
      `Nueva cuota: <strong>${formatSoles(periodAmount)}</strong> · Total: <strong>${formatSoles(totalExpected)}</strong>`;
  }

  function openRecordPaymentModal(memberId) {
    const snap = getCardSnapshot(state.activeCardId);
    if (!snap) return;
    const ledger = snap.ledgers.find((l) => l.member.id === memberId);
    if (!ledger) return;
    const m = ledger.member;
    const freq = FREQ_META[snap.card.frequency];

    document.getElementById("formRecordPayment").reset();
    document.getElementById("paymentMemberId").value = memberId;
    document.getElementById("paymentModalTitle").textContent = `Registrar Pago · ${m.parent_name}`;
    document.getElementById("paymentRemainingInfo").textContent = `Saldo pendiente actual: ${formatSoles(ledger.remainingCents)}`;
    const defaultCents = ledger.remainingCents > 0 && ledger.remainingCents < m.period_amount_cents
      ? ledger.remainingCents
      : m.period_amount_cents;
    document.getElementById("paymentAmount").value = (defaultCents / 100).toFixed(2);

    const presets = [];
    presets.push({ label: `1 ${freq.singular} (${formatSoles(m.period_amount_cents)})`, cents: m.period_amount_cents });
    if (m.periods_count >= 2) {
      presets.push({ label: `2 (${formatSoles(m.period_amount_cents * 2)})`, cents: m.period_amount_cents * 2 });
    }
    if (ledger.remainingCents > 0) {
      presets.push({ label: `Todo (${formatSoles(ledger.remainingCents)})`, cents: ledger.remainingCents });
    }
    const pWrap = document.getElementById("paymentPresets");
    pWrap.innerHTML = presets.map((p) =>
      `<button type="button" class="chip" data-preset="${(p.cents / 100).toFixed(2)}">${p.label}</button>`
    ).join("");
    pWrap.querySelectorAll("[data-preset]").forEach((btn) => {
      btn.onclick = () => {
        document.getElementById("paymentAmount").value = btn.dataset.preset;
        updatePaymentPreview();
      };
    });

    updatePaymentPreview();
    openModal("modalRecordPayment");
  }

  function updatePaymentPreview() {
    const snap = getCardSnapshot(state.activeCardId);
    if (!snap) return;
    const memberId = document.getElementById("paymentMemberId").value;
    const ledger = snap.ledgers.find((l) => l.member.id === memberId);
    if (!ledger) return;
    const cents = parseToCents(document.getElementById("paymentAmount").value);
    const preview = calcMemberLedger(snap.card, ledger.member, ledger.payments, cents);
    const freq = FREQ_META[snap.card.frequency];
    document.getElementById("paymentAutoPreview").innerHTML =
      `Se marcarán automáticamente: <strong>${preview.completedPeriods}/${ledger.member.periods_count} ${freq.plural} completos</strong><br/>Nuevo saldo pendiente: <strong>${formatSoles(preview.remainingCents)}</strong>`;
  }

  function openTxModal(type) {
    document.getElementById("formTransaction").reset();
    document.getElementById("txType").value = type;
    document.getElementById("txDate").value = todayIso();
    document.getElementById("txModalTitle").textContent = type === "EXPENSE" ? "Registrar Egreso / Gasto" : "Registrar Ingreso Extra";
    const submit = document.getElementById("btnSubmitTx");
    submit.className = `btn ${type === "EXPENSE" ? "btn-danger" : "btn-success"}`;
    openModal("modalTransaction");
  }

  // ---------- EVENTS ----------
  function bindEvents() {
    document.getElementById("btnHome").onclick = () => {
      if (state.session.mode !== "UNSET") {
        state.view = "dashboard";
        render();
      }
    };
    document.getElementById("btnOpenDownload").onclick = () => openModal("modalDownload");
    document.getElementById("btnLockNow").onclick = () => {
      if (hasPinConfigured()) openPinOverlay("UNLOCK");
    };
    document.getElementById("linkFooterDownload").onclick = (e) => { e.preventDefault(); openModal("modalDownload"); };

    // PIN Keypad events
    document.querySelectorAll("[data-pin-digit]").forEach((btn) => {
      btn.onclick = () => handlePinDigit(btn.dataset.pinDigit);
    });
    document.getElementById("btnPinBackspace").onclick = handlePinBackspace;
    document.getElementById("btnPinCancel").onclick = () => {
      pinUi.activeMode = null;
      pinUi.entered = "";
      pinUi.firstPin = null;
      renderPinOverlay();
    };
    document.getElementById("btnPinForgotGoogle").onclick = async () => {
      if (!supabaseClient) return;
      const redirectTo = window.location.origin + window.location.pathname + "?reset_pin=1";
      const { error } = await supabaseClient.auth.signInWithOAuth({
        provider: "google",
        options: { redirectTo }
      });
      if (error) showToast("Error al verificar con Google: " + error.message);
    };
    document.addEventListener("keydown", (e) => {
      if (!pinUi.activeMode) return;
      if (e.key >= "0" && e.key <= "9") {
        e.preventDefault();
        handlePinDigit(e.key);
      } else if (e.key === "Backspace") {
        e.preventDefault();
        handlePinBackspace();
      } else if (e.key === "Escape" && pinUi.activeMode !== "UNLOCK") {
        e.preventDefault();
        pinUi.activeMode = null;
        pinUi.entered = "";
        pinUi.firstPin = null;
        renderPinOverlay();
      }
    });
    document.getElementById("btnOpenAccount").onclick = () => {
      if (state.session.mode === "UNSET") {
        state.session.mode = "GUEST";
        saveSession();
      }
      state.view = "account";
      render();
    };

    document.getElementById("btnStartGuest").onclick = () => {
      state.session.mode = "GUEST";
      saveSession();
      state.view = "dashboard";
      render();
    };
    document.getElementById("btnStartGoogle").onclick = signInWithGoogle;
    document.getElementById("btnBannerLinkGoogle").onclick = () => { state.view = "account"; render(); };
    document.getElementById("btnNewCard").onclick = openCreateCardModal;
    document.getElementById("btnBackToDashboard").onclick = () => { state.view = "dashboard"; render(); };
    document.getElementById("btnBackFromAccount").onclick = () => { state.view = "dashboard"; render(); };

    document.querySelectorAll("[data-close]").forEach((btn) =>
      btn.onclick = () => closeModal(btn.dataset.close)
    );
    document.querySelectorAll(".modal-backdrop").forEach((bg) => {
      bg.onclick = (e) => { if (e.target === bg) bg.classList.add("hidden"); };
    });

    // Tabs
    document.querySelectorAll(".tab").forEach((t) => {
      t.onclick = () => { state.activeTab = t.dataset.tab; renderCardDetail(); };
    });
    document.getElementById("inputSearchParent").oninput = (e) => {
      state.search = e.target.value;
      renderCardDetail();
    };
    document.querySelectorAll("[data-filter]").forEach((ch) => {
      ch.onclick = () => { state.filter = ch.dataset.filter; renderCardDetail(); };
    });

    document.getElementById("btnAddParent").onclick = openAddParentModal;
    document.getElementById("btnAddExpense").onclick = () => openTxModal("EXPENSE");
    document.getElementById("btnAddIncome").onclick = () => openTxModal("INCOME");
    document.getElementById("btnTopExportPdf").onclick = () => exportBalancePdf(state.activeCardId);
    document.getElementById("btnBalanceExportPdf").onclick = () => exportBalancePdf(state.activeCardId);
    document.getElementById("btnDeleteCard").onclick = () => {
      const snap = getCardSnapshot(state.activeCardId);
      if (!snap) return;
      document.getElementById("deleteCardModalTitle").textContent = `¿Eliminar tarjeta "${snap.card.title}"?`;
      document.getElementById("deleteCardModalText").textContent =
        `Esta tarjeta tiene ${snap.balance.membersCount} padre(s) y ${formatSoles(snap.balance.cashBalance)} en caja. ` +
        `Se eliminará de este dispositivo y de todos tus dispositivos sincronizados.`;
      openModal("modalDeleteCard");
    };
    document.getElementById("btnConfirmDeleteCard").onclick = () => {
      const card = state.db.fund_cards.find((c) => c.id === state.activeCardId);
      if (card) {
        const now = nowIso();
        card.deleted_at = now;
        card.updated_at = now;
        card._pending = true;
        saveDb();
        autoSyncIfOnline();
        closeModal("modalDeleteCard");
        state.activeCardId = null;
        state.view = "dashboard";
        showToast(`Tarjeta "${card.title}" eliminada.`);
        render();
      }
    };

    // Create card form
    ["cardFrequency", "cardPeriods", "cardAmount", "cardMultiplyChildren"].forEach((id) =>
      document.getElementById(id).addEventListener("input", updateCreateCardPreview)
    );
    document.getElementById("formCreateCard").onsubmit = (e) => {
      e.preventDefault();
      const title = document.getElementById("cardTitle").value.trim();
      const freq = document.getElementById("cardFrequency").value;
      const periods = freq === "ONE_TIME" ? 1 : Math.max(1, Number(document.getElementById("cardPeriods").value) || 1);
      const cents = parseToCents(document.getElementById("cardAmount").value);
      if (!title || !cents) return showToast("Completa el nombre y la cuota.");

      const now = nowIso();
      state.db.fund_cards.push({
        id: uuid(),
        user_id: state.session.userId,
        title,
        description: document.getElementById("cardDesc").value.trim() || null,
        group_label: document.getElementById("cardGroup").value.trim() || null,
        frequency: freq,
        total_periods: periods,
        start_date: document.getElementById("cardStartDate").value || todayIso(),
        unit_amount_cents: cents,
        multiply_by_children: document.getElementById("cardMultiplyChildren").checked,
        is_archived: false,
        created_at: now,
        updated_at: now,
        deleted_at: null,
        _pending: true
      });
      saveDb();
      autoSyncIfOnline();
      closeModal("modalCreateCard");
      showToast(`Tarjeta "${title}" creada.`);
      render();
    };

    // Add parent form
    document.getElementById("parentName").oninput = () => {
      document.getElementById("existingParentId").value = "";
      document.getElementById("wrapParentPhone").classList.remove("hidden");
      updateParentSuggestions();
    };
    document.getElementById("btnChildMinus").onclick = () => {
      if (addChildrenCount > 1) addChildrenCount--;
      document.getElementById("parentChildrenDisplay").textContent = String(addChildrenCount);
      updateAddMemberPreview();
    };
    document.getElementById("btnChildPlus").onclick = () => {
      addChildrenCount++;
      document.getElementById("parentChildrenDisplay").textContent = String(addChildrenCount);
      updateAddMemberPreview();
    };
    document.getElementById("memberPeriods").oninput = updateAddMemberPreview;

    document.getElementById("formAddParent").onsubmit = (e) => {
      e.preventDefault();
      const snap = getCardSnapshot(state.activeCardId);
      if (!snap) return;
      const name = document.getElementById("parentName").value.trim();
      let parentId = document.getElementById("existingParentId").value || null;
      if (!parentId && !name) return showToast("Ingresa el nombre del padre o madre.");

      const now = nowIso();
      if (!parentId) {
        parentId = uuid();
        state.db.parents.push({
          id: parentId,
          user_id: state.session.userId,
          full_name: name,
          phone: document.getElementById("parentPhone").value.trim() || null,
          default_children_count: addChildrenCount,
          notes: null,
          created_at: now,
          updated_at: now,
          deleted_at: null,
          _pending: true
        });
      }

      const duplicate = state.db.card_members.find(
        (m) => m.card_id === snap.card.id && m.parent_id === parentId && !m.deleted_at
      );
      if (duplicate) return showToast("Ese padre ya está registrado en esta tarjeta.");

      const { periodAmount, totalExpected, safePeriods, safeChildren } = computeMemberAmounts(
        snap.card,
        addChildrenCount,
        document.getElementById("memberPeriods").value
      );
      state.db.card_members.push({
        id: uuid(),
        user_id: state.session.userId,
        card_id: snap.card.id,
        parent_id: parentId,
        children_count: safeChildren,
        periods_count: safePeriods,
        period_amount_cents: periodAmount,
        total_expected_cents: totalExpected,
        created_at: now,
        updated_at: now,
        deleted_at: null,
        _pending: true
      });
      saveDb();
      autoSyncIfOnline();
      closeModal("modalAddParent");
      showToast(`${name} agregado.`);
      renderCardDetail();
    };

    // Edit member form
    document.getElementById("btnEditChildMinus").onclick = () => {
      if (editChildrenCount > 1) editChildrenCount--;
      document.getElementById("editChildrenDisplay").textContent = String(editChildrenCount);
      updateEditMemberPreview();
    };
    document.getElementById("btnEditChildPlus").onclick = () => {
      editChildrenCount++;
      document.getElementById("editChildrenDisplay").textContent = String(editChildrenCount);
      updateEditMemberPreview();
    };
    document.getElementById("editMemberPeriods").oninput = updateEditMemberPreview;

    document.getElementById("formEditMember").onsubmit = (e) => {
      e.preventDefault();
      const snap = getCardSnapshot(state.activeCardId);
      const id = document.getElementById("editMemberId").value;
      const m = state.db.card_members.find((x) => x.id === id);
      if (!snap || !m) return;
      const { periodAmount, totalExpected, safePeriods, safeChildren } = computeMemberAmounts(
        snap.card,
        editChildrenCount,
        document.getElementById("editMemberPeriods").value
      );
      m.children_count = safeChildren;
      m.periods_count = safePeriods;
      m.period_amount_cents = periodAmount;
      m.total_expected_cents = totalExpected;
      m.updated_at = nowIso();
      m._pending = true;
      saveDb();
      autoSyncIfOnline();
      closeModal("modalEditMember");
      showToast("Cuota actualizada.");
      renderCardDetail();
    };

    document.getElementById("btnRemoveMember").onclick = () => {
      const id = document.getElementById("editMemberId").value;
      const m = state.db.card_members.find((x) => x.id === id);
      if (m && confirm("¿Retirar a este padre de la tarjeta?")) {
        m.deleted_at = nowIso();
        m.updated_at = nowIso();
        m._pending = true;
        saveDb();
        autoSyncIfOnline();
        closeModal("modalEditMember");
        showToast("Padre retirado.");
        renderCardDetail();
      }
    };

    // Record payment form
    document.getElementById("paymentAmount").oninput = updatePaymentPreview;
    document.getElementById("formRecordPayment").onsubmit = (e) => {
      e.preventDefault();
      const memberId = document.getElementById("paymentMemberId").value;
      const cents = parseToCents(document.getElementById("paymentAmount").value);
      if (!cents) return showToast("Ingresa un monto válido.");
      const now = nowIso();
      state.db.member_payments.push({
        id: uuid(),
        user_id: state.session.userId,
        card_member_id: memberId,
        amount_cents: cents,
        paid_at: now,
        payment_method: document.getElementById("paymentMethod").value,
        note: document.getElementById("paymentNote").value.trim() || null,
        created_at: now,
        updated_at: now,
        deleted_at: null,
        _pending: true
      });
      saveDb();
      autoSyncIfOnline();
      closeModal("modalRecordPayment");
      showToast("Pago registrado y periodos marcados automáticamente.");
      renderCardDetail();
    };

    // Transaction form
    document.getElementById("formTransaction").onsubmit = (e) => {
      e.preventDefault();
      const concept = document.getElementById("txConcept").value.trim();
      const cents = parseToCents(document.getElementById("txAmount").value);
      if (!concept || !cents) return showToast("Completa concepto y monto.");
      const now = nowIso();
      state.db.card_transactions.push({
        id: uuid(),
        user_id: state.session.userId,
        card_id: state.activeCardId,
        type: document.getElementById("txType").value,
        concept,
        amount_cents: cents,
        transaction_date: document.getElementById("txDate").value || todayIso(),
        note: document.getElementById("txNote").value.trim() || null,
        created_at: now,
        updated_at: now,
        deleted_at: null,
        _pending: true
      });
      saveDb();
      autoSyncIfOnline();
      closeModal("modalTransaction");
      showToast("Movimiento guardado.");
      renderCardDetail();
    };

    // PWA install button
    window.addEventListener("beforeinstallprompt", (e) => {
      e.preventDefault();
      deferredInstallPrompt = e;
    });
    window.addEventListener("appinstalled", () => {
      deferredInstallPrompt = null;
      closeModal("modalDownload");
      updateDownloadVisibility();
      showToast("¡Tesorería Escolar instalada!");
    });
    document.getElementById("btnInstallPwa").onclick = async () => {
      if (deferredInstallPrompt) {
        deferredInstallPrompt.prompt();
        await deferredInstallPrompt.userChoice;
        deferredInstallPrompt = null;
      } else {
        showToast("En iPhone (Safari): toca Compartir (⬆) → Agregar a pantalla de inicio.");
      }
    };
  }

  // ---------- INIT ----------
  const urlParams = new URLSearchParams(window.location.search);
  const hasOAuthReturn = window.location.hash.includes("access_token") || urlParams.has("code");
  let pendingPinResetFromOAuth = urlParams.get("reset_pin") === "1" && hasOAuthReturn;
  if (urlParams.get("reset_pin") === "1") {
    window.history.replaceState({}, document.title, window.location.pathname + window.location.hash);
  }

  initSupabase();
  bindEvents();
  if (state.session.mode !== "UNSET") state.view = "dashboard";
  render();

  // Lock on startup if PIN is configured and not unlocked in this tab session
  if (hasPinConfigured() && !pendingPinResetFromOAuth && sessionStorage.getItem(PIN_UNLOCK_KEY) !== "1") {
    openPinOverlay("UNLOCK");
  }
})();
