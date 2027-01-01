// جسر الأبلكيشن: دخول جوجل من الموبايل نفسه، وزرار الرجوع.
// الصفحة نفسها (index.html) بتشوف window.MizanNative موجود ولا لأ وتتصرف على أساسه.
import { Capacitor, SystemBars, SystemBarsStyle, registerPlugin } from '@capacitor/core';
import { App } from '@capacitor/app';
import { FirebaseAuthentication } from '@capacitor-firebase/authentication';
import { LocalNotifications } from '@capacitor/local-notifications';

// رسايل البنك: بلجن صغير جوه الأبلكيشن (android-src/MizanSms.java). بيقرا بس، ومش بيبعت حاجة.
const MizanSms = registerPlugin('MizanSms');

// حفظ ملف في مكان يختاره المستخدم (android-src/MizanTools.java)
const MizanTools = registerPlugin('MizanTools');

window.MizanNative = {
  // قفل التطبيق: بصمة أو وش، أو رقم قفل الموبايل نفسه.
  lock: {
    can: async () => (await MizanTools.lockState()).ok,
    ask: async (title) => (await MizanTools.unlock({ title })).ok,
    recents: (on) => MizanTools.hideRecents({ on }).catch(() => {}),
  },
  widget: {
    set: (d) => MizanTools.widgetSet({ data: JSON.stringify(d) }).catch(() => {}),
    pin: async () => (await MizanTools.widgetPin()).ok,
  },
  // بيرجّع true لما الملف يتكتب فعلًا، وfalse لو المستخدم رجع من غير ما يحفظ.
  saveFile: async (name, content, type) => (await MizanTools.saveFile({ name, content, type })).saved,

  // شاشة الكلام بتاعة الموبايل نفسه: بترجّع النص، أو فاضي لو المستخدم قفلها.
  speech: async (lang, prompt) => (await MizanTools.speech({ lang, prompt })).text || '',

  isNative: () => Capacitor.isNativePlatform(),

  // شاشة اختيار الحساب بتاعة أندرويد نفسها، مش نافذة منبثقة في متصفح.
  // skipNativeAuth مفعّل، يعني البلجن بيرجّع التوكن بس والـ JS SDK هو اللي بيسجّل الدخول،
  // فحالة الدخول بتفضل في نفس المكان اللي الموقع بيقراه منه.
  googleIdToken: async () => {
    const r = await FirebaseAuthentication.signInWithGoogle();
    return r && r.credential ? r.credential.idToken : null;
  },

  signOut: () => FirebaseAuthentication.signOut().catch(() => {}),
  exitApp: () => App.exitApp(),

  // لون أيقونات شريط الحالة حسب الثيم: غامقة على الفاتح، فاتحة على الليلي.
  bars: (dark) => SystemBars.setStyle({ style: dark ? SystemBarsStyle.Dark : SystemBarsStyle.Light }).catch(() => {}),

  // إشعارات الموبايل: كلها بتتجدول على الموبايل نفسه، من غير سيرفر.
  sms: {
    state: async () => (await MizanSms.state()).granted,
    ask: async () => (await MizanSms.ask()).granted,
    read: async (since, max) => (await MizanSms.read({ since, max: max || 300 })).messages || [],
    // إشعارات ثندر وإنستاباي (محتاجة «الوصول للإشعارات» من إعدادات الموبايل)
    notifState: async () => (await MizanSms.notifState()).granted,
    notifOpen: () => MizanSms.notifOpen(),
    notifRead: async () => (await MizanSms.notifRead()).items || [],
    // إشعار فوري مع كل رسالة بنك جديدة
    instant: async (on) => (await MizanSms.instant({ on })).granted,
    takeOpen: async () => (await MizanSms.takeOpen()).to || '',
  },

  notif: {
    ask: async () => (await LocalNotifications.requestPermissions()).display,
    // بيمسح المجدول (ما عدا تذكير النصايح رقم 3) ويجدول القايمة من الأول.
    plan: async (list) => {
      const pend = await LocalNotifications.getPending();
      const old = pend.notifications.filter((n) => n.id !== 3).map((n) => ({ id: n.id }));
      if (old.length) await LocalNotifications.cancel({ notifications: old });
      if (!list || !list.length) return;
      await LocalNotifications.schedule({ notifications: list.map(toNative) });
    },
    once: async (n) => {
      await LocalNotifications.cancel({ notifications: [{ id: n.id }] }).catch(() => {});
      await LocalNotifications.schedule({ notifications: [toNative(n)] });
    },
    cancel: (ids) => LocalNotifications.cancel({ notifications: ids.map((id) => ({ id })) }).catch(() => {}),
  },
};

function toNative(n) {
  return {
    id: n.id,
    title: n.title,
    body: n.body,
    largeBody: n.body,
    smallIcon: 'ic_stat_mizan',
    iconColor: '#111111',
    extra: { to: n.to || '' },
    schedule: n.every
      ? { on: { hour: n.hour, minute: n.minute }, allowWhileIdle: true }
      : { at: new Date(n.at), allowWhileIdle: true },
  };
}

// الضغط على الإشعار بيفتح المكان بتاعه جوه التطبيق.
LocalNotifications.addListener('localNotificationActionPerformed', (a) => {
  const to = a && a.notification && a.notification.extra ? a.notification.extra.to : '';
  const open = () => (window.MizanOpen ? window.MizanOpen(to) : setTimeout(open, 300));
  open();
});

// زرار الرجوع: لو الصفحة قافلة نافذة أو رجعت تبويب، سيبها؛ غير كده اخرج.
App.addListener('backButton', () => {
  if (!window.MizanBack || !window.MizanBack()) App.exitApp();
});

// لما ترجع للأبلكيشن: الصفحة تشوف لو فيه رسايل بنك جديدة.
App.addListener('resume', () => { if (window.MizanResume) window.MizanResume(); });
