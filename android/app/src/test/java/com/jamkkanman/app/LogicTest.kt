package com.jamkkanman.app

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class LogicTest {
    private fun at(m: Int, d: Int, h: Int = 12) = LocalDateTime.of(2026, m, d, h, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun pay(t: Long, amount: Long = 1200, status: Status = Status.NORMAL, feeling: Feeling? = null, kind: Kind = Kind.WEBTOON) =
        Payment("p$t", t, amount, "a", "A", kind, status, feeling)

    @Test fun daysCountFromMidnight() {
        assertEquals(1, Logic.daysBetween(at(12, 27, 23), at(12, 28, 1)))
        assertEquals(0, Logic.daysBetween(at(12, 28, 1), at(12, 28, 23)))
    }

    @Test fun gapsFromThePlan() {
        assertEquals(listOf(Gap.FIRST, Gap.TODAY, Gap.NEAR, Gap.NEAR, Gap.MID, Gap.MID, Gap.LONG), listOf(null, 0, 1, 3, 4, 7, 8).map(Logic::gap))
        assertEquals("결제한 지 2일밖에 안 지났어요.", Logic.pickPhrase(Kind.WEBTOON, 2, emptyMap()).second)
    }

    @Test fun everyKindHasPhrases() {
        for (k in Kind.entries) for (n in listOf(null, 0, 2, 5, 9)) {
            val t = Logic.pickPhrase(k, n, emptyMap()).second
            assertFalse(t, t.isEmpty() || "{n}" in t || "null" in t)
        }
        assertEquals(PHRASES.size, PHRASES.map { it.id }.toSet().size)
    }

    @Test fun phrasesRotate() {
        val used = HashMap<String, Long>()
        val seen = (1L..4L).map { i -> Logic.pickPhrase(Kind.GAME, 2, used).first.also { used[it] = i } }
        assertEquals(3, seen.take(3).toSet().size)
        assertEquals(seen[0], seen[3])
    }

    @Test fun monthSkipsRefundedPendingAndOtherMonths() {
        val rows = listOf(pay(at(12, 1, 0)), pay(at(12, 5), 5000, Status.REFUNDED), pay(at(12, 6), 5000, Status.PENDING), pay(at(11, 30, 23), 9000))
        assertEquals(1200, Logic.month(rows, at(12, 28)).sumOf { it.amount })
        assertEquals(at(12, 1, 0), Logic.last(rows, at(12, 28))!!.at)
        assertNull(Logic.last(rows, at(12, 28), Kind.GAME))
    }

    @Test fun daysBeforeStartAreNotFree() {
        val days = Logic.monthDays(listOf(pay(at(12, 12))), at(12, 14), at(12, 10))
        fun n(s: DayState) = days.count { it == s }
        assertEquals(listOf(9, 4, 1, 17), listOf(n(DayState.UNKNOWN), n(DayState.FREE), n(DayState.BOUGHT), n(DayState.FUTURE)))
    }

    @Test fun weekStartsOnMondayAndCrossesTheYear() {
        assertEquals(LocalDate.of(2026, 12, 21), Logic.week(emptyList(), emptyList(), at(12, 27)).from)
        assertEquals(LocalDate.of(2027, 1, 4), Logic.week(emptyList(), emptyList(), at(12, 28), 1).from)
    }

    @Test fun weekSummary() {
        val rows = listOf(pay(at(12, 28), 1000, feeling = Feeling.REGRET), pay(at(12, 29), 2000, feeling = Feeling.GOOD), pay(at(12, 27), 500))
        val pauses = listOf(Pause("1", at(12, 28), "a", "", null, Result.STOP), Pause("2", at(12, 28), "a", "", null, Result.PASS))
        val w = Logic.week(rows, pauses, at(12, 30))
        assertEquals(listOf(2, 3000L, 1, .5f, .5f), listOf(w.count, w.amount, w.stopped, w.stopRate, w.regretRate))
        assertNull(Logic.week(rows, pauses, at(12, 30), -1).stopRate)
    }

    @Test fun ratesWithMissingKinds() {
        assertEquals(Rates(1000.0, 1.0, 3000 / 13.0), Logic.rates(mapOf("webtoonCount" to 13L, "webtoonAmount" to 3000L)))
        assertNull(Logic.rates(emptyMap()))
    }

    @Test fun backupRoundTrip() {
        val b = Backup(listOf(PayApp("x", "배민", Kind.DELIVERY, 30000, 100, "com.sampleapp", false)), listOf(pay(5, feeling = Feeling.GOOD)),
            listOf(Pause("1", 3, "x", "d-near-1", null, Result.STOP)), mapOf("gameCount" to 3L), 1)
        val r = Backup.parse(b.text())!!
        assertEquals(listOf(b.apps, b.payments, b.pauses, b.baseline, b.startedAt), listOf(r.apps, r.payments, r.pauses, r.baseline, r.startedAt))
    }

    @Test fun readsWebAppFileAndRejectsOthers() {
        val web = """{"format":"pause-app","version":1,"startedAt":1,"baseline":null,"pauses":[],
            "apps":[{"id":"naver","name":"네이버","kind":"shopping","limit":0,"price":0}],
            "payments":[{"id":"p","at":5,"amount":1200,"appId":"naver","appName":"네이버","kind":"shopping","source":"manual","status":"normal","feeling":null}]}"""
        assertEquals(1200L, Backup.parse(web)!!.payments.single().amount)
        for (bad in listOf("", "{}", web.replace(":1200", ":\"1200\""), web.replace(":1200", ":-1"), web.replace("normal", "x"))) assertNull(Backup.parse(bad))
    }
}
