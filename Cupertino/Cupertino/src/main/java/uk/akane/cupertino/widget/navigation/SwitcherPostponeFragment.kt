package uk.akane.cupertino.widget.navigation

import androidx.fragment.app.Fragment

open class SwitcherPostponeFragment : Fragment() {
    private var postponed = false
    private var contentLoaded = false
    private var readyCallback: (() -> Unit)? = null

    fun postponeSwitcherAnimation() {
        postponed = true
    }

    fun notifyContentLoaded() {
        contentLoaded = true
        readyCallback?.invoke()
        readyCallback = null
    }

    internal fun runWhenReady(action: () -> Unit) {
        if (!postponed || contentLoaded) {
            action()
        } else {
            readyCallback = action
        }
    }
}
