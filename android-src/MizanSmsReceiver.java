package io.github.technicalteam774.mizan;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Telephony;
import android.telephony.SmsMessage;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/*
 * When a bank or wallet message arrives, show one notification right away:
 * "195 EGP just went out. What was it?" Tapping it opens Mizan on that
 * transaction. Only the amount is read here; the message itself stays in the
 * phone's inbox and the app reads it as usual.
 */
public class MizanSmsReceiver extends BroadcastReceiver {
    static final String CH = "mizan_tx";
    static final Pattern AMT = Pattern.compile("(?:EGP|LE|جم|جنيه|جنية|ج\\.\\s?م)\\s*([\\d,]+(?:\\.\\d{1,2})?)|([\\d,]+(?:\\.\\d{1,2})?)\\s*(?:EGP|LE|جم|جنيه|جنية|ج\\.\\s?م)", Pattern.CASE_INSENSITIVE);
    static final Pattern SKIP = Pattern.compile("otp|one[- ]?time|verification|password|كود|رمز|كلمة السر|logged|تسجيل الدخول|declined|مرفوض|%|احصل على|استفيد|قدّم|عرض|offer|تذكير|reminder|limit to use", Pattern.CASE_INSENSITIVE);
    static final Pattern IN = Pattern.compile("(?:إلى|الى|على)\\s*حساب|وارد|credited|received|استلام|إيداع|ايداع|deposit|refund|استرداد|أضيف|جهة العمل", Pattern.CASE_INSENSITIVE);
    static final Pattern MOVE = Pattern.compile("خصم|سحب|شراء|دفع|سداد|تحويل|debited|purchase|paid|payment|withdraw|sent|transfer|charged|credited|received|إيداع|ايداع|استلام", Pattern.CASE_INSENSITIVE);

    static String digits(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) b.append(c >= '٠' && c <= '٩' ? (char) ('0' + (c - '٠')) : c);
        return b.toString();
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        try {
            if (!ctx.getSharedPreferences(MizanNotifs.PREFS, Context.MODE_PRIVATE).getBoolean("instant", false)) return;
            SmsMessage[] parts = Telephony.Sms.Intents.getMessagesFromIntent(intent);
            if (parts == null || parts.length == 0) return;
            String from = parts[0].getDisplayOriginatingAddress();
            StringBuilder sb = new StringBuilder();
            for (SmsMessage p : parts) sb.append(p.getMessageBody());
            String body = digits(sb.toString());
            String f = from == null ? "" : from.replaceAll("\\s", "");
            if (f.matches("\\+?\\d{8,}")) return; // a person, not a bank
            if (SKIP.matcher(body).find() || !MOVE.matcher(body).find()) return;
            Matcher m = AMT.matcher(body);
            if (!m.find()) return;
            String amt = m.group(1) != null ? m.group(1) : m.group(2);
            amt = amt.replaceAll("\\.00$", "");
            boolean in = IN.matcher(body).find();
            show(ctx, in ? "دخلّك " + amt + " جنيه" : "صرفت " + amt + " جنيه", in ? "الفلوس دي جاية منين؟ دوس وسجّلها." : "دي كانت إيه؟ دوس وقولّي.");
        } catch (Exception ignored) {
        }
    }

    static void show(Context ctx, String title, String text) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CH, "حركات البنك", NotificationManager.IMPORTANCE_HIGH);
            ((NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE)).createNotificationChannel(ch);
        }
        Intent open = ctx.getPackageManager().getLaunchIntentForPackage(ctx.getPackageName());
        if (open == null) return;
        open.putExtra("mizan_to", "sms");
        open.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx, (int) (System.currentTimeMillis() & 0xffff), open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        int icon = ctx.getResources().getIdentifier("ic_stat_mizan", "drawable", ctx.getPackageName());
        NotificationCompat.Builder n = new NotificationCompat.Builder(ctx, CH)
            .setSmallIcon(icon != 0 ? icon : android.R.drawable.ic_dialog_info)
            .setColor(0xFF1F7A99)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pi);
        try {
            NotificationManagerCompat.from(ctx).notify((int) (System.currentTimeMillis() & 0x7fffffff), n.build());
        } catch (SecurityException ignored) {
        }
    }
}
