package com.example.oldmusic;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;

// Home-screen widget: spinning disc, song name and buttons
public class MusicWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        m.updateAppWidget(ids, Panel.build(c, MusicService.inst, false));
    }
}
