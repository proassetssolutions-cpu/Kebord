# لوحة الدراسة الذكية — Smart Keyboard Pro + TinyMCE Compatibility

لوحة مفاتيح Android حقيقية (عربية/إنجليزية) مع حافظة ذكية وإدخال تدريجي، ومعالج لصق متوافق مع TinyMCE.

## المكوّنات
- `app/` — مشروع Android Studio كامل (Kotlin، minSdk 29، الحزمة `com.smartstudy.keyboard`)
- `tinymce-paste-fix/` — مصدر تعديلات TinyMCE (`paste_preprocess`) + منظّف HTML الآمن + اختبارات
- `.github/workflows/build-apk.yml` — بناء تلقائي على GitHub Actions (Debug + Release + الاختبارات)

## البناء
```
./gradlew assembleDebug assembleRelease test
```
الإصدار Release يُوقَّع تلقائياً إن وُجد `keystore/release.jks` محلياً (لا يُرفع إلى المستودع).
لإنشاء مفتاح: `keytool -genkeypair -keystore keystore/release.jks -alias smartstudy -keyalg RSA -keysize 2048 -validity 10000`

## الاختبارات
- اختبارات JVM: `./gradlew test` (الإدراج التدريجي + النسخ الاحتياطي)
- اختبارات TinyMCE: افتح `tinymce-paste-fix/tests/test-runner.html` (8 حالات)
- اختبارات الجهاز: `./gradlew connectedAndroidTest` (تحتاج جهازاً/محاكي)

## الحقوق والاستخدام
مستقل ومجاني، لا يجمع كلمات المرور ولا يرسل البيانات إلى الإنترنت.
تعديلات TinyMCE مخصصة لتطبيقات تملك مصدرها وصلاحية تعديله فقط.
