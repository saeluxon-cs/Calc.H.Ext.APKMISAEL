package cl.apkmisael.calcextras

import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

object SeedHolidays {
    // Días nacionales publicados por DGAC (2025–2027); territoriales 2026 según calendario público.
    private val dates=mapOf(
        2025 to listOf("01-01","04-18","04-19","05-01","05-21","06-20","06-29","07-16","08-15","09-18","09-19","10-12","10-31","11-01","12-08","12-25"),
        2026 to listOf("01-01","04-03","04-04","05-01","05-21","06-21","06-29","07-16","08-15","09-18","09-19","10-12","10-31","11-01","12-08","12-25"),
        2027 to listOf("01-01","03-26","03-27","05-01","05-21","06-21","06-28","07-16","08-15","09-18","09-19","10-11","10-31","11-01","12-08","12-25"))
    private val names=mapOf("01-01" to "Año Nuevo","05-01" to "Día del Trabajo","05-21" to "Glorias Navales","07-16" to "Virgen del Carmen","08-15" to "Asunción","09-18" to "Independencia Nacional","09-19" to "Glorias del Ejército","10-31" to "Iglesias Evangélicas y Protestantes","11-01" to "Todos los Santos","12-08" to "Inmaculada Concepción","12-25" to "Navidad")
    fun all():List<Holiday> = dates.flatMap { (year,ds)->ds.mapIndexed { i,s ->
        val title=names[s]?:when(i){1->"Viernes Santo";2->"Sábado Santo";5->"Pueblos Indígenas";6->"San Pedro y San Pablo";11->"Encuentro de Dos Mundos";else->"Feriado nacional"}
        Holiday(LocalDate.parse("$year-$s"),title)
    }} + (2025..2027).flatMap { y -> listOf(
        Holiday(LocalDate.parse("$y-06-07"),"Asalto y Toma del Morro de Arica","ARICA","Nager.Date / calendario regional"),
        Holiday(LocalDate.parse("$y-08-20"),"Natalicio de Bernardo O’Higgins","CHILLAN","Nager.Date / calendario regional"))
    } + listOf(
        Holiday(LocalDate.parse("2025-11-16"),"Elecciones presidenciales y parlamentarias","ALL","Nager.Date"),
        Holiday(LocalDate.parse("2025-12-14"),"Segunda votación presidencial","ALL","Nager.Date"),
        Holiday(LocalDate.parse("2027-09-17"),"Feriado adicional de Fiestas Patrias","ALL","Ley 20.983"))
}

object HolidaySync {
    fun due(s:Settings,today:LocalDate):Boolean {
        val dates=listOf(s.lastAttempt,s.lastSuccess).filter { it.isNotBlank() }.map { LocalDate.parse(it) }
        val last=dates.maxOrNull()?:return true
        return !today.isBefore(last.plusMonths(2))
    }
    // No registra ni envía turnos: tres GET que contienen solo el año y país.
    fun download(year:Int):List<Holiday> {
        val c=(URL("https://date.nager.at/api/v3/PublicHolidays/$year/CL").openConnection() as HttpURLConnection)
        c.connectTimeout=8000;c.readTimeout=10000;c.requestMethod="GET";c.instanceFollowRedirects=false
        c.setRequestProperty("Accept","application/json")
        try {
            require(c.responseCode==200) { "No se pudo obtener el calendario $year." }
            val raw=c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return parse(year,raw)
        } finally { c.disconnect() }
    }
    fun parse(year:Int,raw:String):List<Holiday> {
        require(raw.length<=1000000)
        val rows=JSONArray(raw)
        val list=(0 until rows.length()).mapNotNull { i ->
            val r=rows.getJSONObject(i)
            val date=LocalDate.parse(r.getString("date"));require(date.year==year)
            require(r.getString("countryCode")=="CL")
            val types=r.getJSONArray("types")
            if((0 until types.length()).none{types.getString(it)=="Public"}) return@mapNotNull null
            val title=r.getString("localName");require(title.isNotBlank())
            val counties=r.optJSONArray("counties")
            val codes=if(counties==null)emptyList() else (0 until counties.length()).map{counties.getString(it)}
            val scope=when {
                r.getBoolean("global") -> "ALL"
                "CL-AP" in codes -> "ARICA"
                // El festivo de O'Higgins no se extiende a toda Ñuble: solo Chillán y Chillán Viejo.
                "CL-NB" in codes && date.monthValue==8 && date.dayOfMonth==20 -> "CHILLAN"
                else -> return@mapNotNull null
            }
            Holiday(date,title,scope,"Nager.Date")
        }.distinctBy { it.date to it.scope }
        val national=list.filter { it.scope=="ALL" }.map { it.date }.toSet()
        require(national.size>=12 && national.contains(LocalDate.of(year,1,1)) && national.contains(LocalDate.of(year,12,25))) { "Calendario incompleto: $year." }
        val seed=SeedHolidays.all().filter { it.date.year==year && it.scope=="ALL" }.map { it.date }.toSet()
        require(national.containsAll(seed)) { "Calendario $year no coincide con la base inicial; revise manualmente." }
        return list
    }
}
