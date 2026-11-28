# NovaPlayer Pro v2.0 (Android Video Player)

مشغل فيديو أندرويد مفتوح المصدر (Kotlin + AndroidX Media3 ExoPlayer) مستوحى من تجربة وتصميم مشغلات الفيديو الاحترافية بواجهة داكنة/AMOLED وشبكة مجلدات ومشغل متكامل.

## المميزات (Features)
- **متصفح المجلدات والفيديوهات:**
  - عرض شبكة (3 أعمدة للمجلدات / عمودان للفيديوهات) أو قائمة، مع شارة عدد الفيديوهات الجديدة.
  - نافذة **View / Layout / Sort** (الترتيب حسب الاسم، التاريخ، المدة، الحجم، الدقة + تصاعدي/تنازلي).
  - شريط اختصارات علوي: `Private Folder`، `Video Playlists`، `Media Manager`، `Network Stream`، `App Theme`.
  - **مدير الوسائط (Media Manager):** شريط مساحة التخزين + تبويبات `Recently Played`، `Large Files`، `Recently Added`، `Haven't Played`.
  - **المجلد الخاص (Private Folder)** محمي برمز PIN، و**قوائم التشغيل (Playlists)**.
  - **ثيمات التطبيق (App Theme):** `Adaptive`، `Dark Theme`، `Light Theme`، `Amoled Black` + شبكة ألوان كلاسيكية.
- **مشغل الفيديو الاحترافي:**
  - شريط اختصارات علوي قابل للطي والتمرير: السرعة (`0.25x–4.0x`)، لقطة شاشة (`Screenshot`)، التشغيل في الخلفية، التكرار (`Loop`)، الوضع الليلي (`Night Mode`)، كتم الصوت (`Mute`)، المعادل الصوتي (`Equalizer` خماسي النطاقات + Bass Boost)، تكرار `A-B Repeat`، مؤقت النوم (`Sleep Timer`)، وصورة داخل صورة (`PiP`).
  - اختيار مفكك التشفير عبر نافذة `Select decoder` (`HW` / `HW+` / `SW`).
  - إيماءات السحب: السطوع (يسار)، الصوت حتى **200% Boost** (يمين)، التقديم والتأخير الدقيق مع عرض الفارق `[+00:15]`، النقر المزدوج `±10s`، والتكبير بإصبعين.
  - أوضاع الشاشة (`FIT TO SCREEN` / `STRETCH` / `CROP` / `100%`)، قفل الشاشة، عرض معلومات الفيديو الكاملة (`Information`)، والترجمة المدمجة والخارجية (`.srt/.vtt/.ass`).

## البناء التلقائي لملف APK عبر GitHub Actions
بمجرد رفع هذا المشروع إلى مستودع GitHub، سيعمل `.github/workflows/build-and-release.yml` تلقائياً لبناء وتوقيع `NovaPlayerPro-v2.0-release.apk` ونشره في قسم **Releases**.
