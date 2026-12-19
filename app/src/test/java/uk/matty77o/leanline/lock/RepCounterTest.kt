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
}
