package nl.tader.mines
import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.view.*
import android.widget.*
import nl.tader.toolkit.*
import kotlin.random.Random

class MinesApp:EpocApp {
 override val name="Mijnenveger"
 override fun create(host:EpocHost):View{val w=MinesWorkspace(host);host.commands(emptyList());return host.shell(name,w,w.railCommands(),w)}
}

/** Level choice, custom size, question-mark option and best times, in prefs "mines". */
internal class MinesPrefs(context:Context){
 private val prefs=context.getSharedPreferences("mines",0)
 var level:String get()=prefs.getString("level",MinesLevel.BEGINNER)!!;set(v){prefs.edit().putString("level",v).apply()}
 var questions:Boolean get()=prefs.getBoolean("questions",true);set(v){prefs.edit().putBoolean("questions",v).apply()}
 fun custom()=MinesLevel.custom(prefs.getInt("customCols",20),prefs.getInt("customRows",12),prefs.getInt("customMines",40))
 fun setCustom(l:MinesLevel){prefs.edit().putInt("customCols",l.cols).putInt("customRows",l.rows).putInt("customMines",l.mines).apply()}
 fun best(key:String):Long?=prefs.getLong("best.$key",-1).takeIf{it>=0}
 /** Stores [seconds] when it beats the level's best; returns true for a new record. */
 fun record(level:MinesLevel,seconds:Long):Boolean{val key=MinesRecords.key(level);if(!MinesRecords.improves(best(key),seconds))return false;prefs.edit().putLong("best.$key",seconds).apply();return true}
 fun clearBest(){val e=prefs.edit();prefs.all.keys.filter{it.startsWith("best.")}.forEach{e.remove(it)};e.apply()}
}

internal class MinesWorkspace(private val host:EpocHost):LinearLayout(host.activity),EpocCommandProvider,EpocStatusProvider {
 private val main=Handler(Looper.getMainLooper())
 private val prefs=MinesPrefs(context)
 private var aspect=2f
 private var game=MinesGame(levelFor(prefs.level))
 private var cursor=0
 var flagMode=false;private set
 private var record=false
 private fun dp(n:Int)=(n*resources.displayMetrics.density+.5f).toInt()
 private fun t(nl:String,en:String)=UiStyle.label(en,nl)
 private val board=MinesBoard(this)
 private val toolbar=MinesCounters(context).apply{tag=TopToolbar{true}}
 /** Shown under the field only while the top bar is hidden (Ctrl+Shift+T), so the counters never disappear. */
 private val strip=MinesCounters(context)
 private val tick=object:Runnable{override fun run(){updateCounters();if(game.state==MinesGame.State.PLAYING)main.postDelayed(this,1000-(SystemClock.elapsedRealtime()-start)%1000)}}
 private var start=0L
 init{
  orientation=VERTICAL;UiStyle.bindSurface(this)
  addView(toolbar,LayoutParams(-1,dp(36)));addView(board,LayoutParams(-1,0,1f));addView(strip,LayoutParams(-1,dp(36)))
  cursor=game.index(game.cols/2,game.rows/2);updateCounters()
 }
 override fun onMeasure(w:Int,h:Int){val hidden=!toolbar.isShown&&toolbar.parent!==this;val v=if(hidden)VISIBLE else GONE;if(strip.visibility!=v)strip.visibility=v;super.onMeasure(w,h)}
 override fun onAttachedToWindow(){super.onAttachedToWindow();board.requestFocus();if(game.state==MinesGame.State.PLAYING)main.post(tick)}
 override fun onDetachedFromWindow(){main.removeCallbacks(tick);super.onDetachedFromWindow()}

