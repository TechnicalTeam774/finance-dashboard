package io.github.technicalteam774.mizan;

import android.app.Notification;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import org.json.JSONArray;
import org.json.JSONObject;

/*
 * Some apps (Thndr, InstaPay) move money without an SMS and only show a
 * notification. Once the user turns on notification access for Mizan, this keeps
 * those few apps' notifications on the phone until the app reads them. Every
 * other app's notifications are ignored.
 */
public class MizanNotifs extends NotificationListenerService {
    static final String PREFS = "mizan_notifs";
    static final String KEY = "list";

    static boolean wanted(String pkg) {
        String p = pkg == null ? "" : pkg.toLowerCase();
        return p.contains("thndr") || p.contains("instapay");
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            if (sbn == null || !wanted(sbn.getPackageName())) return;
            Bundle x = sbn.getNotification().extras;
            if (x == null) return;
            CharSequence title = x.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence text = x.getCharSequence(Notification.EXTRA_BIG_TEXT);
            if (text == null) text = x.getCharSequence(Notification.EXTRA_TEXT);
            JSONObject o = new JSONObject();
            o.put("pkg", sbn.getPackageName());
            o.put("title", title == null ? "" : title.toString());
            o.put("text", text == null ? "" : text.toString());
            o.put("date", sbn.getPostTime());
            synchronized (MizanNotifs.class) {
                SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
                JSONArray a = new JSONArray(sp.getString(KEY, "[]"));
                a.put(o);
                JSONArray keep = new JSONArray();
                for (int i = Math.max(0, a.length() - 200); i < a.length(); i++) keep.put(a.get(i));
                sp.edit().putString(KEY, keep.toString()).apply();
            }
        } catch (Exception ignored) {
        }
    }
}
