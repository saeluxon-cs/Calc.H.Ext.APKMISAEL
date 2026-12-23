package cl.apkmisael.calcextras

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit

enum class Kind { L, N, D, P }
enum class Mode { FOUR, CUSTOM }

data class Span(val start: LocalDateTime, val end: LocalDateTime) {
    init {
        require(start.minute == 0 && end.minute == 0 && start.second == 0 && end.second == 0 &&
            start.nano == 0 && end.nano == 0) { "Solo se permiten horas enteras." }
        require(end > start) { "El término debe ser posterior al inicio." }
    }
    val hours: Long get() = ChronoUnit.HOURS.between(start, end)
    fun overlaps(other: Span) = start < other.end && other.start < end
    fun contains(other: Span) = start <= other.start && end >= other.end
    fun clip(other: Span): Span? {
        val a = maxOf(start, other.start)
        val b = minOf(end, other.end)
        return if (a < b) Span(a,b) else null
    }
}

data class Segment(val kind: Kind, val span: Span, val comment: String = "")
data class Entry(val id: String, val span: Span, val segments: List<Segment>, val comment: String, val automatic: Boolean, val originMode: Mode=Mode.FOUR, val originRule: DayRule=DayRule()) {
    init {
        require(segments.isNotEmpty())
        require(segments.first().span.start == span.start && segments.last().span.end == span.end)
        require(segments.zipWithNext().all { (a,b) -> a.span.end == b.span.start }) { "Desglose discontinuo." }
    }
}
data class DayRule(val start: Int = 8, val end: Int = 17) {
    init { require(start in 0..23 && end in 1..23 && start < end) { "Horario D debe ser del mismo día." } }
}
data class Totals(val h125: Long = 0, val h150: Long = 0) {
    val total: Long get() = h125 + h150
    operator fun plus(other: Totals) = Totals(h125 + other.h125, h150 + other.h150)
}
data class Rates(val limit: Int = 40, val h125: Long? = null, val h150: Long? = null) {
    init { require(limit >= 0 && (h125 == null || h125 > 0) && (h150 == null || h150 > 0)) }
    fun payable(t: Totals) = Totals(minOf(t.h125,limit.toLong()),t.h150)
    fun balance(t: Totals) = limit.toLong() - t.h125
    fun amount125(t: Totals) = h125?.let { Math.multiplyExact(it,payable(t).h125) }
    fun amount150(t: Totals) = h150?.let { Math.multiplyExact(it,t.h150) }
    fun totalAmount(t: Totals): Long? = if(h125 != null && h150 != null) Math.addExact(amount125(t)!!,amount150(t)!!) else null
}

class LaborCalendar(private val holidays: Set<LocalDate>) {
    fun holiday(d: LocalDate) = d in holidays
    fun working(d: LocalDate) = d.dayOfWeek != DayOfWeek.SATURDAY && d.dayOfWeek != DayOfWeek.SUNDAY && !holiday(d)
}

object Engine {
    private fun at(d: LocalDate, h: Int) = d.atStartOfDay().plusHours(h.toLong())
    fun preset(day: LocalDate, kind: Kind, cal: LaborCalendar, rule: DayRule): Span = when(kind) {
        Kind.L -> Span(at(day,if(cal.working(day)) 8 else 9),at(day,20))
        Kind.N -> Span(at(day,20),at(day.plusDays(1),if(cal.working(day.plusDays(1))) 8 else 9))
        Kind.D -> {
            require(cal.working(day)) { "D no está disponible en días no hábiles." }
            Span(at(day,rule.start),at(day,rule.end))
        }
        Kind.P -> error("P requiere un intervalo personalizado.")
    }
    fun conflict(span: Span, entries: List<Entry>, exceptId: String? = null) =
        entries.any { it.id != exceptId && span.overlaps(it.span) }

    // Busca primero L y N completos. Luego D completos que no colisionen.
    // Todo intervalo restante se registra como P; la partición no altera horas.
    fun recognize(span: Span, cal: LaborCalendar, rule: DayRule, mode: Mode): List<Segment> {
        if(mode == Mode.CUSTOM) return listOf(Segment(Kind.P,span))
        val complete = mutableListOf<Segment>()
        var d = span.start.toLocalDate().minusDays(1)
        while(d <= span.end.toLocalDate()) {
            for(k in listOf(Kind.L,Kind.N)) {
                val s = preset(d,k,cal,rule)
                if(span.contains(s) && complete.none { it.span.overlaps(s) }) complete.add(Segment(k,s))
            }
            d=d.plusDays(1)
        }
        d=span.start.toLocalDate()
        while(d <= span.end.toLocalDate()) {
            if(cal.working(d)) {
                val s=preset(d,Kind.D,cal,rule)
                if(span.contains(s) && complete.none { it.span.overlaps(s) }) complete.add(Segment(Kind.D,s))
            }
            d=d.plusDays(1)
        }
        val result=mutableListOf<Segment>()
        var cursor=span.start
        for(s in complete.sortedBy { it.span.start }) {
            if(cursor<s.span.start) result.add(Segment(Kind.P,Span(cursor,s.span.start)))
            result.add(s)
            cursor=s.span.end
        }
        if(cursor<span.end) result.add(Segment(Kind.P,Span(cursor,span.end)))
        check(result.sumOf { it.span.hours } == span.hours)
        return result
    }
    fun monthSpan(month: YearMonth) = Span(month.atDay(1).atStartOfDay(),month.plusMonths(1).atDay(1).atStartOfDay())
    fun classify(span: Span, cal: LaborCalendar): Totals {
        var d=span.start.toLocalDate()
        var x=0L
        while(d.atStartOfDay()<span.end) {
            if(cal.working(d)) x += span.clip(Span(at(d,7),at(d,21)))?.hours ?: 0
            d=d.plusDays(1)
        }
        return Totals(x,span.hours-x)
    }
    fun monthly(entries: List<Entry>, month: YearMonth, cal: LaborCalendar): Totals {
        val bound=monthSpan(month)
        return entries.fold(Totals()) { t,e -> t+(e.span.clip(bound)?.let { classify(it,cal) } ?: Totals()) }
    }
    fun months(span: Span): List<YearMonth> {
        var m=YearMonth.from(span.start)
        val out=mutableListOf<YearMonth>()
        while(m.atDay(1).atStartOfDay()<span.end) { out.add(m);m=m.plusMonths(1) }
        return out
    }
}
