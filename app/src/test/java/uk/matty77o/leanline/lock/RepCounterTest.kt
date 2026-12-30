package uk.matty77o.leanline.lock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random

class RepCounterTest {
    /** A real camera sends many frames per position; hold each pose for [n] frames. */
    private fun RepCounter.hold(b: Body, n: Int = 6) = repeat(n) { feed(b) }

    // Standing person, ~600 px tall in the frame. y grows downwards.
    private fun pose(armsUp: Boolean, feetApart: Boolean, kneeUpL: Boolean = false, kneeUpR: Boolean = false, squat: Boolean = false, lying: Boolean = false): Body {
        if (lying) return Body(Pt(100f, 500f), Pt(110f, 520f), Pt(300f, 510f), Pt(310f, 530f), Pt(420f, 520f), Pt(430f, 530f),
            Pt(520f, 520f), Pt(530f, 530f), Pt(60f, 540f), Pt(70f, 540f))
        val sh = 200f; val hip = 400f
        val wristY = if (armsUp) 100f else 420f
        val feet = if (feetApart) 140f else 40f
        val kneeY = { up: Boolean -> if (squat) 470f else if (up) 410f else 520f }
        val ankleY = 640f
        val kneeX = { side: Float -> if (squat) side * 90f else side * 30f }
        return Body(
            Pt(260f, sh), Pt(340f, sh), Pt(270f, hip), Pt(330f, hip),
            Pt(300f + kneeX(-1f), kneeY(kneeUpL)), Pt(300f + kneeX(1f), kneeY(kneeUpR)),
            Pt(300f - feet, ankleY), Pt(300f + feet, ankleY),
            Pt(230f, wristY), Pt(370f, wristY)
        )
    }

    @Test fun countsJumpingJacks() {
        val c = RepCounter(Move.JUMPING_JACKS)
        repeat(5) { c.hold(pose(armsUp = false, feetApart = false)); c.hold(pose(armsUp = true, feetApart = true)); c.hold(pose(armsUp = false, feetApart = false)) }
        assertEquals(5, c.reps)
    }

    @Test fun halfAJumpingJackDoesNotCount() {
        val c = RepCounter(Move.JUMPING_JACKS)
        repeat(4) { c.hold(pose(armsUp = true, feetApart = false)); c.hold(pose(armsUp = false, feetApart = false)) }
        assertEquals(0, c.reps)
    }

    @Test fun countsEachHighKnee() {
        val c = RepCounter(Move.HIGH_KNEES)
        repeat(3) { c.hold(pose(false, false, kneeUpL = true), 3); c.hold(pose(false, false), 3); c.hold(pose(false, false, kneeUpR = true), 3); c.hold(pose(false, false), 3) }
        assertEquals(6, c.reps)
    }

    @Test fun countsBurpees() {
        val c = RepCounter(Move.BURPEES)
        repeat(3) { c.hold(pose(false, false)); c.hold(pose(false, false, lying = true)); c.hold(pose(false, false)) }
        assertEquals(3, c.reps)
    }

    @Test fun everyLockBurnsAtLeast10Kcal() {
        val rnd = Random(3)
        listOf(60.0, 90.0, 120.0).forEach { kg ->
            Move.entries.forEach { m ->
                val n = m.reps(rnd, kg)
                assertTrue("$m at $kg kg: $n reps", n * m.kcalPerRep(kg) >= 10.0)
            }
        }
    }

    @Test fun locksOnlyBetween9And9WithA2HourGap() {
        val zone = ZoneId.of("Europe/London")
        val rnd = Random(7)
        val starts = listOf("2026-12-19T06:00:00Z", "2026-12-19T12:00:00Z", "2026-12-19T20:30:00Z", "2026-12-19T23:00:00Z")
        starts.forEach { s ->
            val now = Instant.parse(s).toEpochMilli()
            repeat(20) {
                val t = LockPrefs.nextLockTime(now, 3, zone, rnd)
                assertTrue(LockPrefs.inWindow(t, zone))
                assertTrue(t - now >= 2 * 3600_000L || Instant.ofEpochMilli(t).atZone(zone).hour == 9)
            }
        }
    }

    private fun frontOn(shoulderY: Float, hipY: Float) = Body(Pt(260f, shoulderY), Pt(340f, shoulderY), Pt(270f, hipY), Pt(330f, hipY),
        Pt(270f, hipY + 120f), Pt(330f, hipY + 120f), Pt(260f, 640f), Pt(340f, 640f), Pt(230f, shoulderY + 150f), Pt(370f, shoulderY + 150f))
    private val gone = Body(null, null, null, null, null, null, null, null, null, null)

