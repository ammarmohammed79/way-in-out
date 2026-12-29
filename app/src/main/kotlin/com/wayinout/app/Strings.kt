package com.wayinout.app

object Strings {
    private val en = mapOf(
        "nav_guide" to "Guide",
        "nav_record" to "Record",
        "nav_saved" to "Saved",
        "nav_settings" to "Settings",
        "exit_path" to "Exit Path",
        "go_path" to "Go Path",
        "empty_title" to "No saved routes yet",
        "empty_desc" to "Record your path once while walking inside a building. Way In Out mirrors it automatically so you always find the exit.",
        "empty_cta" to "Record First Route",
        "tab_steps" to "Steps",
        "tab_map" to "Floor Map",
        "tab_floors" to "Floors",
        "route_timeline" to "Route Timeline",
        "tap_any_step" to "Tap any step",
        "indoor_map" to "Indoor Map",
        "next_step" to "Next Step",
        "arrived_exit" to "Arrived · Start Exit",
        "done" to "Done",
        "approaching_turn" to "Approaching next action — get ready!",
        "play_voice_note" to "Play Voice Note",
        "playing_voice" to "Playing...",
        "park_banner_title" to "Parked your car?",
        "park_banner_sub" to "Snap the pillar & start walking in",
        "park_btn" to "Park Car",
        "park_sheet_title" to "Save Parked Car",
        "park_floor" to "Parking Level",
        "park_bay" to "Pillar / Zone / Spot",
        "snap_pillar" to "Snap Pillar / Spot Photo",
        "park_start_cta" to "Save Car & Start Walking In",
        "start_route_title" to "Start a Building Route",
        "start_route_sub" to "Snap the building entrance, choose your starting floor, and tap turns as you walk.",
        "building_name" to "Building Name",
        "building_photo" to "Building Photo (optional)",
        "take_building_photo" to "Take Building Photo",
        "retake_photo" to "Retake Photo",
        "remove" to "Remove",
        "starting_floor" to "Starting Floor",
        "entry_point" to "Entry Point (optional)",
        "start_walking" to "Start Walking & Logging",
        "tap_as_you_walk" to "Tap as You Walk",
        "edit_info" to "Edit Info",
        "log_now" to "Log Now",
        "steps_word" to "Steps",
        "total_word" to "Total",
        "logged_steps" to "Logged Steps",
        "live_map" to "Live Map",
        "rec_empty_hint" to "Tap any button above to log your first turn, stair, or checkpoint.",
        "act_straight" to "Straight",
        "act_turn_left" to "Turn Left",
        "act_turn_right" to "Turn Right",
        "act_elevator" to "Elevator",
        "act_stairs" to "Stairs",
        "act_escalator" to "Escalator",
        "act_door" to "Door",
        "act_bridge" to "Bridge / Hall",
        "act_ramp" to "Ramp",
        "act_intersection" to "Junction",
        "act_security" to "Security",
        "act_lobby" to "Lobby / Hall",
        "act_landmark" to "Landmark",
        "act_parking" to "Parking / Zone",
        "act_uturn" to "U-Turn",
        "dest_floor" to "Destination Floor",
        "approx_length" to "Approximate Length",
        "dist_short" to "Short",
        "dist_medium" to "Medium",
        "dist_long" to "Long",
        "side_left" to "Left",
        "side_front" to "Ahead",
        "side_right" to "Right",
        "short_note" to "Short Note or Sign",
        "record_voice" to "Record Voice",
        "stop_voice" to "Stop ●",
        "voice_to_text" to "Voice → Text",
        "quick_camera" to "Quick Camera",
        "gallery" to "Gallery",
        "add_step" to "Add Step",
        "save_dest_title" to "Save Destination",
        "save_dest_sub" to "Name this destination so you can follow the reversed exit path now and return easily next time.",
        "dest_name" to "Destination Name *",
        "save_open_exit" to "Save & Open Exit Path",
        "switch_route" to "Switch Route",
        "share_qr" to "Share via QR Code",
        "copy_route_code" to "Share / Copy Route Code",
        "import_code_title" to "Import Shared Route Code",
        "import_code_desc" to "Paste the scanned QR code or shared WIO1: route code below.",
        "import_btn" to "Import Route",
        "cancel" to "Cancel",
        "confirm" to "Confirm",
        "close" to "Close",
        "search_ph" to "Search buildings, rooms, zones, or landmarks...",
        "finish_save" to "Arrived — Save & Build Exit Path",
        "save_changes" to "Save Changes",
        "onetap_on" to "1-Tap: On",
        "onetap_off" to "1-Tap: Off",
        "pause" to "Pause",
        "resume" to "Resume",
        // Settings
        "set_appearance" to "Appearance & Language",
        "set_appearance_sub" to "Language, Light/Night mode, color themes & text size",
        "set_lang_label" to "App Language",
        "set_mode_label" to "Theme Mode (Light / Night)",
        "theme_auto" to "Auto",
        "theme_light" to "Light",
        "theme_night" to "Night",
        "set_palette_label" to "Color Theme",
        "set_text_size" to "Text Size",
        "scale_normal" to "Normal",
        "scale_large" to "Large",
        "set_sensors" to "Steps & Sensors",
        "set_sensors_sub" to "Pedometer sensitivity, compass, barometer & vibration alerts",
        "set_step_sens" to "Steps Counter Sensitivity",
        "sens_low" to "Low",
        "sens_normal" to "Normal",
        "sens_high" to "High",
        "set_auto_guide_steps" to "Auto-Count Steps in Guide",
        "set_auto_guide_steps_sub" to "Start counting Steps automatically when navigating a route",
        "set_haptic_alert" to "Haptic Turn Alerts",
        "set_haptic_alert_sub" to "Vibrate when approaching the next turn or elevator",
        "set_alert_pct" to "Turn Alert Timing",
        "set_alert_pct_sub" to "Trigger alert at % of recorded Steps",
        "set_compass" to "Live Compass & Auto-Turn",
        "set_compass_sub" to "Show heading and suggest turns while walking",
        "set_baro" to "Barometer Floor Detector",
        "set_baro_sub" to "Detect floor changes automatically via air pressure",
        "set_guidance" to "Walking & Guidance",
        "set_guidance_sub" to "1-Tap speed, voice guidance, wake lock & notifications",
        "set_default_onetap" to "1-Tap Fast Mode by Default",
        "set_default_onetap_sub" to "Log turns & doors with 1 tap (long-press for details)",
        "set_voice" to "Spoken Voice Guidance",
        "set_voice_sub" to "Read each navigation step aloud offline",
        "set_awake" to "Keep Screen Awake",
        "set_awake_sub" to "Prevent screen sleep while recording or navigating",
        "set_notif" to "Live Notification & Background Steps",
        "set_notif_sub" to "Keep Steps running in background & show current turn in shade",
        "set_def_floor" to "Default Starting Floor",
        "set_backup_title" to "Backup & Restore",
        "set_backup_sub" to "Save all buildings, routes, photos, voice notes & settings",
        "stat_buildings" to "Buildings",
        "stat_routes" to "Routes",
        "stat_storage" to "Storage",
        "btn_backup_save" to "Save Backup",
        "btn_backup_share" to "Share Backup",
        "btn_restore" to "Restore Backup",
        "btn_import_qr" to "Import Code",
        "btn_reset_demos" to "Restore Demo Routes",
        "btn_reset_demos_sub" to "Add back the sample hospital & civic complex routes",
        "restore_short" to "Restore",
        "btn_clear_all" to "Clear All Saved Routes",
        "btn_clear_all_sub" to "Permanently remove all routes from this device",
        "clear_short" to "Clear",
        "about_desc" to "100% Native Kotlin · Offline SQLite · Hybrid Steps Sensor · EN/AR",
        "restore_sheet_title" to "Restore Backup",
        "restore_include_settings" to "Restore App Settings & Theme",
        "restore_include_settings_sub" to "Apply saved language, color theme & sensor options",
        "restore_merge" to "Merge with Existing Routes",
        "restore_replace" to "Replace All Current Routes",
        // v3.1.0 Features
        "instant_snap" to "Instant Snap",
        "hold_to_talk" to "Hold to Talk",
        "release_to_save" to "Release to Save ●",
        "quick_stt" to "Voice → Text",
        "stt_lang_label" to "Speech-to-Text Language",
        "stt_auto" to "Auto",
        "stt_ar" to "العربية",
        "stt_en" to "English",
        "set_capture_title" to "Fast Capture & Voice",
        "set_capture_sub" to "Zero-preview instant camera, Arabic/English voice STT & auto-play",
        "set_instant_cam" to "Instant No-Preview Camera",
        "set_instant_cam_sub" to "Snap photos in <1s without preview or confirmation screen",
        "set_autoplay_voice" to "Auto-Play Voice Notes in Guide",
        "set_autoplay_voice_sub" to "Automatically play recorded step voice notes upon arrival",
        "set_volume_keys" to "Volume Buttons Hands-Free Mode",
        "set_volume_keys_sub" to "Record: Vol+ instant photo, Vol- voice note · Guide: Next / Prev",
        "set_auto_advance" to "Auto-Advance Steps in Guide",
        "set_auto_advance_sub" to "Automatically move to next step when live Steps reach 100%",
        "edit_step" to "Edit Step",
        "save_step" to "Save Step",
        "photo_trail" to "Photo Trail",
        "where_am_i" to "Where Am I?",
        "where_am_i_sub" to "Pick the floor or landmark you currently see to recalibrate Steps.",
        "quick_note_now" to "+ Quick Note",
        "quick_note_title" to "Quick Mid-Walk Note",
        "quick_note_sub" to "Attach an instant photo, voice note, or reminder to this step.",
        "scan_qr_camera" to "Scan QR Camera",
        "scan_qr_title" to "Scan Route QR Code",
        "scan_qr_hint" to "Point camera at a Way In Out QR code (100% offline)",
        "paste_code_instead" to "Paste Code Instead",
        "category_label" to "Building Category",
        "cat_all" to "All",
        "cat_fav" to "★ Favorites",
        "cat_general" to "General",
        "cat_hospital" to "Hospital",
        "cat_parking" to "Parking",
        "cat_government" to "Government",
        "cat_mall" to "Mall",
        "cat_work" to "Office / Work",
        "listening_now" to "Listening... Speak now",
        // v3.2.0 Navigation Dock Customization
        "set_dock_title" to "Navigation Dock",
        "set_dock_sub" to "Liquid glass floating dock, icon labels, shape, position & size",
        "dock_style_label" to "Dock Style",
        "dock_style_liquid" to "Liquid Glass",
        "dock_style_floating" to "Floating Card",
        "dock_style_classic" to "Classic Bar",
        "dock_show_labels" to "Show Icon Titles",
        "dock_show_labels_sub" to "Hide text labels for a minimal icon-only dock",
        "dock_shape_label" to "Dock Shape",
        "dock_shape_pill" to "Capsule",
        "dock_shape_rounded" to "Rounded",
        "dock_shape_compact" to "Island",
        "dock_pos_label" to "Dock Position",
        "dock_pos_bottom" to "Bottom",
        "dock_pos_top" to "Top",
        "dock_pos_left" to "Left",
        "dock_pos_right" to "Right",
        "dock_size_label" to "Dock Size",
        "dock_size_small" to "Small",
        "dock_size_medium" to "Medium",
        "dock_size_large" to "Large",
        // v3.3.0 Features
        "map_heading_up" to "Heading-Up",
        "map_north_up" to "Fixed Map",
        "map_reset" to "Reset",
        "map_zoom_hint" to "Pinch to zoom · Drag to pan · Double-tap to reset",
        "swipe_hint" to "Swipe card ← / →",
        "baro_guide_detected" to "Floor change detected! Ready for next step?",
        "baro_guide_advance" to "Next Step",
        "export_pdf" to "Export Visual PDF Card",
        "duplicate_branch" to "Duplicate & Edit End",
        "step_free_badge" to "♿ Step-Free",
        "cat_step_free" to "♿ Step-Free",
        "btn_clean_media" to "Clean Unused Media",
        "btn_clean_media_sub" to "Delete orphan photos & voice memos from deleted routes",
        "clean_short" to "Clean",
        // v3.4.0 Figma App Layouts & Themes
        "set_layout_title" to "App Layout (Figma Templates)",
        "set_layout_sub" to "Switch the entire app structure & card geometry — inspired by Figma UI kits",
        "layout_active_badge" to "Active",
        "bento_floor" to "Floor",
        "bento_progress" to "Progress",
        "bento_eta" to "Walk ETA",
        "bento_steps" to "Steps",
        "cockpit_live_map" to "Live Cockpit 2D Map",
        // v3.4.1 About Section
        "about_title" to "About",
        "about_sub" to "App version, updates & open-source repository",
        "about_version_label" to "Version",
        "about_check_updates" to "Check for Updates",
        "about_check_updates_sub" to "GitHub Releases · Komi Store",
        "about_source_code" to "Source Code",
        "about_source_code_sub" to "github.com/ammarmohammed79/way-in-out",
        "about_open_btn" to "Open"
    )

