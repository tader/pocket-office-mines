package nl.tader.mines

import kotlin.random.Random

/** A board size; [id] keys the best times ("beginner", "intermediate", "expert" or "custom"). */
data class MinesLevel(val id:String,val cols:Int,val rows:Int,val mines:Int){
 companion object {
  const val BEGINNER="beginner";const val INTERMEDIATE="intermediate";const val EXPERT="expert";const val CUSTOM="custom"
  val beginner=MinesLevel(BEGINNER,9,9,10)
  val intermediate=MinesLevel(INTERMEDIATE,16,16,40)
  /** Expert keeps 16 rows and widens to the field's aspect ratio (a landscape screen gives ~30 columns),
   *  at the classic density of 99 mines on 30×16. */
  fun expert(aspect:Float):MinesLevel{val rows=16;val cols=Math.round(rows*aspect.coerceIn(1f,3f)).coerceIn(16,48);return MinesLevel(EXPERT,cols,rows,Math.round(cols*rows*99f/480f))}
  /** Custom sizes are clamped to 5..60 × 5..30 and leave at least the 3×3 first-click area free. */
  fun custom(cols:Int,rows:Int,mines:Int):MinesLevel{val c=cols.coerceIn(5,60);val r=rows.coerceIn(5,30);return MinesLevel(CUSTOM,c,r,mines.coerceIn(1,c*r-9))}
 }
}

/** Pure minesweeper rules: no Android types, seeded [random], time passed in by the caller (ms). */
class MinesGame(val level:MinesLevel,private val random:Random=Random.Default){
 enum class State { READY, PLAYING, WON, LOST }
 enum class Mark { NONE, FLAG, QUESTION }
 val cols=level.cols;val rows=level.rows;val size=cols*rows
 private val mine=BooleanArray(size)
 private val open=BooleanArray(size)
 private val marks=Array(size){Mark.NONE}
 private val near=IntArray(size)
 var state=State.READY;private set
 /** Cell whose mine went off, or -1. */
 var exploded=-1;private set
 private var placed=false
 private var startedAt=0L
 private var endedAt=0L
 var opened=0;private set
 val flags get()=marks.count{it==Mark.FLAG}
 /** "Mijnen" counter: mines minus flags; negative when the player over-flags. */
 val minesLeft get()=level.mines-flags
 val over get()=state==State.WON||state==State.LOST

 fun index(col:Int,row:Int)=row*cols+col
 fun col(i:Int)=i%cols
 fun row(i:Int)=i/cols
 fun isMine(i:Int)=mine[i]
 fun isOpen(i:Int)=open[i]
 fun mark(i:Int)=marks[i]
 fun count(i:Int)=near[i]
 fun neighbours(i:Int):List<Int>{val c=col(i);val r=row(i);val out=ArrayList<Int>(8)
  for(dr in -1..1)for(dc in -1..1){if(dr==0&&dc==0)continue;val x=c+dc;val y=r+dr;if(x in 0 until cols&&y in 0 until rows)out+=index(x,y)};return out}
 /** Whole seconds on the clock: 0 before the first reveal, frozen when the game ends. */
 fun seconds(now:Long)=when(state){State.READY->0L;State.PLAYING->(now-startedAt)/1000;else->(endedAt-startedAt)/1000}.coerceIn(0L,999*60L)

 /** Mines are laid on the first reveal, never on [first] or (when room allows) its neighbours, so it opens an area. */
 private fun place(first:Int){
  val keep=(neighbours(first)+first).toSet().takeIf{size-it.size>=level.mines}?:setOf(first)
  val free=(0 until size).filter{it !in keep}.shuffled(random)
  free.take(level.mines).forEach{mine[it]=true}
  for(i in 0 until size)near[i]=neighbours(i).count{mine[it]}
  placed=true
 }
 /** Test hook: lays mines at fixed cells instead of at random on the first reveal. */
 fun layMines(cells:Collection<Int>){require(!placed);cells.forEach{mine[it]=true};for(i in 0 until size)near[i]=neighbours(i).count{mine[it]};placed=true}

 /** Opens [i]; an empty cell opens its whole empty region and the numbers around it. Returns true when anything changed. */
 fun reveal(i:Int,now:Long):Boolean{
  if(over||open[i]||marks[i]==Mark.FLAG)return false
  if(!placed)place(i)
  if(state==State.READY){state=State.PLAYING;startedAt=now}
  if(mine[i]){lose(i,now);return true}
  flood(i);checkWin(now);return true
 }
 private fun flood(start:Int){
  val queue=ArrayDeque<Int>();queue.add(start)
  while(queue.isNotEmpty()){val i=queue.removeFirst();if(open[i]||mine[i]||marks[i]==Mark.FLAG)continue
   open[i]=true;marks[i]=Mark.NONE;opened++
   if(near[i]==0)neighbours(i).filterTo(queue){!open[it]}}
 }
 /** On an open number whose flags around it equal the number: opens every other covered neighbour. */
 fun chord(i:Int,now:Long):Boolean{
  if(over||!open[i]||near[i]==0)return false
  val around=neighbours(i);if(around.count{marks[it]==Mark.FLAG}!=near[i])return false
  val targets=around.filter{!open[it]&&marks[it]!=Mark.FLAG};if(targets.isEmpty())return false
  targets.firstOrNull{mine[it]}?.let{lose(it,now);return true}
  targets.forEach{flood(it)};checkWin(now);return true
 }
 /** Cycles a covered cell: none, flag, question mark (when [questions]), none. */
 fun toggleMark(i:Int,questions:Boolean=true):Boolean{
  if(over||open[i])return false
  marks[i]=when(marks[i]){Mark.NONE->Mark.FLAG;Mark.FLAG->if(questions)Mark.QUESTION else Mark.NONE;Mark.QUESTION->Mark.NONE};return true
 }
 private fun lose(i:Int,now:Long){exploded=i;state=State.LOST;endedAt=now}
 private fun checkWin(now:Long){if(opened==size-level.mines){state=State.WON;endedAt=now;for(j in 0 until size)if(mine[j])marks[j]=Mark.FLAG}}
}

/** Best time per level key, in seconds; the pure ranking rule kept apart for tests. */
object MinesRecords {
 fun key(level:MinesLevel)=if(level.id==MinesLevel.CUSTOM)"custom-${level.cols}x${level.rows}-${level.mines}" else level.id
 fun improves(previous:Long?,seconds:Long)=previous==null||seconds<previous
 fun clock(seconds:Long)="%02d:%02d".format(seconds/60,seconds%60)
}
