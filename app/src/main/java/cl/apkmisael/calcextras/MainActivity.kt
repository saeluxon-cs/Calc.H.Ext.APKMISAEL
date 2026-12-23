package cl.apkmisael.calcextras

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity:Activity() {
    private lateinit var store:Store
    private var selected=LocalDate.now(ZoneId.of("America/Santiago"))
    private lateinit var root:LinearLayout
    private var syncing=false
    private val es=Locale("es","CL")
    private val fmt=DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm",es)
    private val colors=mapOf(Kind.L to 0xffd85b95.toInt(),Kind.N to 0xff654299.toInt(),Kind.D to 0xfff7e49a.toInt(),Kind.P to 0xffc33240.toInt())
    private var dark=false
    private val fg get()=if(dark)0xfff4f4f5.toInt() else 0xff20232a.toInt()
    private val muted get()=if(dark)0xffb4bac6.toInt() else 0xff535c69.toInt()
    private val bg get()=if(dark)0xff15171b.toInt() else 0xfff6f7fa.toInt()
    private val surface get()=if(dark)0xff242830.toInt() else Color.WHITE
    private val green get()=if(dark)0xff76d6a6.toInt() else 0xff207347.toInt()
    private val red get()=if(dark)0xffff919a.toInt() else 0xffa82436.toInt()
    private val orange get()=if(dark)0xfff8d376.toInt() else 0xff8b610c.toInt()
    private val month get()=YearMonth.from(selected)
    private var exportText=""
    private val context get()=ContextThemeWrapper(this,if(dark)android.R.style.Theme_Material_NoActionBar else android.R.style.Theme_Material_Light_NoActionBar)

    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState);store=Store(this)
        selected=savedInstanceState?.getString("selected")?.let { LocalDate.parse(it) } ?: selected
        render()
    }
    override fun onResume(){super.onResume();if(::store.isInitialized){checkYear();sync(false);render()}}
    override fun onSaveInstanceState(outState:Bundle){outState.putString("selected",selected.toString());super.onSaveInstanceState(outState)}
    override fun onConfigurationChanged(newConfig:Configuration){super.onConfigurationChanged(newConfig);render()}
    private fun today()=LocalDate.now(ZoneId.of("America/Santiago"))
    private fun dp(v:Int)=(v*resources.displayMetrics.density+0.5f).toInt()
    private fun box(color:Int=surface,round:Int=12)=GradientDrawable().apply { setColor(color);cornerRadius=dp(round).toFloat() }
    private fun column()=LinearLayout(context).apply { orientation=LinearLayout.VERTICAL }
    private fun row()=LinearLayout(context).apply { orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL }
    private fun label(s:String,size:Float=14f,color:Int=fg,bold:Boolean=false)=TextView(context).apply {
        text=s;textSize=size;setTextColor(color);if(bold)setTypeface(typeface,android.graphics.Typeface.BOLD)
    }
    private fun LinearLayout.addBlock(v:View,margin:Int=5){addView(v,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(margin)})}
    private fun LinearLayout.gap(h:Int){addView(View(context),LinearLayout.LayoutParams(1,dp(h)))}
    private fun button(s:String,action:()->Unit)=Button(context).apply{text=s;isAllCaps=false;setOnClickListener{action()}}
    private fun smallButton(s:String,action:()->Unit)=label(s,14f,green,true).apply{
        gravity=Gravity.CENTER;minHeight=dp(48);setPadding(dp(8),0,dp(8),0);isClickable=true;setOnClickListener{action()}
    }
    private fun card()=column().apply{background=box();setPadding(dp(12),dp(12),dp(12),dp(12))}
    private fun titleMonth()=month.atDay(1).format(DateTimeFormatter.ofPattern("MMMM yyyy",es)).replaceFirstChar { it.uppercase(es) }
    private fun currency(v:Long?)=v?.let{"$"+String.format(es,"%,d",it)}?:"—"
    private fun dayName(d:LocalDate)=d.format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM",es)).replaceFirstChar{it.uppercase(es)}
    private fun message(s:String){Toast.makeText(this,s,Toast.LENGTH_LONG).show()}
    private fun problem(e:Throwable){AlertDialog.Builder(context).setTitle("Revisa el registro").setMessage(e.message?:"No se pudo completar la operación.").setPositiveButton("Aceptar",null).show()}
    private fun kindName(k:Kind)=when(k){Kind.L->"Largo";Kind.N->"Noche";Kind.D->"Diurno";Kind.P->"Parcial"}
    private fun checkYear(){
        val s=store.settings();val y=today().year
        if(s.lastYear==0)store.setSettings(s.copy(lastYear=y))
        else if(s.lastYear!=y) store.setSettings(s.copy(lastYear=y,yearAlert=true))
    }
    private fun sync(manual:Boolean){
        val s=store.settings();val now=today()
        if(syncing||!manual&&!HolidaySync.due(s,now))return
        syncing=true;store.setSettings(s.copy(lastAttempt=now.toString()))
        Thread {
            val result=runCatching{(now.year-1..now.year+1).associateWith{HolidaySync.download(it)}}
            runOnUiThread {
                syncing=false
                val alive=!isFinishing&&!isDestroyed
                result.onSuccess { years->runCatching { store.replaceYears(years,now) }.onSuccess { if(manual&&alive)message("Calendarios descargados y verificados.") }.onFailure{if(manual&&alive)problem(it)} }
                    .onFailure { if(manual&&alive) message("No se pudo actualizar. Se conservan los feriados existentes.") }
                if(alive)render()
            }
        }.start()
        if(manual)message("Verificando tres años de feriados…")
    }

    private fun render(){
        val settings=store.settings()
        dark=when(settings.theme){"dark"->true;"light"->false;else->(resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES}
        window.statusBarColor=bg;window.navigationBarColor=bg
        if(Build.VERSION.SDK_INT>=30)window.setDecorFitsSystemWindows(false)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility=(if(dark)0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR) or
            (if(Build.VERSION.SDK_INT<30)View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION else 0)
        val scroll=ScrollView(context).apply { isFillViewport=true;background=box(bg,0) }
        root=column().apply { setPadding(dp(12),dp(8),dp(12),dp(14));gravity=Gravity.CENTER_HORIZONTAL }
        val wrapper=FrameLayout(context).apply { background=box(bg,0);addView(scroll,FrameLayout.LayoutParams(-1,-1)) }
        scroll.addView(root,FrameLayout.LayoutParams(-1,-2))
        setContentView(wrapper)
        wrapper.setOnApplyWindowInsetsListener { v,i ->
            if(Build.VERSION.SDK_INT>=30){val z=i.getInsets(WindowInsets.Type.systemBars());v.setPadding(z.left,z.top,z.right,z.bottom)}
            else {@Suppress("DEPRECATION") v.setPadding(i.systemWindowInsetLeft,i.systemWindowInsetTop,i.systemWindowInsetRight,i.systemWindowInsetBottom)}
            i
        }
        wrapper.requestApplyInsets()
        val entries=store.entries();val holidays=store.holidays();val cal=LaborCalendar(holidays.map{it.date}.toSet());val totals=Engine.monthly(entries,month,cal);val rates=store.rates(month)
        val header=row()
        header.addView(column().apply{addView(label("APKMISAEL",12f,green,true));addView(label("Calc.H.Ext.APKMISAEL",20f,fg,true));addView(label(if(settings.mode==Mode.FOUR)"Cuarto turno" else "Horario personalizado",12f,muted))},LinearLayout.LayoutParams(0,-2,1f))
        header.addView(smallButton("Ajustes"){settingsDialog()})
        root.addBlock(header)
        if(settings.yearAlert) root.addBlock(label("⚠ Nuevo año: sincroniza los festivos cuando tengas conexión.",13f,orange,true).apply { setOnClickListener{sync(true)} })
        val calendarCard=card()
        calendarCard.addBlock(label("Sólo anote sus extras aquí",14f,muted,true).apply{gravity=Gravity.CENTER})
        val nav=row()
        nav.addView(smallButton("‹"){moveMonth(-1)},LinearLayout.LayoutParams(dp(48),dp(48)))
        nav.addView(smallButton(titleMonth()){pickDate(selected){selected=it;render()}},LinearLayout.LayoutParams(0,dp(48),1f))
        nav.addView(smallButton("›"){moveMonth(1)},LinearLayout.LayoutParams(dp(48),dp(48)))
        calendarCard.addBlock(nav)
        val week=row()
        listOf("Lun","Mar","Mié","Jue","Vie","Sáb","Dom").forEachIndexed { index,s->week.addView(label(s,12f,if(index>=5)red else muted,true).apply{gravity=Gravity.CENTER},LinearLayout.LayoutParams(0,dp(27),1f)) }
        calendarCard.addBlock(week,1)
        val first=month.atDay(1);val offset=first.dayOfWeek.value-1
        val cells=((offset+month.lengthOfMonth()+6)/7)*7
        for(w in 0 until cells/7){
            val r=row()
            for(i in 0..6){
                val day=w*7+i-offset+1
                val lp=LinearLayout.LayoutParams(0,dp(52),1f).apply{setMargins(dp(1),dp(1),dp(1),dp(1))}
                if(day !in 1..month.lengthOfMonth()){r.addView(View(context),lp);continue}
                val d=month.atDay(day)
                val marked=entries.flatMap { e->e.segments.filter{it.span.start.toLocalDate()==d}.map { it to e } }
                val kinds=marked.map{it.first.kind}.distinct()
                val hasComment=marked.any { it.first.comment.isNotBlank()||it.second.comment.isNotBlank() }
                val cell=DayCell(d,kinds,cal.holiday(d),!cal.working(d),hasComment,selected==d)
                cell.setOnClickListener{selected=d;render()}
                r.addView(cell,lp)
            }
            calendarCard.addBlock(r,1)
        }
        val bal=rates.balance(totals)
        val saldo=row()
        saldo.addView(label("Saldo H125%",15f,fg,true),LinearLayout.LayoutParams(0,-2,1f))
        saldo.addView(label((if(bal<0)"⚠ −" else if(bal>0)"+" else "")+kotlin.math.abs(bal)+" h",22f,if(bal<0)red else if(bal==0L)orange else green,true))
        calendarCard.gap(7);calendarCard.addBlock(saldo,0)
        root.addBlock(calendarCard,8)
        if(month.year !in store.yearsAvailable())root.addBlock(label("Calendario local sin datos verificados para este año. Revisa Ajustes.",12f,muted))
        val selectedCard=card()
        selectedCard.addBlock(label(dayName(selected),17f,fg,true))
        val holidayNames=holidays.filter{it.date==selected}.map{it.title}.distinct()
        selectedCard.addBlock(label(if(holidayNames.isNotEmpty())holidayNames.joinToString(" · ") else if(cal.working(selected))"Día hábil" else "Fin de semana",12f,muted))
        val buttons=row()
        val types=if(settings.mode==Mode.FOUR)listOf(Kind.L,Kind.N,Kind.D,Kind.P) else listOf(Kind.P)
        for(k in types){
            val available=k!=Kind.D||cal.working(selected)
            val text=if(settings.mode==Mode.CUSTOM)"＋ Horario personalizado" else when(k){Kind.L->"☀ Largo";Kind.N->"☾ Noche";Kind.D->"☀ Diurno";Kind.P->"◷ Parcial"}
            val v=label(text,13f,if(k==Kind.D)0xff59440c.toInt() else Color.WHITE,true).apply{
                gravity=Gravity.CENTER;minHeight=dp(54);background=box(if(available)colors.getValue(k) else 0xffa4a8ae.toInt(),10)
                isEnabled=available;isClickable=available;alpha=if(available)1f else .55f
                setOnClickListener{if(available){if(k==Kind.P)intervalDialog(null) else quick(k)}}
            }
            buttons.addView(v,LinearLayout.LayoutParams(0,dp(56),1f).apply{setMargins(dp(2),0,dp(2),0)})
        }
        selectedCard.addBlock(buttons)
        val daySpan=Span(selected.atStartOfDay(),selected.plusDays(1).atStartOfDay())
        val dayRecords=entries.filter{it.span.overlaps(daySpan)}
        if(dayRecords.isEmpty())selectedCard.addBlock(label("Sin extras registrados para este día.",12f,muted))
        dayRecords.forEach { e->
            val displaySegments=e.segments.filter{it.span.overlaps(daySpan)}
            displaySegments.forEach { seg->
                val t=Engine.classify(seg.span,cal)
                val item=row();val stripe=View(context).apply{background=box(colors.getValue(seg.kind),2)}
                item.addView(stripe,LinearLayout.LayoutParams(dp(4),dp(56)).apply{rightMargin=dp(8)})
                item.addView(column().apply {
                    addView(label("${seg.kind} · ${kindName(seg.kind)}   ${seg.span.hours} h",14f,fg,true))
                    addView(label("${seg.span.start.format(fmt)} – ${seg.span.end.format(fmt)}",11f,muted))
                    addView(label("H125% ${t.h125} h · H150% ${t.h150} h",12f,muted))
                    val comment=seg.comment.ifBlank{e.comment}
                    if(comment.isNotBlank())addView(label("▤ $comment",12f,muted))
                },LinearLayout.LayoutParams(0,-2,1f))
                item.addView(smallButton("Editar"){entryActions(e,seg)})
                selectedCard.addBlock(item,7)
            }
        }
        root.addBlock(selectedCard,8)

        val summary=card();summary.addBlock(label("Resumen mensual",17f,fg,true))
        val metrics=row()
        for((name,num) in listOf("H125%" to totals.h125,"H150%" to totals.h150)){
            metrics.addView(column().apply{addView(label(name,13f,muted));addView(label("$num h",28f,green,true))},LinearLayout.LayoutParams(0,-2,1f))
        }
        summary.addBlock(metrics);summary.addBlock(label("Total: ${totals.total} h · ${entries.count { it.span.overlaps(Engine.monthSpan(month)) }} registros",14f,fg,true))
        if(totals.h125>rates.limit)summary.addBlock(label("H125% pagables estimadas: ${rates.payable(totals).h125} h de ${totals.h125} h trabajadas",12f,orange))
        if(rates.h125!=null||rates.h150!=null){
            summary.addBlock(label("H125%: ${currency(rates.amount125(totals))}   H150%: ${currency(rates.amount150(totals))}",13f,muted))
            summary.addBlock(label("Bruto estimado: ${currency(rates.totalAmount(totals))}",18f,green,true))
        }else summary.addBlock(label("Tarifas monetarias sin definir.",12f,muted))
        val actions=row();actions.addView(smallButton("Copiar"){copySummary(totals)},LinearLayout.LayoutParams(0,-2,1f))
        actions.addView(smallButton("Tarifas"){ratesDialog()},LinearLayout.LayoutParams(0,-2,1f))
        actions.addView(smallButton("Liquidación"){paymentDialog()},LinearLayout.LayoutParams(0,-2,1f))
        summary.addBlock(actions,0)
        val payment=store.payment(month)
        summary.addBlock(label("Pago previsto: ${month.plusMonths(1)} · ${payment.status}",12f,muted))
        if(payment.h125!=null||payment.h150!=null) summary.addBlock(label("Liquidación: H125% ${payment.h125?:"—"} h · H150% ${payment.h150?:"—"} h",12f,muted))
        root.addBlock(summary)
        root.addBlock(label("APKMISAEL · v1.0  |  ${if(syncing)"Actualizando feriados" else "Datos locales"}",11f,muted).apply{gravity=Gravity.CENTER})
    }

    private inner class DayCell(private val date:LocalDate,private val kinds:List<Kind>,private val festive:Boolean,private val nonWorking:Boolean,private val comment:Boolean,private val chosen:Boolean):View(context){
        private val p=Paint(Paint.ANTI_ALIAS_FLAG)
        init { contentDescription=(if(festive)"Feriado " else "")+date.dayOfMonth+" "+kinds.joinToString("+")+(if(comment)" con comentario" else "");isClickable=true;isFocusable=true}
        override fun onDraw(c:Canvas){
            super.onDraw(c)
            val w=width.toFloat();val h=height.toFloat();val r=dp(9).toFloat()
            val path=android.graphics.Path().apply{addRoundRect(RectF(0f,0f,w,h),r,r,android.graphics.Path.Direction.CW)}
            c.save();c.clipPath(path)
            val cs=if(kinds.isEmpty())listOf(if(dark)0xff303541.toInt() else 0xffeef0f4.toInt()) else kinds.map{colors.getValue(it)}
            cs.forEachIndexed{idx,col->p.color=col;p.style=Paint.Style.FILL;c.drawRect(0f,h*idx/cs.size,w,h*(idx+1)/cs.size,p)}
            if(kinds.size>1){p.color=0x87000000.toInt();c.drawRoundRect(RectF(w*.08f,h*.12f,w*.92f,h*.86f),dp(5).toFloat(),dp(5).toFloat(),p)}
            p.color=if(kinds.size>1)Color.WHITE else if(kinds.firstOrNull()==Kind.D)0xff59440c.toInt() else if(kinds.isNotEmpty())Color.WHITE else if(nonWorking)red else fg
            p.textAlign=Paint.Align.CENTER;p.typeface=android.graphics.Typeface.DEFAULT_BOLD;p.textSize=dp(16).toFloat()
            c.drawText((if(festive)"F" else "")+date.dayOfMonth,w/2,if(kinds.isEmpty())h*.60f else h*.44f,p)
            if(kinds.isNotEmpty()){p.textSize=dp(11).toFloat();c.drawText(kinds.joinToString("+"),w/2,h*.73f,p)}
            if(comment){p.textSize=dp(10).toFloat();c.drawText("▤",w-dp(8),h-dp(4),p)}
            c.restore()
            if(chosen){p.color=green;p.style=Paint.Style.STROKE;p.strokeWidth=dp(2).toFloat();c.drawRoundRect(RectF(dp(1).toFloat(),dp(1).toFloat(),w-dp(1),h-dp(1)),r,r,p);p.style=Paint.Style.FILL}
        }
    }

    private fun moveMonth(amount:Long){val next=month.plusMonths(amount);selected=next.atDay(minOf(selected.dayOfMonth,next.lengthOfMonth()));render()}
    private fun pickDate(d:LocalDate,done:(LocalDate)->Unit){
        DatePickerDialog(context,{_,y,m,day->done(LocalDate.of(y,m+1,day))},d.year,d.monthValue-1,d.dayOfMonth).show()
    }
    private fun pickHour(hour:Int,done:(Int)->Unit){
        val number=NumberPicker(context).apply{minValue=0;maxValue=23;displayedValues=Array(24){String.format(Locale.ROOT,"%02d:00",it)};value=hour}
        AlertDialog.Builder(context).setTitle("Seleccionar hora").setView(number).setPositiveButton("Aceptar"){_,_->done(number.value)}.setNegativeButton("Cancelar",null).show()
    }
    private fun quick(kind:Kind){
        runCatching{
            val span=Engine.preset(selected,kind,store.calendar(),store.settings().rule)
            store.add(store.newEntry(span,listOf(Segment(kind,span))));render()
        }.onFailure(::problem)
    }
    private fun input(text:String="",hint:String="",number:Boolean=false)=EditText(context).apply{
        setText(text);this.hint=hint;inputType=if(number)InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        if(number)setSingleLine(true)
    }
    private fun intervalDialog(existing:Entry?){
        val previous=existing?.span
        var a=previous?.start?:selected.atTime(17,0)
        var b=previous?.end?:selected.atTime(20,0)
        val body=column().apply{setPadding(dp(16),dp(10),dp(16),dp(10))}
        val start=button(""){};val end=button(""){}
        fun refresh(){start.text=a.format(fmt);end.text=b.format(fmt)}
        start.setOnClickListener{pickDate(a.toLocalDate()){d->pickHour(a.hour){h->a=d.atTime(h,0);refresh()}}}
        end.setOnClickListener{pickDate(b.toLocalDate()){d->pickHour(b.hour){h->b=d.atTime(h,0);refresh()}}}
        refresh()
        body.addBlock(label("Inicio",13f,muted));body.addBlock(start);body.addBlock(label("Término",13f,muted));body.addBlock(end)
        body.addBlock(button("Mismo día"){b=a.toLocalDate().atTime(b.hour,0);refresh()})
        body.addBlock(button("Día siguiente"){b=a.toLocalDate().plusDays(1).atTime(b.hour,0);refresh()})
        val comment=input(existing?.comment?:"","Comentario opcional");body.addBlock(comment)
        val d=AlertDialog.Builder(context).setTitle(if(existing==null)"Horario personalizado" else "Editar intervalo").setView(ScrollView(context).apply{addView(body)}).setNegativeButton("Cancelar",null).setPositiveButton("Ver desglose",null).create()
        d.setOnShowListener{d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
            runCatching {
                val span=Span(a,b);require(!Engine.conflict(span,store.entries(),existing?.id)){"Se superpone con otro turno."}
                val originMode=existing?.originMode?:store.settings().mode
                val originRule=existing?.originRule?:store.settings().rule
                val segs=if(existing!=null&&existing.span==span)existing.segments else Engine.recognize(span,store.calendar(),originRule,originMode).map { s->s.copy(comment=existing?.segments?.find { it.kind==s.kind&&it.span==s.span }?.comment?:"") }
                val e=Entry(existing?.id?:java.util.UUID.randomUUID().toString(),span,segs,comment.text.toString(),true,originMode,originRule)
                val text=segs.joinToString("\n"){ "${it.kind} · ${it.span.start.format(fmt)} → ${it.span.end.format(fmt)} (${it.span.hours} h)"}
                AlertDialog.Builder(context).setTitle("Desglose · ${span.hours} h").setMessage(text).setNegativeButton("Volver",null).setPositiveButton("Guardar"){_,_->
                    runCatching{store.add(e);selected=span.start.toLocalDate();d.dismiss();render()}.onFailure(::problem)
                }.show()
            }.onFailure(::problem)
        }}
        d.show()
    }
    private fun entryActions(e:Entry,seg:Segment){
        val options=if(e.segments.size>1)arrayOf("Comentario de este segmento","Editar intervalo original","Eliminar este segmento","Eliminar intervalo completo") else arrayOf("Agregar o editar comentario","Editar horario","Eliminar registro")
        AlertDialog.Builder(context).setTitle("${seg.kind} · ${seg.span.hours} h").setItems(options){_,i->
            when(i){
                0->{val edit=input(if(e.segments.size==1)e.comment else seg.comment,"Ej.: persona a quien reemplaza")
                    AlertDialog.Builder(context).setTitle("Comentario").setView(edit).setNegativeButton("Cancelar",null).setPositiveButton("Guardar"){_,_->
                        val updated=if(e.segments.size==1)e.copy(comment=edit.text.toString()) else e.copy(segments=e.segments.map{if(it==seg)it.copy(comment=edit.text.toString())else it})
                        runCatching{store.add(updated);render()}.onFailure(::problem)
                    }.show()}
                1->intervalDialog(e)
                else->AlertDialog.Builder(context).setTitle("Eliminar registro").setMessage(if(i==2&&e.segments.size>1)"Se conservarán los demás segmentos como registros independientes." else "Se eliminarán las horas de este intervalo.").setNegativeButton("Cancelar",null).setPositiveButton("Eliminar"){_,_->
                    runCatching{if(i==2&&e.segments.size>1)store.removeSegment(e,seg) else store.delete(e.id);render()}.onFailure(::problem)
                }.show()
            }
        }.show()
    }

    private fun ratesDialog(){
        val r=store.rates(month);val body=column().apply{setPadding(dp(16),dp(10),dp(16),dp(10))}
        val x=input(r.h125?.toString()?:"","Sin definir",true);val y=input(r.h150?.toString()?:"","Sin definir",true);val l=input(r.limit.toString(),"40",true)
        body.addBlock(label("Valor H125% ($/h)"));body.addBlock(x);body.addBlock(label("Valor H150% ($/h)"));body.addBlock(y);body.addBlock(label("Límite H125% (h)"));body.addBlock(l)
        val future=CheckBox(context).apply{text="Usar también como predeterminados para meses nuevos";isChecked=true};body.addBlock(future)
        val d=AlertDialog.Builder(context).setTitle("Tarifas · ${titleMonth()}").setView(body).setNegativeButton("Cancelar",null).setPositiveButton("Guardar",null).create()
        d.setOnShowListener{d.getButton(-1).setOnClickListener{runCatching{
            fun value(v:EditText):Long?=v.text.toString().trim().let{if(it.isEmpty())null else it.toLong().also{n->require(n in 1..1_000_000_000L)}}
            val limit=l.text.toString().toInt();require(limit in 0..100000)
            store.setRates(month,Rates(limit,value(x),value(y)),future.isChecked);d.dismiss();render()
        }.onFailure(::problem)}}
        d.show()
    }
    private fun paymentDialog(){
        val p=store.payment(month);val actual=Engine.monthly(store.entries(),month,store.calendar());val pay=store.rates(month).payable(actual)
        val body=column().apply{setPadding(dp(16),dp(10),dp(16),dp(10))}
        body.addBlock(label("Mes trabajado: ${titleMonth()}"));body.addBlock(label("Mes de pago esperado: ${month.plusMonths(1)}"))
        body.addBlock(label("Estimación pagable: ${pay.h125} h / ${pay.h150} h"))
        val x=input(p.h125?.toString()?:"","H125% reconocidas",true);val y=input(p.h150?.toString()?:"","H150% reconocidas",true);body.addBlock(x);body.addBlock(y)
        val states=listOf("Pendiente","Pagado","Diferencia");val s=Spinner(context);s.adapter=ArrayAdapter(context,android.R.layout.simple_spinner_dropdown_item,states);s.setSelection(states.indexOf(p.status));body.addBlock(s)
        val d=AlertDialog.Builder(context).setTitle("Liquidación").setView(body).setNegativeButton("Cancelar",null).setPositiveButton("Guardar",null).create()
        d.setOnShowListener{d.getButton(-1).setOnClickListener{runCatching{
            fun number(v:EditText)=v.text.toString().trim().let{if(it.isBlank())null else it.toLong()}
            val a=number(x);val b=number(y)
            val status=if((a!=null&&a!=pay.h125)||(b!=null&&b!=pay.h150))"Diferencia" else states[s.selectedItemPosition]
            store.setPayment(month,Payment(a,b,status));d.dismiss();render()
            if(status=="Diferencia")message("Diferencia H125%: ${a?.minus(pay.h125) ?: "—"} h; H150%: ${b?.minus(pay.h150) ?: "—"} h")
        }.onFailure(::problem)}}
        d.show()
    }
    private fun copySummary(t:Totals){
        val text="${titleMonth()}\nHrs.extras diurnas-H125% = ${t.h125}\nHrs.extras nocturnas-H150% = ${t.h150}"
        (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Horas extras",text));message("Resumen copiado.")
    }
    private fun settingsDialog(){
        val s=store.settings();val body=column().apply{setPadding(dp(16),dp(8),dp(16),dp(8))}
        fun spinner(values:List<String>,current:Int):Spinner=Spinner(context).apply{adapter=ArrayAdapter(context,android.R.layout.simple_spinner_dropdown_item,values);setSelection(current)}
        body.addBlock(label("Modalidad de trabajo",15f,fg,true))
        val mode=spinner(listOf("Cuarto turno","Horario personalizado"),s.mode.ordinal);body.addBlock(mode)
        body.addBlock(label("Diurno · horario habitual"))
        val start=spinner((0..23).map{String.format(Locale.ROOT,"%02d:00",it)},s.rule.start)
        val end=spinner((1..23).map{String.format(Locale.ROOT,"%02d:00",it)},s.rule.end-1)
        body.addBlock(start);body.addBlock(end)
        body.addBlock(label("Lugar de trabajo · festivos territoriales"))
        val loc=spinner(LOCATIONS.values.toList(),LOCATIONS.keys.toList().indexOf(s.location));body.addBlock(loc)
        val themes=listOf("system","light","dark")
        body.addBlock(label("Apariencia"));val theme=spinner(listOf("Sistema","Claro","Oscuro"),themes.indexOf(s.theme));body.addBlock(theme)
        body.addBlock(label("Última actualización: ${s.lastSuccess.ifBlank{"Base incluida, sin sincronizar"}}",12f,muted))
        body.addBlock(label("Último intento: ${s.lastAttempt.ifBlank{"—"}} · Automática cada 2 meses",12f,muted))
        val d=AlertDialog.Builder(context).setTitle("Ajustes").setView(ScrollView(context).apply{addView(body)}).setNegativeButton("Cancelar",null).setPositiveButton("Guardar",null).create()
        body.addBlock(button("Sincronizar festivos ahora"){d.dismiss();sync(true)})
        body.addBlock(button("Agregar o eliminar festivo manual"){d.dismiss();manualDialog()})
        body.addBlock(button("Tarifas y límite mensual"){d.dismiss();ratesDialog()})
        body.addBlock(button("Exportar mes a CSV"){d.dismiss();exportDialog()})
        body.addBlock(button("Compartir resumen"){d.dismiss();shareSummary()})
        body.addBlock(button("Crear respaldo JSON"){d.dismiss();exportText=store.backup();createDocument("application/json","HorasExtras-respaldo.json",41)})
        body.addBlock(button("Restaurar respaldo"){d.dismiss();startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="*/*";addCategory(Intent.CATEGORY_OPENABLE)},42)})
        d.setOnShowListener{d.getButton(-1).setOnClickListener{runCatching {
            val current=store.settings()
            store.setSettings(current.copy(mode=Mode.entries[mode.selectedItemPosition],rule=DayRule(start.selectedItemPosition,end.selectedItemPosition+1),
                location=LOCATIONS.keys.toList()[loc.selectedItemPosition],theme=themes[theme.selectedItemPosition]))
            d.dismiss();render()
        }.onFailure(::problem)}}
        d.show()
    }
    private fun manualDialog(){
        val manual=store.manual()
        val opts=listOf("Agregar feriado local")+manual.map{"Eliminar ${it.date} · ${it.title}"}
        AlertDialog.Builder(context).setTitle("Festivos manuales").setItems(opts.toTypedArray()){_,i->
            if(i==0)pickDate(selected){date->
                val field=input("","Nombre del feriado")
                AlertDialog.Builder(context).setTitle("Feriado · $date").setView(field).setNegativeButton("Cancelar",null).setPositiveButton("Agregar"){_,_->
                    if(field.text.isNotBlank()){store.setManual(manual+Holiday(date,field.text.toString(),store.settings().location,"Manual"));render()}
                }.show()
            }else{store.setManual(manual.filterIndexed{idx,_->idx!=i-1});render()}
        }.show()
    }
    private fun shareSummary(){
        val t=Engine.monthly(store.entries(),month,store.calendar())
        val s="${titleMonth()}\nHrs.extras diurnas-H125% = ${t.h125}\nHrs.extras nocturnas-H150% = ${t.h150}"
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply{type="text/plain";putExtra(Intent.EXTRA_TEXT,s)},"Compartir resumen"))
    }
    private fun exportDialog(){
        val check=CheckBox(context).apply{text="Incluir comentarios (pueden contener nombres)";isChecked=false}
        AlertDialog.Builder(context).setTitle("Exportar mes").setView(check).setNegativeButton("Cancelar",null).setPositiveButton("Exportar"){_,_->
            fun quote(s:String):String{val safe=if(s.firstOrNull() in listOf('=','+','-','@','\t','\r')) "'$s" else s;return "\""+safe.replace("\"","\"\"")+"\""}
            val cal=store.calendar();val bound=Engine.monthSpan(month)
            val lines=mutableListOf("Tipo;Inicio;Termino;Horas;H125%;H150%"+if(check.isChecked)";Comentario" else "")
            for(e in store.entries())for(s in e.segments){
                val clipped=s.span.clip(bound)?:continue;val t=Engine.classify(clipped,cal)
                val cols=listOf(s.kind.name,clipped.start.format(fmt),clipped.end.format(fmt),clipped.hours.toString(),t.h125.toString(),t.h150.toString())+(if(check.isChecked)listOf(s.comment.ifBlank{e.comment})else emptyList())
                lines.add(cols.joinToString(";"){quote(it)})
            }
            exportText="\uFEFF"+lines.joinToString("\r\n")
            createDocument("text/csv","HorasExtras-$month.csv",40)
        }.show()
    }
    private fun createDocument(type:String,name:String,code:Int){
        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply{this.type=type;addCategory(Intent.CATEGORY_OPENABLE);putExtra(Intent.EXTRA_TITLE,name)},code)
    }
    @Deprecated("Android activity result")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
        super.onActivityResult(requestCode,resultCode,data);if(resultCode!=RESULT_OK)return
        val uri=data?.data?:return
        runCatching{
            when(requestCode){
                40,41->{contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use{it.write(exportText)}?:error("No se pudo escribir.");message("Archivo guardado.")}
                42->{val raw=contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use{it.readText()}?:error("No se pudo leer.")
                    require(raw.length<=20_000_000){"Respaldo demasiado grande."}
                    AlertDialog.Builder(context).setTitle("Restaurar respaldo").setMessage("Se reemplazarán los registros locales por el contenido del archivo. Guarda una copia antes de continuar.").setNegativeButton("Cancelar",null).setPositiveButton("Restaurar"){_,_->runCatching{store.restore(raw);render();message("Respaldo restaurado.")}.onFailure(::problem)}.show()}
            }
        }.onFailure(::problem)
    }
}
