(function () {
  "use strict";

  const CONFIG = (typeof window !== "undefined" && window.SHAREFLOW_PORTAL_CONFIG) || {
    releasesRepo: "ow7ab/Share-Flow",
    assetFileName: "Share-Flow.apk",
    manifestFileName: "version.json",
    directLatestApkUrl: "https://github.com/ow7ab/Share-Flow/releases/latest/download/Share-Flow.apk",
    officialVersionManifestUrl: "https://ow7ab.github.io/Share-Flow/version.json",
    portalUrl: "https://ow7ab.github.io/Share-Flow/",
    customManifestUrl: "",
    galleryItems: []
  };

  const I18N = {
    ar: {
      dir: "rtl",
      langBtn: "English",
      brandSub: "مشاركة ملفات سريعة بلا إعلانات • أندرويد",
      navFeatures: "المميزات",
      navAbout: "عن التطبيق",
      navGallery: "واجهة التطبيق",
      navReleases: "الإصدارات",
      navFaq: "الأسئلة الشائعة",
      navContact: "تواصل معي",
      scrollProgressLabel: "تقدم التمرير في الصفحة",
      themeToLightLabel: "فاتح",
      themeToDarkLabel: "داكن",
      themeToLightAria: "التبديل إلى الوضع الفاتح عالي التباين",
      themeToDarkAria: "التبديل إلى وضع الياقوت الداكن (Deep Ruby)",
      heroEyebrow: "هل مللت من الإعلانات المزعجة في تطبيقات مشاركة الملفات؟",
      officialBadge: "الموقع الرسمي • خالي تماماً من الإعلانات",
      heroTitle: "جرّب Share Flow. شارك ملفاتك بسهولة، بسرعة، وبتجربة أكثر راحة.",
      heroDesc:
        "تجربة مشاركة ملفات مصممة لتكون بسيطة وسلسة، دون تشتيت غير ضروري. انقل الصور والفيديوهات والتطبيقات والمستندات مباشرة عبر Wi-Fi ورمز QR بلا إنترنت.",
      discoverBtn: "اكتشف المميزات",
      spotlightTagline: "نقل محلي مشفّر • تثبيت مباشر • تحديث تلقائي",
      chipAdfree: "0% إعلانات",
      chipOffline: "بدون إنترنت",
      chipEncrypted: "AES-256-GCM",
      chipAndroid: "Android 7.0+",
      autoUpdateNote: "متصل تلقائياً بالتطبيق عبر version.json — لا حاجة لإدخال أي رابط يدوياً.",
      loadingStatus: "جاري التحقق من أحدث إصدار رسمي موقّع (Share-Flow.apk)…",
      readyStatus: "أحدث إصدار رسمي موقّع وجاهز للتثبيت المباشر (Share-Flow.apk)",
      unavailableStatus:
        "لا يوجد إصدار APK منشور للعامة حالياً. فور نشر أول إصدار رسمي في مستودع التوزيع العام سيظهر زر التحميل المباشر تلقائياً هنا.",
      privateHint:
        "تُوزَّع ملفات APK وملف version.json والموقع الرسمي مباشرة عبر المستودع الرسمي الموحّد (ow7ab/Share-Flow).",
      rateLimitStatus:
        "تم بلوغ حد الطلبات المؤقت لخادم الإصدارات من هذه الشبكة. أعد المحاولة بعد قليل.",
      errorStatus:
        "تعذّر الاتصال بخادم الإصدارات حالياً. تحقق من اتصال الإنترنت ثم أعد المحاولة.",
      downloadDirect: "تحميل Share Flow",
      downloadWaiting: "جاري تجهيز تحميل Share Flow…",
      downloadUnavailable: "التحميل غير متاح حالياً",
      downloadStarted: "بدأ تنزيل Share-Flow.apk مباشرة. بعد اكتمال التنزيل افتح الملف لتثبيته.",
      retryBtn: "إعادة الفحص",
      copyShaBtn: "نسخ SHA-256",
      copiedShaBtn: "تم نسخ SHA-256",
      metaVersion: "رقم الإصدار",
      metaPrevVersion: "الإصدار السابق",
      metaSize: "حجم الملف",
      metaUpdated: "تاريخ آخر تحديث",
      metaPackage: "صيغة التثبيت",
      metaSha: "بصمة التحقق الأمني SHA-256",
      releaseNotesLabel: "سجل التغييرات في هذا الإصدار",
      apkFormatValue: "Share-Flow.apk (مباشر بدون ZIP)",
      featuresKicker: "مميزات حقيقية مبنية داخل التطبيق",
      featuresHeading: "لماذا يختار المستخدمون Share Flow؟",
      featuresLead: "كل ميزة هنا موجودة فعلياً داخل تطبيق أندرويد ومصممة لراحتك وخصوصيتك.",
      f1Title: "إرسال واستقبال محلي فائق السرعة",
      f1Desc: "شارك ملفاتك مباشرة عبر Wi-Fi المحلي أو Wi-Fi Direct أو نقطة الاتصال دون استهلاك رصيد الإنترنت.",
      f2Title: "تجربة نظيفة خالية تماماً من الإعلانات",
      f2Desc: "لا إعلانات منبثقة ولا شاشات مزعجة — افتح التطبيق وابدأ الإرسال أو الاستقبال مباشرة بتركيز كامل.",
      f3Title: "ربط فوري عبر رمز QR",
      f3Desc: "امسح رمز QR من الجهاز المستقبِل ليتم الاتصال فوراً بوضوح وأمان دون إعدادات معقدة.",
      f4Title: "دعم شامل لجميع أنواع ملفاتك",
      f4Desc: "يدعم الصور، الفيديوهات، الصوتيات، المستندات، المجلدات، والتطبيقات المثبّتة (بما فيها Split APKs).",
      f5Title: "أمان وتشفير وخصوصية عالية",
      f5Desc: "تشفير AES-256-GCM أثناء النقل، تحقق SHA-256 لسلامة كل ملف، وخزنة خاصة محمية بقفل الجهاز.",
      f6Title: "تحديثات تلقائية آمنة من داخل التطبيق",
      f6Desc: "اضغط «التحقق من التحديثات» داخل الإعدادات ليفحص التطبيق أحدث إصدار ويتحقق من SHA-256 والشهادة تلقائياً.",
      aboutKicker: "الهوية، التطوير، ورخصة الاستخدام",
      aboutHeading: "حول تطبيق Share Flow",
      aboutLead: "تعرّف على رؤية المشروع، فريق التطوير، وشروط الاستخدام الرسمية لضمان تجربة آمنة وشفافة.",
      aboutAppTag: "عن التطبيق",
      aboutAppTitle: "تطبيق Share Flow لأندرويد",
      aboutAppDesc:
        "تطبيق أندرويد مبني أصلياً بلغة Kotlin وواجهة Jetpack Compose لنقل الملفات محلياً بسرعة عالية عبر Wi-Fi ورمز QR دون إنترنت، مع تشفير AES-256-GCM، تحقق SHA-256، وتجربة نظيفة خالية تماماً من الإعلانات.",
      aboutAppFact1: "يدعم Android 7.0+ (API 24) حتى أحدث إصدارات Android.",
      aboutAppFact2: "تحديثات موثّقة تلقائياً عبر version.json مع تثبيت مباشر فوق النسخة السابقة.",
      aboutDevTag: "المطورون",
      aboutDevTitle: "فريق تطوير Share Flow (ow7ab)",
      aboutDevDesc:
        "يُطوَّر Share Flow ويُصان بواسطة فريق التطوير المستقل (ow7ab) بتركيز كامل على الخصوصية والأمان المحلي وجودة تجربة المستخدم العربية والعالمية دون أي تتبع أو مكتبات إعلانية.",
      aboutDevFact1: "بناء مؤتمت وموقّع رقمياً مع فحص مستمر للتوقيع والمحاذاة قبل كل إصدار.",
      aboutDevFact2: "توزيع شفاف لملفات APK وبصمات SHA-256 عبر مستودع الإصدارات العام.",
      aboutReleasesLink: "صفحة الإصدارات الرسمية على GitHub ↗",
      aboutLicenseTag: "رخصة الاستخدام",
      aboutLicenseTitle: "ترخيص مجاني للاستخدام الشخصي",
      aboutLicenseDesc:
        "تطبيق Share Flow متاح مجاناً للاستخدام الشخصي وغير التجاري دون أي إعلانات أو رسوم مخفية، بينما تبقى الشيفرة المصدرية والعلامة البصرية محفوظة الحقوق للمطورين.",
      aboutLicenseFact1: "يُسمح بتنزيل وتثبيت ومشاركة النسخة الرسمية الموقّعة Share-Flow.apk كما هي.",
      aboutLicenseFact2: "يُمنع تعديل ملف APK أو إعادة توقيعه أو توزيع نسخ غير رسمية باسم Share Flow.",
      aboutLicenseBadge: "جميع الحقوق محفوظة © Share Flow",
      galleryKicker: "الهوية ولقطات المشروع",
      galleryHeading: "معرض صور ومكونات Share Flow",
      galleryLead: "اضغط على أي صورة للتكبير والتنقل بينها بوضوح. تُعرض فقط الأصول واللقطات الحقيقية للمشروع.",
      zoomLabel: "تكبير",
      galleryImageFallback: "تعذّر تحميل الصورة حالياً",
      mod1Title: "الرئيسية (إرسال / استقبال)",
      mod1Desc: "وصول فوري لزرَي الإرسال والاستقبال وآخر التحويلات من أعلى الشاشة.",
      mod2Title: "مدير الملفات والوسائط والتطبيقات",
      mod2Desc: "تصفح منظم للصور، الفيديوهات، الموسيقى، المستندات، والتطبيقات المثبّتة.",
      mod3Title: "الأدوات والخزنة الخاصة",
      mod3Desc: "محلل التخزين، الخزنة المشفّرة، ومشغل الوسائط المدمج داخل التطبيق.",
      mod4Title: "الإعدادات والتحديث السحابي",
      mod4Desc: "تبديل اللغة والمظهر والتحقق التلقائي من تحديثات Share Flow بضغطة واحدة.",
      installTitle: "خطوات التثبيت والتحديث الآمن على أندرويد",
      i1: "اضغط زر «تحميل Share Flow» لتنزيل ملف Share-Flow.apk مباشرة دون أي ملفات ZIP.",
      i2: "افتح ملف Share-Flow.apk فور اكتمال التحميل من إشعارات المتصفح أو مجلد التنزيلات.",
      i3: "عند الطلب لأول مرة، اسمح بتثبيت التطبيقات من هذا المصدر في إعدادات Android.",
      i4: "في التحديثات اللاحقة يمكنك التحديث مباشرة من داخل الإعدادات أو من هذا الموقع مع الحفاظ على بياناتك.",
      historyTitle: "سجل الإصدارات السابقة",
      historySubtitle: "تتحدّث هذه القائمة تلقائياً مع كل إصدار رسمي موقّع جديد.",
      historyEmpty: "سيظهر سجل الإصدارات السابقة فور نشر أكثر من إصدار.",
      historyDownload: "تحميل Share-Flow.apk",
      faqKicker: "إجابات واضحة ومباشرة",
      faqHeading: "الأسئلة الشائعة",
      faqQ1: "ما هو Share Flow؟",
      faqA1: "تطبيق أندرويد سريع وآمن لمشاركة الصور والفيديوهات والمستندات والتطبيقات والمجلدات محلياً عبر شبكة Wi-Fi ورمز QR دون إنترنت، مع تشفير AES-256-GCM وبدون أي إعلانات.",
      faqQ2: "كيف أحمل التطبيق؟",
      faqA2: "اضغط زر «تحميل Share Flow» في أعلى هذه الصفحة ليبدأ تنزيل ملف Share-Flow.apk مباشرة، ثم افتحه لتثبيته على جهازك الأندرويد.",
      faqQ3: "هل التطبيق مجاني وخالي من الإعلانات؟",
      faqA3: "نعم، تطبيق Share Flow مجاني بالكامل وخالي تماماً من الإعلانات ولا يحتوي على أي مكتبات إعلانية.",
      faqQ4: "كيف أستقبل الملفات؟",
      faqA4: "افتح التطبيق واضغط «استقبال» من الشاشة الرئيسية ليظهر رمز QR وجاهزية الاستقبال المحلي، ثم يقوم المرسِل بمسح الرمز أو اختيار جهازك لبدء النقل فوراً.",
      faqQ5: "كيف أتحقق من وجود تحديث؟",
      faqA5: "من داخل تطبيق Share Flow انتقل إلى تبويب «الإعدادات» ثم اضغط «التحقق من التحديثات». سيفحص التطبيق ملف version.json الرسمي تلقائياً، وإذا وُجد إصدار أحدث سيعرض لك رقم الإصدار وسجل التغييرات وزر التنزيل والتحقق والتثبيت.",
      faqQ6: "هل أحتاج إلى إدخال رابط التحديث يدوياً؟",
      faqA6: "لا إطلاقاً. رابط التحديث الرسمي مدمج ومضبوط تلقائياً داخل التطبيق، ويكفي الضغط على زر التحقق من التحديثات فقط.",
      faqQ7: "ماذا أفعل إذا فشل تثبيت التحديث؟",
      faqA7: "تأكد أولاً من تفعيل إذن «تثبيت التطبيقات غير المعروفة» لـ Share Flow أو المتصفح وتوفر مساحة تخزين كافية. وإذا كانت النسخة القديمة على جهازك نسخة اختبارية قديمة (Debug) وتنتقل لأول مرة إلى النسخة الرسمية، احذف النسخة التجريبية مرة واحدة ثم ثبّت النسخة الرسمية لتعمل جميع التحديثات التالية تلقائياً فوقها.",
      contactKicker: "قنوات التواصل الرسمية",
      contactHeading: "تواصل معي",
      contactLead: "يسعدني تواصلك معي عبر القنوات التالية",
      contactFacebookLabel: "فيسبوك",
      contactLinkedinLabel: "لينكدإن",
      contactWhatsappLabel: "واتساب",
      contactEmailLabel: "البريد الإلكتروني",
      contactFacebookAria: "فتح حساب فيسبوك ow7ab",
      contactLinkedinAria: "فتح الملف الشخصي على لينكدإن ow7ab",
      contactWhatsappAria: "بدء محادثة واتساب مع +249963003301",
      contactEmailAria: "إرسال بريد إلكتروني إلى oaw7ab@gmail.com",
      footer: "Share Flow — ملفاتك على أجهزتك وتحت تحكمك الكامل.",
      footerMeta: "HTTPS • ملف APK رسمي موقّع • بدون إعلانات",
      statAdsLabel: "إعلانات وتتبع",
      statCryptoLabel: "تشفير محلي",
      statVerifyLabel: "تحقق ملفات",
      statSdkLabel: "دعم أندرويد",
      bentoTagSpeed: "Wi-Fi • Hotspot",
      bentoTagSecurity: "Zero-Trust Local",
      menuOpenAria: "فتح قائمة التنقل",
      menuCloseAria: "إغلاق قائمة التنقل",
      backToTopAria: "العودة إلى أعلى الصفحة"
    },
    en: {
      dir: "ltr",
      langBtn: "العربية",
      brandSub: "Fast Ad-Free Local File Sharing • Android",
      navFeatures: "Features",
      navAbout: "About",
      navGallery: "Showcase",
      navReleases: "Releases",
      navFaq: "FAQ",
      navContact: "Contact Me",
      scrollProgressLabel: "Page scroll progress",
      themeToLightLabel: "Light",
      themeToDarkLabel: "Dark",
      themeToLightAria: "Switch to high-contrast light theme",
      themeToDarkAria: "Switch to Deep Ruby dark theme",
      heroEyebrow: "Tired of intrusive ads in file-sharing apps?",
      officialBadge: "Official Website • 100% Ad-Free",
      heroTitle: "Try Share Flow. Share your files easily, fast, and comfortably.",
      heroDesc:
        "A clean, smooth local file-sharing experience built without unnecessary distractions. Transfer photos, videos, apps, and documents over direct Wi-Fi and QR pairing with zero internet required.",
      discoverBtn: "Explore Features",
      spotlightTagline: "Encrypted Local Transfer • Direct APK • Auto Updates",
      chipAdfree: "0% Ads",
      chipOffline: "Offline Ready",
      chipEncrypted: "AES-256-GCM",
      chipAndroid: "Android 7.0+",
      autoUpdateNote: "Connected automatically to the app via version.json — no manual URL entry needed.",
      loadingStatus: "Checking latest signed official release (Share-Flow.apk)…",
      readyStatus: "Latest signed official release verified and ready for direct install (Share-Flow.apk)",
      unavailableStatus:
        "No public APK release is published yet. Once the first official release is published, the direct APK download button activates automatically here.",
      privateHint:
        "Signed APKs, version.json, and the official portal are distributed directly from the unified Share Flow repository (ow7ab/Share-Flow).",
      rateLimitStatus:
        "Temporary release server rate limit reached from this network. Please retry shortly.",
      errorStatus:
        "Unable to reach the release server right now. Check your internet connection and retry.",
      downloadDirect: "Download Share Flow",
      downloadWaiting: "Preparing Share Flow download…",
      downloadUnavailable: "Download Currently Unavailable",
      downloadStarted: "Downloading Share-Flow.apk directly. Open the file once complete to install.",
      retryBtn: "Check Again",
      copyShaBtn: "Copy SHA-256",
      copiedShaBtn: "SHA-256 Copied",
      metaVersion: "Version",
      metaPrevVersion: "Previous Version",
      metaSize: "File Size",
      metaUpdated: "Last Updated",
      metaPackage: "Install Format",
      metaSha: "SHA-256 Security Checksum",
      releaseNotesLabel: "Changelog & Release Notes",
      apkFormatValue: "Share-Flow.apk (Direct install, no ZIP)",
      featuresKicker: "Real capabilities built into the Android app",
      featuresHeading: "Why users choose Share Flow",
      featuresLead: "Every feature listed here is genuinely implemented in the Android app for speed and privacy.",
      f1Title: "Fast Offline Send & Receive",
      f1Desc: "Transfer files directly over local Wi-Fi, Wi-Fi Direct, or Hotspot without using mobile data.",
      f2Title: "Clean, 100% Ad-Free Experience",
      f2Desc: "Zero pop-ups, zero ad SDKs — open Share Flow and transfer immediately without distractions.",
      f3Title: "Instant QR Code Pairing",
      f3Desc: "Scan the receiver's QR code to connect directly and securely in seconds.",
      f4Title: "Supports All Your File Types",
      f4Desc: "Share photos, videos, audio, documents, folders, and installed apps (including Split APKs).",
      f5Title: "Strong Encryption & Privacy",
      f5Desc: "AES-256-GCM transport encryption, SHA-256 file verification, and a device-locked Private Vault.",
      f6Title: "Automatic Verified In-App Updates",
      f6Desc: "Tap Check for Updates in Settings to fetch version.json, verify SHA-256 and signing cert, and update in-place.",
      aboutKicker: "Identity, Developers & Usage License",
      aboutHeading: "About Share Flow",
      aboutLead: "Learn about the project vision, the developers behind it, and the official usage license.",
      aboutAppTag: "About the App",
      aboutAppTitle: "Share Flow for Android",
      aboutAppDesc:
        "A native Android application built with Kotlin and Jetpack Compose for high-speed offline local file sharing over Wi-Fi and QR pairing, featuring AES-256-GCM encryption, SHA-256 integrity checks, and a 100% ad-free experience.",
      aboutAppFact1: "Supports Android 7.0+ (API 24) through modern Android releases.",
      aboutAppFact2: "Automatic verified in-app updates via version.json with seamless in-place upgrades.",
      aboutDevTag: "Developers",
      aboutDevTitle: "Share Flow Engineering Team (ow7ab)",
      aboutDevDesc:
        "Designed and maintained independently by the Share Flow team (ow7ab) with a strict focus on local privacy, cryptographic security, and polished bilingual Arabic & English UX with zero tracking or ad SDKs.",
      aboutDevFact1: "Automated CI/CD signed release builds verified for signature and alignment prior to publishing.",
      aboutDevFact2: "Transparent public distribution of signed APKs and SHA-256 checksums via GitHub Releases.",
      aboutReleasesLink: "Official GitHub Releases Page ↗",
      aboutLicenseTag: "Usage License",
      aboutLicenseTitle: "Free Personal Use License",
      aboutLicenseDesc:
        "Share Flow is free for personal and non-commercial use with zero ads or hidden fees. Source code, signing keys, and brand identity remain proprietary and reserved by the developers.",
      aboutLicenseFact1: "Downloading, installing, and sharing the unmodified signed Share-Flow.apk is permitted.",
      aboutLicenseFact2: "Modifying, re-signing, or redistributing unofficial builds under the Share Flow name is prohibited.",
      aboutLicenseBadge: "All Rights Reserved © Share Flow",
      galleryKicker: "Project Visuals & Modules",
      galleryHeading: "Share Flow Visual Showcase",
      galleryLead: "Click any visual to zoom and browse. Only authentic project assets and real screenshots are shown.",
      zoomLabel: "Zoom",
      galleryImageFallback: "Image preview unavailable",
      mod1Title: "Home (Send / Receive)",
      mod1Desc: "Immediate top-level Send & Receive controls with recent transfers and local connection status.",
      mod2Title: "Files, Media & Apps Hub",
      mod2Desc: "Organized browsing for photos, videos, music, documents, folders, and installed APKs.",
      mod3Title: "Tools & Private Vault",
      mod3Desc: "Storage analyzer, encrypted private vault, and built-in media player.",
      mod4Title: "Settings & Cloud Updates",
      mod4Desc: "Language and theme preferences plus one-tap verified update checks.",
      installTitle: "Safe Android Installation & Update Steps",
      i1: "Tap Download Share Flow to download Share-Flow.apk directly (never a ZIP archive).",
      i2: "Open Share-Flow.apk once the download finishes from your browser or Downloads folder.",
      i3: "Allow installation from this source when prompted by Android for the first time.",
      i4: "Future updates install smoothly in-place from Settings or this website while preserving all data.",
      historyTitle: "Previous Releases",
      historySubtitle: "Updates dynamically whenever a new signed official release is published.",
      historyEmpty: "Previous releases will appear here once more than one release is published.",
      historyDownload: "Download Share-Flow.apk",
      faqKicker: "Clear & Direct Answers",
      faqHeading: "Frequently Asked Questions",
      faqQ1: "What is Share Flow?",
      faqA1: "A fast, ad-free Android app for sharing photos, videos, documents, folders, and installed apps offline over local Wi-Fi and QR pairing with AES-256-GCM encryption.",
      faqQ2: "How do I download the app?",
      faqA2: "Tap Download Share Flow at the top of this page to download Share-Flow.apk directly, then open the APK to install.",
      faqQ3: "Is Share Flow free and ad-free?",
      faqA3: "Yes. Share Flow is completely free and contains zero ads or advertising SDKs.",
      faqQ4: "How do I receive files?",
      faqA4: "Open Share Flow and tap Receive on the home screen to show your QR code and local receiver status; the sender scans it to start transferring immediately.",
      faqQ5: "How do I check for updates?",
      faqA5: "Open Settings inside Share Flow and tap Check for Updates. The app reads the official version.json automatically and verifies SHA-256 and signing certificate before installing.",
      faqQ6: "Do I need to type an update URL manually?",
      faqA6: "Never. The official HTTPS version.json endpoint is built into Share Flow automatically.",
      faqQ7: "What should I do if installing an update fails?",
      faqA7: "Ensure Install Unknown Apps is allowed for Share Flow or your browser and that free storage is available. If upgrading for the very first time from an older Debug build to an official Release build, uninstall the Debug build once; all subsequent official releases will update in-place.",
      contactKicker: "Official Social Channels",
      contactHeading: "Contact Me",
      contactLead: "I'd be happy to connect with you through the channels below",
      contactFacebookLabel: "Facebook",
      contactLinkedinLabel: "LinkedIn",
      contactWhatsappLabel: "WhatsApp",
      contactEmailLabel: "Email",
      contactFacebookAria: "Open Facebook account ow7ab",
      contactLinkedinAria: "Open LinkedIn profile ow7ab",
      contactWhatsappAria: "Start WhatsApp chat with +249963003301",
      contactEmailAria: "Compose email to oaw7ab@gmail.com",
      footer: "Share Flow — Your Files. Your Devices. Your Control.",
      footerMeta: "HTTPS • Direct Signed APK • Zero Ads",
      statAdsLabel: "Ads & Tracking",
      statCryptoLabel: "Local Encryption",
      statVerifyLabel: "File Integrity",
      statSdkLabel: "Android Support",
      bentoTagSpeed: "Wi-Fi • Hotspot",
      bentoTagSecurity: "Zero-Trust Local",
      menuOpenAria: "Open navigation menu",
      menuCloseAria: "Close navigation menu",
      backToTopAria: "Back to top"
    }
  };

  const THEME_STORAGE_KEY = "shareflow_theme";
  const loadedGallerySrcs = new Set();
  let galleryObserver = null;
  let currentLang = "ar";
  let currentTheme = "dark";
  let latestReleaseState = { status: "loading", data: null, history: [] };
  let activeLightboxIndex = -1;
  let lightboxCloseTimer = null;
  let lightboxLoadToken = 0;
  let lastFocusedGalleryTrigger = null;

  const GALLERY_LAZY_CONFIG = Object.freeze({
    rootMargin: "160px 0px",
    threshold: 0.01,
    loading: "lazy",
    decoding: "async",
    fetchPriority: "low"
  });

  function getGalleryLazyConfig() {
    return GALLERY_LAZY_CONFIG;
  }

  function resolveInitialTheme(savedTheme) {
    return savedTheme === "light" ? "light" : "dark";
  }

  function getNextTheme(theme) {
    return theme === "light" ? "dark" : "light";
  }

  function isValidGalleryAssetSrc(rawSrc) {
    if (typeof rawSrc !== "string") return false;
    const trimmed = rawSrc.trim();
    if (!trimmed || trimmed.length > 256) return false;
    if (trimmed.includes("..") || trimmed.startsWith("//") || /^[a-zA-Z][a-zA-Z0-9+.-]*:/.test(trimmed)) {
      return false;
    }
    return /\.(png|jpe?g|webp|svg)$/i.test(trimmed);
  }

  function createGalleryImageState(src, alreadyLoaded) {
    if (!isValidGalleryAssetSrc(src)) {
      return { valid: false, shouldDefer: false, initialState: "error" };
    }
    if (alreadyLoaded) {
      return { valid: true, shouldDefer: false, initialState: "loaded" };
    }
    return { valid: true, shouldDefer: true, initialState: "idle" };
  }

  function isPrivateOrLoopbackHost(hostname) {
    const clean = String(hostname || "").toLowerCase().replace(/^\[|\]$/g, "");
    if (
      !clean ||
      clean === "localhost" ||
      clean.endsWith(".localhost") ||
      clean.endsWith(".local") ||
      clean.endsWith(".internal") ||
      clean.endsWith(".home.arpa")
    ) {
      return true;
    }
    if (
      clean.includes(":") &&
      (clean === "::1" ||
        clean === "::" ||
        clean.startsWith("::ffff:") ||
        clean.startsWith("fc") ||
        clean.startsWith("fd") ||
        clean.startsWith("ff") ||
        /^fe[89ab]/.test(clean))
    ) {
      return true;
    }
    const parts = clean.split(".");
    if (parts.length === 4 && parts.every((p) => /^\d+$/.test(p) && Number(p) >= 0 && Number(p) <= 255)) {
      const a = Number(parts[0]);
      const b = Number(parts[1]);
      const c = Number(parts[2]);
      return (
        a === 10 ||
        a === 127 ||
        a === 0 ||
        a >= 224 ||
        (a === 100 && b >= 64 && b <= 127) ||
        (a === 169 && b === 254) ||
        (a === 172 && b >= 16 && b <= 31) ||
        (a === 192 && b === 0 && c === 0) ||
        (a === 192 && b === 168) ||
        (a === 198 && (b === 18 || b === 19))
      );
    }
    return false;
  }

  function isSafeDirectApkUrl(rawUrl) {
    if (typeof rawUrl !== "string") return false;
    const trimmed = rawUrl.trim();
    if (!trimmed || trimmed.length > 512) return false;
    try {
      const parsed = new URL(trimmed);
      if (parsed.protocol !== "https:") return false;
      if (parsed.username || parsed.password) return false;
      if (!parsed.hostname || !parsed.hostname.includes(".")) return false;
      if (isPrivateOrLoopbackHost(parsed.hostname)) return false;
      const pathLower = parsed.pathname.toLowerCase();
      if (!pathLower.endsWith(".apk")) return false;
      if (
        pathLower.endsWith(".zip") ||
        pathLower.endsWith(".tar.gz") ||
        pathLower.includes("/archive/") ||
        pathLower.includes("/zipball/") ||
        pathLower.includes("/tarball/")
      ) {
        return false;
      }
      return true;
    } catch {
      return false;
    }
  }

  function isSafeHttpsEndpoint(rawUrl) {
    if (typeof rawUrl !== "string") return false;
    try {
      const parsed = new URL(rawUrl.trim());
      if (parsed.protocol !== "https:") return false;
      if (parsed.username || parsed.password) return false;
      if (!parsed.hostname || !parsed.hostname.includes(".")) return false;
      return !isPrivateOrLoopbackHost(parsed.hostname);
    } catch {
      return false;
    }
  }

  function formatBytes(bytes, lang) {
    if (!Number.isFinite(bytes) || bytes <= 0) return "—";
    const units = lang === "ar" ? ["بايت", "ك.ب", "م.ب", "ج.ب"] : ["B", "KB", "MB", "GB"];
    let value = bytes;
    let idx = 0;
    while (value >= 1024 && idx < units.length - 1) {
      value /= 1024;
      idx++;
    }
    return `${value.toFixed(idx === 0 ? 0 : 2)} ${units[idx]}`;
  }

  function formatDate(isoString, lang) {
    if (!isoString) return "—";
    const date = new Date(isoString);
    if (Number.isNaN(date.getTime())) return "—";
    return new Intl.DateTimeFormat(lang === "ar" ? "ar-SD" : "en-US", {
      year: "numeric",
      month: "long",
      day: "numeric"
    }).format(date);
  }

  function extractShaFromNotes(body) {
    if (typeof body !== "string") return "";
    const labeled = body.match(/SHA-256[^0-9a-fA-F]*([0-9a-fA-F]{64})\b/i);
    if (labeled) return labeled[1].toLowerCase();
    const match = body.match(/\b[0-9a-fA-F]{64}\b/);
    return match ? match[0].toLowerCase() : "";
  }

  function extractBuildNumber(title, body, tagName = "") {
    const combined = `${title || ""}\n${body || ""}`;
    const match =
      combined.match(/\b(?:Build|versionCode)\s*[:=#-]?\s*(\d+)\b/i) ||
      combined.match(/بناء\s+(\d+)/);
    if (match) return Number(match[1]);
    const cleanTag = String(tagName || "").trim().replace(/^[vV]\s*/, "");
    if (/^[1-9]\d{0,8}$/.test(cleanTag)) return Number(cleanTag);
    return null;
  }

  function formatReleaseNotes(rawBody) {
    if (Array.isArray(rawBody)) {
      return rawBody
        .map((item) => formatReleaseNotes(String(item || "")))
        .filter(Boolean)
        .join("\n");
    }
    if (typeof rawBody !== "string") return "";
    const cleanedLines = rawBody
      .replace(/\r\n/g, "\n")
      .split("\n")
      .map((line) =>
        line
          .replace(/^\s*#{1,6}\s*/, "")
          .replace(/^\s*[-*]\s+/, "• ")
          .replace(/\*\*(.*?)\*\*/g, "$1")
          .replace(/`([^`]+)`/g, "$1")
          .replace(/\[([^\]]+)\]\((https?:\/\/[^)]+)\)/g, "$1")
          .trim()
      )
      .filter((line) => line.length > 0 && !/^-{3,}$/.test(line));

    const joined = cleanedLines.join("\n").trim();
    return joined.length > 1500 ? `${joined.slice(0, 1497)}…` : joined;
  }

  function toChangelogLines(notesText) {
    if (!notesText) return [];
    return notesText
      .split("\n")
      .map((line) => line.replace(/^•\s*/, "").trim())
      .filter(Boolean)
      .slice(0, 12);
  }

  function selectApkAsset(assets, preferredFileName) {
    if (!Array.isArray(assets)) return null;
    const expectedName = preferredFileName || CONFIG.assetFileName || "Share-Flow.apk";
    const exact = assets.find(
      (a) => a && a.name === expectedName && isSafeDirectApkUrl(a.browser_download_url)
    );
    if (exact) return exact;
    return (
      assets.find(
        (a) =>
          a &&
          typeof a.name === "string" &&
          a.name.toLowerCase().endsWith(".apk") &&
          isSafeDirectApkUrl(a.browser_download_url)
      ) || null
    );
  }

  function normalizeTagKey(tag) {
    return String(tag || "").trim().replace(/^[vV]\s*/, "").toLowerCase();
  }

  function extractVersionDisplay(tagName, versionName, versionCode) {
    const cleanTag = String(tagName || "").trim();
    const cleanVer = String(versionName || "").trim().replace(/^[vV]\s*/, "");
    if (cleanTag) {
      if (/^[vV]\d+\.\d+\.\d+/.test(cleanTag)) {
        return `v${cleanTag.slice(1)}`;
      }
      if (/^\d+\.\d+\.\d+$/.test(cleanTag)) {
        return `v${cleanTag}`;
      }
      if (/^[vV]?[1-9]\d*$/.test(cleanTag)) {
        return `Version ${cleanTag.replace(/^[vV]/, "")}`;
      }
      return cleanTag;
    }
    if (cleanVer && /^[1-9]\d*$/.test(cleanVer) && (!versionCode || Number(cleanVer) === Number(versionCode))) {
      return `Version ${cleanVer}`;
    }
    if (cleanVer) {
      return `v${cleanVer}`;
    }
    return versionCode ? `Build ${versionCode}` : "";
  }

  function extractShaFromReleaseAsset(apkAsset, body) {
    const rawDigest = apkAsset && typeof apkAsset.digest === "string" ? apkAsset.digest.trim() : "";
    const digestMatch = rawDigest.match(/^(?:sha256:)?([0-9a-fA-F]{64})$/i);
    if (digestMatch) return digestMatch[1].toLowerCase();
    return extractShaFromNotes(body);
  }

  function mapGithubRelease(release, preferredFileName, canonicalLatestUrl) {
    if (!release || release.draft || release.prerelease) return null;
    if (typeof release.tag_name !== "string" || !release.tag_name.trim()) return null;
    const expectedName = preferredFileName || CONFIG.assetFileName || "Share-Flow.apk";
    const apkAsset = selectApkAsset(release.assets, expectedName);
    if (!apkAsset) return null;

    const useCanonicalLatest =
      Boolean(canonicalLatestUrl) &&
      apkAsset.name === expectedName &&
      isSafeDirectApkUrl(canonicalLatestUrl);

    const buildNumber = extractBuildNumber(release.name, release.body, release.tag_name);
    const tagName = release.tag_name.trim();
    const versionNumber = extractVersionDisplay(tagName, "", buildNumber);
    const baseLabel = release.name || tagName || "Latest";
    return {
      versionLabel: baseLabel,
      versionNumber: versionNumber || baseLabel,
      tagName,
      buildNumber,
      prerelease: false,
      apkUrl: useCanonicalLatest ? canonicalLatestUrl.trim() : apkAsset.browser_download_url,
      perTagApkUrl: apkAsset.browser_download_url,
      fileSizeBytes: Number(apkAsset.size) || 0,
      publishedAt: release.published_at || apkAsset.updated_at || "",
      sha256: extractShaFromReleaseAsset(apkAsset, release.body),
      releaseNotes: formatReleaseNotes(release.body),
      previousVersion: "",
      previousRelease: null
    };
  }

  function sortReleasesNewestFirst(items) {
    return items
      .map((item, idx) => ({ item, idx }))
      .sort((a, b) => {
        const timeA = Date.parse(a.item.publishedAt || "");
        const timeB = Date.parse(b.item.publishedAt || "");
        const validA = Number.isFinite(timeA);
        const validB = Number.isFinite(timeB);
        if (validA && validB && timeA !== timeB) {
          return timeB - timeA;
        }
        return a.idx - b.idx;
      })
      .map((entry) => entry.item);
  }

  function resolveReleasesList(releases, preferredFileName, directLatestApkUrl) {
    if (!Array.isArray(releases) || releases.length === 0) {
      return { status: "unavailable", data: null, history: [] };
    }

    const mapped = sortReleasesNewestFirst(
      releases
        .map((r) => mapGithubRelease(r, preferredFileName, ""))
        .filter(Boolean)
    );

    if (mapped.length === 0) {
      return { status: "unavailable", data: null, history: [] };
    }

    const primary = Object.assign({}, mapped[0]);
    if (
      directLatestApkUrl &&
      isSafeDirectApkUrl(directLatestApkUrl) &&
      primary.perTagApkUrl &&
      primary.perTagApkUrl.endsWith(`/${preferredFileName || CONFIG.assetFileName || "Share-Flow.apk"}`)
    ) {
      primary.apkUrl = directLatestApkUrl.trim();
    }
    const history = mapped.slice(1);
    if (history.length > 0) {
      primary.previousRelease = history[0];
      primary.previousVersion = history[0].versionNumber || history[0].tagName || history[0].versionLabel;
    }

    return {
      status: "ready",
      data: primary,
      history
    };
  }

  function resolveLatestAndHistory(latestRelease, allReleases, preferredFileName, directLatestApkUrl) {
    const primaryFromLatest = mapGithubRelease(
      latestRelease,
      preferredFileName,
      directLatestApkUrl || ""
    );

    const mappedList = Array.isArray(allReleases)
      ? sortReleasesNewestFirst(
          allReleases.map((r) => mapGithubRelease(r, preferredFileName, "")).filter(Boolean)
        )
      : [];

    if (primaryFromLatest) {
      const primaryKey = normalizeTagKey(primaryFromLatest.tagName);
      const seenKeys = new Set(primaryKey ? [primaryKey] : []);
      const history = mappedList.filter((item) => {
        const key = normalizeTagKey(item.tagName);
        if (!key) return item.apkUrl !== primaryFromLatest.perTagApkUrl;
        if (seenKeys.has(key)) return false;
        seenKeys.add(key);
        return true;
      });
      if (history.length > 0) {
        primaryFromLatest.previousRelease = history[0];
        primaryFromLatest.previousVersion =
          history[0].versionNumber || history[0].tagName || history[0].versionLabel;
      }
      return {
        status: "ready",
        data: primaryFromLatest,
        history
      };
    }

    return resolveReleasesList(allReleases, preferredFileName, directLatestApkUrl);
  }

  function normalizeHistoryEntry(entry) {
    if (!entry || typeof entry !== "object") return null;
    const candidateUrl =
      typeof entry.downloadUrl === "string" && isSafeDirectApkUrl(entry.downloadUrl)
        ? entry.downloadUrl.trim()
        : typeof entry.apkDownloadUrl === "string" && isSafeDirectApkUrl(entry.apkDownloadUrl)
          ? entry.apkDownloadUrl.trim()
          : typeof entry.apkUrl === "string" && isSafeDirectApkUrl(entry.apkUrl)
            ? entry.apkUrl.trim()
            : "";
    if (!candidateUrl) return null;

    const tagName = typeof entry.releaseTag === "string"
      ? entry.releaseTag.trim()
      : typeof entry.tagName === "string"
        ? entry.tagName.trim()
        : "";
    const versionCode = Number(entry.versionCode) > 0 ? Number(entry.versionCode) : null;
    const rawVer = typeof entry.versionName === "string" ? entry.versionName.trim().replace(/^[vV]\s*/, "") : "";
    const versionNumber = extractVersionDisplay(tagName, rawVer, versionCode);
    const isUnifiedNumeric =
      versionCode !== null &&
      /^[1-9]\d*$/.test(rawVer) &&
      Number(rawVer) === versionCode;
    const versionLabel = isUnifiedNumeric
      ? `Version ${rawVer}`
      : rawVer && versionCode
        ? `v${rawVer} (Build ${versionCode})`
        : versionNumber || tagName || "Release";

    return {
      versionLabel,
      versionNumber: versionNumber || versionLabel,
      tagName,
      buildNumber: versionCode,
      prerelease: false,
      apkUrl: candidateUrl,
      perTagApkUrl: candidateUrl,
      fileSizeBytes: Number(entry.fileSizeBytes) || 0,
      publishedAt: typeof entry.publishedAt === "string" ? entry.publishedAt : "",
      sha256:
        typeof entry.sha256 === "string" && /^[0-9a-fA-F]{64}$/.test(entry.sha256.trim())
          ? entry.sha256.trim().toLowerCase()
          : "",
      releaseNotes: formatReleaseNotes(entry.releaseNotes || "")
    };
  }

  function normalizeCustomManifest(data) {
    if (!data || typeof data !== "object") {
      return { status: "unavailable", data: null, history: [] };
    }
    const perTagCandidate =
      typeof data.downloadUrl === "string" && isSafeDirectApkUrl(data.downloadUrl)
        ? data.downloadUrl.trim()
        : typeof data.apkDownloadUrl === "string" && isSafeDirectApkUrl(data.apkDownloadUrl)
          ? data.apkDownloadUrl.trim()
          : "";
    const candidateUrl =
      typeof data.latestApkDownloadUrl === "string" && isSafeDirectApkUrl(data.latestApkDownloadUrl)
        ? data.latestApkDownloadUrl
        : perTagCandidate || data.apkUrl;
    if (!isSafeDirectApkUrl(candidateUrl)) {
      return { status: "unavailable", data: null, history: [] };
    }
    const rawVersionName =
      typeof data.versionName === "string" && data.versionName.trim()
        ? data.versionName.trim().replace(/^[vV]\s*/, "")
        : "latest";
    const versionName = rawVersionName || "latest";
    const versionCode = Number(data.versionCode) > 0 ? Number(data.versionCode) : null;
    const isUnifiedNumeric =
      versionCode !== null &&
      /^[1-9]\d*$/.test(versionName) &&
      Number(versionName) === versionCode;
    const label = isUnifiedNumeric
      ? `Version ${versionName}`
      : versionCode
        ? `v${versionName} (Build ${versionCode})`
        : `v${versionName}`;
    const tagName = typeof data.releaseTag === "string" ? data.releaseTag.trim() : "";
    const versionNumber = extractVersionDisplay(tagName, versionName, versionCode) || label;
    const notesAr = typeof data.releaseNotesAr === "string" ? data.releaseNotesAr.trim() : "";
    const notesEn = typeof data.releaseNotesEn === "string" ? data.releaseNotesEn.trim() : "";
    const genericNotes = Array.isArray(data.releaseNotes)
      ? formatReleaseNotes(data.releaseNotes)
      : typeof data.releaseNotes === "string"
        ? data.releaseNotes.trim()
        : "";
    const isMandatory = Boolean(
      typeof data.isMandatory === "boolean" ? data.isMandatory : data.mandatory
    );

    const currentKey = normalizeTagKey(tagName || versionName);
    const seenHistoryKeys = new Set(currentKey ? [currentKey] : []);
    const historyCandidates = [];
    if (Array.isArray(data.previousReleases)) {
      historyCandidates.push(...data.previousReleases);
    } else if (data.previousRelease && typeof data.previousRelease === "object") {
      historyCandidates.push(data.previousRelease);
    }

    const history = [];
    for (const rawEntry of historyCandidates) {
      const normalizedEntry = normalizeHistoryEntry(rawEntry);
      if (!normalizedEntry) continue;
      const key = normalizeTagKey(normalizedEntry.tagName || normalizedEntry.versionNumber);
      if (key && seenHistoryKeys.has(key)) continue;
      if (key) seenHistoryKeys.add(key);
      history.push(normalizedEntry);
    }

    const rawPrevVersion =
      typeof data.previousVersion === "string" && data.previousVersion.trim()
        ? data.previousVersion.trim()
        : typeof data.previousReleaseTag === "string" && data.previousReleaseTag.trim()
          ? extractVersionDisplay(data.previousReleaseTag.trim(), "", Number(data.previousVersionCode) || null)
          : history[0]
            ? history[0].versionNumber
            : "";

    return {
      status: "ready",
      data: {
        versionLabel: label,
        versionNumber,
        tagName,
        buildNumber: versionCode,
        isMandatory,
        prerelease: false,
        apkUrl: candidateUrl.trim(),
        perTagApkUrl: perTagCandidate || candidateUrl.trim(),
        fileSizeBytes: Number(data.fileSizeBytes) || 0,
        publishedAt: typeof data.publishedAt === "string" ? data.publishedAt : "",
        sha256:
          typeof data.sha256 === "string" && /^[0-9a-fA-F]{64}$/.test(data.sha256.trim())
            ? data.sha256.trim().toLowerCase()
            : "",
        releaseNotes: formatReleaseNotes(genericNotes || notesAr || notesEn),
        releaseNotesAr: formatReleaseNotes(notesAr || genericNotes),
        releaseNotesEn: formatReleaseNotes(notesEn || genericNotes),
        previousVersion: rawPrevVersion,
        previousRelease: history[0] || null
      },
      history
    };
  }

  function setText(id, value) {
    const el = document.getElementById(id);
    if (el) el.textContent = value;
  }

  function applyStaticStrings() {
    const t = I18N[currentLang];
    document.documentElement.lang = currentLang;
    document.documentElement.dir = t.dir;

    setText("lang-toggle", t.langBtn);
    setText("brand-subtitle", t.brandSub);
    setText("nav-features", t.navFeatures);
    setText("nav-about", t.navAbout);
    setText("nav-gallery", t.navGallery);
    setText("nav-releases", t.navReleases);
    setText("nav-faq", t.navFaq);
    setText("nav-contact", t.navContact);
    setText("mobile-nav-features", t.navFeatures);
    setText("mobile-nav-about", t.navAbout);
    setText("mobile-nav-gallery", t.navGallery);
    setText("mobile-nav-releases", t.navReleases);
    setText("mobile-nav-faq", t.navFaq);
    setText("mobile-nav-contact", t.navContact);
    const mobileToggle = document.getElementById("mobile-menu-toggle");
    if (mobileToggle) {
      const isExpanded = mobileToggle.getAttribute("aria-expanded") === "true";
      mobileToggle.setAttribute("aria-label", isExpanded ? t.menuCloseAria : t.menuOpenAria);
    }
    const backToTop = document.getElementById("back-to-top-btn");
    if (backToTop) backToTop.setAttribute("aria-label", t.backToTopAria);
    const progressBar = document.getElementById("scroll-progress-bar");
    if (progressBar) progressBar.setAttribute("aria-label", t.scrollProgressLabel);
    updateThemeToggleUi();
    setText("hero-eyebrow", t.heroEyebrow);
    setText("official-badge-text", t.officialBadge);
    setText("hero-title", t.heroTitle);
    setText("hero-desc", t.heroDesc);
    setText("discover-features-btn", t.discoverBtn);
    setText("spotlight-tagline", t.spotlightTagline);
    setText("chip-adfree", t.chipAdfree);
    setText("chip-offline", t.chipOffline);
    setText("chip-encrypted", t.chipEncrypted);
    setText("chip-android", t.chipAndroid);
    setText("stat-ads-label", t.statAdsLabel);
    setText("stat-crypto-label", t.statCryptoLabel);
    setText("stat-verify-label", t.statVerifyLabel);
    setText("stat-sdk-label", t.statSdkLabel);
    setText("bento-tag-speed", t.bentoTagSpeed);
    setText("bento-tag-security", t.bentoTagSecurity);
    setText("auto-update-note", t.autoUpdateNote);
    setText("retry-btn", t.retryBtn);
    setText("copy-sha-btn", t.copyShaBtn);
    setText("meta-version-label", t.metaVersion);
    setText("meta-prev-version-label", t.metaPrevVersion);
    setText("meta-size-label", t.metaSize);
    setText("meta-updated-label", t.metaUpdated);
    setText("meta-package-label", t.metaPackage);
    setText("meta-package-value", t.apkFormatValue);
    setText("meta-sha-label", t.metaSha);
    setText("release-notes-label", t.releaseNotesLabel);

    setText("features-kicker", t.featuresKicker);
    setText("features-heading", t.featuresHeading);
    setText("features-lead", t.featuresLead);
    setText("feat-title-1", t.f1Title);
    setText("feat-desc-1", t.f1Desc);
    setText("feat-title-2", t.f2Title);
    setText("feat-desc-2", t.f2Desc);
    setText("feat-title-3", t.f3Title);
    setText("feat-desc-3", t.f3Desc);
    setText("feat-title-4", t.f4Title);
    setText("feat-desc-4", t.f4Desc);
    setText("feat-title-5", t.f5Title);
    setText("feat-desc-5", t.f5Desc);
    setText("feat-title-6", t.f6Title);
    setText("feat-desc-6", t.f6Desc);

    renderAboutSection(t);

    setText("gallery-kicker", t.galleryKicker);
    setText("gallery-heading", t.galleryHeading);
    setText("gallery-lead", t.galleryLead);
    setText("mod-1-title", t.mod1Title);
    setText("mod-1-desc", t.mod1Desc);
    setText("mod-2-title", t.mod2Title);
    setText("mod-2-desc", t.mod2Desc);
    setText("mod-3-title", t.mod3Title);
    setText("mod-3-desc", t.mod3Desc);
    setText("mod-4-title", t.mod4Title);
    setText("mod-4-desc", t.mod4Desc);

    setText("install-title", t.installTitle);
    setText("inst-1", t.i1);
    setText("inst-2", t.i2);
    setText("inst-3", t.i3);
    setText("inst-4", t.i4);
    setText("history-title", t.historyTitle);
    setText("history-subtitle", t.historySubtitle);

    setText("faq-kicker", t.faqKicker);
    setText("faq-heading", t.faqHeading);
    setText("faq-q1", t.faqQ1);
    setText("faq-a1", t.faqA1);
    setText("faq-q2", t.faqQ2);
    setText("faq-a2", t.faqA2);
    setText("faq-q3", t.faqQ3);
    setText("faq-a3", t.faqA3);
    setText("faq-q4", t.faqQ4);
    setText("faq-a4", t.faqA4);
    setText("faq-q5", t.faqQ5);
    setText("faq-a5", t.faqA5);
    setText("faq-q6", t.faqQ6);
    setText("faq-a6", t.faqA6);
    setText("faq-q7", t.faqQ7);
    setText("faq-a7", t.faqA7);

    renderContactSection(t);

    setText("footer-text", t.footer);
    setText("footer-meta", t.footerMeta);

    renderGallery();
  }

  function renderContactSection(t) {
    setText("contact-kicker", t.contactKicker);
    setText("contact-heading", t.contactHeading);
    setText("contact-lead", t.contactLead);
    setText("contact-facebook-label", t.contactFacebookLabel);
    setText("contact-linkedin-label", t.contactLinkedinLabel);
    setText("contact-whatsapp-label", t.contactWhatsappLabel);
    setText("contact-email-label", t.contactEmailLabel);

    const fb = document.getElementById("contact-link-facebook");
    const li = document.getElementById("contact-link-linkedin");
    const wa = document.getElementById("contact-link-whatsapp");
    const em = document.getElementById("contact-link-email");
    if (fb) fb.setAttribute("aria-label", t.contactFacebookAria);
    if (li) li.setAttribute("aria-label", t.contactLinkedinAria);
    if (wa) wa.setAttribute("aria-label", t.contactWhatsappAria);
    if (em) em.setAttribute("aria-label", t.contactEmailAria);
  }

  function renderAboutSection(t) {
    setText("about-kicker", t.aboutKicker);
    setText("about-heading", t.aboutHeading);
    setText("about-lead", t.aboutLead);
    setText("about-app-tag", t.aboutAppTag);
    setText("about-app-title", t.aboutAppTitle);
    setText("about-app-desc", t.aboutAppDesc);
    setText("about-app-fact-1", t.aboutAppFact1);
    setText("about-app-fact-2", t.aboutAppFact2);
    setText("about-dev-tag", t.aboutDevTag);
    setText("about-dev-title", t.aboutDevTitle);
    setText("about-dev-desc", t.aboutDevDesc);
    setText("about-dev-fact-1", t.aboutDevFact1);
    setText("about-dev-fact-2", t.aboutDevFact2);
    setText("about-releases-link", t.aboutReleasesLink);
    setText("about-license-tag", t.aboutLicenseTag);
    setText("about-license-title", t.aboutLicenseTitle);
    setText("about-license-desc", t.aboutLicenseDesc);
    setText("about-license-fact-1", t.aboutLicenseFact1);
    setText("about-license-fact-2", t.aboutLicenseFact2);
    setText("about-license-badge", t.aboutLicenseBadge);
  }

  function calculateScrollProgress(scrollTop, scrollHeight, clientHeight) {
    const scrollable = Number(scrollHeight) - Number(clientHeight);
    if (!Number.isFinite(scrollable) || scrollable <= 0) return 0;
    const raw = Number(scrollTop) / scrollable;
    if (!Number.isFinite(raw) || raw <= 0) return 0;
    if (raw >= 1) return 1;
    return raw;
  }

  function updateThemeToggleUi() {
    const t = I18N[currentLang];
    const btn = document.getElementById("theme-toggle");
    const iconEl = document.getElementById("theme-toggle-icon");
    const labelEl = document.getElementById("theme-toggle-label");
    const isLight = currentTheme === "light";

    if (iconEl) iconEl.textContent = isLight ? "☾" : "☀";
    if (labelEl) labelEl.textContent = isLight ? t.themeToDarkLabel : t.themeToLightLabel;
    if (btn) {
      btn.setAttribute("aria-pressed", String(isLight));
      btn.setAttribute("aria-label", isLight ? t.themeToDarkAria : t.themeToLightAria);
    }
  }

  function applyTheme(theme, persist) {
    currentTheme = resolveInitialTheme(theme);
    document.documentElement.setAttribute("data-theme", currentTheme);

    const themeColorMeta = document.querySelector('meta[name="theme-color"]');
    if (themeColorMeta) {
      themeColorMeta.setAttribute("content", currentTheme === "light" ? "#FFF9F2" : "#CA2851");
    }

    if (persist) {
      try {
        window.localStorage.setItem(THEME_STORAGE_KEY, currentTheme);
      } catch {
        // Storage unavailable (private mode / restricted context)
      }
    }

    updateThemeToggleUi();
  }

  let scrollMetricsVersion = 0;
  let scrollSpyController = null;

  function setupScrollProgressBar() {
    const bar = document.getElementById("scroll-progress-bar");
    const fill = document.getElementById("scroll-progress-fill");
    const header = document.getElementById("site-header");
    const backToTop = document.getElementById("back-to-top-btn");
    if (!bar && !fill && !header && !backToTop) return;

    let cachedMaxScroll = 0;
    let lastScrollTop = -1;
    let lastRatio = -1;
    let lastPercent = -1;
    let lastScrolled = null;
    let lastBackToTopVisible = null;
    let rafId = 0;

    const measureMaxScroll = () => {
      const docEl = document.documentElement;
      const viewportH = window.innerHeight || docEl.clientHeight || 0;
      cachedMaxScroll = Math.max(0, (docEl.scrollHeight || 0) - viewportH);
      scrollMetricsVersion++;
    };

    const syncScrollUi = () => {
      rafId = 0;
      const docEl = document.documentElement;
      const scrollTop = window.scrollY || window.pageYOffset || docEl.scrollTop || 0;
      if (scrollTop !== lastScrollTop) {
        lastScrollTop = scrollTop;
        scrollMetricsVersion++;
      }
      const ratio = calculateScrollProgress(
        scrollTop,
        cachedMaxScroll + (window.innerHeight || docEl.clientHeight || 0),
        window.innerHeight || docEl.clientHeight || 0
      );

      if (fill && Math.abs(ratio - lastRatio) >= 0.0005) {
        lastRatio = ratio;
        fill.style.transform = `scaleX(${ratio.toFixed(4)})`;
      }
      if (bar) {
        const percent = Math.round(ratio * 100);
        if (percent !== lastPercent) {
          lastPercent = percent;
          bar.setAttribute("aria-valuenow", String(percent));
        }
      }
      if (header) {
        const scrolled = scrollTop > 24;
        if (scrolled !== lastScrolled) {
          lastScrolled = scrolled;
          header.classList.toggle("is-scrolled", scrolled);
        }
      }
      if (backToTop) {
        const visible = scrollTop > 420;
        if (visible !== lastBackToTopVisible) {
          lastBackToTopVisible = visible;
          backToTop.classList.toggle("is-visible", visible);
          backToTop.setAttribute("aria-hidden", visible ? "false" : "true");
          backToTop.tabIndex = visible ? 0 : -1;
        }
      }
      if (scrollSpyController) {
        scrollSpyController.handleEdges(scrollTop, cachedMaxScroll);
      }
    };

    const scheduleUpdate = () => {
      if (rafId) return;
      if (typeof window.requestAnimationFrame === "function") {
        rafId = window.requestAnimationFrame(syncScrollUi);
      } else {
        syncScrollUi();
      }
    };

    const scheduleMeasureAndUpdate = () => {
      measureMaxScroll();
      scheduleUpdate();
    };

    window.addEventListener("scroll", scheduleUpdate, { passive: true });
    window.addEventListener("resize", scheduleMeasureAndUpdate, { passive: true });
    window.addEventListener("load", scheduleMeasureAndUpdate, { passive: true });

    if (typeof ResizeObserver === "function" && document.body) {
      const resizeObserver = new ResizeObserver(scheduleMeasureAndUpdate);
      resizeObserver.observe(document.body);
    }

    if (backToTop) {
      backToTop.addEventListener("click", () => {
        window.scrollTo({ top: 0, behavior: prefersReducedMotion() ? "auto" : "smooth" });
      });
    }

    const brandHomeLink = document.querySelector(".site-header .brand");
    if (brandHomeLink) {
      brandHomeLink.addEventListener("click", (event) => {
        if (brandHomeLink.getAttribute("href") !== "#top") return;
        event.preventDefault();
        window.scrollTo({ top: 0, behavior: prefersReducedMotion() ? "auto" : "smooth" });
      });
    }

    measureMaxScroll();
    syncScrollUi();
  }

  function markGalleryImageLoaded(wrap, img, src) {
    loadedGallerySrcs.add(src);
    img.dataset.lazyState = "loaded";
    img.classList.add("is-loaded");
    wrap.classList.remove("is-loading");
    wrap.classList.add("is-loaded");
    wrap.setAttribute("aria-busy", "false");
  }

  function markGalleryImageError(wrap, img, fallbackText) {
    img.dataset.lazyState = "error";
    wrap.classList.remove("is-loading");
    wrap.classList.add("is-error");
    wrap.setAttribute("aria-busy", "false");
    if (!wrap.querySelector(".gallery-error-badge")) {
      const badge = document.createElement("span");
      badge.className = "gallery-error-badge";
      badge.textContent = fallbackText;
      wrap.appendChild(badge);
    }
  }

  function triggerGalleryImageLoad(wrap, img, src, fallbackText) {
    if (img.dataset.lazyState === "loading" || img.dataset.lazyState === "loaded") return;
    img.dataset.lazyState = "loading";

    let settled = false;
    const handleLoaded = () => {
      if (settled) return;
      settled = true;
      if (typeof img.decode === "function") {
        img
          .decode()
          .catch(() => {})
          .finally(() => markGalleryImageLoaded(wrap, img, src));
      } else {
        markGalleryImageLoaded(wrap, img, src);
      }
    };

    const handleError = () => {
      if (settled) return;
      settled = true;
      markGalleryImageError(wrap, img, fallbackText);
    };

    img.addEventListener("load", handleLoaded, { once: true });
    img.addEventListener("error", handleError, { once: true });

    img.src = src;
    if (img.complete && img.naturalWidth > 0) {
      handleLoaded();
    }
  }

  function renderGallery() {
    const t = I18N[currentLang];
    const grid = document.getElementById("gallery-grid");
    if (!grid) return;

    if (galleryObserver) {
      galleryObserver.disconnect();
      galleryObserver = null;
    }

    while (grid.firstChild) {
      grid.removeChild(grid.firstChild);
    }
    grid.setAttribute("aria-busy", "false");

    const supportsObserver = typeof window !== "undefined" && typeof window.IntersectionObserver === "function";
    if (supportsObserver) {
      galleryObserver = new window.IntersectionObserver(
        (entries, observer) => {
          entries.forEach((entry) => {
            if (!entry.isIntersecting) return;
            const img = entry.target;
            const src = img.dataset.src;
            const wrap = img.closest(".gallery-thumb-wrap");
            observer.unobserve(img);
            if (wrap && src) {
              triggerGalleryImageLoad(wrap, img, src, I18N[currentLang].galleryImageFallback);
            }
          });
        },
        { rootMargin: GALLERY_LAZY_CONFIG.rootMargin, threshold: GALLERY_LAZY_CONFIG.threshold }
      );
    }

    const items = Array.isArray(CONFIG.galleryItems) ? CONFIG.galleryItems : [];
    items.forEach((item, index) => {
      if (!item || !isValidGalleryAssetSrc(item.src)) return;

      const src = item.src.trim();
      const imageState = createGalleryImageState(src, loadedGallerySrcs.has(src));

      const card = document.createElement("button");
      card.type = "button";
      const itemKind = item.kind === "screenshot" ? "screenshot" : item.kind === "brand" ? "brand" : "artwork";
      const itemAccent = ["ruby", "coral", "peach", "cream"].includes(item.accent) ? item.accent : "ruby";
      card.className = `glass-card gallery-card gallery-card-${itemKind} gallery-accent-${itemAccent}`;
      card.setAttribute("data-kind", itemKind);
      card.addEventListener("click", () => openLightbox(index, card));

      const wrap = document.createElement("div");
      const wrapStateClass = imageState.initialState === "loaded" ? "is-loaded" : "is-loading";
      wrap.className = `gallery-thumb-wrap gallery-stage-${itemKind} ${wrapStateClass}`;
      wrap.setAttribute("aria-busy", imageState.initialState === "loaded" ? "false" : "true");

      const skeletonOverlay = document.createElement("div");
      skeletonOverlay.className = "gallery-skeleton-overlay";
      skeletonOverlay.setAttribute("aria-hidden", "true");

      const shimmer = document.createElement("span");
      shimmer.className = "gallery-skeleton-shimmer";
      skeletonOverlay.appendChild(shimmer);

      const img = document.createElement("img");
      img.alt = currentLang === "ar" ? item.altAr || "" : item.altEn || "";
      img.loading = "lazy";
      img.decoding = "async";
      img.setAttribute("fetchpriority", GALLERY_LAZY_CONFIG.fetchPriority);
      if ("fetchPriority" in img) {
        img.fetchPriority = GALLERY_LAZY_CONFIG.fetchPriority;
      }
      img.dataset.src = src;
      img.dataset.lazyState = imageState.initialState;
      const baseImgClass = src.includes("icon")
        ? "gallery-thumb contain-media"
        : itemKind === "screenshot"
          ? "gallery-thumb screenshot-media"
          : "gallery-thumb";
      img.className = imageState.initialState === "loaded" ? `${baseImgClass} is-loaded` : baseImgClass;

      wrap.appendChild(skeletonOverlay);

      if (itemKind === "screenshot") {
        const aura = document.createElement("span");
        aura.className = "gallery-aura";
        aura.setAttribute("aria-hidden", "true");
        wrap.appendChild(aura);

        const deviceFrame = document.createElement("div");
        deviceFrame.className = "gallery-device-frame";

        const notch = document.createElement("span");
        notch.className = "gallery-device-notch";
        notch.setAttribute("aria-hidden", "true");

        const screen = document.createElement("div");
        screen.className = "gallery-device-screen";
        screen.appendChild(img);

        const sheen = document.createElement("span");
        sheen.className = "gallery-device-sheen";
        sheen.setAttribute("aria-hidden", "true");
        screen.appendChild(sheen);

        deviceFrame.appendChild(notch);
        deviceFrame.appendChild(screen);
        wrap.appendChild(deviceFrame);
      } else {
        wrap.appendChild(img);
      }

      const badgeText = currentLang === "ar" ? item.badgeAr || "" : item.badgeEn || "";
      if (badgeText) {
        const teaserBadge = document.createElement("span");
        teaserBadge.className = "gallery-teaser-badge";
        teaserBadge.textContent = badgeText;
        wrap.appendChild(teaserBadge);
      }

      const zoomTag = document.createElement("span");
      zoomTag.className = "gallery-zoom-tag";
      zoomTag.textContent = t.zoomLabel;
      wrap.appendChild(zoomTag);

      const meta = document.createElement("div");
      meta.className = "gallery-meta";

      const hookText = currentLang === "ar" ? item.hookAr || "" : item.hookEn || "";
      if (hookText) {
        const hookPill = document.createElement("span");
        hookPill.className = "gallery-hook-pill";
        hookPill.textContent = hookText;
        meta.appendChild(hookPill);
      }

      const title = document.createElement("h3");
      title.textContent = currentLang === "ar" ? item.titleAr || "" : item.titleEn || "";

      const desc = document.createElement("p");
      desc.textContent = currentLang === "ar" ? item.captionAr || "" : item.captionEn || "";

      meta.appendChild(title);
      meta.appendChild(desc);

      card.appendChild(wrap);
      card.appendChild(meta);
      grid.appendChild(card);

      if (imageState.initialState === "loaded") {
        img.src = src;
      } else if (galleryObserver) {
        galleryObserver.observe(img);
      } else {
        triggerGalleryImageLoad(wrap, img, src, t.galleryImageFallback);
      }
    });
  }

  function revealLightboxImage(stage, img, token) {
    if (token !== lightboxLoadToken) return;
    const finishReveal = () => {
      if (token !== lightboxLoadToken) return;
      img.classList.remove("is-switching");
      img.classList.add("is-ready");
      if (stage) stage.classList.add("is-ready");
    };
    if (typeof window !== "undefined" && typeof window.requestAnimationFrame === "function") {
      window.requestAnimationFrame(finishReveal);
    } else {
      finishReveal();
    }
  }

  function openLightbox(index, triggerEl) {
    const items = Array.isArray(CONFIG.galleryItems) ? CONFIG.galleryItems : [];
    if (!items.length || index < 0 || index >= items.length) return;
    const item = items[index];
    if (!item || !isValidGalleryAssetSrc(item.src)) return;

    const modal = document.getElementById("lightbox");
    const stage = document.getElementById("lightbox-stage");
    const img = document.getElementById("lightbox-img");
    if (!modal || !img) return;

    if (lightboxCloseTimer) {
      clearTimeout(lightboxCloseTimer);
      lightboxCloseTimer = null;
    }

    const wasClosed = activeLightboxIndex < 0 || modal.classList.contains("hidden");
    if (triggerEl && typeof triggerEl.focus === "function") {
      lastFocusedGalleryTrigger = triggerEl;
    } else if (wasClosed && typeof document !== "undefined" && document.activeElement) {
      lastFocusedGalleryTrigger = document.activeElement;
    }

    activeLightboxIndex = index;
    const token = ++lightboxLoadToken;
    const src = item.src.trim();

    if (stage) stage.classList.remove("is-ready");
    img.classList.remove("is-ready");
    img.classList.add("is-switching");
    img.alt = currentLang === "ar" ? item.altAr || "" : item.altEn || "";
    setText("lightbox-title", currentLang === "ar" ? item.titleAr || "" : item.titleEn || "");
    setText("lightbox-desc", currentLang === "ar" ? item.captionAr || "" : item.captionEn || "");

    const onImageReady = () => {
      if (token !== lightboxLoadToken) return;
      if (typeof img.decode === "function") {
        img
          .decode()
          .catch(() => {})
          .finally(() => revealLightboxImage(stage, img, token));
      } else {
        revealLightboxImage(stage, img, token);
      }
    };

    img.addEventListener("load", onImageReady, { once: true });
    img.addEventListener(
      "error",
      () => {
        if (token !== lightboxLoadToken) return;
        if (stage) stage.classList.add("is-ready");
        img.classList.remove("is-switching");
      },
      { once: true }
    );
    img.src = src;
    if (img.complete && img.naturalWidth > 0) {
      onImageReady();
    }

    modal.setAttribute("aria-hidden", "false");
    if (document.body) document.body.classList.add("lightbox-open");

    if (wasClosed) {
      modal.classList.remove("hidden");
      const activateOpen = () => {
        if (activeLightboxIndex < 0) return;
        modal.classList.add("is-open");
      };
      if (typeof window !== "undefined" && typeof window.requestAnimationFrame === "function") {
        window.requestAnimationFrame(() => window.requestAnimationFrame(activateOpen));
      } else {
        activateOpen();
      }
      const closeBtn = document.getElementById("lightbox-close");
      if (closeBtn && typeof closeBtn.focus === "function") {
        closeBtn.focus({ preventScroll: true });
      }
    } else {
      modal.classList.add("is-open");
    }
  }

  function closeLightbox() {
    const modal = document.getElementById("lightbox");
    const img = document.getElementById("lightbox-img");
    activeLightboxIndex = -1;
    lightboxLoadToken++;

    if (document.body) document.body.classList.remove("lightbox-open");

    if (modal) {
      modal.classList.remove("is-open");
      modal.setAttribute("aria-hidden", "true");
      if (lightboxCloseTimer) clearTimeout(lightboxCloseTimer);
      const finalizeHide = () => {
        if (activeLightboxIndex >= 0) return;
        modal.classList.add("hidden");
        if (img) {
          img.classList.remove("is-ready", "is-switching");
        }
        lightboxCloseTimer = null;
      };
      modal.addEventListener("transitionend", finalizeHide, { once: true });
      lightboxCloseTimer = setTimeout(finalizeHide, 300);
    }

    if (lastFocusedGalleryTrigger && typeof lastFocusedGalleryTrigger.focus === "function") {
      try {
        lastFocusedGalleryTrigger.focus({ preventScroll: true });
      } catch {
        // Ignore focus restoration errors if element was detached
      }
    }
    lastFocusedGalleryTrigger = null;
  }

  function stepLightbox(delta) {
    const items = Array.isArray(CONFIG.galleryItems) ? CONFIG.galleryItems : [];
    if (!items.length || activeLightboxIndex < 0) return;
    const nextIdx = (activeLightboxIndex + delta + items.length) % items.length;
    openLightbox(nextIdx);
  }

  function renderReleaseState(overrideState) {
    const state = overrideState || latestReleaseState;
    const t = I18N[currentLang];
    const banner = document.getElementById("status-banner");
    const spinner = document.getElementById("status-spinner");
    const statusText = document.getElementById("status-text");
    const downloadBtn = document.getElementById("download-apk-btn");
    const retryBtn = document.getElementById("retry-btn");
    const prevVersionCard = document.getElementById("meta-prev-version-card");
    const shaCard = document.getElementById("meta-sha-card");
    const notesCard = document.getElementById("release-notes-card");
    const notesList = document.getElementById("release-notes-list");
    const copyShaBtn = document.getElementById("copy-sha-btn");
    const privateNote = document.getElementById("private-hint");

    banner.className = "status-banner";
    privateNote.classList.add("hidden");

    if (state.status === "loading") {
      banner.classList.add("status-loading");
      spinner.classList.remove("hidden");
      statusText.textContent = t.loadingStatus;
      downloadBtn.textContent = t.downloadWaiting;
      downloadBtn.removeAttribute("href");
      downloadBtn.setAttribute("aria-disabled", "true");
      retryBtn.classList.add("hidden");
      if (prevVersionCard) prevVersionCard.classList.add("hidden");
      shaCard.classList.add("hidden");
      if (notesCard) notesCard.classList.add("hidden");
      copyShaBtn.classList.add("hidden");
      setText("meta-version-value", "…");
      setText("meta-prev-version-value", "—");
      setText("meta-size-value", "…");
      setText("meta-updated-value", "…");
    } else if (state.status === "ready" && state.data) {
      const rel = state.data;
      const targetDownloadUrl = isSafeDirectApkUrl(rel.perTagApkUrl)
        ? rel.perTagApkUrl
        : isSafeDirectApkUrl(rel.apkUrl)
          ? rel.apkUrl
          : "";
      banner.classList.add("status-ready");
      spinner.classList.add("hidden");
      statusText.textContent = t.readyStatus;
      downloadBtn.textContent = `${t.downloadDirect} (${rel.versionNumber || rel.versionLabel})`;
      if (targetDownloadUrl) {
        downloadBtn.setAttribute("href", targetDownloadUrl);
        downloadBtn.setAttribute("download", CONFIG.assetFileName || "Share-Flow.apk");
        downloadBtn.removeAttribute("aria-disabled");
      } else {
        downloadBtn.removeAttribute("href");
        downloadBtn.setAttribute("aria-disabled", "true");
      }
      retryBtn.classList.add("hidden");

      setText("meta-version-value", rel.versionLabel);
      const firstPrev = (state.history && state.history[0]) || null;
      const prevVersionText =
        rel.previousVersion ||
        (firstPrev && (firstPrev.versionNumber || firstPrev.tagName || firstPrev.versionLabel)) ||
        "";
      if (prevVersionCard && prevVersionText) {
        setText("meta-prev-version-value", prevVersionText);
        prevVersionCard.classList.remove("hidden");
      } else if (prevVersionCard) {
        setText("meta-prev-version-value", "—");
        prevVersionCard.classList.add("hidden");
      }

      setText("meta-size-value", formatBytes(rel.fileSizeBytes, currentLang));
      setText("meta-updated-value", formatDate(rel.publishedAt, currentLang));

      if (rel.sha256) {
        shaCard.classList.remove("hidden");
        copyShaBtn.classList.remove("hidden");
        setText("meta-sha-value", rel.sha256);
      } else {
        shaCard.classList.add("hidden");
        copyShaBtn.classList.add("hidden");
      }

      const localizedNotes =
        currentLang === "ar"
          ? rel.releaseNotesAr || rel.releaseNotes || ""
          : rel.releaseNotesEn || rel.releaseNotes || "";
      const noteLines = toChangelogLines(localizedNotes);
      if (notesCard && notesList && noteLines.length > 0) {
        while (notesList.firstChild) notesList.removeChild(notesList.firstChild);
        noteLines.forEach((line) => {
          const li = document.createElement("li");
          li.textContent = line;
          notesList.appendChild(li);
        });
        notesCard.classList.remove("hidden");
      } else if (notesCard) {
        notesCard.classList.add("hidden");
      }
    } else if (state.status === "unavailable") {
      banner.classList.add("status-unavailable");
      spinner.classList.add("hidden");
      statusText.textContent = t.unavailableStatus;
      privateNote.textContent = t.privateHint;
      privateNote.classList.remove("hidden");
      downloadBtn.textContent = t.downloadUnavailable;
      downloadBtn.removeAttribute("href");
      downloadBtn.setAttribute("aria-disabled", "true");
      retryBtn.classList.remove("hidden");
      if (prevVersionCard) prevVersionCard.classList.add("hidden");
      shaCard.classList.add("hidden");
      if (notesCard) notesCard.classList.add("hidden");
      copyShaBtn.classList.add("hidden");
      setText("meta-version-value", "—");
      setText("meta-prev-version-value", "—");
      setText("meta-size-value", "—");
      setText("meta-updated-value", "—");
    } else {
      banner.classList.add("status-error");
      spinner.classList.add("hidden");
      statusText.textContent =
        state.status === "rate_limited" ? t.rateLimitStatus : t.errorStatus;
      downloadBtn.textContent = t.downloadUnavailable;
      downloadBtn.removeAttribute("href");
      downloadBtn.setAttribute("aria-disabled", "true");
      retryBtn.classList.remove("hidden");
      if (prevVersionCard) prevVersionCard.classList.add("hidden");
      shaCard.classList.add("hidden");
      if (notesCard) notesCard.classList.add("hidden");
      copyShaBtn.classList.add("hidden");
      setText("meta-version-value", "—");
      setText("meta-prev-version-value", "—");
      setText("meta-size-value", "—");
      setText("meta-updated-value", "—");
    }

    renderHistory(state);
  }

  function renderHistory(overrideState) {
    const state = overrideState || latestReleaseState;
    const t = I18N[currentLang];
    const container = document.getElementById("history-list");
    if (!container) return;
    while (container.firstChild) {
      container.removeChild(container.firstChild);
    }

    const items = state.history || [];
    if (items.length === 0) {
      const empty = document.createElement("p");
      empty.className = "section-subcopy";
      empty.textContent = t.historyEmpty;
      container.appendChild(empty);
      return;
    }

    items.forEach((rel) => {
      if (!isSafeDirectApkUrl(rel.apkUrl)) return;
      const row = document.createElement("div");
      row.className = "history-row";

      const info = document.createElement("div");
      const title = document.createElement("strong");
      title.textContent = rel.versionLabel;
      const meta = document.createElement("div");
      meta.className = "status-subhint";
      meta.textContent = `${formatBytes(rel.fileSizeBytes, currentLang)} • ${formatDate(rel.publishedAt, currentLang)}`;
      info.appendChild(title);
      info.appendChild(meta);

      const link = document.createElement("a");
      link.className = "history-link";
      link.setAttribute("href", rel.apkUrl);
      link.setAttribute("download", CONFIG.assetFileName || "Share-Flow.apk");
      link.setAttribute("rel", "noopener noreferrer");
      link.textContent = t.historyDownload;

      row.appendChild(info);
      row.appendChild(link);
      container.appendChild(row);
    });
  }

  async function fetchJsonWithTimeout(url, headers, timeoutMs) {
    const controller = typeof AbortController !== "undefined" ? new AbortController() : null;
    const timer = controller ? setTimeout(() => controller.abort(), timeoutMs) : null;
    try {
      const res = await fetch(url, {
        headers,
        cache: "no-store",
        signal: controller ? controller.signal : undefined
      });
      return res;
    } finally {
      if (timer) clearTimeout(timer);
    }
  }

  async function fetchFromCustomManifest(manifestUrl) {
    const res = await fetchJsonWithTimeout(
      manifestUrl,
      { Accept: "application/json" },
      12000
    );
    if (!res.ok) throw new Error(`HTTP_${res.status}`);
    const data = await res.json();
    return normalizeCustomManifest(data);
  }

  async function trySameOriginVersionManifest() {
    const candidates = ["./version.json", "./latest-release.json"];
    for (const path of candidates) {
      try {
        const res = await fetchJsonWithTimeout(path, { Accept: "application/json" }, 5000);
        if (!res.ok) continue;
        const data = await res.json();
        const normalized = normalizeCustomManifest(data);
        if (normalized.status === "ready") return normalized;
      } catch {
        // Try next same-origin manifest candidate
      }
    }
    return null;
  }

  function enrichResolvedFromManifest(resolved, sameOriginManifest) {
    if (!resolved || resolved.status !== "ready" || !resolved.data) return resolved;
    if (!sameOriginManifest || sameOriginManifest.status !== "ready" || !sameOriginManifest.data) {
      return resolved;
    }

    const resolvedKey = normalizeTagKey(resolved.data.tagName);
    const manifestKey = normalizeTagKey(sameOriginManifest.data.tagName);
    const tagsMatch = !manifestKey || !resolvedKey || manifestKey === resolvedKey;

    if (tagsMatch) {
      resolved.data.sha256 = resolved.data.sha256 || sameOriginManifest.data.sha256;
      resolved.data.releaseNotesAr =
        sameOriginManifest.data.releaseNotesAr || resolved.data.releaseNotes;
      resolved.data.releaseNotesEn =
        sameOriginManifest.data.releaseNotesEn || resolved.data.releaseNotes;
      if (!resolved.data.previousVersion && sameOriginManifest.data.previousVersion) {
        resolved.data.previousVersion = sameOriginManifest.data.previousVersion;
      }
    }

    if ((!resolved.history || resolved.history.length === 0) && Array.isArray(sameOriginManifest.history)) {
      const filtered = sameOriginManifest.history.filter(
        (item) => !resolvedKey || normalizeTagKey(item.tagName || item.versionNumber) !== resolvedKey
      );
      if (filtered.length > 0) {
        resolved.history = filtered;
        if (!resolved.data.previousVersion) {
          resolved.data.previousRelease = filtered[0];
          resolved.data.previousVersion =
            filtered[0].versionNumber || filtered[0].tagName || filtered[0].versionLabel;
        }
      }
    }
    return resolved;
  }

  async function fetchLatestRelease() {
    latestReleaseState = { status: "loading", data: null, history: [] };
    renderReleaseState();

    try {
      if (CONFIG.customManifestUrl && isSafeHttpsEndpoint(CONFIG.customManifestUrl)) {
        latestReleaseState = await fetchFromCustomManifest(CONFIG.customManifestUrl);
        renderReleaseState();
        return;
      }

      const repo = CONFIG.releasesRepo || "ow7ab/Share-Flow";
      const latestUrl = `https://api.github.com/repos/${repo}/releases/latest`;
      const listUrl = `https://api.github.com/repos/${repo}/releases?per_page=30`;
      const headers = { Accept: "application/vnd.github+json" };

      const [sameOriginManifest, latestRes, listRes] = await Promise.all([
        trySameOriginVersionManifest(),
        fetchJsonWithTimeout(latestUrl, headers, 12000).catch(() => null),
        fetchJsonWithTimeout(listUrl, headers, 12000).catch(() => null)
      ]);

      const allReleases =
        listRes && listRes.ok ? await listRes.json().catch(() => []) : [];

      if (latestRes && latestRes.ok) {
        const latestRelease = await latestRes.json().catch(() => null);
        const resolved = resolveLatestAndHistory(
          latestRelease,
          allReleases,
          CONFIG.assetFileName,
          CONFIG.directLatestApkUrl
        );
        if (resolved.status === "ready") {
          latestReleaseState = enrichResolvedFromManifest(resolved, sameOriginManifest);
          renderReleaseState();
          return;
        }
      }

      if (Array.isArray(allReleases) && allReleases.length > 0) {
        const resolvedFromList = resolveReleasesList(
          allReleases,
          CONFIG.assetFileName,
          CONFIG.directLatestApkUrl
        );
        if (resolvedFromList.status === "ready") {
          latestReleaseState = enrichResolvedFromManifest(resolvedFromList, sameOriginManifest);
          renderReleaseState();
          return;
        }
      }

      if (sameOriginManifest) {
        latestReleaseState = sameOriginManifest;
        renderReleaseState();
        return;
      }

      if (
        (latestRes && (latestRes.status === 403 || latestRes.status === 429)) ||
        (listRes && (listRes.status === 403 || listRes.status === 429))
      ) {
        latestReleaseState = { status: "rate_limited", data: null, history: [] };
        renderReleaseState();
        return;
      }

      if ((latestRes && latestRes.status === 404) || (listRes && listRes.ok)) {
        latestReleaseState = { status: "unavailable", data: null, history: [] };
        renderReleaseState();
        return;
      }

      latestReleaseState = { status: "error", data: null, history: [] };
      renderReleaseState();
    } catch {
      const fallback = await trySameOriginVersionManifest();
      latestReleaseState = fallback || { status: "error", data: null, history: [] };
      renderReleaseState();
    }
  }

  function init() {
    let savedTheme = null;
    try {
      savedTheme = window.localStorage.getItem(THEME_STORAGE_KEY);
    } catch {
      savedTheme = null;
    }
    applyTheme(resolveInitialTheme(savedTheme), false);
    applyStaticStrings();

    const themeBtn = document.getElementById("theme-toggle");
    if (themeBtn) {
      themeBtn.addEventListener("click", () => {
        applyTheme(getNextTheme(currentTheme), true);
      });
    }

    const langBtn = document.getElementById("lang-toggle");
    if (langBtn) {
      langBtn.addEventListener("click", () => {
        currentLang = currentLang === "ar" ? "en" : "ar";
        applyStaticStrings();
        renderReleaseState();
        if (activeLightboxIndex >= 0) openLightbox(activeLightboxIndex);
      });
    }

    const retryBtn = document.getElementById("retry-btn");
    if (retryBtn) {
      retryBtn.addEventListener("click", fetchLatestRelease);
    }

    const downloadBtn = document.getElementById("download-apk-btn");
    const feedback = document.getElementById("download-feedback");
    if (downloadBtn && feedback) {
      downloadBtn.addEventListener("click", () => {
        if (downloadBtn.getAttribute("aria-disabled") === "true") return;
        feedback.textContent = I18N[currentLang].downloadStarted;
        feedback.classList.remove("hidden");
      });
    }

    const copyShaBtn = document.getElementById("copy-sha-btn");
    if (copyShaBtn) {
      copyShaBtn.addEventListener("click", async () => {
        const sha = latestReleaseState.data && latestReleaseState.data.sha256;
        if (!sha || !navigator.clipboard) return;
        try {
          await navigator.clipboard.writeText(sha);
          copyShaBtn.textContent = I18N[currentLang].copiedShaBtn;
          setTimeout(() => {
            copyShaBtn.textContent = I18N[currentLang].copyShaBtn;
          }, 2000);
        } catch {
          // Clipboard permission unavailable
        }
      });
    }

    const closeBtn = document.getElementById("lightbox-close");
    const backdrop = document.getElementById("lightbox-backdrop");
    const prevBtn = document.getElementById("lightbox-prev");
    const nextBtn = document.getElementById("lightbox-next");
    if (closeBtn) closeBtn.addEventListener("click", closeLightbox);
    if (backdrop) backdrop.addEventListener("click", closeLightbox);
    if (prevBtn) prevBtn.addEventListener("click", () => stepLightbox(-1));
    if (nextBtn) nextBtn.addEventListener("click", () => stepLightbox(1));

    document.addEventListener("keydown", (event) => {
      if (activeLightboxIndex < 0) return;
      if (event.key === "Escape") closeLightbox();
      if (event.key === "ArrowLeft") stepLightbox(currentLang === "ar" ? 1 : -1);
      if (event.key === "ArrowRight") stepLightbox(currentLang === "ar" ? -1 : 1);
    });

    setupScrollSpy();
    setupScrollProgressBar();
    setupMobileMenu();
    setupScrollReveal();
    setupCardSpotlights();
    setupLightboxGestures();
    fetchLatestRelease();
  }

  function prefersReducedMotion() {
    if (typeof window === "undefined" || typeof window.matchMedia !== "function") return false;
    return window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  }

  function setupMobileMenu() {
    const header = document.getElementById("site-header");
    const toggle = document.getElementById("mobile-menu-toggle");
    const drawer = document.getElementById("mobile-nav-drawer");
    if (!toggle || !drawer) return;

    let closeTimer = null;

    const setOpen = (open) => {
      if (closeTimer) {
        clearTimeout(closeTimer);
        closeTimer = null;
      }
      toggle.setAttribute("aria-expanded", open ? "true" : "false");
      drawer.setAttribute("aria-hidden", open ? "false" : "true");
      const t = I18N[currentLang];
      if (t) {
        toggle.setAttribute("aria-label", open ? t.menuCloseAria : t.menuOpenAria);
      }

      if (open) {
        drawer.classList.remove("hidden");
        const activate = () => drawer.classList.add("is-open");
        if (prefersReducedMotion()) {
          activate();
        } else if (typeof window.requestAnimationFrame === "function") {
          window.requestAnimationFrame(() => window.requestAnimationFrame(activate));
        } else {
          activate();
        }
      } else {
        drawer.classList.remove("is-open");
        const finalizeHide = () => {
          if (toggle.getAttribute("aria-expanded") === "true") return;
          drawer.classList.add("hidden");
          closeTimer = null;
        };
        if (prefersReducedMotion()) {
          finalizeHide();
        } else {
          drawer.addEventListener("transitionend", finalizeHide, { once: true });
          closeTimer = setTimeout(finalizeHide, 260);
        }
      }
    };

    toggle.addEventListener("click", () => {
      const isOpen = toggle.getAttribute("aria-expanded") === "true";
      setOpen(!isOpen);
    });

    drawer.querySelectorAll("a").forEach((link) => {
      link.addEventListener("click", () => setOpen(false));
    });

    document.addEventListener("click", (event) => {
      if (toggle.getAttribute("aria-expanded") !== "true") return;
      if (header && header.contains(event.target)) return;
      setOpen(false);
    });

    document.addEventListener("keydown", (event) => {
      if (event.key === "Escape" && toggle.getAttribute("aria-expanded") === "true") {
        setOpen(false);
        toggle.focus();
      }
    });

    window.addEventListener("resize", () => {
      if (window.innerWidth >= 960 && toggle.getAttribute("aria-expanded") === "true") {
        setOpen(false);
      }
    }, { passive: true });
  }

  function setupScrollSpy() {
    if (typeof IntersectionObserver !== "function") return;
    const sectionIds = ["features", "about", "screenshots", "releases", "faq", "contact"];
    const sections = sectionIds
      .map((id) => document.getElementById(id))
      .filter((el) => Boolean(el));
    if (!sections.length) return;

    const navLinks = Array.from(document.querySelectorAll("[data-section]"));
    if (!navLinks.length) return;

    let lastActiveId = "";

    const setActive = (id) => {
      if (id === lastActiveId) return;
      lastActiveId = id;
      navLinks.forEach((link) => {
        const active = Boolean(id) && link.getAttribute("data-section") === id;
        link.classList.toggle("is-active", active);
        if (active) {
          link.setAttribute("aria-current", "true");
        } else {
          link.removeAttribute("aria-current");
        }
      });
    };

    const observer = new IntersectionObserver(
      (entries) => {
        const visible = entries
          .filter((entry) => entry.isIntersecting)
          .sort((a, b) => b.intersectionRatio - a.intersectionRatio);
        if (visible.length && visible[0].target && visible[0].target.id) {
          setActive(visible[0].target.id);
        }
      },
      { rootMargin: "-20% 0px -55% 0px", threshold: [0, 0.15, 0.4] }
    );

    sections.forEach((section) => observer.observe(section));

    scrollSpyController = {
      handleEdges(scrollTop, maxScroll) {
        if (scrollTop < 160) {
          setActive("");
        } else if (maxScroll > 160 && scrollTop >= maxScroll - 24) {
          setActive(sectionIds[sectionIds.length - 1]);
        }
      }
    };
  }

  function setupScrollReveal() {
    const items = Array.from(document.querySelectorAll(".reveal-on-scroll"));
    if (!items.length) return;

    if (typeof IntersectionObserver !== "function" || prefersReducedMotion()) {
      items.forEach((el) => el.classList.add("is-revealed"));
      return;
    }

    const observer = new IntersectionObserver(
      (entries, obs) => {
        entries.forEach((entry) => {
          if (entry.isIntersecting) {
            entry.target.classList.add("is-revealed");
            obs.unobserve(entry.target);
          }
        });
      },
      { rootMargin: "0px 0px -4% 0px", threshold: 0.01 }
    );

    items.forEach((el) => {
      el.classList.add("will-reveal");
      observer.observe(el);
    });
  }

  function setupCardSpotlights() {
    if (
      typeof window === "undefined" ||
      typeof window.matchMedia !== "function" ||
      prefersReducedMotion() ||
      !window.matchMedia("(hover: hover) and (pointer: fine)").matches
    ) {
      return;
    }

    const surfaces = Array.from(document.querySelectorAll(".spotlight-surface"));
    surfaces.forEach((surface) => {
      let rafId = 0;
      let nextX = 50;
      let nextY = 50;
      let cachedRect = null;
      let cachedVersion = -1;

      const refreshRect = () => {
        cachedRect = surface.getBoundingClientRect();
        cachedVersion = scrollMetricsVersion;
      };

      surface.addEventListener("pointerenter", refreshRect, { passive: true });
      surface.addEventListener("pointerleave", () => {
        cachedRect = null;
      }, { passive: true });

      surface.addEventListener("pointermove", (event) => {
        if (!cachedRect || cachedVersion !== scrollMetricsVersion) {
          refreshRect();
        }
        if (!cachedRect.width || !cachedRect.height) return;
        nextX = Math.max(0, Math.min(100, ((event.clientX - cachedRect.left) / cachedRect.width) * 100));
        nextY = Math.max(0, Math.min(100, ((event.clientY - cachedRect.top) / cachedRect.height) * 100));
        if (rafId) return;
        rafId = window.requestAnimationFrame(() => {
          surface.style.setProperty("--mx", `${nextX.toFixed(1)}%`);
          surface.style.setProperty("--my", `${nextY.toFixed(1)}%`);
          rafId = 0;
        });
      }, { passive: true });
    });
  }

  function setupLightboxGestures() {
    const stage = document.getElementById("lightbox-stage");
    if (!stage) return;

    let startX = 0;
    let startY = 0;
    let tracking = false;

    stage.addEventListener("pointerdown", (event) => {
      if (activeLightboxIndex < 0) return;
      tracking = true;
      startX = event.clientX;
      startY = event.clientY;
    }, { passive: true });

    const cancelTracking = () => {
      tracking = false;
    };

    stage.addEventListener("pointercancel", cancelTracking, { passive: true });
    stage.addEventListener("pointerup", (event) => {
      if (!tracking || activeLightboxIndex < 0) return;
      tracking = false;
      const dx = event.clientX - startX;
      const dy = event.clientY - startY;
      if (Math.abs(dx) < 48 || Math.abs(dx) < Math.abs(dy) * 1.4) return;
      const goNext = currentLang === "ar" ? dx > 0 : dx < 0;
      stepLightbox(goNext ? 1 : -1);
    }, { passive: true });
  }

  if (typeof module !== "undefined" && module.exports) {
    module.exports = {
      isSafeDirectApkUrl,
      isSafeHttpsEndpoint,
      selectApkAsset,
      formatBytes,
      formatReleaseNotes,
      toChangelogLines,
      extractShaFromNotes,
      extractShaFromReleaseAsset,
      extractBuildNumber,
      extractVersionDisplay,
      normalizeTagKey,
      resolveReleasesList,
      resolveLatestAndHistory,
      normalizeCustomManifest,
      enrichResolvedFromManifest,
      renderReleaseState,
      calculateScrollProgress,
      resolveInitialTheme,
      getNextTheme,
      isValidGalleryAssetSrc,
      createGalleryImageState,
      getGalleryLazyConfig
    };
  } else {
    document.addEventListener("DOMContentLoaded", init);
  }
})();
