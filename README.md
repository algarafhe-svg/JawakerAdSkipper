# Jawaker Ad Skipper

Android/Kotlin app for capturing screen templates and detecting ad close/skip buttons with OpenCV, then tapping through an Accessibility Service.

## Build

The GitHub Actions workflow builds a debug APK with JDK 17 and Android SDK and publishes it as an artifact.

**Project source archive required:** upload the original `JawakerAdSkipper.zip` to the repository root. The archive should contain the `JawakerAdSkipper/` project folder with `gradlew`, `settings.gradle.kts`, and the `app/` directory.

After the archive is committed, open **Actions → Build Android APK**. When the run succeeds, download the `JawakerAdSkipper-debug-apk` artifact. The APK path inside the build is:

`app/build/outputs/apk/debug/app-debug.apk`

## Requirements

- JDK 17
- Android SDK platform 34
- Gradle wrapper (included in the source archive)

## التثبيت على MEmu

- اسحب ملف APK وأفلته على نافذة MEmu، أو:
```
adb connect 127.0.0.1:21503
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
(المنفذ 21503 للنسخة الأولى عادةً؛ تحقق من منفذ نسختك.)

## الاستخدام

1. فعّل خدمة إمكانية الوصول من التطبيق.
2. اضغط «بدء المراقبة» ووافق على إذن تسجيل الشاشة.
3. افتح اللعبة وعند ظهور زر الإعلان، اضغط «التقاط قالب جديد» — ستفتح نافذة التحديد **العائمة فوق اللعبة مباشرة** (لا حاجة لشريط الإشعارات ولا لمغادرة اللعبة).
4. حدّد الزر بالإطار (سحب الحواف والزوايا، المنزلقات، أزرار + و −) ثم اضغط «حفظ القالب».
5. اترك المراقبة تعمل أثناء مشاهدة الإعلانات.

إن كانت اللقطة سوداء جرّب تغيير وضع العرض في إعدادات MEmu.

## جديد في هذا الإصدار

شاشة تحديد القالب أصبحت نافذة عائمة حقيقية (`SYSTEM_ALERT_WINDOW`) تُOverlay أعلى Jawaker، بدلاً من شاشة Activity كاملة كانت تتطلب سحب شريط الإشعارات.

Co-Authored-By: Claude Opus 4.5 <noreply@anthropic.com>
