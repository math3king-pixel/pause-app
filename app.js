(function () {
  const L = Logic, $ = (s) => document.querySelector(s);
  const WAIT = 10;
  const state = { apps: [], payments: [], pauses: [], used: {}, baseline: null, startedAt: 0 };
  let view = "home", arg = null, timer = null, toastTimer = null;

  const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  const won = (n) => Math.round(n).toLocaleString("ko-KR") + "원";
  const uid = () => Date.now().toString(36) + Math.random().toString(36).slice(2, 9);
  const byId = (rows, id) => rows.find((r) => r.id === id);
  const activeApps = () => state.apps.filter((a) => !a.archived);
  const itemName = (kind) => (kind === "webtoon" ? "쿠키" : "결제");
  const percent = (r) => (r === null ? "-" : Math.round(r * 100) + "%");
  const when = (t) => new Date(t).toLocaleString("ko-KR", { month: "long", day: "numeric", hour: "numeric", minute: "2-digit" });
  const shortDay = (t) => new Date(t).toLocaleDateString("ko-KR", { month: "long", day: "numeric" });
  const localInput = (t) => new Date(t - new Date(t).getTimezoneOffset() * 60000).toISOString().slice(0, 16);
  const STATUS = { normal: "정상", pending: "확인 필요", canceled: "취소", refunded: "환불" };

  function toast(msg) {
    clearTimeout(toastTimer);
    $("#toast").textContent = msg;
    toastTimer = setTimeout(() => ($("#toast").textContent = ""), 4000);
  }

  // 저장에 성공한 뒤에만 화면의 상태를 바꾼다.
  async function save(ops) {
    await DB.write(ops);
    for (const o of ops) {
      if (o.store === "meta") { state[o.put.id] = o.put.value; continue; }
      const id = o.put ? o.put.id : o.del, rows = state[o.store].filter((r) => r.id !== id);
      if (o.put) rows.push(o.put);
      state[o.store] = rows;
    }
  }

  const views = {
    home() {
      const now = Date.now(), month = L.monthPayments(state.payments, now), last = L.lastPayment(state.payments, now);
      const days = L.monthDays(state.payments, now, state.startedAt);
      const pending = state.payments.filter((p) => p.status === "pending").sort((a, b) => a.at - b.at);
      const limits = activeApps().filter((a) => a.limit);
      const gap = last && L.daysBetween(last.at, now);
      const label = { bought: "산 날", free: "안 산 날", unknown: "기록 전", future: "아직" };
      return `
        ${pending.length ? `<div class="banner"><p><strong>${esc(pending[0].appName)} ${won(pending[0].amount)}, 샀나요?</strong></p>
          ${pending.length > 1 ? `<p class="sub">확인할 결제가 ${pending.length}건 있어요.</p>` : ""}
          <button data-act="after" data-id="${esc(pending[0].id)}">확인하기</button></div>` : ""}
        <h1 class="sub" tabindex="-1">이번 달 웹툰+게임</h1>
        <p class="total num">${won(L.sum(month))}</p>
        <p>${month.length}번 결제 · ${last ? (gap === 0 ? "오늘 결제했어요" : `마지막 결제 ${gap}일 전`) : "아직 결제 기록이 없어요"}</p>
        <button class="want wide" data-act="go" data-view="want">사고 싶다</button>
        <h2>이번 달 안 산 날 ${days.filter((d) => d.state === "free").length}일</h2>
        <ol class="days num">${days.map((d) => `<li class="${d.state}" aria-label="${d.day}일 ${label[d.state]}">${d.day}</li>`).join("")}</ol>
        <p class="sub">채운 칸은 산 날, 테두리 칸은 안 산 날이에요.</p>
        ${limits.length ? `<h2>월 한도</h2><ul class="list">${limits.map((a) => {
          const left = a.limit - L.sum(month.filter((p) => p.appId === a.id));
          return `<li class="item"><span>${esc(a.name)}</span><span class="${left < 0 ? "bad" : ""}">${left < 0 ? won(-left) + " 넘음" : won(left) + " 남음"}</span></li>`;
        }).join("")}</ul>` : ""}
        ${state.baseline ? "" : `<h2>먼저 할 일</h2><p>지난 3개월 동안 쓴 횟수와 금액을 적어 두면, 줄었는지 비교할 수 있어요.</p><button data-act="go" data-view="settings">기준값 적기</button>`}`;
    },

    want() {
      const apps = activeApps(), first = apps[0];
      if (!first) return `<h1 tabindex="-1">등록된 앱이 없어요</h1><button class="main wide" data-act="app" data-id="">앱 추가하기</button>`;
      return `<h1 tabindex="-1">무엇을 사려고 해요?</h1>
        <form data-form="want">
          <fieldset><legend>앱</legend><div class="chips">${apps.map((a, i) => `<label><input type="radio" name="app" value="${esc(a.id)}" ${i ? "" : "checked"}><span>${esc(a.name)}</span></label>`).join("")}</div></fieldset>
          <div class="field"><label for="amount">금액(원)</label><input id="amount" name="amount" type="number" inputmode="numeric" min="1" step="1" required value="${first.price || ""}"></div>
          <button class="main wide">다음</button>
        </form>
        <div class="row"><button data-act="go" data-view="home">돌아가기</button></div>`;
    },

    // 결제 전 팝업
    pause() {
      const { app, amount, phrase, now } = arg;
      const month = L.monthPayments(state.payments, now), total = L.sum(month), last = L.lastPayment(state.payments, now);
      const base = L.baselineRates(state.baseline);
      const year = total ? ["이대로면 1년에", total * 12]
        : base ? ["지난 3개월 속도면 1년에", base.monthAmount * 12]
        : ["이만큼 매주 사면 1년에", amount * 52];
      const free = L.monthDays(state.payments, now, state.startedAt).filter((d) => d.state === "free").length;
      const left = app.limit - L.sum(month.filter((p) => p.appId === app.id));
      const gap = last && L.daysBetween(last.at, now);
      return `<p>${esc(app.name)} ${itemName(app.kind)}, ${won(amount)}</p>
        <h1 tabindex="-1">${esc(phrase.text)}</h1>
        ${last ? `<p>마지막 결제는 ${gap === 0 ? "오늘" : gap + "일 전"}, ${esc(last.appName)} ${won(last.amount)}이에요.</p>` : ""}
        <dl class="facts num">
          <div><dt>이번 달 웹툰+게임</dt><dd>${won(total)}</dd></div>
          <div><dt>${year[0]}</dt><dd>${won(year[1])}</dd></div>
          ${app.limit ? `<div><dt>${esc(app.name)} 이번 달 한도</dt><dd>${left < 0 ? won(-left) + " 넘음" : won(left) + " 남음"}</dd></div>` : ""}
        </dl>
        ${app.limit && left >= 0 && amount > left ? `<p><strong>이걸 사면 한도를 ${won(amount - left)} 넘어요.</strong></p>` : ""}
        <p>이번 달 안 산 날은 ${free}일이에요.</p>
        <div class="actions">
          <button class="quit wide" data-act="quit">그만둘래요</button>
          <button class="buy wide num" id="buy" data-act="buy" disabled>${WAIT}초 뒤에 살 수 있어요</button>
        </div>`;
    },

    // 결제 후 확인
    after() {
      const p = byId(state.payments, arg);
      if (!p) return views.home();
      const head = `<p class="sub">${esc(p.appName)} ${itemName(p.kind)}, ${when(p.at)}</p>`;
      if (p.status === "pending") return `${head}<h1 tabindex="-1">${won(p.amount)}, 실제로 샀나요?</h1>
        <p>앱에서 결제를 마친 뒤에 눌러 주세요. 나중에 홈에서 답해도 돼요.</p>
        <button class="main wide" data-act="confirm">샀어요</button>
        <div class="row"><button data-act="edit" data-id="${esc(p.id)}">금액이 달라요</button><button data-act="notbought">안 샀어요</button></div>
        <button class="wide" data-act="go" data-view="home">나중에 답하기</button>`;
      return `${head}<h1 tabindex="-1">사고 나니 어때요?</h1>
        <div class="row"><button data-act="feel" data-value="good" aria-pressed="${p.feeling === "good"}">잘 샀어요</button>
        <button data-act="feel" data-value="regret" aria-pressed="${p.feeling === "regret"}" class="${p.feeling === "regret" ? "main" : ""}">후회돼요</button></div>
        ${p.feeling === "regret" ? `<h2>환불 요청하기</h2>
          <p>구글플레이는 산 뒤 48시간 안에 요청해야 승인되기 쉬워요.</p>
          <div class="row"><button data-act="refund" data-store="google">구글플레이</button><button data-act="refund" data-store="apple">앱스토어</button></div>
          <p class="sub">환불받았다면 눌러 주세요. 이번 달 금액에서 빠져요.</p>
          <button class="wide" data-act="refunded">환불받았어요</button>` : ""}
        <div class="row"><button data-act="go" data-view="home">홈으로</button></div>`;
    },

    records() {
      const rows = [...state.payments].sort((a, b) => b.at - a.at);
      return `<h1 tabindex="-1">결제 기록</h1>
        <button class="main wide" data-act="edit" data-id="">결제 직접 적기</button>
        <h2>모두 ${rows.length}건</h2>
        ${rows.length ? `<ul class="list">${rows.map((p) => `<li><button class="item" data-act="edit" data-id="${esc(p.id)}">
          <span><strong>${esc(p.appName)}</strong><span class="sub">${when(p.at)}${p.status === "normal" ? "" : " · " + STATUS[p.status]}${p.feeling === "regret" ? " · 후회" : ""}</span></span>
          <span class="num ${p.status === "canceled" || p.status === "refunded" ? "off" : ""}">${won(p.amount)}</span></button></li>`).join("")}</ul>`
          : "<p>결제하면 여기에 쌓여요. 이미 산 것은 직접 적을 수 있어요.</p>"}`;
    },

    edit() {
      const p = byId(state.payments, arg), apps = state.apps.filter((a) => !a.archived || (p && p.appId === a.id));
      if (!apps.length) return views.want();
      const known = !p || apps.some((a) => a.id === p.appId);
      const status = p && p.status !== "pending" ? p.status : "normal";
      return `<h1 tabindex="-1">${p ? "결제 고치기" : "결제 적기"}</h1>
        <form data-form="payment">
          <div class="field"><label for="e-app">앱</label><select id="e-app" name="app">${known ? "" : `<option value="">${esc(p.appName)}</option>`}${apps.map((a) => `<option value="${esc(a.id)}" ${p && p.appId === a.id ? "selected" : ""}>${esc(a.name)}</option>`).join("")}</select></div>
          <div class="field"><label for="e-amount">금액(원)</label><input id="e-amount" name="amount" type="number" inputmode="numeric" min="1" step="1" required value="${p ? p.amount : ""}"></div>
          <div class="field"><label for="e-at">산 때</label><input id="e-at" name="at" type="datetime-local" required max="${localInput(Date.now())}" value="${localInput(p ? p.at : Date.now())}"></div>
          <div class="field"><label for="e-status">상태</label><select id="e-status" name="status">${["normal", "canceled", "refunded"].map((s) => `<option value="${s}" ${s === status ? "selected" : ""}>${STATUS[s]}</option>`).join("")}</select></div>
          <button class="main wide">저장</button>
        </form>
        <div class="row"><button data-act="go" data-view="records">취소</button>${p ? `<button class="bad" data-act="delpay">삭제</button>` : ""}</div>`;
    },

    week() {
      const off = arg || 0, now = Date.now();
      const a = L.weekSummary(state.payments, state.pauses, now, off), b = L.weekSummary(state.payments, state.pauses, now, off - 1);
      const base = L.baselineRates(state.baseline);
      const row = (name, f) => `<tr><th scope="row">${name}</th><td>${f(a)}</td><td>${f(b)}</td></tr>`;
      return `<h1 tabindex="-1">${off ? "주간 요약" : "이번 주 요약"}</h1>
        <p>${shortDay(a.from)} ~ ${shortDay(a.to - 1)}${off ? "" : " · 아직 진행 중이에요"}</p>
        <table><thead><tr><th scope="col"></th><th scope="col">${off ? "이 주" : "이번 주"}</th><th scope="col">그 전 주</th></tr></thead><tbody>
          ${row("산 횟수", (w) => w.count + "번")}
          ${row("쓴 금액", (w) => won(w.amount))}
          ${row("그만둔 횟수", (w) => w.stopped + "번")}
          ${row("팝업에서 그만둔 비율", (w) => percent(w.stopRate))}
          ${row("후회한 비율", (w) => percent(w.regretRate))}
        </tbody></table>
        <div class="row"><button data-act="week" data-off="${off - 1}">이전 주</button><button data-act="week" data-off="${off + 1}" ${off >= 0 ? "disabled" : ""}>다음 주</button></div>
        <h2>앱을 쓰기 전과 비교</h2>
        ${base ? `<p>지난 3개월에는 한 주에 평균 ${base.weekCount.toFixed(1)}번, ${won(base.weekAmount)}을 썼어요.</p>`
          : `<p>설정에서 지난 3개월 기준값을 적으면 여기에 나와요.</p>`}`;
    },

    settings() {
      const b = state.baseline || {}, v = (k) => (b[k] === undefined ? "" : b[k]);
      const num = (k, label) => `<div class="field"><label for="${k}">${label}</label><input id="${k}" name="${k}" type="number" inputmode="numeric" min="0" step="1" required value="${v(k)}"></div>`;
      return `<h1 tabindex="-1">설정</h1>
        <h2>앱과 월 한도</h2>
        <ul class="list">${activeApps().map((a) => `<li><button class="item" data-act="app" data-id="${esc(a.id)}"><span><strong>${esc(a.name)}</strong><span class="sub">${a.kind === "webtoon" ? "웹툰" : "게임"}</span></span><span>${a.limit ? "월 " + won(a.limit) : "한도 없음"}</span></button></li>`).join("")}</ul>
        <div class="row"><button data-act="app" data-id="">앱 추가</button></div>
        <h2>지난 3개월 기준값</h2>
        <p class="sub">구글플레이나 앱스토어의 구매 내역을 보고 적어 주세요. 안 썼으면 0을 적어요.</p>
        <form data-form="baseline">
          <div class="row">${num("webtoonCount", "웹툰 횟수")}${num("webtoonAmount", "웹툰 금액(원)")}</div>
          <div class="row">${num("gameCount", "게임 횟수")}${num("gameAmount", "게임 금액(원)")}</div>
          <button class="main wide">기준값 저장</button>
        </form>
        <h2>기록 옮기기</h2>
        <p class="sub">기록은 이 브라우저에만 있어요. 브라우저 데이터를 지우면 함께 사라지니 가끔 파일로 내보내 두세요.</p>
        <div class="row"><button data-act="export">파일로 내보내기</button><button data-act="import">파일 불러오기</button></div>
        <input type="file" id="file" accept="application/json,.json" hidden>`;
    },

    app() {
      const a = byId(state.apps, arg) || { name: "", kind: "game", limit: 0, price: 0 };
      return `<h1 tabindex="-1">${a.id ? "앱 고치기" : "앱 추가"}</h1>
        <form data-form="app">
          <div class="field"><label for="a-name">이름</label><input id="a-name" name="name" required maxlength="30" value="${esc(a.name)}"></div>
          <fieldset><legend>종류</legend><div class="chips">${[["webtoon", "웹툰"], ["game", "게임"]].map(([k, n]) => `<label><input type="radio" name="kind" value="${k}" ${a.kind === k ? "checked" : ""}><span>${n}</span></label>`).join("")}</div></fieldset>
          <div class="field"><label for="a-limit">월 한도(원), 비우면 한도 없음</label><input id="a-limit" name="limit" type="number" inputmode="numeric" min="0" step="1" value="${a.limit || ""}"></div>
          <button class="main wide">저장</button>
        </form>
        <div class="row"><button data-act="go" data-view="settings">취소</button>${a.id ? `<button class="bad" data-act="delapp">목록에서 빼기</button>` : ""}</div>`;
    },
  };

  function go(next, nextArg = null) {
    clearInterval(timer);
    $("#toast").textContent = "";
    view = next; arg = nextArg;
    // 안드로이드 뒤로 가기: 다른 화면에서는 홈으로, 홈에서는 앱 밖으로 나간다.
    const inside = history.state && history.state.inside;
    if (view !== "home" && !inside) history.pushState({ inside: true }, "");
    if (view === "home" && inside) history.back();
    document.body.className = view === "pause" ? "stop" : ["want", "after", "edit", "app"].includes(view) ? "flow" : "";
    $("#view").innerHTML = views[view]();
    document.querySelectorAll("#nav button").forEach((b) => (b.dataset.view === view ? b.setAttribute("aria-current", "page") : b.removeAttribute("aria-current")));
    window.scrollTo(0, 0);
    const h = $("#view h1");
    if (h) h.focus({ preventScroll: true });
    if (view === "pause") countdown();
  }

  // 화면을 보고 있는 동안에만 10초를 센다.
  function countdown() {
    let left = WAIT;
    timer = setInterval(() => {
      if (document.hidden) return;
      left -= 1;
      const b = $("#buy");
      if (left > 0) { b.textContent = `${left}초 뒤에 살 수 있어요`; return; }
      clearInterval(timer);
      b.disabled = false;
      b.textContent = "그래도 살래요";
    }, 1000);
  }

  const pauseRow = (result) => ({ id: uid(), at: Date.now(), appId: arg.app.id, phraseId: arg.phrase.id, amount: arg.amount, result });

  const acts = {
    go: (d) => go(d.view),
    week: (d) => go("week", Number(d.off)),
    edit: (d) => go("edit", d.id || null),
    app: (d) => go("app", d.id || null),
    after: (d) => go("after", d.id),
    async quit() {
      const { amount } = arg;
      await save([{ store: "pauses", put: pauseRow("stop") }]);
      go("home");
      toast(`${won(amount)} 안 썼어요.`);
    },
    async buy() {
      const { app, amount } = arg, pause = pauseRow("pass");
      const p = { id: uid(), at: Date.now(), amount, appId: app.id, appName: app.name, kind: app.kind, source: "manual", status: "pending", feeling: null, pauseId: pause.id };
      await save([{ store: "pauses", put: pause }, { store: "payments", put: p }, { store: "apps", put: { ...app, price: amount } }]);
      go("after", p.id);
    },
    async confirm() {
      await save([{ store: "payments", put: { ...byId(state.payments, arg), status: "normal" } }]);
      go("after", arg);
    },
    // 통과했지만 결국 안 샀으면 그만둔 것으로 센다.
    async notbought() {
      const p = byId(state.payments, arg), pause = byId(state.pauses, p.pauseId);
      await save([{ store: "payments", del: p.id }, ...(pause ? [{ store: "pauses", put: { ...pause, result: "stop" } }] : [])]);
      go("home");
      toast("그만둔 것으로 기록했어요.");
    },
    async feel(d) {
      await save([{ store: "payments", put: { ...byId(state.payments, arg), feeling: d.value } }]);
      if (d.value === "good") { go("home"); toast("기록했어요."); } else go("after", arg);
    },
    refund(d) {
      window.open(d.store === "google" ? "https://support.google.com/googleplay/workflow/9813244" : "https://reportaproblem.apple.com", "_blank", "noopener");
    },
    async refunded() {
      await save([{ store: "payments", put: { ...byId(state.payments, arg), status: "refunded" } }]);
      go("home");
      toast("이번 달 금액에서 뺐어요.");
    },
    async delpay() {
      if (!confirm("이 결제 기록을 지울까요?")) return;
      await save([{ store: "payments", del: arg }]);
      go("records");
    },
    async delapp() {
      if (!confirm("목록에서 뺄까요? 지난 결제 기록은 남아요.")) return;
      await save([{ store: "apps", put: { ...byId(state.apps, arg), archived: true } }]);
      go("settings");
    },
    export() {
      const { apps, payments, pauses, baseline, startedAt } = state;
      const blob = new Blob([JSON.stringify({ format: "pause-app", version: 1, apps, payments, pauses, baseline, startedAt }, null, 2)], { type: "application/json" });
      const a = document.createElement("a");
      a.href = URL.createObjectURL(blob);
      a.download = `잠깐만-기록-${localInput(Date.now()).slice(0, 10)}.json`;
      a.click();
      setTimeout(() => URL.revokeObjectURL(a.href), 10000);
    },
    import: () => $("#file").click(),
  };

  const forms = {
    async want(f) {
      const app = byId(state.apps, f.get("app")), now = Date.now(), last = L.lastPayment(state.payments, now);
      const phrase = L.pickPhrase(app.kind, last && L.daysBetween(last.at, now), state.used);
      await save([{ store: "meta", put: { id: "used", value: { ...state.used, [phrase.id]: now } } }]);
      go("pause", { app, amount: Number(f.get("amount")), phrase, now });
    },
    async payment(f) {
      const old = byId(state.payments, arg), app = byId(state.apps, f.get("app"));
      const at = new Date(f.get("at")).getTime();
      const row = {
        id: uid(), source: "manual", feeling: null, ...old,
        ...(app ? { appId: app.id, appName: app.name, kind: app.kind } : {}),
        amount: Number(f.get("amount")), status: f.get("status"), at: Math.min(at, Date.now()),
      };
      await save([{ store: "payments", put: row }]);
      if (old && old.status === "pending" && row.status === "normal") go("after", row.id);
      else { go("records"); toast("저장했어요."); }
    },
    async baseline(f) {
      const value = Object.fromEntries([...f].map(([k, v]) => [k, Number(v)]));
      await save([{ store: "meta", put: { id: "baseline", value } }]);
      go("settings");
      toast(`한 달 평균 ${won(L.baselineRates(value)?.monthAmount || 0)}이에요.`);
    },
    async app(f) {
      const name = f.get("name").trim();
      if (!name) return toast("이름을 적어 주세요.");
      const old = byId(state.apps, arg);
      await save([{ store: "apps", put: { id: uid(), price: 0, createdAt: Date.now(), ...old, name, kind: f.get("kind"), limit: Number(f.get("limit")) } }]);
      go("settings");
    },
  };

  async function importFile(file) {
    let d;
    try { d = JSON.parse(await file.text()); } catch { d = null; }
    if (!L.validBackup(d)) return toast("이 앱에서 내보낸 파일이 아니에요. 바뀐 것은 없어요.");
    if (!confirm(`결제 ${d.payments.length}건을 불러올까요? 지금 기록에 합쳐요.`)) return;
    const put = (store) => (r) => ({ store, put: r });
    await save([...d.apps.map(put("apps")), ...d.payments.map(put("payments")), ...d.pauses.map(put("pauses")),
      ...(d.baseline ? [{ store: "meta", put: { id: "baseline", value: d.baseline } }] : []),
      { store: "meta", put: { id: "startedAt", value: Math.min(state.startedAt, d.startedAt) } }]);
    go("home");
    toast("불러왔어요.");
  }

  // 저장이 끝나기 전에 두 번 누르면 기록이 겹치므로 한 번에 하나만 처리한다.
  let busy = false;
  async function run(fn) {
    if (busy) return;
    busy = true;
    try { await fn(); } catch (e) { console.error(e); toast("저장하지 못했어요. 다시 눌러 주세요."); } finally { busy = false; }
  }

  document.addEventListener("click", (e) => {
    const b = e.target.closest("[data-act]");
    if (b) run(() => acts[b.dataset.act](b.dataset));
  });
  document.addEventListener("submit", (e) => {
    e.preventDefault();
    run(() => forms[e.target.dataset.form](new FormData(e.target)));
  });
  document.addEventListener("change", (e) => {
    if (e.target.id === "file" && e.target.files[0]) {
      const file = e.target.files[0];
      e.target.value = "";
      run(() => importFile(file));
    }
    if (view === "want" && e.target.name === "app") $("#amount").value = byId(state.apps, e.target.value).price || "";
  });
  window.addEventListener("popstate", () => { if (view !== "home") go("home"); });
  // 자정이 지난 뒤 돌아와도 날짜가 맞게 다시 그린다.
  document.addEventListener("visibilitychange", () => { if (!document.hidden && view === "home") go("home"); });

  async function start() {
    await DB.open();
    for (const s of ["apps", "payments", "pauses"]) state[s] = await DB.all(s);
    for (const m of await DB.all("meta")) state[m.id] = m.value;
    if (!state.startedAt) {
      const now = Date.now();
      await save([
        { store: "meta", put: { id: "startedAt", value: now } },
        { store: "apps", put: { id: "naver-webtoon", name: "네이버웹툰", kind: "webtoon", limit: 0, price: 1200 } },
        { store: "apps", put: { id: "my-game", name: "내 게임", kind: "game", limit: 0, price: 0 } },
      ]);
    }
    go("home");
    if (navigator.storage && navigator.storage.persist) navigator.storage.persist().catch(() => {});
    if ("serviceWorker" in navigator && location.protocol.startsWith("http")) navigator.serviceWorker.register("sw.js").catch(console.error);
  }
  start().catch((e) => {
    console.error(e);
    $("#view").innerHTML = "<h1>기록을 열지 못했어요</h1><p>비공개(시크릿) 창이라면 일반 창에서 열어 주세요.</p>";
  });
})();
