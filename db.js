// 모든 기록은 이 브라우저의 IndexedDB에만 저장한다.
(function (root) {
  const STORES = ["apps", "payments", "pauses", "meta"];
  let db;
  const open = () => new Promise((ok, fail) => {
    const r = indexedDB.open("pause-app", 1);
    r.onupgradeneeded = () => STORES.forEach((s) => r.result.createObjectStore(s, { keyPath: "id" }));
    r.onsuccess = () => { db = r.result; db.onversionchange = () => db.close(); ok(); };
    r.onerror = () => fail(r.error);
  });
  const all = (store) => new Promise((ok, fail) => {
    const r = db.transaction(store).objectStore(store).getAll();
    r.onsuccess = () => ok(r.result);
    r.onerror = () => fail(r.error);
  });
  // ops: [{ store, put: 객체 } 또는 { store, del: id }]. 한 묶음이 모두 저장되거나 모두 취소된다.
  const write = (ops) => new Promise((ok, fail) => {
    const tx = db.transaction([...new Set(ops.map((o) => o.store))], "readwrite");
    ops.forEach((o) => (o.put ? tx.objectStore(o.store).put(o.put) : tx.objectStore(o.store).delete(o.del)));
    tx.oncomplete = () => ok();
    tx.onerror = tx.onabort = () => fail(tx.error);
  });
  root.DB = { open, all, write };
})(self);