 fun levelFor(id:String)=when(id){MinesLevel.INTERMEDIATE->MinesLevel.intermediate;MinesLevel.EXPERT->MinesLevel.expert(aspect);MinesLevel.CUSTOM->prefs.custom();else->MinesLevel.beginner}
 fun current()=game
 fun cursorCell()=cursor
 /** Called by the board when its size is known: Expert re-fits to the field while no game is running. */
 fun fieldAspect(a:Float){aspect=a;if(game.level.id==MinesLevel.EXPERT&&game.state==MinesGame.State.READY){val next=MinesLevel.expert(a);if(next!=game.level)newGame()}}
 fun newGame(){main.removeCallbacks(tick);game=MinesGame(levelFor(prefs.level),Random(System.nanoTime()));record=false;cursor=game.index(game.cols/2,game.rows/2);changed()}
 fun setLevel(id:String){prefs.level=id;newGame()}
 private fun changed(){board.invalidate();updateCounters();NativeToolbar.refresh(this)}
 private fun now()=SystemClock.elapsedRealtime()
 private fun after(before:MinesGame.State){
  if(before==MinesGame.State.READY&&game.state==MinesGame.State.PLAYING){start=now();main.removeCallbacks(tick);main.postDelayed(tick,1000)}
  // Debug builds only: the layout goes to logcat so device tests can script a won game.
  if(before==MinesGame.State.READY&&context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE!=0)android.util.Log.i("Mines","layout ${game.cols}x${game.rows} mines="+(0 until game.size).filter{game.isMine(it)}.joinToString(","))
  if(game.state==MinesGame.State.WON)record=prefs.record(game.level,game.seconds(now()))
  if(game.over)main.removeCallbacks(tick)
  changed()
 }
 fun reveal(i:Int=cursor){cursor=i;val s=game.state;if(game.isOpen(i))game.chord(i,now())else game.reveal(i,now());after(s)}
 fun chord(i:Int=cursor){cursor=i;val s=game.state;game.chord(i,now());after(s)}
 fun mark(i:Int=cursor){cursor=i;if(game.toggleMark(i,prefs.questions))changed()}
 fun move(dc:Int,dr:Int){val c=(game.col(cursor)+dc).coerceIn(0,game.cols-1);val r=(game.row(cursor)+dr).coerceIn(0,game.rows-1);cursor=game.index(c,r);board.invalidate()}
 fun tap(i:Int){if(game.over)return;if(flagMode&&!game.isOpen(i))mark(i)else reveal(i)}
 fun longPress(i:Int){if(game.over)return;if(flagMode)reveal(i)else if(game.isOpen(i))chord(i)else mark(i)}

 private fun levelName(l:MinesLevel)=when(l.id){MinesLevel.BEGINNER->t("Beginner","Beginner");MinesLevel.INTERMEDIATE->t("Gemiddeld","Intermediate");MinesLevel.EXPERT->t("Expert","Expert");else->t("Aangepast","Custom")}
 private fun levelText(l:MinesLevel)="${levelName(l)} · ${l.cols}×${l.rows} · ${l.mines}"
 private fun outcome()=when(game.state){MinesGame.State.WON->t("Gewonnen!","You won!")+if(record)" "+t("Nieuw record","New record") else "";MinesGame.State.LOST->t("Boem! Verloren","Boom! You lost");MinesGame.State.READY->t("Klaar","Ready");else->""}
 private fun updateCounters(){
  val time=MinesRecords.clock(game.seconds(now()))
  for(c in listOf(toolbar,strip))c.show(listOf(t("Tijd","Time") to time,t("Mijnen","Mines") to game.minesLeft.toString(),t("Vlaggen","Flags") to game.flags.toString()),levelText(game.level),outcome())
 }
 override fun statusText():CharSequence="${levelText(game.level)}\n${t("Tijd","Time")} ${MinesRecords.clock(game.seconds(now()))} · ${t("Mijnen","Mines")} ${game.minesLeft} · ${t("Vlaggen","Flags")} ${game.flags}"+outcome().let{if(it.isBlank())"" else "\n$it"}