    private val ar = mapOf(
        "nav_guide" to "الإرشاد",
        "nav_record" to "تسجيل",
        "nav_saved" to "المحفوظة",
        "nav_settings" to "الإعدادات",
        "exit_path" to "طريق الخروج",
        "go_path" to "طريق الذهاب",
        "empty_title" to "لا توجد مسارات محفوظة بعد",
        "empty_desc" to "سجّل طريقك مرة واحدة أثناء دخولك أي مبنى، وسيعكسه التطبيق تلقائياً لتخرج بسهولة.",
        "empty_cta" to "سجّل أول مسار",
        "tab_steps" to "الخطوات",
        "tab_map" to "خريطة الطابق",
        "tab_floors" to "الطوابق",
        "route_timeline" to "خطوات المسار",
        "tap_any_step" to "اضغط على أي خطوة",
        "indoor_map" to "الخريطة الداخلية",
        "next_step" to "الخطوة التالية",
        "arrived_exit" to "وصلت · ابدأ الخروج",
        "done" to "تم بنجاح",
        "approaching_turn" to "اقتربت من الحركة التالية — استعد!",
        "play_voice_note" to "تشغيل الملاحظة الصوتية",
        "playing_voice" to "جارٍ التشغيل...",
        "park_banner_title" to "أوقفت سيارتك؟",
        "park_banner_sub" to "صوّر رقم العمود وابدأ مسارك للداخل",
        "park_btn" to "حفظ السيارة",
        "park_sheet_title" to "حفظ موقع السيارة",
        "park_floor" to "طابق الموقف",
        "park_bay" to "رقم العمود / المنطقة",
        "snap_pillar" to "تصوير العمود / الموقف",
        "park_start_cta" to "احفظ السيارة وابدأ المشي للداخل",
        "start_route_title" to "بدء مسار داخل مبنى",
        "start_route_sub" to "صوّر مدخل المبنى واختر طابق البداية، ثم سجّل انعطافاتك بضغطة واحدة.",
        "building_name" to "اسم المبنى",
        "building_photo" to "صورة المبنى (اختياري)",
        "take_building_photo" to "التقاط صورة للمبنى",
        "retake_photo" to "إعادة التصوير",
        "remove" to "حذف",
        "starting_floor" to "طابق البداية",
        "entry_point" to "نقطة الدخول (اختياري)",
        "start_walking" to "ابدأ المشي والتسجيل",
        "tap_as_you_walk" to "اضغط أثناء المشي",
        "edit_info" to "تعديل البيانات",
        "log_now" to "سجّل الآن",
        "steps_word" to "خطوة",
        "total_word" to "الإجمالي",
        "logged_steps" to "الخطوات المسجّلة",
        "live_map" to "الخريطة الحية",
        "rec_empty_hint" to "اضغط على أي زر أعلاه لتسجيل أول انعطاف أو درج أو باب.",
        "act_straight" to "للأمام",
        "act_turn_left" to "انعطف يساراً",
        "act_turn_right" to "انعطف يميناً",
        "act_elevator" to "مصعد",
        "act_stairs" to "درج / سلّم",
        "act_escalator" to "سلّم كهربائي",
        "act_door" to "باب",
        "act_bridge" to "جسر / ممر",
        "act_ramp" to "منحدر",
        "act_intersection" to "تقاطع / تفرّع",
        "act_security" to "أمن / استعلامات",
        "act_lobby" to "بهو / صالة",
        "act_landmark" to "علامة مميزة",
        "act_parking" to "موقف / منطقة",
        "act_uturn" to "التفاف للخلف",
        "dest_floor" to "إلى أي طابق؟",
        "approx_length" to "طول الممر التقريبي",
        "dist_short" to "قصير",
        "dist_medium" to "متوسط",
        "dist_long" to "طويل",
        "side_left" to "يسار",
        "side_front" to "أمام",
        "side_right" to "يمين",
        "short_note" to "ملاحظة أو لافتة",
        "record_voice" to "تسجيل صوتي",
        "stop_voice" to "إيقاف ●",
        "voice_to_text" to "صوت ← نص",
        "quick_camera" to "كاميرا سريعة",
        "gallery" to "المعرض",
        "add_step" to "إضافة الخطوة",
        "save_dest_title" to "حفظ الوجهة",
        "save_dest_sub" to "سمّ هذه الوجهة لتتبع طريق الخروج المعكوس الآن وتعود إليها بسهولة لاحقاً.",
        "dest_name" to "اسم الوجهة *",
        "save_open_exit" to "حفظ وفتح طريق الخروج",
        "switch_route" to "تبديل المسار",
        "share_qr" to "مشاركة عبر رمز QR",
        "copy_route_code" to "مشاركة / نسخ رمز المسار",
        "import_code_title" to "استيراد مسار مُشارك",
        "import_code_desc" to "الصق رمز QR الممسوح أو كود WIO1: هنا لإضافة المسار فوراً.",
        "import_btn" to "استيراد المسار",
        "cancel" to "إلغاء",
        "confirm" to "تأكيد",
        "close" to "إغلاق",
        "search_ph" to "ابحث باسم المبنى أو الغرفة أو المعلم...",
        "finish_save" to "وصلت — احفظ وجهّز طريق الخروج",
        "save_changes" to "حفظ التعديلات",
        "onetap_on" to "ضغطة واحدة: مفعل",
        "onetap_off" to "ضغطة واحدة: متوقف",
        "pause" to "إيقاف",
        "resume" to "استئناف",
        // Settings
        "set_appearance" to "المظهر واللغة",
        "set_appearance_sub" to "تغيير اللغة، الوضع النهاري/الليلي، الثيمات وحجم الخط",
        "set_lang_label" to "لغة التطبيق",
        "set_mode_label" to "وضع السطوع (نهاري / ليلي)",
        "theme_auto" to "تلقائي",
        "theme_light" to "نهاري",
        "theme_night" to "ليلي",
        "set_palette_label" to "ثيم الألوان",
        "set_text_size" to "حجم النص",
        "scale_normal" to "عادي",
        "scale_large" to "كبير",
        "set_sensors" to "الخطوات والحساسات",
        "set_sensors_sub" to "حساسية العداد، البوصلة، الباروميتر وتنبيهات الاهتزاز",
        "set_step_sens" to "حساسية عداد الخطوات",
        "sens_low" to "منخفضة",
        "sens_normal" to "عادية",
        "sens_high" to "عالية",
        "set_auto_guide_steps" to "تشغيل العداد تلقائياً في الإرشاد",
        "set_auto_guide_steps_sub" to "بدء عدّ الخطوات تلقائياً عند فتح أي مسار",
        "set_haptic_alert" to "تنبيه الاهتزاز قبل الانعطاف",
        "set_haptic_alert_sub" to "اهتزاز الهاتف عند الاقتراب من المنعطف أو المصعد التالي",
        "set_alert_pct" to "توقيت تنبيه الانعطاف",
        "set_alert_pct_sub" to "تفعيل التنبيه عند نسبة معينة من الخطوات المسجلة",
        "set_compass" to "البوصلة الحية واكتشاف الانعطاف",
        "set_compass_sub" to "عرض الاتجاه واقتراح الانعطافات أثناء المشي",
        "set_baro" to "كاشف تغيّر الطابق (الباروميتر)",
        "set_baro_sub" to "رصد صعود ونزول الطوابق تلقائياً عبر الضغط الجوي",
        "set_guidance" to "المشي والإرشاد",
        "set_guidance_sub" to "الوضع السريع، النطق الصوتي، إضاءة الشاشة والإشعارات",
        "set_default_onetap" to "الوضع السريع بضغطة واحدة افتراضياً",
        "set_default_onetap_sub" to "تسجيل الحركات بضغطة واحدة (ضغط مطوّل للتفاصيل)",
        "set_voice" to "الإرشاد الصوتي المنطوق",
        "set_voice_sub" to "قراءة كل خطوة بصوت مسموع بدون إنترنت",
        "set_awake" to "إبقاء الشاشة مضاءة",
        "set_awake_sub" to "منع انطفاء الشاشة أثناء التسجيل أو الإرشاد",
        "set_notif" to "الإشعار المباشر والعمل بالخلفية",
        "set_notif_sub" to "استمرار عداد الخطوات بالخلفية وعرض الخطوة في الإشعارات",
        "set_def_floor" to "طابق البداية الافتراضي",
        "set_backup_title" to "النسخ الاحتياطي والاستعادة",
        "set_backup_sub" to "حفظ واستعادة جميع المباني والمسارات والصور والصوت والإعدادات",
        "stat_buildings" to "المباني",
        "stat_routes" to "المسارات",
        "stat_storage" to "التخزين",
        "btn_backup_save" to "حفظ نسخة احتياطية",
        "btn_backup_share" to "مشاركة النسخة",
        "btn_restore" to "استعادة نسخة",
        "btn_import_qr" to "استيراد رمز",
        "btn_reset_demos" to "استرجاع المسارات التجريبية",
        "btn_reset_demos_sub" to "إعادة إضافة مسار المستشفى والمجمع الحكومي للتجربة",
        "restore_short" to "استرجاع",
        "btn_clear_all" to "مسح جميع المسارات المحفوظة",
        "btn_clear_all_sub" to "حذف كافة المسارات نهائياً من هذا الجهاز",
        "clear_short" to "مسح",
        "about_desc" to "تطبيق Kotlin أصلي 100% · قاعدة SQLite أوفلاين · عداد خطوات هجين",
        "restore_sheet_title" to "استعادة النسخة الاحتياطية",
        "restore_include_settings" to "استعادة إعدادات التطبيق والثيم أيضاً",
        "restore_include_settings_sub" to "تطبيق اللغة وثيم الألوان وخيارات الحساسات المحفوظة",
        "restore_merge" to "دمج مع المسارات الحالية",
        "restore_replace" to "استبدال جميع المسارات الحالية",
        // v3.1.0 Features
        "instant_snap" to "لقطة فورية",
        "hold_to_talk" to "اضغط مطوّلاً للصوت",
        "release_to_save" to "ارفع للحفظ ●",
        "quick_stt" to "صوت ← نص",
        "stt_lang_label" to "لغة تحويل الصوت إلى نص (STT)",
        "stt_auto" to "تلقائي",
        "stt_ar" to "العربية",
        "stt_en" to "English",
        "set_capture_title" to "التصوير والصوت السريع",
        "set_capture_sub" to "تصوير فوري بدون معاينة، تحويل الصوت لنص بالعربية والإنجليزية والتشغيل التلقائي",
        "set_instant_cam" to "التقاط صور فوري بدون معاينة",
        "set_instant_cam_sub" to "التقاط الصورة في أقل من ثانية دون فتح تطبيق الكاميرا أو شاشة التأكيد",
        "set_autoplay_voice" to "تشغيل الملاحظات الصوتية تلقائياً",
        "set_autoplay_voice_sub" to "تشغيل التسجيل الصوتي للخطوة تلقائياً عند الوصول إليها في الإرشاد",
        "set_volume_keys" to "التحكم بأزرار الصوت بدون لمس الشاشة",
        "set_volume_keys_sub" to "التسجيل: رفع الصوت لقطة فورية، خفضه تسجيل صوتي · الإرشاد: التالي / السابق",
        "set_auto_advance" to "الانتقال التلقائي للخطوة التالية",
        "set_auto_advance_sub" to "الانتقال تلقائياً للخطوة التالية عند وصول عداد الخطوات إلى 100%",
        "edit_step" to "تعديل الخطوة",
        "save_step" to "حفظ الخطوة",
        "photo_trail" to "شريط الصور",
        "where_am_i" to "أين أنا؟",
        "where_am_i_sub" to "اختر الطابق أو المعلم الذي تراه أمامك الآن لإعادة معايرة الخطوات.",
        "quick_note_now" to "+ ملاحظة سريعة",
        "quick_note_title" to "ملاحظة سريعة أثناء الخروج",
        "quick_note_sub" to "أرفق صورة فورية أو تسجيلاً صوتياً أو تذكيراً لهذه الخطوة الآن.",
        "scan_qr_camera" to "مسح QR بالكاميرا",
        "scan_qr_title" to "مسح رمز QR للمسار",
        "scan_qr_hint" to "وجّه الكاميرا نحو رمز QR لتطبيق Way In Out (بدون إنترنت 100%)",
        "paste_code_instead" to "لصق الكود يدوياً",
        "category_label" to "تصنيف المبنى",
        "cat_all" to "الكل",
        "cat_fav" to "★ المفضلة",
        "cat_general" to "عام",
        "cat_hospital" to "مستشفى",
        "cat_parking" to "موقف سيارات",
        "cat_government" to "دائرة حكومية",
        "cat_mall" to "مول / سوق",
        "cat_work" to "عمل / مكتب",
        "listening_now" to "جارٍ الاستماع... تحدّث الآن",
        // v3.2.0 Navigation Dock Customization
        "set_dock_title" to "شريط التنقل السفلي (Dock)",
        "set_dock_sub" to "الزجاج المائي العائم، إخفاء العناوين، الشكل، المكان والحجم",
        "dock_style_label" to "نمط الشريط (Dock Style)",
        "dock_style_liquid" to "زجاجي مائي",
        "dock_style_floating" to "عائم صلب",
        "dock_style_classic" to "كلاسيكي",
        "dock_show_labels" to "إظهار عناوين الرموز",
        "dock_show_labels_sub" to "أطفئه لعرض الرموز فقط بمظهر أنيق ومضغوط",
        "dock_shape_label" to "شكل الـ Dock",
        "dock_shape_pill" to "كبسولي",
        "dock_shape_rounded" to "زوايا ناعمة",
        "dock_shape_compact" to "جزيرة مدمجة",
        "dock_pos_label" to "مكان الـ Dock",
        "dock_pos_bottom" to "الأسفل",
        "dock_pos_top" to "الأعلى",
        "dock_pos_left" to "اليسار",
        "dock_pos_right" to "اليمين",
        "dock_size_label" to "حجم الـ Dock",
        "dock_size_small" to "صغير",
        "dock_size_medium" to "متوسط",
        "dock_size_large" to "كبير",
        // v3.3.0 Features
        "map_heading_up" to "تدوير مع البوصلة",
        "map_north_up" to "خريطة ثابتة",
        "map_reset" to "إعادة ضبط",
        "map_zoom_hint" to "قرّب بإصبعين · اسحب للتحريك · نقر مزدوج للإعادة",
        "swipe_hint" to "اسحب البطاقة يميناً / يساراً",
        "baro_guide_detected" to "رُصد تغيّر الطابق! الانتقال للخطوة التالية؟",
        "baro_guide_advance" to "التالية",
        "export_pdf" to "تصدير كبطاقة PDF مرئية",
        "duplicate_branch" to "نسخ المسار وتعديل نهايته",
        "step_free_badge" to "♿ بدون درج",
        "cat_step_free" to "♿ بدون درج",
        "btn_clean_media" to "تنظيف الوسائط غير المستخدمة",
        "btn_clean_media_sub" to "حذف الصور والتسجيلات اليتيمة من المسارات المحذوفة",
        "clean_short" to "تنظيف",
        // v3.4.0 Figma App Layouts & Themes
        "set_layout_title" to "تخطيط التطبيق (قوالب Figma)",
        "set_layout_sub" to "غيّر شكل وتخطيط البطاقات والشاشات بالكامل من قوالب Figma",
        "layout_active_badge" to "مفعّل",
        "bento_floor" to "الطابق",
        "bento_progress" to "التقدّم",
        "bento_eta" to "الوقت التقديري",
        "bento_steps" to "الخطوات",
        "cockpit_live_map" to "خريطة القمرة الحية 2D",
        // v3.4.1 About Section
        "about_title" to "حول التطبيق",
        "about_sub" to "إصدار التطبيق، التحديثات، والكود المصدري المفتوح",
        "about_version_label" to "الإصدار",
        "about_check_updates" to "التحقق من التحديثات",
        "about_check_updates_sub" to "إصدارات GitHub · متجر Komi Store",
        "about_source_code" to "الكود المصدري",
        "about_source_code_sub" to "github.com/ammarmohammed79/way-in-out",
        "about_open_btn" to "فتح"
    )

