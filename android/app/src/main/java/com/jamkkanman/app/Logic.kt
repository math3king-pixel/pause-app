package com.jamkkanman.app

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

enum class DayState(val label: String) { BOUGHT("산 날"), FREE("안 산 날"), UNKNOWN("기록 전"), FUTURE("아직") }

data class Week(
    val from: LocalDate, val to: LocalDate, val count: Int, val amount: Long,
    val stopped: Int, val stopRate: Float?, val regretRate: Float?,
)

data class Rates(val monthAmount: Double, val weekCount: Double, val weekAmount: Double)

/** 날짜와 금액 계산. 안드로이드 기능을 쓰지 않아 PC에서 테스트할 수 있다. */
object Logic {
    fun day(at: Long): LocalDate = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()

    /** 24시간이 아니라 자정을 기준으로 센다. */
    fun daysBetween(a: Long, b: Long): Int = ChronoUnit.DAYS.between(day(a), day(b)).toInt()

    private fun counted(p: List<Payment>) = p.filter { it.status == Status.NORMAL }

    fun last(payments: List<Payment>, now: Long, kind: Kind? = null): Payment? =
        counted(payments).filter { it.at <= now && (kind == null || it.kind == kind) }.maxByOrNull { it.at }

    fun month(payments: List<Payment>, now: Long): List<Payment> {
        val m = YearMonth.from(day(now))
        return counted(payments).filter { YearMonth.from(day(it.at)) == m }
    }

    fun monthDays(payments: List<Payment>, now: Long, startedAt: Long): List<DayState> {
        val today = day(now)
        val bought = month(payments, now).mapTo(HashSet()) { day(it.at) }
        val began = day(minOf(startedAt, counted(payments).minOfOrNull { it.at } ?: startedAt))
        return (1..today.lengthOfMonth()).map {
            val d = today.withDayOfMonth(it)
            when {
                d in bought -> DayState.BOUGHT
                d > today -> DayState.FUTURE
                d < began -> DayState.UNKNOWN
                else -> DayState.FREE
            }
        }
    }

    fun gap(days: Int?): Gap = when {
        days == null -> Gap.FIRST
        days <= 0 -> Gap.TODAY
        days <= 3 -> Gap.NEAR
        days <= 7 -> Gap.MID
        else -> Gap.LONG
    }

    /** 조건에 맞는 문구 가운데 가장 오래전에 쓴 것. */
    fun pickPhrase(kind: Kind, days: Int?, used: Map<String, Long>): Pair<String, String> {
        val g = gap(days)
        val p = PHRASES.filter { it.gap == g && (it.kind == null || it.kind == kind) }.minBy { used[it.id] ?: 0 }
        return p.id to p.text.replace("{n}", days.toString())
    }

    /** 한 주는 월요일에 시작한다. */
    fun week(payments: List<Payment>, pauses: List<Pause>, now: Long, offset: Int = 0): Week {
        val from = day(now).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(offset.toLong())
        val to = from.plusDays(6)
        val bought = counted(payments).filter { day(it.at) in from..to }
        val stops = pauses.filter { day(it.at) in from..to }
        val rated = bought.filter { it.feeling != null }
        val stopped = stops.count { it.result == Result.STOP }
        return Week(
            from, to, bought.size, bought.sumOf { it.amount }, stopped,
            if (stops.isEmpty()) null else stopped.toFloat() / stops.size,
            if (rated.isEmpty()) null else rated.count { it.feeling == Feeling.REGRET }.toFloat() / rated.size,
        )
    }

    /** 기준값: 지난 3개월(약 13주)의 횟수와 금액. */
    fun rates(b: Map<String, Long>): Rates? {
        val count = Kind.entries.sumOf { b[it.key + "Count"] ?: 0 }
        val amount = Kind.entries.sumOf { b[it.key + "Amount"] ?: 0 }
        return if (count == 0L && amount == 0L) null else Rates(amount / 3.0, count / 13.0, amount / 13.0)
    }
}