    @Test fun burpeesFacingTheCamera() {
        val c = RepCounter(Move.BURPEES)
        repeat(4) {
            c.hold(frontOn(200f, 400f))                                 // standing
            c.hold(frontOn(330f, 470f), 2); c.hold(frontOn(460f, 510f)) // going down, plank seen from the front
            c.hold(frontOn(200f, 400f))                                 // jump back up
        }
        assertEquals(4, c.reps)
    }

    @Test fun burpeeCountsEvenIfYouDropOutOfView() {
        val c = RepCounter(Move.BURPEES)
        repeat(3) {
            c.hold(frontOn(200f, 400f)); c.hold(frontOn(300f, 450f), 2) // standing, heading down
            c.hold(gone, 4)                                             // camera loses you on the floor
            c.hold(frontOn(200f, 400f), 8)                              // back up
        }
        assertEquals(3, c.reps)
    }

    @Test fun justBobbingIsNotABurpee() {
        val c = RepCounter(Move.BURPEES)
        repeat(5) { c.hold(frontOn(200f, 400f)); c.hold(frontOn(240f, 420f)) }
        assertEquals(0, c.reps)
    }

    private fun squatPose(down: Boolean) = if (!down)
        Body(Pt(260f, 200f), Pt(340f, 200f), Pt(270f, 400f), Pt(330f, 400f), Pt(270f, 520f), Pt(330f, 520f),
            Pt(260f, 640f), Pt(340f, 640f), Pt(230f, 380f), Pt(370f, 380f))
    else Body(Pt(260f, 320f), Pt(340f, 320f), Pt(270f, 500f), Pt(330f, 500f), Pt(210f, 520f), Pt(390f, 520f),
            Pt(260f, 640f), Pt(340f, 640f), Pt(230f, 450f), Pt(370f, 450f))

    @Test fun countsRealSquats() {
        val c = RepCounter(Move.SQUATS)
        c.hold(squatPose(false), 10)
        repeat(4) { c.hold(squatPose(true), 8); c.hold(squatPose(false), 8) }
        assertEquals(4, c.reps)
    }

    @Test fun standingStillWithCameraWobbleCountsNothing() {
        val rnd = Random(42)
        fun wobble(b: Body, px: Float): Body {
            fun w(p: Pt?) = p?.let { Pt(it.x + (rnd.nextFloat() - 0.5f) * 2 * px, it.y + (rnd.nextFloat() - 0.5f) * 2 * px, 0.6f + rnd.nextFloat() * 0.4f) }
            return Body(w(b.lShoulder), w(b.rShoulder), w(b.lHip), w(b.rHip), w(b.lKnee), w(b.rKnee), w(b.lAnkle), w(b.rAnkle), w(b.lWrist), w(b.rWrist))
        }
        Move.entries.forEach { m ->
            val c = RepCounter(m)
            repeat(300) { c.feed(wobble(squatPose(false), 15f)) }
            assertEquals("$m counted reps while standing still", 0, c.reps)
        }
    }

    @Test fun aSingleGlitchyFrameIsIgnored() {
        val c = RepCounter(Move.SQUATS)
        repeat(20) { c.hold(squatPose(false), 5); c.feed(squatPose(true)); }
        assertEquals(0, c.reps)
    }

    // ---- the newer moves ----
    private val stand = squatPose(false)
    private fun shift(b: Body, dx: Float): Body {
        fun m(p: Pt?) = p?.let { Pt(it.x + dx, it.y) }
        return Body(m(b.lShoulder), m(b.rShoulder), m(b.lHip), m(b.rHip), m(b.lKnee), m(b.rKnee), m(b.lAnkle), m(b.rAnkle), m(b.lWrist), m(b.rWrist))
    }

    @Test fun countsButtKicks() {
        val c = RepCounter(Move.BUTT_KICKS)
        c.hold(stand, 3)   // standing still for a moment first, so Lemy learns your legs
        repeat(3) {
            c.hold(stand.copy(lAnkle = Pt(270f, 500f)), 3); c.hold(stand, 3)
            c.hold(stand.copy(rAnkle = Pt(330f, 500f)), 3); c.hold(stand, 3)
        }
        assertEquals(6, c.reps)
    }

