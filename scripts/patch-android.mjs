// بعد `npx cap add android`: اسم الأبلكيشن والأيقونة وشاشة الفتح، والتوقيع من أسرار جيت هاب.
// يقدر يتشغّل أكتر من مرة من غير ما يكرّر نفسه.
import fs from 'node:fs';
import path from 'node:path';

const APP = 'android/app';
const RES = `${APP}/src/main/res`;
if (!fs.existsSync(APP)) {
  console.error('android/ not found: run `npx cap add android` first');
  process.exit(1);
}

function copyDir(src, dst) {
  fs.mkdirSync(dst, { recursive: true });
  for (const f of fs.readdirSync(src)) {
    const s = path.join(src, f);
    const d = path.join(dst, f);
    if (fs.statSync(s).isDirectory()) copyDir(s, d);
    else fs.copyFileSync(s, d);
  }
}
function edit(file, fn) {
  const before = fs.readFileSync(file, 'utf8');
  const after = fn(before);
  if (after !== before) fs.writeFileSync(file, after);
}

// 1) شاشة الفتح الأصلية بتاعة Capacitor تتشال (بتاعتنا layer-list XML مش PNG)
for (const dir of fs.readdirSync(RES)) {
  const f = path.join(RES, dir, 'splash.png');
  if (dir.startsWith('drawable') && fs.existsSync(f)) fs.unlinkSync(f);
}

// 2) أيقونات وألوان وشاشة فتح ميزان
copyDir('android-res', RES);
for (const dir of fs.readdirSync(RES)) {
  const f = path.join(RES, dir, 'ic_launcher_foreground.png');
  if (dir.startsWith('mipmap') && fs.existsSync(f)) fs.unlinkSync(f);
}
for (const f of [
  path.join(RES, 'drawable-v24', 'ic_launcher_foreground.xml'),
  path.join(RES, 'drawable', 'ic_launcher_background.xml'),
]) {
  if (fs.existsSync(f)) fs.unlinkSync(f);
}

// 3) شاشة الفتح في أندرويد 12 وأحدث
edit(path.join(RES, 'values', 'styles.xml'), (s) => {
  if (s.includes('windowSplashScreenBackground')) return s;
  return s.replace(
    '<item name="android:background">@drawable/splash</item>',
    '<item name="android:background">@drawable/splash</item>\n'
    + '        <item name="windowSplashScreenBackground">@color/mizan_splash_bg</item>\n'
    + '        <item name="windowSplashScreenAnimatedIcon">@mipmap/ic_launcher_fg</item>\n'
    + '        <item name="windowSplashScreenIconBackgroundColor">@color/ic_launcher_background</item>',
  );
});

// 4) الاسم
edit(path.join(RES, 'values', 'strings.xml'), (s) => s
  .replace(/<string name="app_name">[^<]*<\/string>/, '<string name="app_name">ميزان</string>')
  .replace(/<string name="title_activity_main">[^<]*<\/string>/, '<string name="title_activity_main">ميزان</string>'));

// 5) الكيبورد ميغطيش خانة إدخال المبلغ
edit(path.join(APP, 'src/main/AndroidManifest.xml'), (s) => (s.includes('windowSoftInputMode')
  ? s
  : s.replace('android:launchMode="singleTask"', 'android:launchMode="singleTask"\n            android:windowSoftInputMode="adjustResize"')));

