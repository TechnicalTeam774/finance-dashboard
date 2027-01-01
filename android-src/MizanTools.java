package io.github.technicalteam774.mizan;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.speech.RecognizerIntent;
import androidx.activity.result.ActivityResult;
import androidx.annotation.NonNull;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/* Phone features the page can't reach by itself. */
@CapacitorPlugin(name = "MizanTools")
public class MizanTools extends Plugin {
    // Fingerprint or face, with the phone's own PIN / pattern as the way in when they fail.
    private static final int LOCK = BiometricManager.Authenticators.BIOMETRIC_WEAK | BiometricManager.Authenticators.DEVICE_CREDENTIAL;

    // ok: the phone has a screen lock we can ask for.
    @PluginMethod
    public void lockState(PluginCall call) {
        JSObject r = new JSObject();
        r.put("ok", BiometricManager.from(getContext()).canAuthenticate(LOCK) == BiometricManager.BIOMETRIC_SUCCESS);
        call.resolve(r);
    }

    @PluginMethod
    public void unlock(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            try {
                BiometricPrompt p = new BiometricPrompt(getActivity(), ContextCompat.getMainExecutor(getContext()),
                    new BiometricPrompt.AuthenticationCallback() {
                        @Override
                        public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                            done(call, true);
                        }

                        @Override
                        public void onAuthenticationError(int code, @NonNull CharSequence msg) {
                            done(call, false);
                        }
                    });
                p.authenticate(new BiometricPrompt.PromptInfo.Builder()
                    .setTitle(call.getString("title", "ميزان"))
                    .setAllowedAuthenticators(LOCK)
                    .build());
            } catch (Exception e) {
                call.reject("unlock_failed", e);
            }
        });
    }

    private void done(PluginCall call, boolean ok) {
        JSObject r = new JSObject();
        r.put("ok", ok);
        call.resolve(r);
    }

    // With the lock on, the app's picture in the recent-apps list is blank (Android 13+).
    @PluginMethod
    public void hideRecents(PluginCall call) {
        boolean on = Boolean.TRUE.equals(call.getBoolean("on", false));
        getActivity().runOnUiThread(() -> {
            if (Build.VERSION.SDK_INT >= 33) getActivity().setRecentsScreenshotEnabled(!on);
            call.resolve();
        });
    }

    @PluginMethod
    public void widgetSet(PluginCall call) {
        getContext().getSharedPreferences(MizanWidget.PREFS, Context.MODE_PRIVATE).edit()
            .putString(MizanWidget.KEY, call.getString("data", "{}")).commit();
        MizanWidget.refresh(getContext());
        call.resolve();
    }

    // Asks the launcher to place the widget; some launchers don't support being asked.
    @PluginMethod
    public void widgetPin(PluginCall call) {
        boolean ok = false;
        if (Build.VERSION.SDK_INT >= 26) {
            AppWidgetManager m = AppWidgetManager.getInstance(getContext());
            if (m.isRequestPinAppWidgetSupported()) ok = m.requestPinAppWidget(new ComponentName(getContext(), MizanWidget.class), null, null);
        }
        JSObject r = new JSObject();
        r.put("ok", ok);
        call.resolve(r);
    }

    // The phone's own speech screen: it listens and returns the words. No microphone
    // permission is needed here, and nothing is recorded by the app.
    @PluginMethod
    public void speech(PluginCall call) {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, call.getString("lang", "ar-EG"));
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, call.getString("prompt", ""));
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        try {
            startActivityForResult(call, i, "speechDone");
        } catch (Exception e) {
            call.reject("no_speech", e);
        }
    }

    @ActivityCallback
    private void speechDone(PluginCall call, ActivityResult result) {
        if (call == null) return;
        Intent data = result.getData();
        ArrayList<String> said = result.getResultCode() == Activity.RESULT_OK && data != null
            ? data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS) : null;
        JSObject r = new JSObject();
        r.put("text", said == null || said.isEmpty() ? "" : said.get(0));
        call.resolve(r);
    }

    // Opens Android's "save as" screen; the user picks the place and the name.
    @PluginMethod
    public void saveFile(PluginCall call) {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(call.getString("type", "application/octet-stream"));
        i.putExtra(Intent.EXTRA_TITLE, call.getString("name", "mizan.txt"));
        try {
            startActivityForResult(call, i, "saveDone");
        } catch (Exception e) {
            call.reject("no_picker", e);
        }
    }

    @ActivityCallback
    private void saveDone(PluginCall call, ActivityResult result) {
        if (call == null) return;
        Intent data = result.getData();
        Uri uri = data == null ? null : data.getData();
        JSObject r = new JSObject();
        if (result.getResultCode() != Activity.RESULT_OK || uri == null) {
            r.put("saved", false);
            call.resolve(r);
            return;
        }
        try (OutputStream out = getContext().getContentResolver().openOutputStream(uri, "wt")) {
            if (out == null) throw new java.io.IOException("no stream");
            out.write(call.getString("content", "").getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            call.reject("write_failed", e);
            return;
        }
        r.put("saved", true);
        call.resolve(r);
    }
}
