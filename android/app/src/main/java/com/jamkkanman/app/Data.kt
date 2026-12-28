package com.jamkkanman.app

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import java.util.UUID

enum class Kind(val label: String, val item: String) {
    WEBTOON("웹툰", "쿠키"), GAME("게임", "결제"), DELIVERY("배달", "주문"), SHOPPING("쇼핑", "결제");
    val key get() = name.lowercase()
}
enum class Status(val label: String) { NORMAL("정상"), PENDING("확인 필요"), CANCELED("취소"), REFUNDED("환불") }
enum class Feeling { GOOD, REGRET }
enum class Result { STOP, PASS }

fun newId(): String = UUID.randomUUID().toString()

/** 결제하는 앱. [guard]가 false면 자동 팝업을 띄우지 않는다. */
@Entity(tableName = "apps")
data class PayApp(
    @PrimaryKey val id: String, val name: String, val kind: Kind, val monthLimit: Long = 0, val price: Long = 0,
    val pkg: String? = null, val guard: Boolean = true, val archived: Boolean = false,
)

/** [amount]가 0이면 화면에서 금액을 못 읽은 것이다. */
@Entity(tableName = "payments")
data class Payment(
    @PrimaryKey val id: String, val at: Long, val amount: Long, val appId: String, val appName: String, val kind: Kind,
    val status: Status = Status.NORMAL, val feeling: Feeling? = null, val pauseId: String? = null,
)

@Entity(tableName = "pauses")
data class Pause(@PrimaryKey val id: String, val at: Long, val appId: String, val phraseId: String, val amount: Long?, val result: Result)

@Entity(tableName = "phrase_uses")
data class PhraseUse(@PrimaryKey val id: String, val at: Long)

/** 시작한 날, 기준값처럼 숫자 하나로 된 설정. */
@Entity(tableName = "meta")
data class Meta(@PrimaryKey val key: String, val value: Long)

@Dao
interface PauseDao {
    @Query("SELECT * FROM apps ORDER BY rowid") fun apps(): Flow<List<PayApp>>
    @Query("SELECT * FROM payments ORDER BY at DESC") fun payments(): Flow<List<Payment>>
    @Query("SELECT * FROM pauses") fun pauses(): Flow<List<Pause>>
    @Query("SELECT * FROM phrase_uses") fun phraseUses(): Flow<List<PhraseUse>>
    @Query("SELECT * FROM meta") fun meta(): Flow<List<Meta>>
    @Upsert suspend fun put(row: PayApp)
    @Upsert suspend fun put(row: Payment)
    @Upsert suspend fun put(row: Pause)
    @Upsert suspend fun put(row: PhraseUse)
    @Upsert suspend fun put(row: Meta)
    @Query("DELETE FROM payments WHERE id = :id") suspend fun deletePayment(id: String)
    @Query("UPDATE pauses SET result = 'STOP' WHERE id = :id") suspend fun markStopped(id: String)
}

@Database(entities = [PayApp::class, Payment::class, Pause::class, PhraseUse::class, Meta::class], version = 1)
abstract class PauseDb : RoomDatabase() { abstract fun dao(): PauseDao }

data class AppState(
    val apps: List<PayApp>, val payments: List<Payment>, val pauses: List<Pause>,
    val used: Map<String, Long>, val meta: Map<String, Long>,
) {
    val active get() = apps.filter { !it.archived }
    val startedAt get() = meta["startedAt"] ?: System.currentTimeMillis()
    val baseline get() = meta.filterKeys { it.endsWith("Count") || it.endsWith("Amount") }
}

/** 결제 전 팝업 한 번에 필요한 것. */
data class Ask(val app: PayApp, val amount: Long?, val phraseId: String, val phrase: String, val now: Long)

/** 모든 기록은 폰 안의 데이터베이스에만 있다. */
class Repo private constructor(context: Context) {
    private val db = Room.databaseBuilder(context, PauseDb::class.java, "pause.db").build()
    private val dao = db.dao()

    val state: Flow<AppState> = combine(dao.apps(), dao.payments(), dao.pauses(), dao.phraseUses(), dao.meta()) { a, p, s, u, m ->
        AppState(a, p, s, u.associate { it.id to it.at }, m.associate { it.key to it.value })
    }
    val apps get() = dao.apps()

    suspend fun put(app: PayApp) = dao.put(app)
    suspend fun put(p: Payment) = dao.put(p)
    suspend fun putMeta(values: Map<String, Long>) = db.withTransaction { values.forEach { (k, v) -> dao.put(Meta(k, v)) } }
    suspend fun deletePayment(id: String) = dao.deletePayment(id)

