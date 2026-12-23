package cl.apkmisael.calcextras

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.UUID

data class Settings(
    val mode: Mode=Mode.FOUR, val rule: DayRule=DayRule(), val defaults: Rates=Rates(),
    val location: String="RM", val theme: String="system",
    val lastAttempt: String="", val lastSuccess: String="", val lastYear: Int=0,
    val yearAlert: Boolean=false
)
data class Payment(val h125: Long?=null,val h150: Long?=null,val status: String="Pendiente") {
    init { require((h125==null||h125>=0)&&(h150==null||h150>=0));require(status in listOf("Pendiente","Pagado","Diferencia")) }
}
data class Holiday(val date: LocalDate,val title: String,val scope: String="ALL",val source: String="DGAC")
private fun JSONObject.nullLong(key:String):Long?=if(!has(key)||isNull(key))null else getLong(key)
private fun ratesJSON(r:Rates)=JSONObject().put("limit",r.limit).put("h125",r.h125?:JSONObject.NULL).put("h150",r.h150?:JSONObject.NULL)
private fun ratesFrom(j:JSONObject)=Rates(j.getInt("limit"),j.nullLong("h125"),j.nullLong("h150"))
private fun spanJSON(s:Span)=JSONObject().put("start",s.start.toString()).put("end",s.end.toString())
private fun spanFrom(j:JSONObject)=Span(LocalDateTime.parse(j.getString("start")),LocalDateTime.parse(j.getString("end")))
private fun entryJSON(e:Entry)=spanJSON(e.span).put("id",e.id).put("comment",e.comment).put("automatic",e.automatic)
    .put("originMode",e.originMode.name).put("originDStart",e.originRule.start).put("originDEnd",e.originRule.end)
    .put("segments",JSONArray().apply { e.segments.forEach { put(spanJSON(it.span).put("kind",it.kind.name).put("comment",it.comment)) } })
private fun entryFrom(j:JSONObject):Entry {
    val a=j.getJSONArray("segments")
    val segments=(0 until a.length()).map { val x=a.getJSONObject(it); Segment(Kind.valueOf(x.getString("kind")),spanFrom(x),x.optString("comment")) }
    return Entry(j.getString("id"),spanFrom(j),segments,j.optString("comment"),j.optBoolean("automatic"),Mode.valueOf(j.optString("originMode","FOUR")),DayRule(j.optInt("originDStart",8),j.optInt("originDEnd",17)))
}
private fun settingsJSON(s:Settings)=JSONObject().put("mode",s.mode.name).put("dStart",s.rule.start).put("dEnd",s.rule.end)
    .put("defaults",ratesJSON(s.defaults)).put("location",s.location).put("theme",s.theme)
    .put("lastAttempt",s.lastAttempt).put("lastSuccess",s.lastSuccess).put("lastYear",s.lastYear).put("yearAlert",s.yearAlert)
private fun settingsFrom(j:JSONObject)=Settings(Mode.valueOf(j.getString("mode")),DayRule(j.getInt("dStart"),j.getInt("dEnd")),
    ratesFrom(j.getJSONObject("defaults")),j.getString("location"),j.getString("theme"),j.optString("lastAttempt"),j.optString("lastSuccess"),j.optInt("lastYear"),j.optBoolean("yearAlert")).also {
        require(it.theme in listOf("system","light","dark")); require(it.location in LOCATIONS.keys)
        if(it.lastAttempt.isNotEmpty()) LocalDate.parse(it.lastAttempt)
        if(it.lastSuccess.isNotEmpty()) LocalDate.parse(it.lastSuccess)
    }
private fun paymentJSON(p:Payment)=JSONObject().put("h125",p.h125?:JSONObject.NULL).put("h150",p.h150?:JSONObject.NULL).put("status",p.status)
private fun paymentFrom(j:JSONObject)=Payment(j.nullLong("h125"),j.nullLong("h150"),j.getString("status"))
private fun holidaysJSON(list:List<Holiday>)=JSONArray().apply { list.forEach { put(JSONObject().put("date",it.date.toString()).put("title",it.title).put("scope",it.scope).put("source",it.source)) } }
private fun holidaysFrom(a:JSONArray)=(0 until a.length()).map {
    val j=a.getJSONObject(it); Holiday(LocalDate.parse(j.getString("date")),j.getString("title"),j.getString("scope"),j.getString("source"))
}

val LOCATIONS=linkedMapOf("RM" to "Región Metropolitana / resto del país", "ARICA" to "Arica y Parinacota",
    "CHILLAN" to "Chillán / Chillán Viejo", "OTHER" to "Otro territorio (festivos locales manuales)")

