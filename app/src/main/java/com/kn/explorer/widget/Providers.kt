package com.kn.explorer.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle

abstract class KnWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { WidgetRenderer.update(context, mgr, it) }
    }
    override fun onAppWidgetOptionsChanged(context: Context, mgr: AppWidgetManager, id: Int, o: Bundle) {
        WidgetRenderer.update(context, mgr, id)
    }
    override fun onDeleted(context: Context, ids: IntArray) {
        ids.forEach { WidgetStore.remove(context, it) }
    }
}

class FolderWidget : KnWidgetProvider()
class RecentWidget : KnWidgetProvider()
class StorageWidget : KnWidgetProvider()
class ShortcutsWidget : KnWidgetProvider()
