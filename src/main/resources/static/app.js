(() => {
  "use strict";
  const $ = (id) => document.getElementById(id);
  let me = null, tab = "dashboard", selected = null, timer = null, simTimer = null, toastT = null;

  const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) =>
    ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  const clock = (iso) => iso ? new Date(iso).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" }) : "";

  function toast(msg, kind = "warning") {
    const t = $("toast");
    t.className = "toast " + kind; t.textContent = msg; t.hidden = false;
    clearTimeout(toastT); toastT = setTimeout(() => (t.hidden = true), 3800);
  }

  async function api(path, method = "GET", body) {
    const opt = { method, headers: { "X-Requested-With": "QueueSense" }, credentials: "same-origin" };
    if (body !== undefined) { opt.headers["Content-Type"] = "application/json"; opt.body = JSON.stringify(body); }
    let res;
    try { res = await fetch(path, opt); } catch (e) { throw { kind: "error", message: "Cannot reach the server." }; }
    let data = null; try { data = await res.json(); } catch (e) { /* no body */ }
    if (res.status === 401 && me) { showLogin(); throw { kind: "warning", message: "Session expired. Please sign in." }; }
    if (!res.ok) throw { kind: (data && data.kind) || "error", message: (data && data.error) || "Request failed." };
    return data;
  }
  const guard = (fn) => async (...a) => { try { await fn(...a); } catch (e) { toast(e.message || "Error", e.kind || "error"); } };

  // ---------------------------------------------------------- views
  function showLogin() {
    me = null; stopTimers();
    $("app-view").hidden = true; $("login-view").hidden = false; $("l-pass").value = "";
  }
  function showApp() {
    $("login-view").hidden = true; $("app-view").hidden = false;
    $("who-name").textContent = me.full_name;
    $("who-role").textContent = me.role;
    $("who-avatar").textContent = me.full_name.trim().split(/\s+/).slice(0, 2).map((part) => part[0]).join("").toUpperCase();
    document.querySelectorAll(".admin-only").forEach((b) => (b.hidden = !me.is_admin));
    setTab("dashboard"); startTimers();
  }
  function setTab(name) {
    tab = name; selected = null;
    const pages = {
      dashboard: ["Dashboard", "A live view of today’s service operations."],
      register: ["Register customer", "Create a token and welcome a customer into the queue."],
      queue: ["Queue operations", "Call customers through your active service counters."],
      counters: ["Counters", "Manage availability across your service points."],
      admin: ["Settings & simulation", "Configure queue behavior and demonstration arrivals."],
      analytics: ["Analytics", "Track today’s queue activity and service performance."]
    };
    document.querySelectorAll(".tabs button").forEach((b) => {
      const active = b.dataset.tab === name;
      b.classList.toggle("active", active);
      b.setAttribute("aria-selected", String(active));
    });
    document.querySelectorAll(".tab").forEach((s) => (s.hidden = s.id !== "tab-" + name));
    $("page-title").textContent = pages[name][0];
    $("page-description").textContent = pages[name][1];
    refresh();
  }

  // ---------------------------------------------------------- refresh
  const refresh = guard(async () => {
    if (!me) return;
    if (tab === "dashboard") return renderDashboard(await api("/api/dashboard"));
    if (tab === "queue") return renderQueue(await api("/api/queue"));
    if (tab === "counters") return renderCounters((await api("/api/counters")).counters);
    if (tab === "analytics") return renderAnalytics(await api("/api/analytics"));
    if (tab === "admin" && !$("set-avg").dataset.loaded) {
      const s = await api("/api/settings");
      $("set-avg").value = s.avg_service_minutes; $("set-thr").value = s.queue_threshold;
      $("set-avg").dataset.loaded = "1";
    }
  });
  function startTimers() { stopTimers(); timer = setInterval(() => { if (!document.hidden) refresh(); }, 2000); }
  function stopTimers() { clearInterval(timer); stopSim(); }

  function statusPill(open) { return `<span class="pill ${open ? "open" : "closed"}">${open ? "Open" : "Closed"}</span>`; }

  function renderDashboard(d) {
    $("s-waiting").textContent = d.waiting; $("s-serving").textContent = d.serving;
    $("s-completed").textContent = d.completed; $("s-skipped").textContent = d.skipped;
    $("s-open").textContent = `${d.open_counters}/${d.total_counters}`;
    $("s-wait").innerHTML = `${d.est_wait}<small> min</small>`;
    const a = $("advice"); a.textContent = d.recommendation.message;
    a.className = "banner " + (d.recommendation.urgent ? "urgent" : "ok");
    $("dash-counters").innerHTML = d.counters.map((c) => `<tr><td>${esc(c.name)}</td><td>${statusPill(c.open)}</td>
      <td>${c.serving ? `<b>${esc(c.serving.label)}</b> · ${esc(c.serving.name)}` : '<span class="muted">—</span>'}</td></tr>`).join("");
  }

  function renderQueue(d) {
    $("q-wcount").textContent = d.waiting.length; $("q-scount").textContent = d.serving.length;
    $("q-waiting").innerHTML = d.waiting.length ? d.waiting.map((t, i) => `<tr><td>${i + 1}</td><td><b>${esc(t.label)}</b></td>
      <td>${esc(t.name)}</td><td>${prioPill(t)}</td><td>${clock(t.created_at)}</td></tr>`).join("")
      : '<tr><td class="empty" colspan="5">No customers are waiting.</td></tr>';
    const names = Object.fromEntries(d.counters.map((c) => [c.id, c.name]));
    if (selected && !d.serving.some((t) => t.id === selected)) selected = null;
    $("q-serving").innerHTML = d.serving.length ? d.serving.map((t) => `<tr data-id="${t.id}" class="${t.id === selected ? "sel" : ""}">
      <td><b>${esc(t.label)}</b></td><td>${esc(t.name)}</td><td>${esc(names[t.counter_id] || "")}</td><td>${clock(t.called_at)}</td></tr>`).join("")
      : '<tr><td class="empty" colspan="4">Nobody is being served.</td></tr>';
    const sel = $("q-counter"), prev = sel.value;
    const open = d.counters.filter((c) => c.open);
    sel.innerHTML = open.length ? open.map((c) => `<option value="${c.id}">${esc(c.name)}</option>`).join("") : '<option value="">No open counter</option>';
    if (prev && [...sel.options].some((o) => o.value === prev)) sel.value = prev;
  }
  const prioPill = (t) => t.priority === "PRIORITY" ? '<span class="pill prio">Priority</span>' : '<span class="pill norm">Normal</span>';

  function renderCounters(list) {
    $("c-body").innerHTML = list.length ? list.map((c, i) => `<article class="card counter-card">
      <div class="counter-head"><div><div class="counter-label">SERVICE COUNTER ${i + 1}</div><div class="counter-name">${esc(c.name)}</div></div>
      <span class="counter-number">${i + 1}</span></div>
      <div class="counter-head"><div><div class="counter-label">AVAILABILITY</div>${statusPill(c.open)}</div></div>
      <div class="counter-label">NOW SERVING</div>
      <div class="counter-serving">${c.serving ? `<b>${esc(c.serving.label)}</b> · ${esc(c.serving.name)}` : '<span class="muted">No customer in service</span>'}</div>
      <div class="counter-actions"><button class="btn primary small" data-open="${esc(c.id)}" ${c.open ? "disabled" : ""}>Open counter</button>
      <button class="btn warn small" data-close="${esc(c.id)}" ${c.open ? "" : "disabled"}>Close counter</button></div></article>`).join("")
      : '<div class="card"><p class="muted">No counters are configured.</p></div>';
  }

  function renderAnalytics(d) {
    $("a-total").textContent = d.total;
    $("a-avg").innerHTML = `${d.avg_service_minutes}<small> min</small>`;
    const items = [["WAITING", "Waiting", "#1d4ed8"], ["SERVING", "Serving", "#7c3aed"], ["COMPLETED", "Completed", "#15803d"], ["SKIPPED", "Skipped", "#b45309"]];
    const max = Math.max(1, ...items.map(([k]) => d.counts[k] || 0));
    $("a-chart").innerHTML = items.map(([k, , c]) => `<div class="bar"><em>${d.counts[k] || 0}</em><i style="height:${Math.round((d.counts[k] || 0) / max * 190)}px;background:${c}"></i></div>`).join("")
      + "";
    let lab = $("a-labels");
    if (!lab) { lab = document.createElement("div"); lab.id = "a-labels"; lab.className = "bar-labels"; $("a-chart").after(lab); }
    lab.innerHTML = items.map(([, n]) => `<span>${n}</span>`).join("");
  }

  // ---------------------------------------------------------- events
  $("login-form").addEventListener("submit", guard(async (e) => {
    e.preventDefault();
    me = await api("/api/login", "POST", { username: $("l-user").value, password: $("l-pass").value });
    showApp();
  }));
  $("logout").addEventListener("click", guard(async () => { await api("/api/logout", "POST", {}); showLogin(); }));
  $("tabs").addEventListener("click", (e) => { const b = e.target.closest("button[data-tab]"); if (b) setTab(b.dataset.tab); });

  $("reg-form").addEventListener("submit", guard(async (e) => {
    e.preventDefault();
    const r = await api("/api/register", "POST", { name: $("r-name").value, phone: $("r-phone").value, priority: $("r-prio").checked });
    const big = $("tr-label"); big.textContent = r.token.label; big.className = "token-big" + (r.token.priority === "PRIORITY" ? " p" : "");
    $("tr-info").textContent = `Token ${r.token.label} – position ${r.position} in queue · estimated wait ${r.est_wait} min`;
    $("reg-form").reset(); $("r-name").focus();
    toast("Token " + r.token.label + " issued.", "success");
  }));

  $("q-serving").addEventListener("click", (e) => {
    const tr = e.target.closest("tr[data-id]"); if (!tr) return;
    selected = +tr.dataset.id;
    document.querySelectorAll("#q-serving tr").forEach((r) => r.classList.toggle("sel", r === tr));
  });
  $("q-call").addEventListener("click", guard(async () => {
    const t = await api("/api/queue/call", "POST", { counter_id: $("q-counter").value });
    toast(`${t.token.label} called to counter.`, "success"); refresh();
  }));
  const act = (what, msg) => guard(async () => {
    if (!selected) throw { kind: "warning", message: "Select a serving row first." };
    await api(`/api/queue/${selected}/${what}`, "POST", {}); selected = null; toast(msg, "success"); refresh();
  });
  $("q-complete").addEventListener("click", act("complete", "Token completed."));
  $("q-skip").addEventListener("click", act("skip", "Token skipped."));

  $("c-body").addEventListener("click", guard(async (e) => {
    const b = e.target.closest("button"); if (!b) return;
    const id = b.dataset.open || b.dataset.close;
    renderCounters((await api(`/api/counters/${id}/${b.dataset.open ? "open" : "close"}`, "POST", {})).counters);
  }));

  $("set-form").addEventListener("submit", guard(async (e) => {
    e.preventDefault();
    await api("/api/settings", "POST", { avg_service_minutes: $("set-avg").value, queue_threshold: $("set-thr").value });
    toast("Settings saved.", "success");
  }));
  $("sim-add").addEventListener("click", guard(async () => {
    const r = await api("/api/simulate", "POST", { count: 5 }); toast(`Added ${r.added} sample customers.`, "success");
  }));
  function stopSim() { clearInterval(simTimer); simTimer = null; $("sim-start").disabled = false; $("sim-stop").disabled = true; $("sim-status").textContent = ""; }
  $("sim-start").addEventListener("click", () => {
    const sec = Math.max(1, Math.min(60, +$("sim-int").value || 3));
    simTimer = setInterval(guard(async () => { const r = await api("/api/simulate", "POST", { count: 1 }); $("sim-status").textContent = "Last arrival: " + r.tokens[0]; }), sec * 1000);
    $("sim-start").disabled = true; $("sim-stop").disabled = false; $("sim-status").textContent = "Running…";
  });
  $("sim-stop").addEventListener("click", stopSim);

  // ---------------------------------------------------------- boot
  (async () => {
    try { me = await api("/api/me"); } catch (e) { me = null; }
    me ? showApp() : showLogin();
  })();
})();