// 6) دخول جوجل من الموبايل (البلجن محتاج السطر ده)
edit('android/variables.gradle', (s) => (s.includes('rgcfaIncludeGoogle') ? s : s.replace(/ext \{\n/, 'ext {\n    rgcfaIncludeGoogle = true\n')));

// 7) رقم النسخة والتوقيع
edit(path.join(APP, 'build.gradle'), (s) => {
  if (s.includes('MIZAN_KEYSTORE')) return s;
  s = s.replace(/versionCode \d+/, 'versionCode((System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInteger())')
    .replace(/versionName "[^"]*"/, 'versionName((System.getenv("MIZAN_VERSION") ?: "1.0.0"))');
  return s.replace(
    /buildTypes \{\s*release \{/,
    `lint {
        checkReleaseBuilds = false
    }
    signingConfigs {
        release {
            if (System.getenv("MIZAN_KEYSTORE")) {
                storeFile file(System.getenv("MIZAN_KEYSTORE"))
                storePassword System.getenv("MIZAN_STORE_PASSWORD")
                keyAlias "mizan"
                keyPassword System.getenv("MIZAN_STORE_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            signingConfig signingConfigs.release`,
  );
});

// 8) قراية رسايل البنك على الموبايل نفسه (بإذن المستخدم بس)
const PKG = `${APP}/src/main/java/io/github/technicalteam774/mizan`;
fs.mkdirSync(PKG, { recursive: true });
fs.copyFileSync('android-src/MizanSms.java', `${PKG}/MizanSms.java`);
fs.copyFileSync('android-src/MizanNotifs.java', `${PKG}/MizanNotifs.java`);
fs.copyFileSync('android-src/MizanSmsReceiver.java', `${PKG}/MizanSmsReceiver.java`);
fs.copyFileSync('android-src/MizanWidget.java', `${PKG}/MizanWidget.java`);
fs.copyFileSync('android-src/MizanTools.java', `${PKG}/MizanTools.java`);
fs.writeFileSync(`${PKG}/MainActivity.java`, `package io.github.technicalteam774.mizan;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

import android.content.Intent;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(MizanSms.class);
        registerPlugin(MizanTools.class);
        super.onCreate(savedInstanceState);
        take(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        take(intent);
    }

    private void take(Intent i) {
        // Reopened from the recent-apps list: the old tap was already handled.
        if (i != null && (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return;
        if (i != null && i.getStringExtra("mizan_to") != null) MizanSms.openTo = i.getStringExtra("mizan_to");
    }
}
`);
edit(path.join(APP, 'src/main/AndroidManifest.xml'), (s) => (s.includes('READ_SMS')
  ? s
  : s.replace('</manifest>', '    <uses-permission android:name="android.permission.READ_SMS" />\n    <uses-permission android:name="android.permission.RECEIVE_SMS" />\n</manifest>')));
// إشعار فوري لما رسالة بنك توصل
edit(path.join(APP, 'src/main/AndroidManifest.xml'), (s) => (s.includes('MizanSmsReceiver')
  ? s
  : s.replace('</application>', `        <receiver android:name=".MizanSmsReceiver" android:exported="true"
            android:permission="android.permission.BROADCAST_SMS">
            <intent-filter android:priority="999">
                <action android:name="android.provider.Telephony.SMS_RECEIVED" />
            </intent-filter>
        </receiver>
    </application>`)));
// إشعارات ثندر وإنستاباي: خدمة بتشتغل بس لو المستخدم فعّل «الوصول للإشعارات» لميزان
edit(path.join(APP, 'src/main/AndroidManifest.xml'), (s) => (s.includes('MizanNotifs')
  ? s
  : s.replace('</application>', `        <service android:name=".MizanNotifs" android:exported="true"
            android:label="ميزان"
            android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE">
            <intent-filter>
                <action android:name="android.service.notification.NotificationListenerService" />
            </intent-filter>
        </service>
    </application>`)));

// ويدجت الشاشة الرئيسية
edit(path.join(APP, 'src/main/AndroidManifest.xml'), (s) => (s.includes('MizanWidget')
  ? s
  : s.replace('</application>', `        <receiver android:name=".MizanWidget" android:exported="false" android:label="ميزان: متاح النهاردة">
            <intent-filter>
                <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
            </intent-filter>
            <meta-data android:name="android.appwidget.provider" android:resource="@xml/mizan_widget_info" />
        </receiver>
    </application>`)));
// قفل البصمة
edit(path.join(APP, 'build.gradle'), (s) => (s.includes('androidx.biometric')
  ? s
  : s.replace(/\ndependencies \{\n/, '\ndependencies {\n    implementation "androidx.biometric:biometric:1.1.0"\n')));
if (!fs.readFileSync(path.join(APP, 'build.gradle'), 'utf8').includes('androidx.biometric')) {
  console.error('biometric dependency was not added: the dependencies anchor moved');
  process.exit(1);
}

console.log('android project patched');
