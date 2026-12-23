package cl.apkmisael.calcextras

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
class HolidayTest {
    @Test fun actualProviderFixtures(){
        for(y in 2025..2027){
            val raw=javaClass.getResourceAsStream("/holidays-$y.json")!!.bufferedReader().use{it.readText()}
            val parsed=HolidaySync.parse(y,raw)
            assertTrue(parsed.any{it.date==LocalDate.of(y,6,7)&&it.scope=="ARICA"})
            assertTrue(parsed.any{it.date==LocalDate.of(y,8,20)&&it.scope=="CHILLAN"})
            assertTrue(parsed.any{it.date==LocalDate.of(y,12,25)&&it.scope=="ALL"})
            assertTrue(parsed.none{it.date==LocalDate.of(y,8,20)&&it.scope=="ALL"})
        }
    }
    @Test(expected=IllegalArgumentException::class) fun rejectIncompleteCalendar(){HolidaySync.parse(2026,"[]")}
    @Test fun automaticEveryTwoMonths(){
        assertTrue(HolidaySync.due(Settings(),LocalDate.of(2026,12,22)))
        val s=Settings(lastAttempt="2026-10-22",lastSuccess="2026-10-22")
        assertFalse(HolidaySync.due(s,LocalDate.of(2026,12,21)))
        assertTrue(HolidaySync.due(s,LocalDate.of(2026,12,22)))
        val failed=Settings(lastAttempt="2026-12-22",lastSuccess="2026-10-22")
        assertFalse(HolidaySync.due(failed,LocalDate.of(2027,1,1)))
    }
    @Test fun seedCoversSeptember17Law(){
        assertTrue(SeedHolidays.all().any { it.date==LocalDate.of(2027,9,17)&&it.scope=="ALL" })
    }
}