 // ---- dialogs ---------------------------------------------------------------------------
 fun chooseLevel(){
  val ids=listOf(MinesLevel.BEGINNER,MinesLevel.INTERMEDIATE,MinesLevel.EXPERT,MinesLevel.CUSTOM)
  EpocDialogBuilder(context).titleUi("Niveau").itemsUi({ids.mapIndexed{n,id->(if(prefs.level==id)"✓ " else "")+"${n+1}  "+levelText(levelFor(id))}.toTypedArray()}){_,n->if(ids[n]==MinesLevel.CUSTOM)customLevel()else setLevel(ids[n])}.negativeUi("Annuleren",null).showUi()
 }
 fun customLevel(){
  val c=prefs.custom()
  fun field(v:Int)=EditText(context).apply{setText(v.toString());inputType=InputType.TYPE_CLASS_NUMBER;setSingleLine(true);UiStyle.bindText(this);selectAll()}
  val cols=field(c.cols);val rows=field(c.rows);val mines=field(c.mines)
  val panel=LinearLayout(context).apply{orientation=VERTICAL;setPadding(dp(20),dp(4),dp(20),0)}
  for((label,f) in listOf(t("Breedte (5–60)","Width (5–60)") to cols,t("Hoogte (5–30)","Height (5–30)") to rows,t("Mijnen","Mines") to mines)){panel.addView(TextView(context).apply{text=label;textSize=12f;UiStyle.watch(this,"mines-label"){setTextColor(UiStyle.current().muted)}});panel.addView(f)}
  EpocDialogBuilder(context).titleUi("Aangepast niveau").setView(panel).negativeUi("Annuleren",null).positiveUi("OK"){_,_->
   prefs.setCustom(MinesLevel.custom(cols.text.toString().toIntOrNull()?:c.cols,rows.text.toString().toIntOrNull()?:c.rows,mines.text.toString().toIntOrNull()?:c.mines));setLevel(MinesLevel.CUSTOM)
  }.showUi()
 }
 fun bestTimes(){
  val lines=listOf(MinesLevel.beginner,MinesLevel.intermediate,MinesLevel.expert(aspect),prefs.custom()).joinToString("\n"){l->levelText(l)+":  "+(prefs.best(MinesRecords.key(l))?.let{MinesRecords.clock(it)}?:"—")}
  EpocDialogBuilder(context).titleUi("Beste tijden").messageUi{lines}.neutralUi("Beste tijden wissen"){_,_->prefs.clearBest()}.positiveUi("Sluiten",null).showUi()
 }

 // ---- commands --------------------------------------------------------------------------
 private fun cmd(label:String,id:String,group:String,key:Int=0,shortcut:String?=null,enabled:(()->Boolean)?=null,checked:(()->Boolean)?=null,action:()->Unit)=EpocCommand(label,group=group,shortcutKey=key,shortcutLabel=shortcut,id=id,enabledNow=enabled,checkedNow=checked,action=action)
 private val playing={!game.over}
 private val newCmd=cmd("Nieuw spel","mines.new","Spel",KeyEvent.KEYCODE_N,"Ctrl+N / N"){newGame()}
 private val revealCmd=cmd("Onthullen","mines.reveal","Spel",shortcut="Spatie / Enter",enabled=playing){reveal()}
 private val flagCmd=cmd("Vlag plaatsen","mines.flag","Spel",shortcut="F",enabled=playing){mark()}
 private val chordCmd=cmd("Rondom openen","mines.chord","Spel",shortcut="C",enabled={!game.over&&game.isOpen(cursor)}){chord()}
 private val levelCmd=cmd("Niveau","mines.level","Niveau",shortcut="1–4"){chooseLevel()}
 private val bestCmd=cmd("Beste tijden","mines.best","Spel"){bestTimes()}
 private val flagModeCmd=cmd("Vlag-modus","mines.flagmode","Spel",checked={flagMode}){flagMode=!flagMode;changed()}
 private val questionsCmd=cmd("Vraagtekens","mines.questions","Spel",checked={prefs.questions}){prefs.questions=!prefs.questions;changed()}
 private fun levelCmd(label:String,id:String,n:Int)=cmd(label,"mines.level.$id","Niveau",shortcut="$n",checked={prefs.level==id}){if(id==MinesLevel.CUSTOM)customLevel()else setLevel(id)}
 private val levelCmds=listOf(levelCmd("Beginner",MinesLevel.BEGINNER,1),levelCmd("Gemiddeld",MinesLevel.INTERMEDIATE,2),levelCmd("Expert",MinesLevel.EXPERT,3),levelCmd("Aangepast…",MinesLevel.CUSTOM,4))
 fun railCommands()=listOf(newCmd,levelCmd,bestCmd,flagModeCmd)
 override fun menuOrder()=AppMenus.order("Mijnenveger")
 override fun menuCommands()=listOf(newCmd,revealCmd,flagCmd,chordCmd,flagModeCmd,questionsCmd,bestCmd,levelCmd)+levelCmds