    fun t(key: String, lang: String): String =
        if (lang == "ar") ar[key] ?: en[key] ?: key else en[key] ?: key

    fun actionLabel(type: String, lang: String): String = t("act_$type", lang)

    fun categoryLabel(cat: String, lang: String): String = t("cat_$cat", lang)

    fun formatEta(route: BuildingRoute, lang: String): String {
        val mins = route.estimateWalkMinutes()
        val sc = route.totalStepsCount()
        return if (lang == "ar") {
            if (sc > 0) "~$mins د · $sc خطوة" else "~$mins د"
        } else {
            if (sc > 0) "~$mins min · $sc Steps" else "~$mins min"
        }
    }

    fun formatElapsedParking(parkedAtMs: Long?, lang: String): String? {
        if (parkedAtMs == null || parkedAtMs <= 0L) return null
        val diffMin = maxOf(0L, (System.currentTimeMillis() - parkedAtMs) / 60_000L)
        val hrs = diffMin / 60L
        val mins = diffMin % 60L
        return if (lang == "ar") {
            when {
                diffMin < 1L -> "🅿 أُوقفت للتو"
                hrs == 0L -> "🅿 منذ $mins د"
                else -> "🅿 منذ ${hrs}س ${mins}د"
            }
        } else {
            when {
                diffMin < 1L -> "🅿 Parked just now"
                hrs == 0L -> "🅿 Parked ${mins}m ago"
                else -> "🅿 Parked ${hrs}h ${mins}m"
            }
        }
    }

