package cz.recaption

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.View
import android.view.WindowInsets

/**
 * Appka cílí na Android 16 (targetSdk 36, od 1.3.8 – Play Protect varuje u appek pro starší Android): od Androidu 15
 * kreslí každá obrazovka i pod stavovou a navigační lištu a vypnout to nejde. Obsah každé obrazovky proto dostane
 * okraje podle lišt, výřezu displeje a klávesnice (dřív to dělal systém sám, i `adjustResize`) – vypadá jako dřív.
 * Jen Android 15+ ([App]); na televizi lišty nejsou, okraje vyjdou nulové.
 */
object SystemBarsPadding : Application.ActivityLifecycleCallbacks {
    override fun onActivityPostCreated(activity: Activity, savedInstanceState: Bundle?) {
        val content = activity.findViewById<View>(android.R.id.content) ?: return
        content.setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            val ime = insets.getInsets(WindowInsets.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            WindowInsets.CONSUMED
        }
        content.requestApplyInsets()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivityStarted(activity: Activity) {}
    override fun onActivityResumed(activity: Activity) {}
    override fun onActivityPaused(activity: Activity) {}
    override fun onActivityStopped(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}
}
