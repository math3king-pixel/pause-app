(function () {
  const L = Logic, $ = (s) => document.querySelector(s);
  const WAIT = 10;
  // 안드로이드 앱 안에서 열렸을 때만 있다. 결제 화면 감지는 앱이 하고, 화면과 기록은 여기서 맡는다.
  const native = window.Native || null;
  const PRESETS = [
    ["com.nhn.android.webtoon", "네이버웹툰", "webtoon"], ["com.kakao.page", "카카오페이지", "webtoon"], ["net.daum.android.webtoon", "카카오웹툰", "webtoon"],
    ["com.sampleapp", "배달의민족", "delivery"], ["com.coupang.mobile.eats", "쿠팡이츠", "delivery"], ["com.fineapp.yogiyo", "요기요", "delivery"],
    ["com.nhn.android.search", "네이버", "shopping"], ["com.coupang.mobile", "쿠팡", "shopping"], ["com.android.vending", "구글플레이", "game"],
  ];
  const state = { apps: [], payments: [], pauses: [], used: {}, baseline: null, startedAt: 0 };
  let view = "home", arg = null, timer = null, toastTimer = null;

  const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  const won = (n) => Math.round(n).toLocaleString("ko-KR") + "원";
  const uid = () => Date.now().toString(36) + Math.random().toString(36).slice(2, 9);
  const byId = (rows, id) => rows.find((r) => r.id === id);
  const activeApps = () => state.apps.filter((a) => !a.archived);
  const itemName = (kind) => L.KINDS[kind].item;
  const lastOfKind = (kind, now) => L.lastPayment(state.payments.filter((p) => p.kind === kind), now);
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
      const id = o.put ? o.put.id : o.del, rows = state[o.store], i = rows.findIndex((r) => r.id === id);
      // 고친 것은 제자리에 두어 목록 순서가 바뀌지 않게 한다.
      if (!o.put) state[o.store] = rows.filter((r) => r.id !== id);
      else if (i < 0) rows.push(o.put);
      else rows[i] = o.put;
    }
    if (ops.some((o) => o.store === "apps")) syncTargets();
  }

  // 자동 팝업은 모든 앱에서 뜬다. 끈 앱만 안드로이드 쪽에 알려 준다.
  function syncTargets() {
    if (native) native.setOff(JSON.stringify(state.apps.filter((a) => a.pkg && a.guard === false).map((a) => a.pkg)));
  }

  const views = {
    home() {
      const now = Date.now(), month = L.monthPayments(state.payments, now), last = L.lastPayment(state.payments, now);
      const days = L.monthDays(state.payments, now, state.startedAt), today = new Date(now).getDate();
      const pending = state.payments.filter((p) => p.status === "pending").sort((a, b) => a.at - b.at);
      const limits = activeApps().filter((a) => a.limit);
      const gap = last && L.daysBetween(last.at, now);
      const label = { bought: "산 날", free: "안 산 날", unknown: "기록 전", future: "아직" };
      const blanks = (new Date(new Date(now).getFullYear(), new Date(now).getMonth(), 1).getDay() + 6) % 7;
      const total = L.sum(month);
      return `
        ${native && !native.serviceEnabled() ? `<div class="banner"><div><p><strong>자동 팝업이 꺼져 있어요</strong></p><button data-act="go" data-view="guard">켜는 방법 보기</button></div></div>` : ""}
        ${pending.length ? `<div class="banner"><div><p><strong>${esc(pending[0].appName)}${pending[0].amount ? " " + won(pending[0].amount) : ""}, 샀나요?</strong></p>
          ${pending.length > 1 ? `<p class="sub">확인할 결제가 ${pending.length}건 있어요.</p>` : ""}
          <button data-act="after" data-id="${esc(pending[0].id)}">확인하기</button></div></div>` : ""}
        <div class="hero"><div>
          <h1 tabindex="-1">이번 달 쓴 돈</h1>
          <div class="total num" data-count="${total}">${won(total)}</div>
          <p>${!last ? "아직 결제 기록이 없어요" : gap === 0 ? "오늘 결제했어요" : `${gap}일째 안 샀어요`}</p></div>
          ${Art.mascot(gap >= 3 ? "happy" : "calm", "small")}</div>
        <button class="want wide" data-act="go" data-view="want">사고 싶다</button>
        <section class="card"><h2>이번 달 안 산 날 ${days.filter((d) => d.state === "free").length}일</h2>
          <ol class="days num">${[..."월화수목금토일"].map((d) => `<li class="wd" style="--i:0" aria-hidden="true">${d}</li>`).join("")}
          ${days.map((d, i) => `<li class="${d.state}${d.day === today ? " today" : ""}" style="--i:${i}${i ? "" : `;grid-column-start:${blanks + 1}`}" aria-label="${d.day}일 ${label[d.state]}">${d.day}</li>`).join("")}</ol>
          <p class="sub"><i class="key free"></i>안 산 날 &nbsp; <i class="key bought"></i>산 날</p></section>
        ${limits.length ? `<section class="card"><h2>월 한도</h2>${limits.map((a) => {
          const used = L.sum(month.filter((p) => p.appId === a.id)), left = a.limit - used;
          return `<div class="limit"><div><span>${esc(a.name)}</span><strong class="num ${left < 0 ? "bad" : ""}">${left < 0 ? won(-left) + " 넘음" : won(left) + " 남음"}</strong></div>
            <div class="bar"><i class="${left < 0 ? "over" : ""}" style="--w:${Math.min(100, (used / a.limit) * 100)}%"></i></div></div>`;
        }).join("")}</section>` : ""}
        ${state.baseline ? "" : `<section class="card"><h2>먼저 할 일</h2><p>지난 3개월 동안 쓴 횟수와 금액을 적어 두면, 줄었는지 비교할 수 있어요.</p><button data-act="go" data-view="settings">기준값 적기</button></section>`}`;
    },

    want() {
      const apps = activeApps(), first = apps[0];
      if (!first) return `<h1 tabindex="-1">등록된 앱이 없어요</h1><button class="main wide" data-act="app" data-id="">앱 추가하기</button>`;
      return `<h1 tabindex="-1">무엇을 사려고 해요?</h1>
        <form data-form="want">
          <fieldset><legend>앱</legend><div class="chips">${apps.map((a, i) => `<label><input type="radio" name="app" value="${esc(a.id)}" ${i ? "" : "checked"}><span>${Art.icon(a.kind)}${esc(a.name)}</span></label>`).join("")}</div></fieldset>
          <div class="field big-amount"><label for="amount">금액(원)</label><input id="amount" name="amount" type="number" inputmode="numeric" min="1" step="1" required value="${first.price || ""}"></div>
          <button class="main wide">다음</button>
        </form>
        <div class="row"><button data-act="go" data-view="home">돌아가기</button></div>`;
    },

    // 결제 전 팝업
    pause() {
      const { app, amount, phrase, now } = arg;
      const month = L.monthPayments(state.payments, now), total = L.sum(month), last = lastOfKind(app.kind, now);
      const base = L.baselineRates(state.baseline);
      const year = total ? ["이대로면 1년에", total * 12]
        : base ? ["지난 3개월 속도면 1년에", base.monthAmount * 12]
        : amount ? ["이만큼 매주 사면 1년에", amount * 52] : null;
      const free = L.monthDays(state.payments, now, state.startedAt).filter((d) => d.state === "free").length;
      const left = app.limit - L.sum(month.filter((p) => p.appId === app.id));
      const gap = last && L.daysBetween(last.at, now);
      return `<p class="what">${esc(app.name)} ${itemName(app.kind)}${amount ? `, <strong>${won(amount)}</strong>` : ""}</p>
        ${Art.mascot("stop")}
        <div class="bubble"><h1 tabindex="-1">${esc(phrase.text)}</h1>
          ${last ? `<p>마지막 ${L.KINDS[app.kind].name} 결제는 ${gap === 0 ? "오늘" : gap + "일 전"}, ${esc(last.appName)} ${won(last.amount)}이에요.</p>` : ""}</div>
        <dl class="facts num">
          <div class="${year ? "" : "full"}"><dt>이번 달 쓴 돈</dt><dd data-count="${total}">${won(total)}</dd></div>
          ${year ? `<div><dt>${year[0]}</dt><dd data-count="${year[1]}">${won(year[1])}</dd></div>` : ""}
          ${app.limit ? `<div class="full"><dt>${esc(app.name)} 이번 달 한도</dt><dd>${left < 0 ? won(-left) + " 넘음" : won(left) + " 남음"}</dd></div>` : ""}
        </dl>
        <p class="warn">${app.limit && left >= 0 && amount > left ? `<strong>이걸 사면 한도를 ${won(amount - left)} 넘어요.</strong>` : `이번 달 안 산 날은 ${free}일이에요.`}</p>
        <div class="actions">
          <button class="quit wide" data-act="quit">그만둘래요</button>
          <button class="buy wide num" id="buy" data-act="buy" disabled><i></i><span>${WAIT}초 뒤에 살 수 있어요</span></button>
        </div>`;
    },

    // 참았을 때 잠깐 보여 주는 축하 화면
    saved() {
      const n = L.weekSummary(state.payments, state.pauses, Date.now()).stopped;
      const coins = Array.from({ length: 18 }, (_, i) => {
        const a = (i / 18) * Math.PI * 2, r = 130 + (i % 3) * 55;
        return `<i style="--x:${Math.round(Math.cos(a) * r)}px;--y:${Math.round(Math.sin(a) * r * 1.3)}px;--r:${i * 47}deg;--d:${(i % 4) * 40}ms"></i>`;
      }).join("");
      return `<div class="coins" aria-hidden="true">${coins}</div>${Art.mascot("happy")}
        <h1 tabindex="-1">${arg.amount ? `${won(arg.amount)} 지켰어요!` : "잘 참았어요!"}</h1>
        <p>이번 주에 ${n}번 멈췄어요.</p>`;
    },

    // 결제 후 확인
    after() {
      const p = byId(state.payments, arg);
      if (!p) return views.home();
      const head = `<p class="sub">${esc(p.appName)} ${itemName(p.kind)}, ${when(p.at)}</p>`;
      if (p.status === "pending") return `<div class="center">${Art.mascot("calm")}</div>${head}<h1 tabindex="-1">${p.amount ? won(p.amount) + ", " : ""}실제로 샀나요?</h1>
        <p>앱에서 결제를 마친 뒤에 눌러 주세요. 나중에 홈에서 답해도 돼요.</p>
        ${p.amount ? `<button class="main wide" data-act="confirm">샀어요</button>` : `<button class="main wide" data-act="edit" data-id="${esc(p.id)}">샀어요, 금액 적기</button>`}
        <div class="row">${p.amount ? `<button data-act="edit" data-id="${esc(p.id)}">금액이 달라요</button>` : ""}<button data-act="notbought">안 샀어요</button></div>
        <button class="wide" data-act="go" data-view="home">나중에 답하기</button>`;
      return `<div class="center">${Art.mascot(p.feeling === "regret" ? "sad" : "calm")}</div>${head}<h1 tabindex="-1">사고 나니 어때요?</h1>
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
        ${rows.length ? `<ul class="list">${rows.map((p) => `<li><button class="item" data-act="edit" data-id="${esc(p.id)}"><span class="badge">${Art.icon(p.kind)}</span>
          <span><strong>${esc(p.appName)}</strong><span class="sub">${when(p.at)}${p.status === "normal" ? "" : " · " + STATUS[p.status]}${p.feeling === "regret" ? " · 후회" : ""}</span></span>
          <span class="num ${p.status === "canceled" || p.status === "refunded" ? "off" : ""}">${p.amount ? won(p.amount) : "금액 모름"}</span></button></li>`).join("")}</ul>`
          : `<div class="card center">${Art.mascot("calm")}<p>결제하면 여기에 쌓여요. 이미 산 것은 직접 적을 수 있어요.</p></div>`}`;
    },

    edit() {
      const p = byId(state.payments, arg), apps = state.apps.filter((a) => !a.archived || (p && p.appId === a.id));
      if (!apps.length) return views.want();
      const known = !p || apps.some((a) => a.id === p.appId);
      const status = p && p.status !== "pending" ? p.status : "normal";
      return `<h1 tabindex="-1">${p ? "결제 고치기" : "결제 적기"}</h1>
        <form data-form="payment">
          <div class="field"><label for="e-app">앱</label><select id="e-app" name="app">${known ? "" : `<option value="">${esc(p.appName)}</option>`}${apps.map((a) => `<option value="${esc(a.id)}" ${p && p.appId === a.id ? "selected" : ""}>${esc(a.name)}</option>`).join("")}</select></div>
          <div class="field"><label for="e-amount">금액(원)</label><input id="e-amount" name="amount" type="number" inputmode="numeric" min="1" step="1" required value="${(p && p.amount) || ""}"></div>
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
      const thisWeek = off ? "이 주" : "이번 주", max = Math.max(a.amount, b.amount, 1);
      const tile = (name, f) => `<div><dt>${name}</dt><dd class="num">${f(a)}<small>그 전 주 ${f(b)}</small></dd></div>`;
      const diff = b.amount - a.amount;
      return `<h1 tabindex="-1">${off ? "주간 요약" : "이번 주 요약"}</h1>
        <p class="sub">${shortDay(a.from)} ~ ${shortDay(a.to - 1)}${off ? "" : " · 아직 진행 중이에요"}</p>
        <section class="card"><h2>${!a.amount && !b.amount ? "아직 쓴 돈이 없어요" : diff > 0 ? `그 전 주보다 ${won(diff)} 덜 썼어요` : diff < 0 ? `그 전 주보다 ${won(-diff)} 더 썼어요` : "그 전 주와 똑같이 썼어요"}</h2>
          <div class="versus num"><span>${thisWeek}</span><div class="bar"><i style="--w:${(a.amount / max) * 100}%"></i></div><strong>${won(a.amount)}</strong>
          <span class="sub">그 전 주</span><div class="bar old"><i style="--w:${(b.amount / max) * 100}%"></i></div><span class="sub">${won(b.amount)}</span></div></section>
        <dl class="tiles">${tile("산 횟수", (w) => w.count + "번")}${tile("그만둔 횟수", (w) => w.stopped + "번")}
          ${tile("팝업에서 그만둔 비율", (w) => percent(w.stopRate))}${tile("후회한 비율", (w) => percent(w.regretRate))}</dl>
        <div class="row"><button data-act="week" data-off="${off - 1}">이전 주</button><button data-act="week" data-off="${off + 1}" ${off >= 0 ? "disabled" : ""}>다음 주</button></div>
        <section class="card"><h2>앱을 쓰기 전과 비교</h2>
        ${base ? `<p>지난 3개월에는 한 주에 평균 ${base.weekCount.toFixed(1)}번, ${won(base.weekAmount)}을 썼어요.</p>`
          : `<p>설정에서 지난 3개월 기준값을 적으면 여기에 나와요.</p>`}</section>`;
    },

    settings() {
      const b = state.baseline || {}, v = (k) => (b[k] === undefined ? "" : b[k]);
      const num = (k, label) => `<div class="field"><label for="${k}">${label}</label><input id="${k}" name="${k}" type="number" inputmode="numeric" min="0" step="1" required value="${v(k)}"></div>`;
      return `<h1 tabindex="-1">설정</h1>
        ${native ? `<h2>자동 팝업</h2><p>${native.serviceEnabled() ? "켜져 있어요. 어떤 앱이든 결제하려고 하면 떠요." : "꺼져 있어요."}</p><button class="wide" data-act="go" data-view="guard">${native.serviceEnabled() ? "자동 팝업 관리" : "자동 팝업 켜기"}</button>` : ""}
        <h2>앱과 월 한도</h2>
        ${native ? `<p class="sub">등록하지 않은 앱에서도 떠요. 월 한도를 정하거나 팝업을 끄고 싶은 앱만 고치면 돼요.</p>` : ""}
        <ul class="list">${activeApps().map((a) => `<li><button class="item" data-act="app" data-id="${esc(a.id)}"><span class="badge">${Art.icon(a.kind)}</span><span><strong>${esc(a.name)}</strong><span class="sub">${L.KINDS[a.kind].name}${native ? (a.guard === false ? " · 자동 팝업 끔" : "") : ""}</span></span><span>${a.limit ? "월 " + won(a.limit) : "한도 없음"}</span></button></li>`).join("")}</ul>
        <div class="row"><button data-act="app" data-id="">앱 추가</button></div>
        <h2>지난 3개월 기준값</h2>
        <p class="sub">각 앱의 주문·구매 내역을 보고 적어 주세요. 안 썼으면 0을 적어요.</p>
        <form data-form="baseline">
          ${Object.entries(L.KINDS).map(([k, x]) => `<div class="row">${num(k + "Count", x.name + " 횟수")}${num(k + "Amount", x.name + " 금액(원)")}</div>`).join("")}
          <button class="main wide">기준값 저장</button>
        </form>
        <h2>기록 옮기기</h2>
        <p class="sub">${native ? "기록은 이 폰에만 있어요. 앱을 지우면" : "기록은 이 브라우저에만 있어요. 브라우저 데이터를 지우면"} 함께 사라지니 가끔 파일로 내보내 두세요.</p>
        <div class="row"><button data-act="export">파일로 내보내기</button><button data-act="import">파일 불러오기</button></div>
        <input type="file" id="file" accept="application/json,.json" hidden>`;
    },

    app() {
      const a = byId(state.apps, arg) || { name: "", kind: "game", limit: 0, price: 0 };
      const taken = new Set(activeApps().filter((x) => x.id !== a.id).map((x) => x.pkg));
      const phone = native ? JSON.parse(native.installedApps()).filter((x) => !taken.has(x.pkg)) : [];
      return `<h1 tabindex="-1">${a.id ? "앱 고치기" : "앱 추가"}</h1>
        <form data-form="app">
          ${native ? `<div class="field"><label for="a-pkg">폰에 있는 앱</label><select id="a-pkg" name="pkg"><option value="">고르지 않음</option>${phone.map((x) => `<option value="${esc(x.pkg)}" ${x.pkg === a.pkg ? "selected" : ""}>${esc(x.name)}</option>`).join("")}</select></div>
          <fieldset><legend>결제하려고 할 때 자동 팝업</legend><div class="chips">${[["on", "켜기"], ["off", "끄기"]].map(([k, n]) => `<label><input type="radio" name="guard" value="${k}" ${(a.guard !== false) === (k === "on") ? "checked" : ""}><span>${n}</span></label>`).join("")}</div></fieldset>` : ""}
          <div class="field"><label for="a-name">이름</label><input id="a-name" name="name" required maxlength="30" value="${esc(a.name)}"></div>
          <fieldset><legend>종류</legend><div class="chips">${Object.entries(L.KINDS).map(([k, { name: n }]) => `<label><input type="radio" name="kind" value="${k}" ${a.kind === k ? "checked" : ""}><span>${n}</span></label>`).join("")}</div></fieldset>
          <div class="field"><label for="a-limit">월 한도(원), 비우면 한도 없음</label><input id="a-limit" name="limit" type="number" inputmode="numeric" min="0" step="1" value="${a.limit || ""}"></div>
          <button class="main wide">저장</button>
        </form>
        <div class="row"><button data-act="go" data-view="settings">취소</button>${a.id ? `<button class="bad" data-act="delapp">목록에서 빼기</button>` : ""}</div>`;
    },

    // 안드로이드 앱에서만 보인다.
    guard() {
      const on = native.serviceEnabled(), diag = native.diagOn();
      return `<div class="center">${Art.mascot(on ? "happy" : "stop")}</div>
        <h1 tabindex="-1">${on ? "준비 끝! 결제하려고 하면 제가 나타날게요" : "한 번만 허가해 주세요"}</h1>
        <p>${on ? "배달, 쇼핑, 게임, 웹툰 어떤 앱이든 따로 등록하지 않아도 돼요." : "허가하면 배달, 쇼핑, 게임, 웹툰 어떤 앱이든 결제하려고 할 때 제가 나타나요."}</p>
        <p class="sub">결제 버튼과 금액을 찾으려고 화면 글자를 읽어요. 비밀번호 칸과 입력 칸은 읽지 않고, 이 앱에는 인터넷 권한이 없어서 폰 밖으로 보낼 수 없어요.</p>
        ${on ? "" : `<ol><li>아래 버튼을 눌러 접근성 설정을 열어요.</li><li>"설치된 앱"에서 <strong>잠깐만</strong>을 찾아 켜요.</li></ol>
          <p class="sub">"제한된 설정"이라고 막히면 폰의 설정 → 애플리케이션 → 잠깐만에서 오른쪽 위 메뉴(⋮)를 눌러 "제한된 설정 허용"을 고른 뒤 다시 켜 주세요.</p>`}
        <button class="${on ? "" : "main "}wide" data-act="a11y">${on ? "접근성 설정 열기" : "허가하러 가기"}</button>
        ${on ? "" : `<div class="row"><button data-act="go" data-view="home">나중에 할게요</button></div>`}
        ${on ? `<h2>팝업이 안 뜨나요?</h2>
        <p>기록을 켜고 그 앱의 결제 화면까지 갔다가 돌아오면, 화면에서 읽은 버튼 글자가 여기에 나와요. 결제 버튼이 있는 화면에서 결제·주문·금액이 들어간 짧은 글자만 남겨요.</p>
        <div class="row"><button data-act="diag" data-on="${diag ? "" : "1"}">${diag ? "기록 끄고 지우기" : "기록 켜기"}</button>${diag ? `<button data-act="go" data-view="guard">새로 고침</button>` : ""}</div>
        ${diag ? `<div class="field"><label for="diag">읽은 글자</label><textarea id="diag" rows="10" readonly>${esc(native.diagLog() || "아직 없어요.")}</textarea></div>` : ""}
        <div class="row"><button class="main" data-act="go" data-view="home">홈으로</button></div>` : ""}`;
    },
  };

  const FLOW = ["want", "after", "edit", "app", "guard"];
  const calm = matchMedia("(prefers-reduced-motion: reduce)");

  function go(next, nextArg = null) {
    clearInterval(timer);
    clearTimeout(timer);
    $("#toast").textContent = "";
    const same = next === view && document.body.className !== "";
    view = next; arg = nextArg;
    // 안드로이드 뒤로 가기: 다른 화면에서는 홈으로, 홈에서는 앱 밖으로 나간다.
    const inside = history.state && history.state.inside;
    if (view !== "home" && !inside) history.pushState({ inside: true }, "");
    if (view === "home" && inside) history.back();
    const look = view === "pause" ? "stop" : view === "saved" ? "cheer" : FLOW.includes(view) ? "flow" : "";
    document.body.className = `app ${look} ${arg && arg.auto ? "auto" : ""}`;
    const main = $("#view");
    main.className = "";
    main.innerHTML = views[view]();
    // 같은 화면을 다시 그릴 때는 움직이지 않는다.
    if (!same) { void main.offsetWidth; main.className = look === "flow" ? "enter push" : "enter"; countUp(main); }
    document.querySelectorAll("#nav button").forEach((b) => (b.dataset.view === view ? b.setAttribute("aria-current", "page") : b.removeAttribute("aria-current")));
    window.scrollTo(0, 0);
    paint(look);
    const h = $("#view h1");
    if (h) h.focus({ preventScroll: true });
    if (view === "pause") countdown();
    if (view === "saved") { buzz("good"); timer = setTimeout(leaveSaved, 2300); }
  }

  // 상태 표시줄도 화면과 같은 색으로 맞춘다.
  function paint(look) {
    const color = getComputedStyle(document.documentElement).getPropertyValue(look === "stop" ? "--amber" : look === "cheer" ? "--mint" : "--bg").trim();
    document.querySelector("meta[name=theme-color]").content = color;
    if (native) native.tint(color);
  }

  function buzz(kind) { if (native) native.haptic(kind); }

  function countUp(rootEl) {
    if (calm.matches) return;
    rootEl.querySelectorAll("[data-count]").forEach((el) => {
      const to = Number(el.dataset.count), t0 = performance.now();
      if (!to) return;
      const step = (t) => {
        const p = Math.min(1, Math.max(0, (t - t0) / 700));
        el.textContent = won(to * (1 - (1 - p) ** 4));
        if (p < 1 && el.isConnected) requestAnimationFrame(step);
      };
      step(t0);
    });
  }

  function leaveSaved() {
    if (view !== "saved") return;
    if (arg.auto) native.quit(); else go("home");
  }

  // 화면을 보고 있는 동안에만 10초를 센다.
  function countdown() {
    let left = WAIT;
    const b = $("#buy"), text = b.querySelector("span");
    const fill = () => b.style.setProperty("--p", (WAIT - left + 1) / WAIT);
    requestAnimationFrame(() => requestAnimationFrame(fill));
    timer = setInterval(() => {
      if (document.hidden) return;
      left -= 1;
      if (left > 0) { text.textContent = `${left}초 뒤에 살 수 있어요`; fill(); return; }
      clearInterval(timer);
      b.disabled = false;
      text.textContent = "그래도 살래요";
      $("#view .mascot").outerHTML = Art.mascot("sad");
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
      const { amount, auto } = arg;
      await save([{ store: "pauses", put: pauseRow("stop") }]);
      go("saved", { amount, auto });
    },
    async buy() {
      const { app, amount } = arg, pause = pauseRow("pass");
      const p = { id: uid(), at: Date.now(), amount: amount || 0, appId: app.id, appName: app.name, kind: app.kind, source: "manual", status: "pending", feeling: null, pauseId: pause.id };
      await save([{ store: "pauses", put: pause }, { store: "payments", put: p }, { store: "apps", put: { ...app, price: amount || app.price } }]);
      if (arg.auto) return native.pass();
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
      go("saved", { amount: p.amount });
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
      if (!confirm(native ? "목록에서 뺄까요? 결제하려고 하면 다시 나타나요. 안 뜨게 하려면 자동 팝업을 끄세요." : "목록에서 뺄까요? 지난 결제 기록은 남아요.")) return;
      await save([{ store: "apps", put: { ...byId(state.apps, arg), archived: true } }]);
      go("settings");
    },
    a11y: () => native.openAccessibility(),
    diag(d) { native.setDiag(Boolean(d.on)); go("guard"); },
    export() {
      const { apps, payments, pauses, baseline, startedAt } = state;
      const text = JSON.stringify({ format: "pause-app", version: 1, apps, payments, pauses, baseline, startedAt }, null, 2);
      const name = `잠깐만-기록-${localInput(Date.now()).slice(0, 10)}.json`;
      if (native) return native.exportFile(name, text);
      const blob = new Blob([text], { type: "application/json" });
      const a = document.createElement("a");
      a.href = URL.createObjectURL(blob);
      a.download = name;
      a.click();
      setTimeout(() => URL.revokeObjectURL(a.href), 10000);
    },
    import: () => $("#file").click(),
  };

  // auto: 안드로이드가 결제 화면을 알아채고 연 팝업. 이때 amount는 모를 수도 있다(null).
  async function openPause(app, amount, auto) {
    const now = Date.now(), last = lastOfKind(app.kind, now);
    const phrase = L.pickPhrase(app.kind, last && L.daysBetween(last.at, now), state.used);
    await save([{ store: "meta", put: { id: "used", value: { ...state.used, [phrase.id]: now } } }]);
    go("pause", { app, amount, phrase, now, auto });
  }

  async function detected({ pkg, name, game, amount }) {
    let app = state.apps.find((a) => a.pkg === pkg);
    if (!app || app.archived) {
      const known = PRESETS.find((p) => p[0] === pkg);
      app = { id: uid(), name: name.slice(0, 30), kind: known ? known[2] : game ? "game" : "shopping", limit: 0, price: 0, pkg, guard: true, ...app, archived: false };
      await save([{ store: "apps", put: app }]);
    }
    await openPause(app, amount, true);
  }

  // 폰에 깔린 앱 가운데 아는 결제 앱을 처음 한 번 목록에 넣는다.
  async function seedNative() {
    if (state.seeded) return;
    const phone = new Set(JSON.parse(native.installedApps()).map((a) => a.pkg));
    await save([
      ...PRESETS.filter(([pkg]) => phone.has(pkg)).map(([pkg, name, kind]) => ({ store: "apps", put: { id: pkg, pkg, name, kind, limit: 0, price: 0, guard: true } })),
      { store: "meta", put: { id: "seeded", value: true } },
    ]);
  }

  const forms = {
    async want(f) {
      await openPause(byId(state.apps, f.get("app")), Number(f.get("amount")), false);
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
      await save([{ store: "apps", put: { id: uid(), price: 0, createdAt: Date.now(), ...old, name, kind: f.get("kind"), limit: Number(f.get("limit")),
        ...(native ? { pkg: f.get("pkg"), guard: f.get("guard") === "on" } : {}) } }]);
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
    const b = e.target.closest("[data-act]"), m = e.target.closest(".mascot");
    if (view === "saved") return leaveSaved();
    if (m) { m.classList.remove("poke"); void m.getBoundingClientRect(); m.classList.add("poke"); buzz("tap"); }
    if (b) buzz("tap");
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
    if (e.target.id === "a-pkg" && e.target.value && !$("#a-name").value) $("#a-name").value = e.target.selectedOptions[0].text.slice(0, 30);
    if (view === "want" && e.target.name === "app") $("#amount").value = byId(state.apps, e.target.value).price || "";
  });
  window.addEventListener("popstate", () => { if (view !== "home") go("home"); });
  // 자정이 지난 뒤 돌아와도 날짜가 맞게 다시 그린다.
  // 자동 팝업은 다른 창에서 기록하므로 저장된 것도 다시 읽는다.
  document.addEventListener("visibilitychange", () => {
    // 적던 내용이 지워지지 않도록 입력 화면은 다시 그리지 않는다.
    if (!document.hidden) run(async () => { await load(); if (["home", "guard", "records", "week"].includes(view)) go(view, arg); });
  });

  async function load() {
    for (const s of ["apps", "payments", "pauses"]) state[s] = await DB.all(s);
    for (const m of await DB.all("meta")) state[m.id] = m.value;
  }

  async function start() {
    document.querySelectorAll("[data-icon]").forEach((el) => (el.outerHTML = Art.icon(el.dataset.icon)));
    await DB.open();
    await load();
    if (!state.startedAt) {
      const now = Date.now();
      await save([
        { store: "meta", put: { id: "startedAt", value: now } },
        ...(native ? [] : [
          { store: "apps", put: { id: "naver-webtoon", name: "네이버웹툰", kind: "webtoon", limit: 0, price: 1200 } },
          { store: "apps", put: { id: "my-game", name: "내 게임", kind: "game", limit: 0, price: 0 } },
          { store: "apps", put: { id: "baemin", name: "배달의민족", kind: "delivery", limit: 0, price: 0 } },
          { store: "apps", put: { id: "naver", name: "네이버", kind: "shopping", limit: 0, price: 0 } },
        ]),
      ]);
    }
    if (native) {
      await seedNative();
      syncTargets();
      const hit = JSON.parse(native.pending());
      if (hit) return detected(hit);
      if (!native.serviceEnabled() && !state.welcomed) {
        await save([{ store: "meta", put: { id: "welcomed", value: true } }]);
        return go("guard");
      }
    }
    go("home");
    if (navigator.storage && navigator.storage.persist) navigator.storage.persist().catch(() => {});
    if (!native && "serviceWorker" in navigator && location.protocol.startsWith("http")) navigator.serviceWorker.register("sw.js").catch(console.error);
  }
  start().catch((e) => {
    console.error(e);
    $("#view").innerHTML = "<h1>기록을 열지 못했어요</h1><p>비공개(시크릿) 창이라면 일반 창에서 열어 주세요.</p>";
  });
})();