    fun formatFloor(f: Int, lang: String): String = if (lang == "ar") {
        when {
            f == 0 -> "الطابق الأرضي"
            f == 1 -> "الطابق الأول"
            f == 2 -> "الطابق الثاني"
            f == 3 -> "الطابق الثالث"
            f < 0 -> "السرداب ${-f} (B${-f})"
            else -> "الطابق $f"
        }
    } else {
        when {
            f == 0 -> "Ground Floor"
            f == 1 -> "1st Floor"
            f == 2 -> "2nd Floor"
            f == 3 -> "3rd Floor"
            f < 0 -> "Basement ${-f} (B${-f})"
            else -> "${f}th Floor"
        }
    }

    fun formatFloorShort(f: Int, lang: String): String = when {
        f == 0 -> if (lang == "ar") "أرضي" else "G"
        f < 0 -> "B${-f}"
        else -> (if (lang == "ar") "ط " else "F") + f
    }

    fun sideLabel(side: String?, lang: String): String = if (lang == "ar") {
        when (side) {
            "right" -> "على يمينك"
            "left" -> "على يسارك"
            else -> "أمامك"
        }
    } else {
        when (side) {
            "right" -> "on your right"
            "left" -> "on your left"
            else -> "straight ahead"
        }
    }

    fun branchLabel(side: String?, lang: String): String = if (lang == "ar") {
        when (side) {
            "right" -> "الفرع الأيمن"
            "left" -> "الفرع الأيسر"
            else -> "المسار الأوسط"
        }
    } else {
        when (side) {
            "right" -> "right branch"
            "left" -> "left branch"
            else -> "center path"
        }
    }