    @Test fun buttKicksCountWhenTheHeelIsHardToSee() {
        // Facing the camera, a flicked heel is often only half-seen; it still counts.
        val c = RepCounter(Move.BUTT_KICKS)
        c.hold(stand, 4)
        repeat(3) {
            c.hold(stand.copy(lAnkle = Pt(270f, 520f, 0.4f)), 2); c.hold(stand, 3)
            c.hold(stand.copy(rAnkle = Pt(330f, 515f, 0.4f)), 2); c.hold(stand, 3)
        }
        assertEquals(6, c.reps)
    }

    @Test fun buttKicksWithOneLegOutOfView() {
        val c = RepCounter(Move.BUTT_KICKS)
        c.hold(stand.copy(rAnkle = null), 4)
        repeat(4) { c.hold(stand.copy(rAnkle = null, lAnkle = Pt(270f, 500f)), 2); c.hold(stand.copy(rAnkle = null), 3) }
        assertEquals(4, c.reps)
    }

    @Test fun fastButtKicksStillCount() {
        // One frame up is enough (quick kicks at 15 frames a second).
        val c = RepCounter(Move.BUTT_KICKS)
        c.hold(stand, 4)
        repeat(5) { c.hold(stand.copy(lAnkle = Pt(270f, 505f)), 1); c.hold(stand, 2); c.hold(stand.copy(rAnkle = Pt(330f, 505f)), 1); c.hold(stand, 2) }
        assertEquals(10, c.reps)
    }

    @Test fun highKneesAreNotButtKicks() {
        val c = RepCounter(Move.BUTT_KICKS)
        repeat(4) { c.hold(pose(false, false, kneeUpL = true), 3); c.hold(pose(false, false), 3) }
        assertEquals(0, c.reps)
    }

    @Test fun countsSkyPunches() {
        val c = RepCounter(Move.SKY_PUNCHES)
        repeat(4) { c.hold(stand.copy(lWrist = Pt(250f, 40f)), 3); c.hold(stand, 3); c.hold(stand.copy(rWrist = Pt(350f, 40f)), 3); c.hold(stand, 3) }
        assertEquals(8, c.reps)
    }

    @Test fun countsToeTouches() {
        val c = RepCounter(Move.TOE_TOUCHES)
        repeat(3) {
            c.hold(stand.copy(rWrist = Pt(270f, 560f)), 6); c.hold(stand, 6)
            c.hold(stand.copy(lWrist = Pt(330f, 560f)), 6); c.hold(stand, 6)
        }
        assertEquals(6, c.reps)
    }

    @Test fun reachingDownOnTheSameSideIsNotAToeTouch() {
        val c = RepCounter(Move.TOE_TOUCHES)
        repeat(4) { c.hold(stand.copy(rWrist = Pt(stand.rWrist!!.x, 560f)), 6); c.hold(stand, 6) }
        assertEquals(0, c.reps)
    }

    @Test fun countsSkaters() {
        val c = RepCounter(Move.SKATERS)
        c.hold(stand, 10)
        repeat(3) { c.hold(shift(stand, 90f), 9); c.hold(shift(stand, -90f), 9) }
        assertEquals(6, c.reps)
    }

    @Test fun countsLungesButNotSquats() {
        val lunge = Body(Pt(260f, 280f), Pt(340f, 280f), Pt(270f, 480f), Pt(330f, 480f), Pt(200f, 500f), Pt(340f, 580f),
            Pt(260f, 640f), Pt(340f, 640f), Pt(230f, 450f), Pt(370f, 450f))
        val c = RepCounter(Move.LUNGES)
        c.hold(stand, 10)
        repeat(4) { c.hold(lunge, 8); c.hold(stand, 8) }
        assertEquals(4, c.reps)
        val sq = RepCounter(Move.LUNGES)
        sq.hold(stand, 10)
        repeat(4) { sq.hold(squatPose(true), 8); sq.hold(stand, 8) }
        assertEquals(0, sq.reps)
    }

    // ---- mixed circuits ----
    @Test fun lockCircuitIsMixedAndBurnsAtLeast10() {
        listOf(60.0, 77.0, 120.0).forEach { kg ->
            repeat(50) { seed ->
                val steps = Circuit.forLock(Random(seed), kg)
                assertTrue("$steps", steps.size >= 2)
                assertTrue(steps.sumOf { it.kcal(kg) } >= 10.0 - 1e-9)
                steps.zipWithNext().forEach { (a, b) -> assertTrue("repeat in $steps", a.move != b.move) }
            }
        }
    }

