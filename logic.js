// 날짜·금액 계산과 문구 고르기. 화면이나 저장소를 건드리지 않는다.
(function (root) {
  const DAY = 86400000;
  const PHRASES = [
    { id: "w-today-1", kind: "webtoon", when: "today", text: "오늘 벌써 샀어요." },
    { id: "w-today-2", kind: "webtoon", when: "today", text: "오늘 또 사려고요? 내일 봐도 그대로 있어요." },
    { id: "w-today-3", kind: "webtoon", when: "today", text: "아까 산 건 다 봤어요?" },
    { id: "w-near-1", kind: "webtoon", when: "near", text: "결제한 지 {n}일밖에 안 지났어요." },
    { id: "w-near-2", kind: "webtoon", when: "near", text: "{n}일 전에도 샀어요. 무료로 풀릴 때까지 기다려 볼까요?" },
    { id: "w-near-3", kind: "webtoon", when: "near", text: "{n}일 만이에요. 다음 화는 도망가지 않아요." },
    { id: "w-mid-1", kind: "webtoon", when: "mid", text: "{n}일 만이에요. 꽤 참았네요." },
    { id: "w-mid-2", kind: "webtoon", when: "mid", text: "{n}일 동안 안 샀어요. 하루만 더 가 볼까요?" },
    { id: "w-mid-3", kind: "webtoon", when: "mid", text: "벌써 {n}일째예요. 일주일을 넘겨 볼까요?" },
    { id: "w-long-1", kind: "webtoon", when: "long", text: "{n}일이나 참았어요. 기록 깨기 아깝지 않아요?" },
    { id: "w-long-2", kind: "webtoon", when: "long", text: "{n}일 동안 안 사고도 잘 지냈어요." },
    { id: "w-long-3", kind: "webtoon", when: "long", text: "{n}일 만이에요. 정말 보고 싶은 화인가요?" },
    { id: "g-today-1", kind: "game", when: "today", text: "오늘 벌써 샀어요. 천장이 부르던가요?" },
    { id: "g-today-2", kind: "game", when: "today", text: "아까 그게 마지막 아니었어요?" },
    { id: "g-today-3", kind: "game", when: "today", text: "오늘 또 뽑아요? 확률은 그대로예요." },
    { id: "g-near-1", kind: "game", when: "near", text: "지난번에도 마지막이라고 했잖아요." },
    { id: "g-near-2", kind: "game", when: "near", text: "{n}일 전의 나도 이번엔 나온다고 했어요." },
    { id: "g-near-3", kind: "game", when: "near", text: "결제한 지 {n}일이에요. 픽업은 또 와요." },
    { id: "g-mid-1", kind: "game", when: "mid", text: "{n}일 참았는데 하필 오늘 뽑아요?" },
    { id: "g-mid-2", kind: "game", when: "mid", text: "{n}일 만이에요. 무료 재화는 다 썼어요?" },
    { id: "g-mid-3", kind: "game", when: "mid", text: "{n}일이나 버텼네요. 다음 픽업이 더 예쁠지도 몰라요." },
    { id: "g-long-1", kind: "game", when: "long", text: "{n}일이나 참았어요. 이 캐릭터가 그 정도예요?" },
    { id: "g-long-2", kind: "game", when: "long", text: "{n}일 기록을 확률에 걸어 볼 거예요?" },
    { id: "g-long-3", kind: "game", when: "long", text: "{n}일 만이에요. 없어도 잘 깨고 있었잖아요." },
    { id: "f-1", kind: "any", when: "first", text: "첫 기록이에요. 지금 꼭 필요한가요?" },
    { id: "f-2", kind: "any", when: "first", text: "사기 전에 10초만 생각해 봐요." },
  ];

  const startOfDay = (t) => { const d = new Date(t); d.setHours(0, 0, 0, 0); return d.getTime(); };
  // 서머타임이 있는 지역에서도 맞도록 반올림한다.
  const daysBetween = (a, b) => Math.round((startOfDay(b) - startOfDay(a)) / DAY);
  const startOfMonth = (t) => { const d = new Date(t); return new Date(d.getFullYear(), d.getMonth(), 1).getTime(); };
  // 한 주는 월요일에 시작한다.
  const startOfWeek = (t, offset = 0) => {
    const d = new Date(t);
    return new Date(d.getFullYear(), d.getMonth(), d.getDate() - ((d.getDay() + 6) % 7) + offset * 7).getTime();
  };

  const counted = (payments) => payments.filter((p) => p.status === "normal");
  const sum = (payments) => payments.reduce((s, p) => s + p.amount, 0);
  const between = (rows, from, to) => rows.filter((r) => r.at >= from && r.at < to);

  function lastPayment(payments, now) {
    return counted(payments).filter((p) => p.at <= now).reduce((a, b) => (!a || b.at > a.at ? b : a), null);
  }

  function monthPayments(payments, now) {
    const d = new Date(now);
    return between(counted(payments), startOfMonth(now), new Date(d.getFullYear(), d.getMonth() + 1, 1).getTime());
  }

  // 날마다 bought / free / unknown(기록 시작 전) / future 가운데 하나.
  function monthDays(payments, now, startedAt) {
    const month = monthPayments(payments, now);
    const bought = new Set(month.map((p) => new Date(p.at).getDate()));
    const began = startOfDay(Math.min(startedAt, ...counted(payments).map((p) => p.at)));
    const d = new Date(now);
    const total = new Date(d.getFullYear(), d.getMonth() + 1, 0).getDate();
    return Array.from({ length: total }, (_, i) => {
      const t = new Date(d.getFullYear(), d.getMonth(), i + 1).getTime();
      let state = "free";
      if (bought.has(i + 1)) state = "bought";
      else if (t > now) state = "future";
      else if (t < began) state = "unknown";
      return { day: i + 1, state };
    });
  }

  function bucket(days) {
    if (days === null) return "first";
    if (days <= 0) return "today";
    if (days <= 3) return "near";
    if (days <= 7) return "mid";
    return "long";
  }

  // 조건에 맞는 문구 가운데 가장 오래전에 쓴 것을 고른다.
  function pickPhrase(kind, days, used) {
    const when = bucket(days);
    const list = PHRASES.filter((p) => p.when === when && (p.kind === kind || p.kind === "any"));
    const best = list.reduce((a, b) => ((used[b.id] || 0) < (used[a.id] || 0) ? b : a));
    return { id: best.id, text: best.text.replace("{n}", days) };
  }

  function weekSummary(payments, pauses, now, offset = 0) {
    const from = startOfWeek(now, offset), to = startOfWeek(now, offset + 1);
    const bought = between(counted(payments), from, to);
    const stops = between(pauses, from, to);
    const rated = bought.filter((p) => p.feeling);
    const stopped = stops.filter((p) => p.result === "stop").length;
    return {
      from, to, count: bought.length, amount: sum(bought), stopped, pauses: stops.length,
      stopRate: stops.length ? stopped / stops.length : null,
      regretRate: rated.length ? rated.filter((p) => p.feeling === "regret").length / rated.length : null,
    };
  }

  // 0단계 기준값: 지난 3개월(약 13주)의 횟수와 금액.
  function baselineRates(b) {
    if (!b) return null;
    const count = b.webtoonCount + b.gameCount, amount = b.webtoonAmount + b.gameAmount;
    return count || amount ? { monthAmount: amount / 3, weekCount: count / 13, weekAmount: amount / 13 } : null;
  }

  const isNum = (n) => typeof n === "number" && Number.isFinite(n) && n >= 0;
  const isStr = (s) => typeof s === "string" && s.length > 0;
  const isKind = (k) => k === "webtoon" || k === "game";
  function validBackup(d) {
    const rows = (list, ok) => Array.isArray(list) && list.every((r) => r && typeof r === "object" && isStr(r.id) && ok(r));
    const b = d && d.baseline;
    return Boolean(d) && d.format === "pause-app" && d.version === 1 &&
      rows(d.apps, (a) => isStr(a.name) && isKind(a.kind) && isNum(a.limit) && isNum(a.price)) &&
      rows(d.payments, (p) => isNum(p.at) && isNum(p.amount) && isStr(p.appId) && isStr(p.appName) && isKind(p.kind) &&
        ["normal", "pending", "canceled", "refunded"].includes(p.status)) &&
      rows(d.pauses, (p) => isNum(p.at) && isStr(p.appId) && ["stop", "pass"].includes(p.result)) &&
      (b == null || ["webtoonCount", "webtoonAmount", "gameCount", "gameAmount"].every((k) => isNum(b[k]))) &&
      isNum(d.startedAt);
  }

  const api = { PHRASES, startOfDay, startOfWeek, daysBetween, sum, lastPayment, monthPayments, monthDays, bucket, pickPhrase, weekSummary, baselineRates, validBackup };
  if (typeof module !== "undefined") module.exports = api;
  else root.Logic = api;
})(typeof self !== "undefined" ? self : this);
