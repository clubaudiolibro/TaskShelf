package it.clubaudiolibro.provawidget

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout

/** Mostra il widget di TaskShelf come farebbe la Home. */
class HomeActivity : Activity() {
    private lateinit var host: AppWidgetHost

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        host = AppWidgetHost(this, 1)
        host.deleteHost()
        val manager = AppWidgetManager.getInstance(this)
        val id = host.allocateAppWidgetId()
        val screen = resources.configuration
        val options = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, screen.screenWidthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, screen.screenWidthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, HEIGHT)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, HEIGHT)
        }
        val widget = ComponentName("it.clubaudiolibro.taskshelf", "it.clubaudiolibro.taskshelf.widget.TaskWidgetReceiver")
        check(manager.bindAppWidgetIdIfAllowed(id, widget, options)) { "manca: adb shell appwidget grantbind --package $packageName --user 0" }
        val view = host.createView(this, id, manager.getAppWidgetInfo(id)).apply { setPadding(0, 0, 0, 0) }
        val height = (HEIGHT * resources.displayMetrics.density).toInt()
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(0xFF8D8FC4.toInt())
            addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, height, Gravity.CENTER))
        })
        host.startListening()
    }

    override fun onDestroy() {
        host.stopListening()
        super.onDestroy()
    }

    private companion object {
        const val HEIGHT = 380
    }
}
