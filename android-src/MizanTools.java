package io.github.technicalteam774.mizan;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import androidx.activity.result.ActivityResult;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/* Phone features the page can't reach by itself. */
@CapacitorPlugin(name = "MizanTools")
public class MizanTools extends Plugin {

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