 /** Plain keys while the field has focus; Ctrl shortcuts stay with the suite. */
 fun key(code:Int,e:KeyEvent):Boolean{
  if(e.isCtrlPressed||e.isAltPressed||e.isMetaPressed)return false
  when(code){
   KeyEvent.KEYCODE_DPAD_LEFT,KeyEvent.KEYCODE_H->move(-1,0)
   KeyEvent.KEYCODE_DPAD_RIGHT,KeyEvent.KEYCODE_L->move(1,0)
   KeyEvent.KEYCODE_DPAD_UP,KeyEvent.KEYCODE_K->move(0,-1)
   KeyEvent.KEYCODE_DPAD_DOWN,KeyEvent.KEYCODE_J->move(0,1)
   KeyEvent.KEYCODE_MOVE_HOME->move(-game.cols,0)
   KeyEvent.KEYCODE_MOVE_END->move(game.cols,0)
   KeyEvent.KEYCODE_PAGE_UP->move(0,-game.rows)
   KeyEvent.KEYCODE_PAGE_DOWN->move(0,game.rows)
   KeyEvent.KEYCODE_SPACE,KeyEvent.KEYCODE_ENTER,KeyEvent.KEYCODE_NUMPAD_ENTER,KeyEvent.KEYCODE_DPAD_CENTER->{if(e.repeatCount==0&&!game.over)reveal()}
   KeyEvent.KEYCODE_F->{if(e.repeatCount==0)mark()}
   KeyEvent.KEYCODE_C->{if(e.repeatCount==0)chord()}
   KeyEvent.KEYCODE_N->{if(e.repeatCount==0)newGame()}
   KeyEvent.KEYCODE_1->setLevel(MinesLevel.BEGINNER)
   KeyEvent.KEYCODE_2->setLevel(MinesLevel.INTERMEDIATE)
   KeyEvent.KEYCODE_3->setLevel(MinesLevel.EXPERT)
   KeyEvent.KEYCODE_4->customLevel()
   else->return false
  }
  return true
 }
}

/** Three framed counters plus the level and the outcome, in the shell's top bar (or under the field). */
internal class MinesCounters(context:Context):LinearLayout(context){
 private fun dp(n:Int)=(n*resources.displayMetrics.density+.5f).toInt()
 private val boxes=List(3){TextView(context).apply{gravity=Gravity.CENTER;textSize=13f;includeFontPadding=false;setSingleLine(true);setPadding(dp(10),0,dp(10),0)}}
 private val level=TextView(context).apply{textSize=12f;setSingleLine(true);gravity=Gravity.CENTER_VERTICAL;setPadding(dp(12),0,dp(8),0)}
 private val outcome=TextView(context).apply{textSize=13f;setSingleLine(true);gravity=Gravity.CENTER_VERTICAL or Gravity.END;setPadding(dp(8),0,dp(12),0);setTypeface(null,Typeface.BOLD)}
 private var values=listOf<Pair<String,String>>()
 init{
  gravity=Gravity.CENTER_VERTICAL;isFocusable=false
  addView(level,LayoutParams(0,-1,1f))
  boxes.forEach{addView(it,LayoutParams(-2,dp(26)).apply{marginStart=dp(4);marginEnd=dp(4)})}
  addView(outcome,LayoutParams(0,-1,1f))
  UiStyle.watch(this,"mines-counters"){val s=UiStyle.current();setBackgroundColor(s.surface);boxes.forEach{it.background=UiStyle.background(context,s.paper);it.setTextColor(s.ink)};level.setTextColor(s.muted);outcome.setTextColor(s.accent);render()}
 }
 private fun render(){boxes.forEachIndexed{i,b->val v=values.getOrNull(i)?:return@forEachIndexed;b.text=android.text.SpannableStringBuilder().append(v.first+"  ",android.text.style.ForegroundColorSpan(UiStyle.current().muted),0).append(v.second,android.text.style.StyleSpan(Typeface.BOLD),0)}}
 fun show(v:List<Pair<String,String>>,levelText:String,result:String){values=v;level.text=levelText;outcome.text=result;render()}
}

