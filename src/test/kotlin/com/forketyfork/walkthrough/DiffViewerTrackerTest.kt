package com.forketyfork.walkthrough

import com.intellij.openapi.Disposable
import com.intellij.openapi.util.CheckedDisposable
import com.intellij.openapi.util.Disposer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class DiffViewerTrackerTest {

    private val session: CheckedDisposable = Disposer.newCheckedDisposable("session")
    private val scheduled = mutableListOf<Runnable>()
    private var closeCount = 0
    private val tracker = DiffViewerTracker<Disposable>(
        sessionDisposable = session,
        runLater = { scheduled += it },
        closeWalkthrough = { closeCount += 1 },
    )

    @AfterEach
    fun tearDown() {
        Disposer.dispose(session)
    }

    private fun newViewer(): Disposable = Disposer.newDisposable("viewer")

    private fun runScheduled() {
        val pending = scheduled.toList()
        scheduled.clear()
        pending.forEach(Runnable::run)
    }

    @Test
    fun closesWalkthroughWhenActiveViewerIsDisposed() {
        val viewer = newViewer()
        tracker.track(viewer)

        Disposer.dispose(viewer)
        runScheduled()

        assertEquals(1, closeCount)
        assertNull(tracker.activeViewer)
    }

    @Test
    fun closeIsDeferredToALaterEventLoopTurn() {
        val viewer = newViewer()
        tracker.track(viewer)

        Disposer.dispose(viewer)

        assertEquals(0, closeCount)
    }

    @Test
    fun keepsWalkthroughWhenReplacementViewerAttachesBeforeTheDeferredCheck() {
        val first = newViewer()
        val second = newViewer()
        tracker.track(first)

        Disposer.dispose(first)
        tracker.track(second)
        runScheduled()

        assertEquals(0, closeCount)
        assertSame(second, tracker.activeViewer)
    }

    @Test
    fun keepsWalkthroughWhileAnotherDiffIsOpening() {
        val viewer = newViewer()
        tracker.track(viewer)
        tracker.markDiffOpening()

        Disposer.dispose(viewer)
        runScheduled()

        assertEquals(0, closeCount)
    }

    @Test
    fun closesWalkthroughOnceAFailedDiffOpenIsAcknowledged() {
        val viewer = newViewer()
        tracker.track(viewer)
        tracker.markDiffOpening()
        tracker.markDiffOpenFinished()

        Disposer.dispose(viewer)
        runScheduled()

        assertEquals(1, closeCount)
    }

    @Test
    fun ignoresDisposalOfAViewerThatIsNoLongerActive() {
        val first = newViewer()
        val second = newViewer()
        tracker.track(first)
        tracker.track(second)

        Disposer.dispose(first)
        runScheduled()

        assertEquals(0, closeCount)
        assertSame(second, tracker.activeViewer)
    }

    @Test
    fun doesNothingWhenTheSessionEndedBeforeTheDeferredCheck() {
        val viewer = newViewer()
        tracker.track(viewer)

        Disposer.dispose(viewer)
        Disposer.dispose(session)
        runScheduled()

        assertEquals(0, closeCount)
    }

    @Test
    fun endingTheSessionDoesNotCloseAgainWhenTheViewerLaterGoesAway() {
        val viewer = newViewer()
        tracker.track(viewer)

        Disposer.dispose(session)
        Disposer.dispose(viewer)
        runScheduled()

        assertEquals(0, closeCount)
    }
}
