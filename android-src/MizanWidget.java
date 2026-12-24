package io.github.technicalteam774.mizan;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import org.json.JSONObject;

/*
 * Home screen widget: what is free to spend today, and a button to log an expense.
 * The page works the numbers out and leaves one per day until the next payday, so
 * a new day shows its own number without opening the app.
 */
public class MizanWidget extends AppWidgetProvider {
    static final String PREFS = "mizan_widget";
    static final String KEY = "data";

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) m.updateAppWidget(id, build(c));
    }

    static void refresh(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, MizanWidget.class));
        for (int id : ids) m.updateAppWidget(id, build(c));
    }

    private static RemoteViews build(Context c) {
        String label = "ميزان", value = "افتح التطبيق";
        try {
            JSONObject o = new JSONObject(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "{}"));
            String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            JSONObject days = o.optJSONObject("days");
            label = o.optString("label", label);
            value = days != null && days.has(today) ? days.getString(today) : o.optString("none", value);
        } catch (Exception e) {
            // Unreadable data: keep the plain "open the app" text.
        }
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.mizan_widget);
        v.setTextViewText(R.id.mizan_w_label, label);
        v.setTextViewText(R.id.mizan_w_value, value);
        v.setOnClickPendingIntent(R.id.mizan_w_root, open(c, "home", 7101));
        v.setOnClickPendingIntent(R.id.mizan_w_add, open(c, "add", 7102));
        return v;
    }

    private static PendingIntent open(Context c, String to, int code) {
        Intent i = new Intent(c, MainActivity.class);
        i.setAction("io.github.technicalteam774.mizan.WIDGET_" + to);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        i.putExtra("mizan_to", to);
        return PendingIntent.getActivity(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
