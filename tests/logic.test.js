const test = require("node:test"), assert = require("node:assert");
const L = require("../logic.js");
const at = (m, d, h = 12) => new Date(2026, m - 1, d, h).getTime();
const pay = (t, amount = 1200, x = {}) => ({ id: "p" + t, at: t, amount, appId: "a", appName: "A", kind: "webtoon", status: "normal", ...x });

test("날짜는 24시간이 아니라 자정을 기준으로 센다", () => {
  assert.equal(L.daysBetween(at(12, 27, 23), at(12, 28, 1)), 1);
  assert.equal(L.daysBetween(at(12, 28, 1), at(12, 28, 23)), 0);
});
test("계획서 표의 경계와 문구", () => {
  assert.deepEqual([null, 0, 1, 3, 4, 7, 8].map(L.bucket), ["first", "today", "near", "near", "mid", "mid", "long"]);
  assert.equal(L.pickPhrase("webtoon", 2, {}).text, "결제한 지 2일밖에 안 지났어요.");
  assert.equal(L.pickPhrase("webtoon", 9, {}).text, "9일이나 참았어요. 기록 깨기 아깝지 않아요?");
});
test("문구는 다 돌기 전에 반복되지 않는다", () => {
  const used = {}, seen = [];
  for (let i = 1; i <= 4; i++) { const p = L.pickPhrase("game", 2, used); used[p.id] = i; seen.push(p.id); }
  assert.equal(new Set(seen.slice(0, 3)).size, 3);
  assert.equal(seen[3], seen[0]);
});
test("취소·환불·확인 필요와 지난달은 이번 달 합계에서 빠진다", () => {
  const rows = [pay(at(12, 1, 0)), pay(at(12, 5), 5000, { status: "refunded" }), pay(at(12, 6), 5000, { status: "pending" }), pay(at(11, 30, 23), 9000)];
  assert.equal(L.sum(L.monthPayments(rows, at(12, 28))), 1200);
  assert.equal(L.lastPayment(rows, at(12, 28)).at, at(12, 1, 0));
});
test("기록을 시작하기 전 날은 안 산 날로 세지 않는다", () => {
  const days = L.monthDays([pay(at(12, 12))], at(12, 14), at(12, 10));
  const n = (s) => days.filter((d) => d.state === s).length;
  assert.deepEqual([n("unknown"), n("free"), n("bought"), n("future")], [9, 4, 1, 17]);
});
test("한 주는 월요일에 시작하고 연말을 넘긴다", () => {
  assert.equal(L.startOfWeek(at(12, 27)), at(12, 21, 0));
  assert.equal(L.startOfWeek(at(12, 28)), at(12, 28, 0));
  assert.equal(L.startOfWeek(at(12, 28), 1), new Date(2027, 0, 4).getTime());
});
test("주간 요약", () => {
  const rows = [pay(at(12, 28), 1000, { feeling: "regret" }), pay(at(12, 29), 2000, { feeling: "good" }), pay(at(12, 27), 500)];
  const pauses = [{ at: at(12, 28), result: "stop" }, { at: at(12, 28), result: "pass" }];
  const w = L.weekSummary(rows, pauses, at(12, 30));
  assert.deepEqual([w.count, w.amount, w.stopped, w.stopRate, w.regretRate], [2, 3000, 1, 0.5, 0.5]);
  assert.equal(L.weekSummary(rows, pauses, at(12, 30), -1).stopRate, null);
});
test("종류마다 조건별 문구가 모두 있고 id는 겹치지 않는다", () => {
  for (const kind of Object.keys(L.KINDS)) for (const n of [null, 0, 2, 5, 9]) {
    const { text } = L.pickPhrase(kind, n, {});
    assert.ok(text && !/\{n\}|null/.test(text), kind + n + text);
  }
  assert.equal(new Set(L.PHRASES.map((p) => p.id)).size, L.PHRASES.length);
});
test("예전 기준값에 배달·쇼핑이 없어도 계산된다", () => {
  assert.deepEqual(L.baselineRates({ webtoonCount: 13, webtoonAmount: 3000, gameCount: 0, gameAmount: 0 }), { monthAmount: 1000, weekCount: 1, weekAmount: 3000 / 13 });
});
test("잘못된 백업 파일은 거른다", () => {
  const good = { format: "pause-app", version: 1, apps: [], payments: [pay(1)], pauses: [], baseline: null, startedAt: 1 };
  assert.equal(L.validBackup(good), true);
  for (const bad of [null, {}, { ...good, payments: [{ ...pay(1), amount: "1200" }] }, { ...good, payments: [null] }]) assert.equal(L.validBackup(bad), false);
});