class Store(context:Context): SQLiteOpenHelper(context.applicationContext,"calcextras.db",null,1) {
    override fun onCreate(db:SQLiteDatabase) { db.execSQL("CREATE TABLE documents (k TEXT PRIMARY KEY NOT NULL, data TEXT NOT NULL)") }
    override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int) { error("Migración no implementada de $oldVersion a $newVersion") }
    private fun get(k:String):String?=readableDatabase.query("documents",arrayOf("data"),"k=?",arrayOf(k),null,null,null).use { if(it.moveToFirst())it.getString(0) else null }
    private fun put(k:String,v:String) { writableDatabase.insertWithOnConflict("documents",null,ContentValues().apply { put("k",k);put("data",v) },SQLiteDatabase.CONFLICT_REPLACE) }
    private fun remove(k:String) { writableDatabase.delete("documents","k=?",arrayOf(k)) }
    private fun all(prefix:String=""):Map<String,String> = readableDatabase.query("documents",arrayOf("k","data"),"k LIKE ?",arrayOf("$prefix%"),null,null,"k").use { c ->
        buildMap { while(c.moveToNext()) put(c.getString(0),c.getString(1)) }
    }
    private inline fun transaction(action:()->Unit) {
        val db=writableDatabase; db.beginTransaction()
        try { action();db.setTransactionSuccessful() } finally { db.endTransaction() }
    }
    fun settings()=get("settings")?.let { settingsFrom(JSONObject(it)) }?:Settings()
    fun setSettings(s:Settings)=put("settings",settingsJSON(s).toString())
    fun rates(m:YearMonth)=get("rates:$m")?.let { ratesFrom(JSONObject(it)) }?:settings().defaults
    fun setRates(m:YearMonth,r:Rates,alsoDefault:Boolean)=transaction {
        put("rates:$m",ratesJSON(r).toString())
        if(alsoDefault) setSettings(settings().copy(defaults=r))
    }
    fun payment(m:YearMonth)=get("payment:$m")?.let { paymentFrom(JSONObject(it)) }?:Payment()
    fun setPayment(m:YearMonth,p:Payment)=put("payment:$m",paymentJSON(p).toString())
    fun entries()=all("entry:").values.map { entryFrom(JSONObject(it)) }.sortedBy { it.span.start }
    fun add(e:Entry)=transaction {
        require(!Engine.conflict(e.span,entries(),e.id)) { "El intervalo se superpone con otro registro." }
        put("entry:${e.id}",entryJSON(e).toString())
        // Fija tarifas y límite de cada mes al registrar sus primeras horas.
        for(m in Engine.months(e.span)) if(get("rates:$m")==null)put("rates:$m",ratesJSON(settings().defaults).toString())
    }
    fun delete(id:String)=remove("entry:$id")
    fun removeSegment(entry:Entry,segment:Segment)=transaction {
        require(segment in entry.segments)
        remove("entry:${entry.id}")
        entry.segments.filter { it!=segment }.forEach { s->
            val replacement=Entry(UUID.randomUUID().toString(),s.span,listOf(s),s.comment.ifBlank { entry.comment },false,entry.originMode,entry.originRule)
            put("entry:${replacement.id}",entryJSON(replacement).toString())
        }
    }
    fun newEntry(span:Span,segments:List<Segment>,comment:String="",auto:Boolean=false)=settings().let { Entry(UUID.randomUUID().toString(),span,segments,comment,auto,it.mode,it.rule) }
    fun downloaded(year:Int)=get("holidays:$year")?.let { holidaysFrom(JSONArray(it)) }
    fun manual()=get("manual")?.let { holidaysFrom(JSONArray(it)) }?:emptyList()
    fun setManual(list:List<Holiday>)=put("manual",holidaysJSON(list).toString())
    fun replaceYears(years:Map<Int,List<Holiday>>,today:LocalDate)=transaction {
        for((year,list) in years) {
            require(list.all { it.date.year==year })
            put("holidays:$year",holidaysJSON(list).toString())
        }
        val s=settings();setSettings(s.copy(lastSuccess=today.toString(),lastAttempt=today.toString(),yearAlert=false,lastYear=today.year))
    }
    fun holidays():List<Holiday> {
        val seeded=SeedHolidays.all()
        val remote=all("holidays:").values.flatMap { holidaysFrom(JSONArray(it)) }
        val location=settings().location
        return (manual()+remote+seeded).distinctBy { it.date to it.scope }
            .filter { it.scope=="ALL" || it.scope==location }
    }
    fun calendar()=LaborCalendar(holidays().map { it.date }.toSet())
    fun yearsAvailable()=(SeedHolidays.all().map { it.date.year }+all("holidays:").keys.map { it.substringAfter(':').toInt() }).toSet()
    fun backup():String=JSONObject().put("format",1).put("data",JSONObject().apply { all().forEach { (k,v)->put(k,v) } }).toString()
    fun restore(raw:String) {
        val b=JSONObject(raw); require(b.getInt("format")==1) { "Formato de respaldo incompatible." }
        val data=b.getJSONObject("data")
        val pairs=data.keys().asSequence().associateWith { data.getString(it) }
        require(pairs.size<=100000)
        val es=mutableListOf<Entry>()
        for((k,v) in pairs) when {
            k=="settings" -> settingsFrom(JSONObject(v))
            k=="manual" -> holidaysFrom(JSONArray(v))
            k.startsWith("entry:") -> { val e=entryFrom(JSONObject(v));require(k=="entry:${e.id}");es.add(e) }
            k.startsWith("rates:") -> { YearMonth.parse(k.substringAfter(':'));ratesFrom(JSONObject(v)) }
            k.startsWith("payment:") -> { YearMonth.parse(k.substringAfter(':'));paymentFrom(JSONObject(v)) }
            k.startsWith("holidays:") -> { val year=k.substringAfter(':').toInt();require(holidaysFrom(JSONArray(v)).all { it.date.year==year }) }
            else -> error("Clave desconocida en respaldo.")
        }
        val sorted=es.sortedBy { it.span.start }
        require(sorted.zipWithNext().none { (a,b)->a.span.overlaps(b.span) }) { "El respaldo contiene turnos superpuestos." }
        transaction { writableDatabase.delete("documents",null,null); pairs.forEach { (k,v)->put(k,v) } }
    }
}