/** The field: square cells as large as the area allows, centred; drawn from the UiStyle tokens on every draw. */
internal class MinesBoard(private val w:MinesWorkspace):View(w.context){
 private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
 private val text=Paint(Paint.ANTI_ALIAS_FLAG).apply{textAlign=Paint.Align.CENTER}
 private val path=Path()
 private var cell=1f;private var ox=0f;private var oy=0f
 private val d=resources.displayMetrics.density
 private val gestures=GestureDetector(context,object:GestureDetector.SimpleOnGestureListener(){
  override fun onDown(e:MotionEvent)=true
  override fun onSingleTapUp(e:MotionEvent):Boolean{at(e)?.let{requestFocus();w.tap(it)};return true}
  override fun onLongPress(e:MotionEvent){at(e)?.let{performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);w.longPress(it)}}
 })
 init{isFocusable=true;isFocusableInTouchMode=true;contentDescription=UiStyle.label("Minefield","Mijnenveld");UiStyle.watch(this,"mines-board"){invalidate()}}
 private fun at(e:MotionEvent):Int?{val g=w.current();val c=((e.x-ox)/cell).toInt();val r=((e.y-oy)/cell).toInt();if(e.x<ox||e.y<oy||c>=g.cols||r>=g.rows)return null;return g.index(c,r)}
 override fun onTouchEvent(e:MotionEvent)=gestures.onTouchEvent(e)
 override fun onKeyDown(code:Int,e:KeyEvent)=w.key(code,e)||super.onKeyDown(code,e)
 override fun onSizeChanged(nw:Int,nh:Int,ow:Int,oh:Int){super.onSizeChanged(nw,nh,ow,oh);if(nw>0&&nh>0)post{w.fieldAspect(nw.toFloat()/nh)}}
 override fun onDraw(c:Canvas){
  val s=UiStyle.current();val g=w.current();c.drawColor(s.paper)
  val pad=4*d;cell=minOf((width-2*pad)/g.cols,(height-2*pad)/g.rows);ox=(width-cell*g.cols)/2;oy=(height-cell*g.rows)/2
  val radius=if(s.cornerRadiusDp>0)minOf(s.cornerRadiusDp*d,cell*.18f)else 0f
  val gap=maxOf(1f,cell*.06f);val hair=maxOf(1f,d)
  text.textSize=cell*.6f;text.typeface=Typeface.DEFAULT_BOLD
  val lost=g.state==MinesGame.State.LOST
  for(i in 0 until g.size){
   val x=ox+g.col(i)*cell;val y=oy+g.row(i)*cell;val r=RectF(x+gap/2,y+gap/2,x+cell-gap/2,y+cell-gap/2)
   val shown=g.isOpen(i)||(lost&&g.isMine(i)&&g.mark(i)!=MinesGame.Mark.FLAG)
   if(shown){
    // Open cell: paper with a hairline, the number in ink; the mine that went off sits on the accent.
    paint.style=Paint.Style.FILL;paint.color=if(i==g.exploded)s.accent else s.paper;c.drawRoundRect(r,radius,radius,paint)
    paint.style=Paint.Style.STROKE;paint.strokeWidth=hair;paint.color=s.border;c.drawRoundRect(r,radius,radius,paint)
    if(g.isMine(i))mine(c,r,if(i==g.exploded)s.paper else s.ink,if(i==g.exploded)s.accent else s.paper)
    else if(g.count(i)>0){text.color=s.ink;c.drawText(g.count(i).toString(),r.centerX(),r.centerY()-(text.descent()+text.ascent())/2,text)}
   }else{
    // Covered cell: the selection fill under an ink outline; the shared style adds an EPOC-like inner bevel.
    paint.style=Paint.Style.FILL;paint.color=s.selection;c.drawRoundRect(r,radius,radius,paint)
    paint.color=s.paper;val b=maxOf(1f,cell*.08f);c.drawRect(r.left,r.top,r.right,r.top+b,paint);c.drawRect(r.left,r.top,r.left+b,r.bottom,paint)
    paint.style=Paint.Style.STROKE;paint.strokeWidth=maxOf(hair,cell*.045f);paint.color=s.ink;c.drawRoundRect(r,radius,radius,paint)
    when(g.mark(i)){
     MinesGame.Mark.FLAG->{flag(c,r,s.ink,s.accent);if(lost&&!g.isMine(i)){paint.style=Paint.Style.STROKE;paint.color=s.ink;paint.strokeWidth=cell*.07f;val k=cell*.2f;c.drawLine(r.left+k,r.top+k,r.right-k,r.bottom-k,paint);c.drawLine(r.right-k,r.top+k,r.left+k,r.bottom-k,paint)}}
     MinesGame.Mark.QUESTION->{text.color=s.muted;c.drawText("?",r.centerX(),r.centerY()-(text.descent()+text.ascent())/2,text)}
     else->{}
    }
   }
  }
  // Keyboard cursor: an accent frame, also shown after the game so the last move stays visible.
  val i=w.cursorCell();val x=ox+g.col(i)*cell;val y=oy+g.row(i)*cell;val k=maxOf(2*d,cell*.08f)
  paint.style=Paint.Style.STROKE;paint.strokeWidth=k;paint.color=if(isFocused||hasFocus())s.accent else s.muted
  c.drawRoundRect(x+k/2,y+k/2,x+cell-k/2,y+cell-k/2,radius,radius,paint)
  if(w.flagMode){paint.style=Paint.Style.STROKE;paint.strokeWidth=2*d;paint.color=s.accent;c.drawRect(ox-2*d,oy-2*d,ox+cell*g.cols+2*d,oy+cell*g.rows+2*d,paint)}
 }
 /** Pennant on a short pole with a foot, in ink line art with an accent fill. */
 private fun flag(c:Canvas,r:RectF,ink:Int,fill:Int){
  val u=r.width();val px=r.left+u*.36f;val top=r.top+u*.2f;val foot=r.top+u*.8f
  path.reset();path.moveTo(px,top);path.lineTo(r.left+u*.74f,top+u*.15f);path.lineTo(px,top+u*.3f);path.close()
  paint.style=Paint.Style.FILL;paint.color=fill;c.drawPath(path,paint)
  paint.style=Paint.Style.STROKE;paint.strokeWidth=maxOf(1f,u*.06f);paint.strokeJoin=Paint.Join.ROUND;paint.strokeCap=Paint.Cap.ROUND;paint.color=ink;c.drawPath(path,paint)
  c.drawLine(px,top,px,foot,paint);c.drawLine(r.left+u*.24f,foot,r.left+u*.6f,foot,paint)
 }
 /** Round mine with eight short spokes and a highlight. */
 private fun mine(c:Canvas,r:RectF,ink:Int,shine:Int){
  val cx=r.centerX();val cy=r.centerY();val rad=r.width()*.22f
  paint.style=Paint.Style.STROKE;paint.strokeWidth=maxOf(1f,r.width()*.07f);paint.strokeCap=Paint.Cap.ROUND;paint.color=ink
  for(k in 0 until 8){val a=Math.PI*k/4;val cs=Math.cos(a).toFloat();val sn=Math.sin(a).toFloat();c.drawLine(cx+cs*rad,cy+sn*rad,cx+cs*rad*1.6f,cy+sn*rad*1.6f,paint)}
  paint.style=Paint.Style.FILL;c.drawCircle(cx,cy,rad,paint);paint.color=shine;c.drawCircle(cx-rad*.35f,cy-rad*.35f,rad*.25f,paint)
 }
}
