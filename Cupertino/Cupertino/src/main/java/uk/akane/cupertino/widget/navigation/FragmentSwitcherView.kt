package uk.akane.cupertino.widget.navigation

import android.content.Context
import android.util.AttributeSet
import android.widget.FrameLayout
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import java.util.UUID

class FragmentSwitcherView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private lateinit var fragmentManager: FragmentManager
    private val baseTags = mutableListOf<String>()
    private val stacks = mutableListOf<MutableList<String>>()
    private var currentTabIndex = 0
    private var isPredictiveBacking = false

    fun setup(
        activity: FragmentActivity,
        fragments: List<Fragment>,
        tags: List<String>
    ) {
        fragmentManager = activity.supportFragmentManager
        baseTags.clear()
        stacks.clear()

        val tx = fragmentManager.beginTransaction()
        fragments.forEachIndexed { index, fragment ->
            val tag = tags.getOrElse(index) { "tab_$index" }
            baseTags.add(tag)
            stacks.add(mutableListOf(tag))
            val existing = fragmentManager.findFragmentByTag(tag)
            if (existing == null) {
                tx.add(id, fragment, tag)
                if (index != 0) tx.hide(fragment)
            } else {
                if (index != 0) tx.hide(existing) else tx.show(existing)
            }
        }
        tx.commitNowAllowingStateLoss()
        currentTabIndex = 0
    }

    fun switchBaseFragment(index: Int) {
        if (index !in stacks.indices || index == currentTabIndex) return
        val currentTopTag = stacks[currentTabIndex].lastOrNull()
        val targetTopTag = stacks[index].lastOrNull()
        val tx = fragmentManager.beginTransaction()
        currentTopTag?.let { tag ->
            fragmentManager.findFragmentByTag(tag)?.let { tx.hide(it) }
        }
        targetTopTag?.let { tag ->
            fragmentManager.findFragmentByTag(tag)?.let { tx.show(it) }
        }
        tx.commitNowAllowingStateLoss()
        currentTabIndex = index
    }

    fun addFragmentToCurrentStack(fragment: Fragment) {
        if (!::fragmentManager.isInitialized || stacks.isEmpty()) return
        val stack = stacks[currentTabIndex]
        val prevTag = stack.lastOrNull()
        val newTag = "${baseTags[currentTabIndex]}_${UUID.randomUUID()}"
        stack.add(newTag)

        val tx = fragmentManager.beginTransaction()
        tx.setCustomAnimations(
            android.R.anim.fade_in,
            android.R.anim.fade_out
        )
        prevTag?.let { tag ->
            fragmentManager.findFragmentByTag(tag)?.let { tx.hide(it) }
        }
        tx.add(id, fragment, newTag)
        tx.commitAllowingStateLoss()
    }

    fun popBackTopFragmentIfExists(): Boolean {
        if (!::fragmentManager.isInitialized || stacks.isEmpty()) return false
        val stack = stacks[currentTabIndex]
        if (stack.size <= 1) return false

        val topTag = stack.removeAt(stack.lastIndex)
        val newTopTag = stack.lastOrNull()
        val tx = fragmentManager.beginTransaction()
        tx.setCustomAnimations(
            android.R.anim.fade_in,
            android.R.anim.fade_out
        )
        fragmentManager.findFragmentByTag(topTag)?.let { tx.remove(it) }
        newTopTag?.let { tag ->
            fragmentManager.findFragmentByTag(tag)?.let { tx.show(it) }
        }
        tx.commitAllowingStateLoss()
        return true
    }

    fun startPredictiveBack() {
        val stack = stacks.getOrNull(currentTabIndex) ?: return
        if (stack.size <= 1) return
        isPredictiveBacking = true
    }

    fun updatePredictiveBack(progress: Float) {
        if (!isPredictiveBacking) return
        val topTag = stacks.getOrNull(currentTabIndex)?.lastOrNull() ?: return
        val topView = fragmentManager.findFragmentByTag(topTag)?.view ?: return
        val clamped = progress.coerceIn(0f, 1f)
        topView.translationX = width * clamped * 0.35f
        topView.alpha = 1f - clamped * 0.25f
    }

    fun cancelPredictiveBack() {
        if (!isPredictiveBacking) return
        isPredictiveBacking = false
        val topTag = stacks.getOrNull(currentTabIndex)?.lastOrNull() ?: return
        val topView = fragmentManager.findFragmentByTag(topTag)?.view ?: return
        topView.animate().translationX(0f).alpha(1f).setDuration(150L).start()
    }

    fun commitPredictiveBack(): Boolean {
        if (!isPredictiveBacking) return false
        isPredictiveBacking = false
        return popBackTopFragmentIfExists()
    }
}
