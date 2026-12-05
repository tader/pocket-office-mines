package nl.tader.mines

import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class MinesGameTest {
 @Test fun firstClickIsAlwaysSafeAndOpensAnArea(){
  for(seed in 0 until 200){
   val g=MinesGame(MinesLevel.beginner,Random(seed))
   val first=g.index(seed%9,(seed/9)%9)
   assertTrue(g.reveal(first,0))
   assertNotEquals(MinesGame.State.LOST,g.state)
   assertFalse(g.isMine(first));assertTrue(g.neighbours(first).none{g.isMine(it)})
   assertEquals(0,g.count(first));assertTrue("seed $seed opened only one cell",g.opened>1)
   assertEquals(10,(0 until g.size).count{g.isMine(it)})
  }
 }
 @Test fun crowdedBoardStillSparesTheFirstCell(){
  val g=MinesGame(MinesLevel.custom(5,5,16),Random(3))
  g.reveal(12,0);assertFalse(g.isMine(12));assertEquals(16,(0 until g.size).count{g.isMine(it)})
 }
 @Test fun sameSeedSameBoard(){
  val a=MinesGame(MinesLevel.intermediate,Random(42));val b=MinesGame(MinesLevel.intermediate,Random(42))
  a.reveal(0,0);b.reveal(0,0);assertEquals((0 until a.size).filter{a.isMine(it)},(0 until b.size).filter{b.isMine(it)})
 }
 @Test fun floodFillStopsAtNumbersAndFlags(){
  // 5×5, one mine in the bottom-right corner: a click top-left opens all but the mine.
  val g=MinesGame(MinesLevel.custom(5,5,1));g.layMines(listOf(24))
  g.toggleMark(g.index(0,4));g.reveal(0,0)
  assertFalse(g.isOpen(g.index(0,4)));assertEquals(MinesGame.Mark.FLAG,g.mark(g.index(0,4)))
  assertTrue(g.isOpen(g.index(3,3)));assertEquals(1,g.count(g.index(3,3)))
  assertEquals(23,g.opened);assertEquals(MinesGame.State.PLAYING,g.state)
 }
 @Test fun floodFillDoesNotCrossANumberWall(){
  // Mines in column 2 split the board: the left side opens, the right side stays covered.
  val g=MinesGame(MinesLevel.custom(5,5,5));g.layMines((0..4).map{g.index(2,it)})
  g.reveal(0,0);assertTrue(g.isOpen(g.index(1,4)));assertFalse(g.isOpen(g.index(3,0)));assertEquals(10,g.opened)
 }
 @Test fun chordOpensAroundASatisfiedNumber(){
  val g=MinesGame(MinesLevel.custom(5,5,2));g.layMines(listOf(g.index(0,0),g.index(4,4)))
  val one=g.index(1,1);g.reveal(one,0);assertEquals(1,g.opened)
  assertFalse("unsatisfied number must not chord",g.chord(one,0))
  g.toggleMark(g.index(0,0));assertTrue(g.chord(one,0))
  assertTrue(g.isOpen(g.index(2,2)));assertTrue(g.isOpen(g.index(0,1)));assertFalse(g.isOpen(g.index(4,4)))
 }
 @Test fun chordOnAWrongFlagLoses(){
  val g=MinesGame(MinesLevel.custom(5,5,2));g.layMines(listOf(g.index(0,0),g.index(4,4)))
  val one=g.index(1,1);g.reveal(one,0);g.toggleMark(g.index(1,0));g.chord(one,5000)
  assertEquals(MinesGame.State.LOST,g.state);assertEquals(g.index(0,0),g.exploded);assertEquals(5L,g.seconds(99_000))
 }
 @Test fun revealingAMineLosesAndFreezesTheGame(){
  val g=MinesGame(MinesLevel.custom(5,5,1));g.layMines(listOf(7))
  g.reveal(7,0);assertEquals(MinesGame.State.LOST,g.state);assertFalse(g.reveal(0,10));assertFalse(g.toggleMark(0))
 }
 @Test fun winWhenEverySafeCellIsOpenFlagsAllMines(){
  val g=MinesGame(MinesLevel.custom(5,5,2));g.layMines(listOf(0,24))
  g.reveal(12,1000);assertEquals(MinesGame.State.WON,g.state)
  assertEquals(MinesGame.Mark.FLAG,g.mark(0));assertEquals(MinesGame.Mark.FLAG,g.mark(24));assertEquals(0,g.minesLeft)
 }
 @Test fun flaggedCellsAreNotRevealedAndMarksCycle(){
  val g=MinesGame(MinesLevel.beginner,Random(1))
  assertTrue(g.toggleMark(5));assertFalse(g.reveal(5,0));assertEquals(MinesGame.State.READY,g.state)
  g.toggleMark(5);assertEquals(MinesGame.Mark.QUESTION,g.mark(5));g.toggleMark(5);assertEquals(MinesGame.Mark.NONE,g.mark(5))
  g.toggleMark(5,questions=false);g.toggleMark(5,questions=false);assertEquals(MinesGame.Mark.NONE,g.mark(5))
 }
 @Test fun countersTrackFlagsMinesAndTime(){
  val g=MinesGame(MinesLevel.beginner,Random(7))
  assertEquals(0L,g.seconds(50_000));assertEquals(10,g.minesLeft)
  repeat(3){g.toggleMark(g.index(it,8))};assertEquals(3,g.flags);assertEquals(7,g.minesLeft)
  g.reveal(g.index(8,0),2_000);assertNotEquals(MinesGame.State.LOST,g.state)
  assertEquals(4L,g.seconds(6_500))
 }
 @Test fun levelsAndRecords(){
  assertEquals(MinesLevel(MinesLevel.EXPERT,32,16,106),MinesLevel.expert(2f))
  assertEquals(MinesLevel(MinesLevel.EXPERT,30,16,99),MinesLevel.expert(1.875f))
  assertEquals(MinesLevel(MinesLevel.CUSTOM,60,5,291),MinesLevel.custom(99,1,999))
  assertEquals("expert",MinesRecords.key(MinesLevel.expert(2f)));assertEquals("custom-10x8-12",MinesRecords.key(MinesLevel.custom(10,8,12)))
  assertTrue(MinesRecords.improves(null,50));assertTrue(MinesRecords.improves(60,50));assertFalse(MinesRecords.improves(50,50))
  assertEquals("01:05",MinesRecords.clock(65))
 }
}
