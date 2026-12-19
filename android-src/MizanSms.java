package io.github.technicalteam774.mizan;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import androidx.core.app.NotificationManagerCompat;
import org.json.JSONArray;
import android.database.Cursor;
import android.net.Uri;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

/*
 * Reads the phone's SMS inbox on the device, only when the app asks and only
 * after the user grants READ_SMS. Nothing here sends anything anywhere: the
 * page parses the bank / wallet / InstaPay messages and keeps just the amount,
 * date and a short hint.
 */
@CapacitorPlugin(name = "MizanSms", permissions = { @Permission(strings = { Manifest.permission.READ_SMS }, alias = "sms"), @Permission(strings = { Manifest.permission.RECEIVE_SMS }, alias = "recv") })
public class MizanSms extends Plugin {
    // Set by MainActivity when the app is opened from a transaction notification.
    static volatile String openTo = null;
    // Same words the page skips (SMS_SKIP in index.html): one-time codes and passwords.
    static final java.util.regex.Pattern SECRET = java.util.regex.Pattern.compile(
        "\\botp\\b|one[- ]?time|verification|password|passcode|\\bpin\\b|كود|رمز|كلمة (السر|المرور)",
        java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.UNICODE_CASE);


    @PluginMethod
    public void state(PluginCall call) {
        JSObject r = new JSObject();
        r.put("granted", getPermissionState("sms") == PermissionState.GRANTED);
        call.resolve(r);
    }

    @PluginMethod
    public void ask(PluginCall call) {
        if (getPermissionState("sms") == PermissionState.GRANTED) {
            state(call);
            return;
        }
        requestPermissionForAlias("sms", call, "askDone");
    }

    @PermissionCallback
    private void askDone(PluginCall call) {
        state(call);
    }

    // since: epoch ms; returns messages newer than that, newest first, at most `max`.
    @PluginMethod
    public void read(PluginCall call) {
        if (getPermissionState("sms") != PermissionState.GRANTED) {
            call.reject("no_permission");
            return;
        }
        long since = call.getLong("since", 0L);
        int max = Math.min(call.getInt("max", 300), 20000);
        JSArray out = new JSArray();
        Cursor c = null;
        try {
            c = getContext().getContentResolver().query(
                Uri.parse("content://sms/inbox"),
                new String[] { "_id", "address", "body", "date" },
                "date > ?",
                new String[] { String.valueOf(since) },
                "date DESC"
            );
            int n = 0;
            while (c != null && c.moveToNext() && n < max) {
                // Login codes never reach the page: the page drops them anyway, so
                // nothing changes for the user, and a bug in the page can't read them.
                String body = c.getString(2);
                if (body != null && SECRET.matcher(body).find()) continue;
                JSObject m = new JSObject();
                m.put("id", c.getString(0));
                m.put("from", c.getString(1));
                m.put("body", c.getString(2));
                m.put("date", c.getLong(3));
                out.put(m);
                n++;
            }
        } catch (Exception e) {
            call.reject("read_failed", e);
            return;
        } finally {
            if (c != null) c.close();
        }
        JSObject r = new JSObject();
        r.put("messages", out);
        call.resolve(r);
    }

    // Notification access (for Thndr / InstaPay app alerts).
    @PluginMethod
    public void notifState(PluginCall call) {
        JSObject r = new JSObject();
        r.put("granted", NotificationManagerCompat.getEnabledListenerPackages(getContext()).contains(getContext().getPackageName()));
        call.resolve(r);
    }

    @PluginMethod
    public void notifOpen(PluginCall call) {
        Intent i = new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        getContext().startActivity(i);
        call.resolve();
    }

    // Hands over the kept notifications and forgets them.
    @PluginMethod
    public void notifRead(PluginCall call) {
        JSObject r = new JSObject();
        try {
            synchronized (MizanNotifs.class) {
                SharedPreferences sp = getContext().getSharedPreferences(MizanNotifs.PREFS, android.content.Context.MODE_PRIVATE);
                JSArray out = new JSArray(sp.getString(MizanNotifs.KEY, "[]"));
                sp.edit().putString(MizanNotifs.KEY, "[]").apply();
                r.put("items", out);
            }
        } catch (Exception e) {
            r.put("items", new JSArray());
        }
        call.resolve(r);
    }

    // Instant notification for each new bank message (needs RECEIVE_SMS).
    @PluginMethod
    public void instant(PluginCall call) {
        boolean on = Boolean.TRUE.equals(call.getBoolean("on", false));
        getContext().getSharedPreferences(MizanNotifs.PREFS, android.content.Context.MODE_PRIVATE).edit().putBoolean("instant", on).apply();
        if (on && getPermissionState("recv") != PermissionState.GRANTED) {
            requestPermissionForAlias("recv", call, "recvDone");
            return;
        }
        recvDone(call);
    }

    @PermissionCallback
    private void recvDone(PluginCall call) {
        JSObject r = new JSObject();
        r.put("granted", getPermissionState("recv") == PermissionState.GRANTED);
        call.resolve(r);
    }

    @PluginMethod
    public void takeOpen(PluginCall call) {
        JSObject r = new JSObject();
        r.put("to", openTo == null ? "" : openTo);
        openTo = null;
        call.resolve(r);
    }
}
