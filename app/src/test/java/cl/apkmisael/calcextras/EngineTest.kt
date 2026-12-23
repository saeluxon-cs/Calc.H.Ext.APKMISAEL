package cl.apkmisael.calcextras

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import kotlin.random.Random

class EngineTest {
    private val cal=LaborCalendar(setOf(LocalDate.parse("2026-12-08"),LocalDate.parse("2026-12-25"),LocalDate.parse("2027-01-01")))
    private val day=DayRule()
    private fun dt(s:String)=LocalDateTime.parse(s)
    private fun span(a:String,b:String)=Span(dt(a),dt(b))
    private fun preset(d:String,k:Kind)=Engine.preset(LocalDate.parse(d),k,cal,day)
    private fun result(s:Span,x:Long,y:Long){assertEquals(Totals(x,y),Engine.classify(s,cal));assertEquals(s.hours,x+y)}
    private fun entry(s:Span)=Entry("test",s,listOf(Segment(Kind.P,s)),"",false)
    @Test fun largoHabil()=result(preset("2026-12-22",Kind.L),12,0)
    @Test fun largoSabado()=result(preset("2026-12-05",Kind.L),0,11)
    @Test fun largoFestivo()=result(preset("2026-12-25",Kind.L),0,11)
    @Test fun nocheHabil()=result(preset("2026-12-22",Kind.N),2,10)
    @Test fun viernesSabado()=result(preset("2026-12-04",Kind.N),1,12)
    @Test fun domingoLunes()=result(preset("2026-12-06",Kind.N),1,11)
    @Test fun sabadoDomingo()=result(preset("2026-12-05",Kind.N),0,13)
    @Test fun nocheAntesDeFestivo()=result(preset("2026-12-24",Kind.N),1,12)
    @Test fun nocheFestivoAHabil()=result(preset("2026-12-08",Kind.N),1,11)
    @Test fun diurnoHabil()=result(preset("2026-12-22",Kind.D),9,0)
    @Test(expected=IllegalArgumentException::class) fun diurnoFestivo() { preset("2026-12-25",Kind.D) }
    @Test(expected=IllegalArgumentException::class) fun diurnoFinDeSemana() { preset("2026-12-05",Kind.D) }
    @Test(expected=IllegalArgumentException::class) fun noFracciones() { span("2026-12-22T08:30","2026-12-22T10:00") }
    @Test(expected=IllegalArgumentException::class) fun noDuracionCero() { span("2026-12-22T08:00","2026-12-22T08:00") }
    @Test(expected=IllegalArgumentException::class) fun noDuracionNegativa() { span("2026-12-22T08:00","2026-12-22T07:00") }
    @Test fun reconocimientoNocheExtendida(){
        val s=span("2026-12-04T20:00","2026-12-05T12:00")
        val r=Engine.recognize(s,cal,day,Mode.FOUR)
        assertEquals(listOf(Kind.N,Kind.P),r.map{it.kind});assertEquals(listOf(13L,3L),r.map{it.span.hours});result(s,1,15)
    }
    @Test fun ingresoAnticipado(){
        val s=span("2026-12-22T14:00","2026-12-23T08:00")
        val r=Engine.recognize(s,cal,day,Mode.FOUR)
        assertEquals(listOf(Kind.P,Kind.N),r.map{it.kind});assertEquals(listOf(6L,12L),r.map{it.span.hours});result(s,8,10)
    }
    @Test fun nocheIncompletaNoSeInventa(){
        val s=span("2026-07-10T14:00","2026-07-11T08:00")
        assertEquals(listOf(Kind.P),Engine.recognize(s,cal,day,Mode.FOUR).map{it.kind});result(s,7,11)
    }
    @Test fun turnoDoble(){
        val s=span("2026-12-22T08:00","2026-12-23T08:00")
        assertEquals(listOf(Kind.L,Kind.N),Engine.recognize(s,cal,day,Mode.FOUR).map{it.kind});result(s,14,10)
    }
    @Test fun diurnoReconocido(){
        val s=span("2026-12-22T08:00","2026-12-22T19:00")
        val r=Engine.recognize(s,cal,day,Mode.FOUR)
        assertEquals(listOf(Kind.D,Kind.P),r.map{it.kind});assertEquals(listOf(9L,2L),r.map{it.span.hours})
    }
    @Test fun modoNoCuartoTurno(){
        val s=span("2026-12-22T08:00","2026-12-23T08:00")
        assertEquals(listOf(Segment(Kind.P,s)),Engine.recognize(s,cal,day,Mode.CUSTOM));result(s,14,10)
    }
    @Test fun variosDiasSinPerderHoras(){
        val s=span("2026-12-22T08:00","2026-12-25T14:00")
        val r=Engine.recognize(s,cal,day,Mode.FOUR)
        assertEquals(s.hours,r.sumOf{it.span.hours})
        assertTrue(r.zipWithNext().all{(a,b)->a.span.end==b.span.start})
        assertEquals(s.start,r.first().span.start);assertEquals(s.end,r.last().span.end)
    }
    @Test fun limitesHorariosExactos(){
        result(span("2026-12-22T06:00","2026-12-22T08:00"),1,1)
        result(span("2026-12-22T20:00","2026-12-22T22:00"),1,1)
        result(span("2026-12-22T07:00","2026-12-22T21:00"),14,0)
    }
    @Test fun cambioMesYAnio(){
        val e=entry(span("2026-12-31T20:00","2027-01-01T09:00"))
        assertEquals(Totals(1,3),Engine.monthly(listOf(e),YearMonth.of(2026,12),cal))
        assertEquals(Totals(0,9),Engine.monthly(listOf(e),YearMonth.of(2027,1),cal))
        assertEquals(listOf(YearMonth.of(2026,12),YearMonth.of(2027,1)),Engine.months(e.span))
    }
    @Test fun horaNominalCambioOficial(){
        assertEquals(13L,span("2026-04-04T20:00","2026-04-05T09:00").hours)
        assertEquals(13L,span("2026-09-05T20:00","2026-09-06T09:00").hours)
    }
    @Test fun superposicionYContiguedad(){
        val e=entry(span("2026-12-22T08:00","2026-12-22T20:00"))
        assertFalse(Engine.conflict(span("2026-12-22T20:00","2026-12-23T08:00"),listOf(e)))
        assertTrue(Engine.conflict(span("2026-12-22T19:00","2026-12-23T08:00"),listOf(e)))
        assertFalse(Engine.conflict(e.span,listOf(e),e.id))
    }
    @Test fun saldoYTarifas(){
        val t=Totals(45,10);val initial=Rates()
        assertEquals(-5L,initial.balance(t));assertEquals(Totals(40,10),initial.payable(t))
        assertNull(initial.totalAmount(t));assertNull(initial.amount125(t))
        assertEquals(149240L,Rates(40,3731,null).amount125(t))
        assertNull(Rates(40,3731,null).totalAmount(t))
        assertEquals(194020L,Rates(40,3731,4478).totalAmount(t))
    }
    @Test fun reconocimientoPrioridadLargoSobreDiurno(){
        assertEquals(listOf(Kind.L),Engine.recognize(preset("2026-12-22",Kind.L),cal,day,Mode.FOUR).map{it.kind})
    }
    @Test fun comprobacionContraOraculoPorHora(){
        val rng=Random(404)
        repeat(3000){
            val start=LocalDate.of(2026,1,1).atStartOfDay().plusHours(rng.nextLong(365L*24))
            val length=rng.nextLong(1,84);val s=Span(start,start.plusHours(length))
            val expected=(0L until length).count { i->val t=start.plusHours(i);cal.working(t.toLocalDate())&&t.hour in 7..20 }.toLong()
            val result=Engine.classify(s,cal)
            assertEquals(expected,result.h125);assertEquals(length-expected,result.h150)
            val pieces=Engine.recognize(s,cal,day,Mode.FOUR)
            assertEquals(length,pieces.sumOf{it.span.hours})
            assertEquals(s.start,pieces.first().span.start);assertEquals(s.end,pieces.last().span.end)
            assertTrue(pieces.zipWithNext().all{(a,b)->a.span.end==b.span.start})
        }
    }
}
