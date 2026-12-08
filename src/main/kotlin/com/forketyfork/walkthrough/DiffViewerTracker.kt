package com.forketyfork.walkthrough

import com.intellij.openapi.Disposable
import com.intellij.openapi.util.CheckedDisposable
import com.intellij.openapi.util.Disposer
import java.lang.ref.WeakReference

/**
 * Tracks the diff viewer a diff walkthrough is currently anchored in and ends the walkthrough when
 * that viewer goes away, i.e. when its diff tab is closed. All methods are meant to run on the EDT.
 *
 * A viewer is also disposed when the diff is re-rendered in the same tab (e.g. switching
 * side-by-side/unified), and the replacement attaches in the same EDT turn. The decision is therefore
 * deferred through [runLater]: the walkthrough is closed only if, by then, no viewer is active and no
 * new diff is being opened.
 */
internal class DiffViewerTracker<V : Disposable>(
    private val sessionDisposable: CheckedDisposable,
    private val runLater: (Runnable) -> Unit,
    private val closeWalkthrough: () -> Unit,
) {
    var activeViewer: V? = null
        private set

    // True between asking DiffManager to open a diff and that diff either attaching a viewer or failing.
    private var diffOpening = false

    fun markDiffOpening() {
        diffOpening = true
    }

    fun markDiffOpenFinished() {
        diffOpening = false
    }

    fun track(viewer: V) {
        diffOpening = false
        if (activeViewer === viewer) return
        activeViewer = viewer
        // Register under the viewer only: a Disposable has a single parent, so registering it under
        // the session as well would move it there and closing the diff tab would never reach it.
        // It holds this tracker weakly so a still-open diff viewer cannot keep the session graph
        // reachable after the session itself has been closed.
        Disposer.register(viewer, createViewerDisposedCallback(WeakReference(this), viewer))
    }

    // Called from the callback below via `WeakReference<DiffViewerTracker<V>>.get()?.…`.
    // Qodana's UnusedSymbol inspection can't resolve the call target through the weak reference
    // (the generic is erased to `Object?`), so it flags the function as unused — suppress here.
    @Suppress("unused")
    fun viewerDisposed(viewer: V) {
        if (activeViewer !== viewer) return
        activeViewer = null
        runLater {
            if (!sessionDisposable.isDisposed && activeViewer == null && !diffOpening) {
                closeWalkthrough()
            }
        }
    }
}

private fun <V : Disposable> createViewerDisposedCallback(
    trackerRef: WeakReference<DiffViewerTracker<V>>,
    viewer: V,
): Disposable = Disposable {
    trackerRef.get()?.viewerDisposed(viewer)
    trackerRef.clear()
}
