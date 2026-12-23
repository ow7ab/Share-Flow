/**
 * Share Flow Official Public Website & Download Portal Configuration
 *
 * Unified official repository (Source Code, GitHub Releases, GitHub Actions & GitHub Pages):
 * ow7ab/Share-Flow
 *
 * Security guarantee:
 * - Browser-side JavaScript NEVER contains tokens, API keys, or keystore secrets.
 * - All APK downloads and version.json manifests are served publicly over HTTPS.
 */
window.SHAREFLOW_PORTAL_CONFIG = Object.freeze({
  releasesRepo: "ow7ab/Share-Flow",
  assetFileName: "Share-Flow.apk",
  manifestFileName: "version.json",
  directLatestApkUrl: "https://github.com/ow7ab/Share-Flow/releases/latest/download/Share-Flow.apk",
  officialVersionManifestUrl: "https://ow7ab.github.io/Share-Flow/version.json",
  portalUrl: "https://ow7ab.github.io/Share-Flow/",
  customManifestUrl: "",
  // Real bundled project visuals and authentic app screenshots under docs/screenshots/.
  galleryItems: Object.freeze([
    Object.freeze({
      src: "screenshots/home-hub.webp",
      kind: "screenshot",
      accent: "ruby",
      badgeAr: "01 • الرئيسية",
      badgeEn: "01 • Home Hub",
      hookAr: "إرسال فوري • دون إنترنت",
      hookEn: "Instant Send • Offline",
      altAr: "لقطة شاشة للواجهة الرئيسية في تطبيق Share Flow تُظهر زري الإرسال والاستلام ومحلل التخزين والأدوات السريعة",
      altEn: "Share Flow home screen showing instant Send and Receive cards, storage overview, and quick tools",
      titleAr: "انطلاقة فورية بلا تعقيد",
      titleEn: "Launch Straight Into Sharing",
      captionAr: "لمسة واحدة تفصلك عن الإرسال أو الاستقبال بسرعة محلية كاملة، مع نظرة حيّة على التخزين وأهم الأدوات أمامك.",
      captionEn: "One tap to send or receive offline at full local speed, with live storage overview and quick tools at hand."
    }),
    Object.freeze({
      src: "screenshots/files-media.webp",
      kind: "screenshot",
      accent: "coral",
      badgeAr: "02 • الملفات",
      badgeEn: "02 • Files Hub",
      hookAr: "فهرسة ذكية • مشغّلات مدمجة",
      hookEn: "Smart Index • Built-in Players",
      altAr: "لقطة شاشة لقسم الملفات والوسائط في Share Flow تُظهر تصنيفات الصور والفيديو والموسيقى وفهرسة التخزين المشترك",
      altEn: "Share Flow Files and Media hub with photo, video, and music players, smart filters, and storage indexing",
      titleAr: "كل ملفاتك مرتّبة ومجاهزة للمشاركة",
      titleEn: "Every File Organized & Ready",
      captionAr: "مشغّلات صور وفيديو وموسيقى مدمجة، فلاتر فورية للمستندات والأرشيف والتطبيقات، وفهرسة تلقائية للتخزين المشترك.",
      captionEn: "Built-in photo, video, and music players with instant category filters and automatic storage indexing."
    }),
    Object.freeze({
      src: "screenshots/tools-vault.webp",
      kind: "screenshot",
      accent: "peach",
      badgeAr: "03 • الأدوات",
      badgeEn: "03 • Tools & Vault",
      hookAr: "7 أدوات • خزنة مشفّرة",
      hookEn: "7 Tools • Private Vault",
      altAr: "لقطة شاشة لقسم الأدوات في Share Flow وتضم الخزنة الخاصة ومعلومات التخزين ونقل بيانات الهاتف وسجل النقل وضغط الملفات وقارئ PDF",
      altEn: "Share Flow Tools tab featuring Private Vault, Storage Info, Phone Transfer, History, Compressor, and PDF Reader",
      titleAr: "صندوق أدوات متكامل داخل تطبيق واحد",
      titleEn: "7 Smart Tools in One Clean Hub",
      captionAr: "من الخزنة الخاصة المشفّرة ونقل بيانات الهاتف إلى قارئ PDF وضغط الملفات وسجل النقل — كل ما تحتاجه دون تطبيقات إضافية.",
      captionEn: "From the encrypted Private Vault and phone migration to PDF reading, compression, and transfer history."
    }),
    Object.freeze({
      src: "screenshots/settings-themes.webp",
      kind: "screenshot",
      accent: "cream",
      badgeAr: "04 • المظهر المزدوج",
      badgeEn: "04 • Dark × Light",
      hookAr: "داكن وفاتح • عربي / English",
      hookEn: "Dark & Light • AR / EN",
      altAr: "لقطة شاشة مزدوجة لقسم الإعدادات في Share Flow تقارن بين الوضع الداكن والفاتح مع خيارات اللغة واسم الجهاز والصلاحيات",
      altEn: "Split showcase of Share Flow Settings comparing Dark and Light themes with language, device name, and permissions",
      titleAr: "داكن أم فاتح؟ التطبيق يتكيّف معك",
      titleEn: "Dark or Light — Built Your Way",
      captionAr: "مقارنة حيّة بين الوضع الداكن والفاتح، تبديل فوري بين العربية والإنجليزية، تخصيص اسم الجهاز، وتحكم شفاف بالصلاحيات.",
      captionEn: "Live Dark vs Light split preview with instant Arabic/English switching, custom device naming, and transparent permissions."
    }),
    Object.freeze({
      src: "assets/shareflow-icon.png",
      kind: "brand",
      accent: "ruby",
      badgeAr: "05 • الهوية الرسمية",
      badgeEn: "05 • Brand Mark",
      hookAr: "تصميم أصلي • 0% إعلانات",
      hookEn: "Original Identity • Zero Ads",
      altAr: "شعار تطبيق Share Flow الرسمي لأندرويد",
      altEn: "Official Share Flow Android app icon",
      titleAr: "هوية Share Flow البصرية",
      titleEn: "Share Flow Visual Identity",
      captionAr: "الأيقونة الرسمية لتطبيق Share Flow لأندرويد — تصميم انسيابي يعكس سرعة نقل الملفات.",
      captionEn: "Official Share Flow Android launcher icon representing fast direct file flow."
    }),
    Object.freeze({
      src: "assets/shareflow-hero.webp",
      kind: "artwork",
      accent: "coral",
      badgeAr: "06 • محرك النقل",
      badgeEn: "06 • Transfer Engine",
      hookAr: "Wi-Fi • QR • AES-256",
      hookEn: "Wi-Fi • QR • AES-256",
      altAr: "تصميم موجات النقل الرقمي لتطبيق Share Flow",
      altEn: "Share Flow local transfer wave artwork",
      titleAr: "موجات النقل المحلي السريع",
      titleEn: "High-Speed Local Transfer Engine",
      captionAr: "العمل الفني المدمج داخل Share Flow لتجربة نقل محلي مشفّر عبر Wi-Fi ورمز QR.",
      captionEn: "In-app visual artwork representing encrypted local Wi-Fi and QR pairing."
    })
  ])
});