    fun distLabel(d: String?, lang: String): String = if (lang == "ar") {
        when (d) {
            "short" -> "قصير (~10 خطوات)"
            "long" -> "طويل (~50 خطوة)"
            else -> "متوسط (~25 خطوة)"
        }
    } else {
        when (d) {
            "short" -> "Short (~10 Steps)"
            "long" -> "Long (~50 Steps)"
            else -> "Medium (~25 Steps)"
        }
    }

    fun headingCardinal(deg: Int, lang: String): String {
        val dirs = if (lang == "ar") {
            arrayOf("ش", "ش.ق", "ق", "ج.ق", "ج", "ج.غ", "غ", "ش.غ")
        } else {
            arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        }
        val norm = ((deg % 360) + 360) % 360
        return dirs[((norm + 22) / 45) % 8]
    }

    fun sensorSourceLabel(source: String, running: Boolean, lang: String): String = if (lang == "ar") {
        when {
            !running -> "متوقف مؤقتاً"
            source == "hybrid" -> "حساس مدمج + حركة"
            source == "hw_step" -> "حساس خطوات مدمج"
            source == "vertical_imu" -> "حساس حركة ذكي"
            source == "accel" -> "حساس تسارع ذكي"
            else -> "عداد نشط"
        }
    } else {
        when {
            !running -> "Paused"
            source == "hybrid" -> "HW + IMU"
            source == "hw_step" -> "HW Step Sensor"
            source == "vertical_imu" -> "Smart IMU"
            source == "accel" -> "Smart Accel"
            else -> "Counting live"
        }
    }

    fun sensitivityShort(sens: String, lang: String): String = if (lang == "ar") {
        when (sens) {
            "high" -> "حساسية: عالية"
            "low" -> "حساسية: منخفضة"
            else -> "حساسية: عادية"
        }
    } else {
        when (sens) {
            "high" -> "Sens: High"
            "low" -> "Sens: Low"
            else -> "Sens: Normal"
        }
    }

    fun formatBytesHuman(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1048576L -> "${maxOf(1L, bytes / 1024L)} KB"
        else -> String.format("%.1f MB", bytes / 1048576.0)
    }
}