    @Test fun earningCircuitAddsUpAndUsesManyMoves() {
        val steps = Circuit.forEarning(Random(7), 77.0, 200.0)
        assertTrue(steps.sumOf { it.kcal(77.0) } >= 200.0)
        assertTrue(steps.map { it.move }.toSet().size >= 6)
        steps.zipWithNext().forEach { (a, b) -> assertTrue(a.move != b.move) }
        steps.filter { it.move.paired }.forEach { assertEquals(0, it.reps % 2) }
    }

    @Test fun circuitsDifferEachTime() {
        val a = Circuit.forLock(Random(1), 77.0); val b = Circuit.forLock(Random(2), 77.0)
        assertTrue(a != b)
        assertEquals(a, Circuit.decode(Circuit.encode(a)))
    }

    @Test fun quickBurnUsesOnlyHardMovesAndIsFaster() {
        val q = Circuit.forEarning(Random(5), 77.0, 150.0, quick = true)
        assertTrue(q.all { it.move.met >= 7.0 })
        val full = Circuit.forEarning(Random(5), 77.0, 150.0)
        assertTrue(q.sumOf { it.reps * it.move.repSeconds } < full.sumOf { it.reps * it.move.repSeconds })
        // About 8–9 kcal a minute at 77 kg: 20 minutes is roughly 170–180 kcal.
        assertTrue(Circuit.quickKcal(20, 77.0) in 160.0..190.0)
    }

    private val tuck = Body(Pt(260f, 150f), Pt(340f, 150f), Pt(270f, 340f), Pt(330f, 340f), Pt(270f, 370f), Pt(330f, 370f),
        Pt(270f, 470f), Pt(330f, 470f), Pt(230f, 300f), Pt(370f, 300f))

    @Test fun countsTuckJumpBurpeesStartingStanding() {
        val c = RepCounter(Move.TUCK_JUMP_BURPEES)
        c.hold(stand, 10)
        repeat(3) { c.hold(pose(false, false, lying = true), 8); c.hold(stand, 4); c.hold(tuck, 4); c.hold(stand, 8) }
        assertEquals(3, c.reps)
    }

    @Test fun countsALowTuckWithFeetOutOfView() {
        // A real tuck jump that barely lifts the shoulders (leaning forward), feet out of the camera, caught in one frame.
        val lowTuck = Body(Pt(260f, 205f), Pt(340f, 205f), Pt(270f, 395f), Pt(330f, 395f), Pt(270f, 400f), Pt(330f, 400f),
            null, null, Pt(230f, 330f), Pt(370f, 330f))
        val c = RepCounter(Move.TUCK_JUMP_BURPEES)
        c.hold(stand, 10)
        repeat(3) { c.hold(pose(false, false, lying = true), 8); c.hold(stand, 4); c.hold(lowTuck, 1); c.hold(stand, 8) }
        assertEquals(3, c.reps)
    }

    @Test fun tuckJumpBurpeeNeedsTheTuck() {
        val c = RepCounter(Move.TUCK_JUMP_BURPEES)
        c.hold(stand, 10)
        repeat(3) { c.hold(pose(false, false, lying = true), 8); c.hold(stand, 12) }
        assertEquals(0, c.reps)
        assertEquals("Jump and tuck those knees up!", c.next)
    }

    @Test fun plainBurpeesStillCountWithATuckJumpToo() {
        val c = RepCounter(Move.BURPEES)
        c.hold(stand, 10)
        repeat(2) { c.hold(pose(false, false, lying = true), 8); c.hold(stand, 4); c.hold(tuck, 4); c.hold(stand, 8) }
        assertEquals(2, c.reps)
    }

    @Test fun gentleMovesOnlyForCSectionRecovery() {
        val gentle = Circuit.forLock(Random(5), 70.0, gentle = true)
        assertTrue(gentle.isNotEmpty() && gentle.all { it.move.gentle })
        assertTrue(Circuit.forLock(Random(5), 70.0).none { it.move.gentle })
        assertTrue(Circuit.GENTLE.none { it in setOf(Move.JUMPING_JACKS, Move.BURPEES, Move.TUCK_JUMP_BURPEES, Move.TOE_TOUCHES, Move.SKATERS, Move.SKY_PUNCHES) })
    }