    /** 처음 켰을 때 시작한 날을 적고, 폰에 깔린 아는 결제 앱을 목록에 넣는다. */
    suspend fun firstRun(installed: Set<String>) = db.withTransaction {
        if (dao.meta().first().any { it.key == "startedAt" }) return@withTransaction
        dao.put(Meta("startedAt", System.currentTimeMillis()))
        KNOWN.filter { it.key in installed }.forEach { (pkg, v) -> dao.put(PayApp(pkg, v.first, v.second, pkg = pkg)) }
    }

    /** 자동 팝업이 뜬 앱을 찾고, 처음 보는 앱이면 목록에 넣는다. */
    suspend fun find(d: Store.Detected): PayApp = db.withTransaction {
        val old = dao.apps().first().firstOrNull { it.pkg == d.pkg }
        if (old != null && !old.archived) return@withTransaction old
        val kind = KNOWN[d.pkg]?.second ?: if (d.game) Kind.GAME else Kind.SHOPPING
        (old?.copy(archived = false) ?: PayApp(newId(), d.name.take(30), kind, pkg = d.pkg)).also { dao.put(it) }
    }

    suspend fun ask(app: PayApp, amount: Long?): Ask {
        val s = state.first()
        val now = System.currentTimeMillis()
        val days = Logic.last(s.payments, now, app.kind)?.let { Logic.daysBetween(it.at, now) }
        val (id, text) = Logic.pickPhrase(app.kind, days, s.used)
        dao.put(PhraseUse(id, now))
        return Ask(app, amount, id, text, now)
    }

    suspend fun quit(a: Ask) = dao.put(Pause(newId(), System.currentTimeMillis(), a.app.id, a.phraseId, a.amount, Result.STOP))

    /** 실제로 샀는지는 나중에 묻는다. 답하기 전에는 합계에 넣지 않는다. */
    suspend fun buy(a: Ask): String = db.withTransaction {
        val now = System.currentTimeMillis()
        val pause = Pause(newId(), now, a.app.id, a.phraseId, a.amount, Result.PASS)
        val p = Payment(newId(), now, a.amount ?: 0, a.app.id, a.app.name, a.app.kind, Status.PENDING, pauseId = pause.id)
        dao.put(pause)
        dao.put(p)
        if (a.amount != null) dao.put(a.app.copy(price = a.amount))
        p.id
    }

    /** 통과했지만 결국 안 샀으면 그만둔 것으로 센다. */
    suspend fun notBought(p: Payment) = db.withTransaction {
        dao.deletePayment(p.id)
        p.pauseId?.let { dao.markStopped(it) }
    }

    /** 지금 기록에 합친다. 같은 기록은 파일의 것으로 바뀐다. */
    suspend fun merge(b: Backup) = db.withTransaction {
        val mine = dao.apps().first().filter { it.pkg != null }.associateBy { it.pkg }
        b.apps.forEach { a -> dao.put(mine[a.pkg]?.let { a.copy(id = it.id) } ?: a) }
        val ids = b.apps.mapNotNull { a -> mine[a.pkg]?.let { a.id to it.id } }.toMap()
        b.payments.forEach { dao.put(it.copy(appId = ids[it.appId] ?: it.appId)) }
        b.pauses.forEach { dao.put(it.copy(appId = ids[it.appId] ?: it.appId)) }
        b.baseline.forEach { (k, v) -> dao.put(Meta(k, v)) }
        val started = dao.meta().first().firstOrNull { it.key == "startedAt" }?.value ?: Long.MAX_VALUE
        dao.put(Meta("startedAt", minOf(started, b.startedAt)))
    }

    companion object {
        @Volatile private var instance: Repo? = null
        fun get(c: Context): Repo = instance ?: synchronized(this) { instance ?: Repo(c.applicationContext).also { instance = it } }

        val KNOWN = mapOf(
            "com.nhn.android.webtoon" to ("네이버웹툰" to Kind.WEBTOON), "com.kakao.page" to ("카카오페이지" to Kind.WEBTOON),
            "net.daum.android.webtoon" to ("카카오웹툰" to Kind.WEBTOON), "com.sampleapp" to ("배달의민족" to Kind.DELIVERY),
            "com.coupang.mobile.eats" to ("쿠팡이츠" to Kind.DELIVERY), "com.fineapp.yogiyo" to ("요기요" to Kind.DELIVERY),
            "com.nhn.android.search" to ("네이버" to Kind.SHOPPING), "com.coupang.mobile" to ("쿠팡" to Kind.SHOPPING),
            "com.android.vending" to ("구글플레이" to Kind.GAME),
        )
    }
}