    @Test fun countsMarchingAndMiniSquats() {
        val st = squatPose(false)
        val march = RepCounter(Move.MARCHING)
        repeat(3) { march.hold(st.copy(lKnee = Pt(270f, 460f))); march.hold(st); march.hold(st.copy(rKnee = Pt(330f, 460f))); march.hold(st) }
        assertEquals(6, march.reps)
        val ms = RepCounter(Move.MINI_SQUATS); ms.hold(st, 10)
        val half = Body(Pt(260f, 235f), Pt(340f, 235f), Pt(270f, 435f), Pt(330f, 435f), Pt(232f, 520f), Pt(368f, 520f), Pt(260f, 640f), Pt(340f, 640f), Pt(230f, 415f), Pt(370f, 415f))
        repeat(3) { ms.hold(half, 8); ms.hold(st, 8) }
        assertEquals(3, ms.reps)
    }

    // ---- Cheats that mustn't count ----
    private val deepSquat = Body(Pt(260f, 360f), Pt(340f, 360f), Pt(270f, 520f), Pt(330f, 520f), Pt(210f, 530f), Pt(390f, 530f),
        Pt(260f, 640f), Pt(340f, 640f), Pt(240f, 600f), Pt(360f, 600f))
    // Coming up fast from the squat with knees still bent: shoulders back to standing, feet still on the floor.
    private val risingBent = Body(Pt(260f, 190f), Pt(340f, 190f), Pt(270f, 380f), Pt(330f, 380f), Pt(250f, 440f), Pt(350f, 440f),
        Pt(260f, 640f), Pt(340f, 640f), Pt(230f, 300f), Pt(370f, 300f))

    @Test fun squattingAndStandingIsNotATuckJumpBurpee() {
        val c = RepCounter(Move.TUCK_JUMP_BURPEES)
        c.hold(stand, 10)
        repeat(5) { c.hold(deepSquat, 8); c.hold(risingBent, 4); c.hold(stand, 8) }
        assertEquals(0, c.reps)
    }

    @Test fun halfSquatsCantDragStandingDown() {
        val c = RepCounter(Move.TUCK_JUMP_BURPEES)
        c.hold(stand, 10)
        val halfSquat = Body(Pt(260f, 240f), Pt(340f, 240f), Pt(270f, 430f), Pt(330f, 430f), Pt(260f, 545f), Pt(340f, 545f),
            Pt(260f, 640f), Pt(340f, 640f), Pt(230f, 400f), Pt(370f, 400f))
        repeat(20) { c.hold(halfSquat, 6); c.hold(stand, 3) }
        repeat(3) { c.hold(deepSquat, 8); c.hold(risingBent, 4); c.hold(stand, 8) }
        assertEquals(0, c.reps)
    }

    @Test fun wigglingArmsInFrontIsNotASkyPunch() {
        val c = RepCounter(Move.SKY_PUNCHES)
        // Hands waving about in front of the face, elbows down at chest height.
        repeat(6) {
            c.hold(stand.copy(lWrist = Pt(280f, 110f), rWrist = Pt(320f, 130f), lElbow = Pt(250f, 260f), rElbow = Pt(350f, 260f)), 3)
            c.hold(stand.copy(lWrist = Pt(290f, 160f), rWrist = Pt(310f, 100f), lElbow = Pt(250f, 260f), rElbow = Pt(350f, 260f)), 3)
        }
        assertEquals(0, c.reps)
    }

    @Test fun properSkyPunchesWithElbowsCount() {
        val c = RepCounter(Move.SKY_PUNCHES)
        val chest = stand.copy(lWrist = Pt(270f, 230f), rWrist = Pt(330f, 230f), lElbow = Pt(240f, 300f), rElbow = Pt(360f, 300f))
        repeat(3) {
            c.hold(chest.copy(lWrist = Pt(255f, 20f), lElbow = Pt(258f, 110f)), 3); c.hold(chest, 3)
            c.hold(chest.copy(rWrist = Pt(345f, 20f), rElbow = Pt(342f, 110f)), 3); c.hold(chest, 3)
        }
        assertEquals(6, c.reps)
    }

    @Test fun bentArmHalfPunchDoesNotCount() {
        val c = RepCounter(Move.SKY_PUNCHES)
        val chest = stand.copy(lWrist = Pt(270f, 230f), rWrist = Pt(330f, 230f), lElbow = Pt(240f, 300f), rElbow = Pt(360f, 300f))
        // Fist up by the face but the elbow is out to the side at shoulder height: a bent arm, not a punch.
        repeat(4) { c.hold(chest.copy(lWrist = Pt(255f, 40f), lElbow = Pt(170f, 190f)), 3); c.hold(chest, 3) }
        assertEquals(0, c.reps)
    }
}
