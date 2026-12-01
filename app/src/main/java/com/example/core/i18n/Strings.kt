package com.example.core.i18n

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.core.model.ApiProtocol
import com.example.core.model.AppLanguage
import com.example.core.model.AuthMethod
import com.example.core.model.CapabilityState
import com.example.core.model.ConnectionTestStatus

interface HomaStrings {
    val isRtl: Boolean
    val appName: String
    val slogan: String
    val brandTagline: String
    // Navigation
    val navChat: String
    val navConnections: String
    val navModels: String
    val navSettings: String
    // Chat
    val newChat: String
    val searchChatsPlaceholder: String
    val pinnedChats: String
    val recentChats: String
    val archivedChats: String
    val showArchived: String
    val folders: String
    val newFolder: String
    val folderName: String
    val allChats: String
    val noChatsYet: String
    val noChatsSubtitle: String
    val selectConnectionAndModel: String
    val noConnectionConfiguredTitle: String
    val noConnectionConfiguredSubtitle: String
    val addConnectionAction: String
    val composerPlaceholder: String
    val send: String
    val stop: String
    val attachImage: String
    val attachFile: String
    val pasteFromClipboard: String
    val visionUnsupportedWarning: String
    val visionUnknownWarning: String
    val sendingToProviderNotice: String
    val copy: String
    val copied: String
    val copyCode: String
    val downloadCode: String
    val regenerate: String
    val editMessage: String
    val retry: String
    val branchConversation: String
    val delete: String
    val rename: String
    val archive: String
    val restore: String
    val pin: String
    val unpin: String
    val moveToFolder: String
    val exportMarkdown: String
    val exportJson: String
    val showMore: String
    val showLess: String
    val reasoningProcess: String
    val interruptedLabel: String
    val streamingLabel: String
    val youLabel: String
    val systemPromptForChat: String
    val systemPromptPlaceholder: String
    val save: String
    val cancel: String
    val reset: String
    val close: String
    val confirm: String
    val sidebarEmptyLabel: String
    val emptyThreadPrompt: String
    // Attachments & Extraction
    val pagesCountLabel: String
    val ocrRequiredWarning: String
    val extractionFailedLabel: String
    val truncatedNotice: String
    val previewExtractedText: String
    val fileTooLargeError: String
    val noClipboardContent: String
    // Voice Chat
    val voiceChat: String
    val voiceNoteMode: String
    val liveSpeechMode: String
    val recordingVoice: String
    val listeningSpeech: String
    val attachVoice: String
    val sendVoiceNow: String
    val micPermissionRequired: String
    val transcribingVoice: String
    val voiceTranscriptLabel: String
    val voiceTranscriptionFailed: String
    val voiceTooShort: String
    val readAloud: String
    val stopReading: String
    val playVoice: String
    val pauseVoice: String
    // Connections
    val connectionsTitle: String
    val connectionsSubtitle: String
    val addConnection: String
    val editConnection: String
    val duplicate: String
    val testConnection: String
    val testingConnection: String
    val connectionName: String
    val providerLabel: String
    val baseUrl: String
    val baseUrlHint: String
    val apiKey: String
    val apiKeyHint: String
    val revealKey: String
    val hideKey: String
    val clearKey: String
    val protocol: String
    val authMethod: String
    val customAuthHeaderName: String
    val customAuthQueryParamName: String
    val defaultModelId: String
    val defaultModelDisplayName: String
    val customEndpointPath: String
    val customModelsPath: String
    val resolvedEndpointPreview: String
    val apiVersion: String
    val connectionDescription: String
    val customHeaders: String
    val addHeader: String
    val headerName: String
    val headerValue: String
    val importHeadersJson: String
    val customParametersJson: String
    val quickParams: String
    val temperature: String
    val topP: String
    val maxTokens: String
    val jsonValid: String
    val jsonInvalid: String
    val enabledLabel: String
    val optionalTemplatesTitle: String
    val templateCustomUniversal: String
    val templateOpenAiCompat: String
    val templateAnthropic: String
    val templateGemini: String
    val templateLocalGateway: String
    val noConnectionsTitle: String
    val noConnectionsSubtitle: String
    val availableModelsTitle: String
    val autoFetchHint: String
    val fetchModelsNow: String
    val noModelsReturned: String
    val selectDiscoveredModelHint: String
    // Models
    val modelsTitle: String
    val modelsSubtitle: String
    val fetchModels: String
    val fetchingModels: String
    val addModelManually: String
    val editModel: String
    val searchModelsPlaceholder: String
    val filterAll: String
    val filterFavorites: String
    val filterRecent: String
    val filterVision: String
    val modelIdLabel: String
    val displayNameLabel: String
    val associatedConnectionLabel: String
    val contextWindowLabel: String
    val maxOutputTokensLabel: String
    val setAsDefault: String
    val defaultBadge: String
    val capabilitiesTitle: String
    val capVision: String
    val capFiles: String
    val capStreaming: String
    val capTools: String
    val capReasoning: String
    val capAudio: String
    val capTemperature: String
    val capSupported: String
    val capUnsupported: String
    val capUnknown: String
    val noModelsTitle: String
    val noModelsSubtitle: String
    // Settings
    val settingsTitle: String
    val settingsGeneral: String
    val settingsPersonalization: String
    val settingsAppearance: String
    val settingsPrivacyVault: String
    val settingsAbout: String
    val languageLabel: String
    val persianLabel: String
    val englishLabel: String
    val themeModeLabel: String
    val themeDark: String
    val themeLight: String
    val themeSystem: String
    val accentColorLabel: String
    val fontSizeLabel: String
    val fontSmall: String
    val fontMedium: String
    val fontLarge: String
    val densityLabel: String
    val densityComfortable: String
    val densityCompact: String
    val streamByDefaultLabel: String
    val autoTitleLabel: String
    val openLastChatLabel: String
    val globalSystemPromptLabel: String
    val preferredLanguageLabel: String
    val responseStyleLabel: String
    val styleBalanced: String
    val styleConcise: String
    val styleDetailed: String
    val styleTechnical: String
    val personasTitle: String
    val resetPersonalization: String
    // Vault & Privacy
    val vaultStatusTitle: String
    val vaultLockedStatus: String
    val vaultUnlockedStatus: String
    val vaultKeystoreOnlyStatus: String
    val vaultSetPassphrase: String
    val vaultChangePassphrase: String
    val vaultRemovePassphrase: String
    val vaultLockNow: String
    val vaultUnlockTitle: String
    val vaultPassphraseInput: String
    val vaultConfirmPassphrase: String
    val vaultWrongPassphrase: String
    val vaultMismatchPassphrase: String
    val vaultSecurityNote: String
    val exportConversationsBtn: String
    val importConversationsBtn: String
    val exportSettingsBtn: String
    val importSettingsBtn: String
    val clearApiKeysBtn: String
    val clearAllDataBtn: String
    val clearAllDataConfirm: String
    val clearApiKeysConfirm: String
    val storageStatsLabel: String
    val aboutVersionLabel: String
    val aboutDescription: String
    val aboutProtocolsTitle: String
    val aboutLimitationsTitle: String
    val aboutLimitationsBody: String
    // Diagnostics
    val latencyMsLabel: String
    val httpStatusLabel: String
    // Agentic & Minimal ChatGPT UX
    val chatModeLabel: String
    val agenticModeLabel: String
    val agenticTagline: String
    val agenticPlaceholder: String
    val agenticToolsTitle: String
    val agenticMaxStepsLabel: String
    val agenticStepsCompleted: String
    val agenticRunning: String
    val toolWebSearch: String
    val toolFetchWebpage: String
    val toolCalculator: String
    val toolDateTime: String
    val toolChatMemory: String
    val toolDeviceAutomation: String
    val automationActiveLabel: String
    val automationNeedsPermissionLabel: String
    val automationEnableAction: String
    val automationDisclosureTitle: String
    val automationDisclosureBody: String
    val automationDisclosureContinue: String
    val attachMore: String
    val minimalWelcomeHint: String

    fun protocolLabel(protocol: ApiProtocol): String = when (protocol) {
        ApiProtocol.OPENAI_CHAT_COMPLETIONS -> if (isRtl) "سازگار با OpenAI (Chat Completions)" else "OpenAI-Compatible (Chat Completions)"
        ApiProtocol.OPENAI_RESPONSES -> if (isRtl) "پاسخ‌های OpenAI (Responses API)" else "OpenAI Responses API"
        ApiProtocol.ANTHROPIC_MESSAGES -> if (isRtl) "پیام‌های Anthropic (Messages API)" else "Anthropic Messages API"
        ApiProtocol.GOOGLE_GEMINI -> if (isRtl) "رابط Google Gemini" else "Google Gemini API"
    }

    fun authMethodLabel(method: AuthMethod): String = when (method) {
        AuthMethod.BEARER_TOKEN -> if (isRtl) "توکن Bearer (Authorization)" else "Bearer Token (Authorization)"
        AuthMethod.X_API_KEY -> "x-api-key"
        AuthMethod.CUSTOM_HEADER -> if (isRtl) "هدر سفارشی" else "Custom Header"
        AuthMethod.QUERY_PARAM -> if (isRtl) "پارامتر کوئری URL" else "Query Parameter"
        AuthMethod.NONE -> if (isRtl) "بدون احراز هویت" else "No Authentication"
    }

    fun capabilityLabel(state: CapabilityState): String = when (state) {
        CapabilityState.SUPPORTED -> capSupported
        CapabilityState.UNSUPPORTED -> capUnsupported
        CapabilityState.UNKNOWN -> capUnknown
    }

    fun testStatusLabel(status: ConnectionTestStatus): String = when (status) {
        ConnectionTestStatus.UNTESTED -> if (isRtl) "تست‌نشده" else "Untested"
        ConnectionTestStatus.SUCCESS -> if (isRtl) "متصل" else "Connected"
        ConnectionTestStatus.AUTH_ERROR -> if (isRtl) "خطای احراز هویت" else "Auth Error"
        ConnectionTestStatus.MODEL_ERROR -> if (isRtl) "خطای مدل / مسیر" else "Model / Endpoint Error"
        ConnectionTestStatus.RATE_LIMITED -> if (isRtl) "محدودیت نرخ" else "Rate Limited"
        ConnectionTestStatus.NETWORK_ERROR -> if (isRtl) "خطای شبکه" else "Network Error"
        ConnectionTestStatus.CONFIG_ERROR -> if (isRtl) "خطای پیکربندی" else "Config Error"
        ConnectionTestStatus.HTTP_ERROR -> if (isRtl) "خطای HTTP" else "HTTP Error"
    }
}

val PersianStrings: HomaStrings = object : HomaStrings {
    override val isRtl = true
    override val appName = "HOMA — هما"
    override val slogan = "تمام هوش‌ها، یکجا."
    override val brandTagline = "میزکار جهانی و مستقل هوش مصنوعی"
    override val navChat = "گفتگو"
    override val navConnections = "اتصال‌ها"
    override val navModels = "مدل‌ها"
    override val navSettings = "تنظیمات"
    override val newChat = "گفتگوی جدید"
    override val searchChatsPlaceholder = "جستجو در عنوان و متن گفتگوها..."
    override val pinnedChats = "سنجاق‌شده"
    override val recentChats = "گفتگوها"
    override val archivedChats = "بایگانی‌شده"
    override val showArchived = "نمایش بایگانی"
    override val folders = "پوشه‌ها"
    override val newFolder = "پوشه جدید"
    override val folderName = "نام پوشه"
    override val allChats = "همه گفتگوها"
    override val noChatsYet = "به هما خوش آمدید"
    override val noChatsSubtitle = "اتصال API دلخواه خود را پیکربندی کنید و با هر مدل هوش مصنوعی از یک محیط یکپارچه گفتگو کنید."
    override val selectConnectionAndModel = "انتخاب اتصال و مدل"
    override val noConnectionConfiguredTitle = "هنوز اتصالی تعریف نشده است"
    override val noConnectionConfiguredSubtitle = "برای شروع گفتگو، ابتدا یک اتصال API با نشانی پایه، کلید و شناسه مدل خود بسازید."
    override val addConnectionAction = "ساخت اتصال جدید"
    override val composerPlaceholder = "پیام خود را بنویسید..."
    override val send = "ارسال"
    override val stop = "توقف تولید"
    override val attachImage = "افزودن تصویر"
    override val attachFile = "افزودن فایل / سند"
    override val pasteFromClipboard = "چسباندن از کلیپ‌بورد"
    override val visionUnsupportedWarning = "مدل انتخاب‌شده قابلیت پردازش تصویر (Vision) ندارد. ارسال تصویر ممکن است با خطا مواجه شود."
    override val visionUnknownWarning = "پشتیبانی تصویر این مدل نامشخص است؛ ارسال تصویر بر عهده سرویس‌دهنده خواهد بود."
    override val sendingToProviderNotice = "محتوای پیام و فایل‌ها مستقیماً به اتصال «%s» ارسال می‌شود."
    override val copy = "کپی"
    override val copied = "کپی شد"
    override val copyCode = "کپی کد"
    override val downloadCode = "ذخیره کد"
    override val regenerate = "تولید مجدد"
    override val editMessage = "ویرایش پیام"
    override val retry = "تلاش مجدد"
    override val branchConversation = "شاخه‌سازی گفتگو"
    override val delete = "حذف"
    override val rename = "تغییر نام"
    override val archive = "بایگانی"
    override val restore = "بازگردانی"
    override val pin = "سنجاق"
    override val unpin = "برداشتن سنجاق"
    override val moveToFolder = "انتقال به پوشه"
    override val exportMarkdown = "خروجی Markdown"
    override val exportJson = "خروجی JSON"
    override val showMore = "نمایش کامل"
    override val showLess = "جمع‌کردن"
    override val reasoningProcess = "فرآیند استدلال"
    override val interruptedLabel = "متوقف‌شده توسط کاربر"
    override val streamingLabel = "در حال دریافت جریان پاسخ..."
    override val youLabel = "شما"
    override val systemPromptForChat = "دستورالعمل سیستم این گفتگو"
    override val systemPromptPlaceholder = "دستورالعمل سفارشی برای این گفتگو بنویسید..."
    override val save = "ذخیره"
    override val cancel = "انصراف"
    override val reset = "بازنشانی"
    override val close = "بستن"
    override val confirm = "تایید"
    override val sidebarEmptyLabel = "گفتگویی یافت نشد"
    override val emptyThreadPrompt = "پیام خود را پایین بنویسید تا گفتگو ادامه یابد."
    override val pagesCountLabel = "%d صفحه"
    override val ocrRequiredWarning = "این PDF فاقد متن قابل استخراج است (احتمالاً اسکن یا تصویر است). OCR محلی در دستگاه فعال نیست و متن استخراج نشد."
    override val extractionFailedLabel = "خطا در پردازش فایل"
    override val truncatedNotice = "متن سند طولانی است و برای هماهنگی با پنجره زمینه برش خورد."
    override val previewExtractedText = "پیش‌نمایش متن استخراج‌شده"
    override val fileTooLargeError = "حجم فایل از حد مجاز (۱۵ مگابایت) بیشتر است."
    override val noClipboardContent = "متن یا تصویری در کلیپ‌بورد یافت نشد."
    override val voiceChat = "چت صوتی"
    override val voiceNoteMode = "ضبط ویس"
    override val liveSpeechMode = "گفتار به متن زنده"
    override val recordingVoice = "در حال ضبط صدا..."
    override val listeningSpeech = "در حال شنیدن گفتار شما..."
    override val attachVoice = "ضمیمه ویس"
    override val sendVoiceNow = "ارسال فوری ویس"
    override val micPermissionRequired = "برای چت صوتی، دسترسی به میکروفون لازم است."
    override val transcribingVoice = "در حال تبدیل صدا به متن برای درک مدل..."
    override val voiceTranscriptLabel = "متن ویس:"
    override val voiceTranscriptionFailed = "تبدیل ویس به متن در این سرور انجام نشد؛ از «گفتار به متن زنده» یا مدل صوتی استفاده کنید."
    override val voiceTooShort = "مدت ضبط خیلی کوتاه بود."
    override val readAloud = "خواندن صوتی پاسخ"
    override val stopReading = "توقف خواندن"
    override val playVoice = "پخش ویس"
    override val pauseVoice = "توقف پخش"
    override val connectionsTitle = "اتصال‌های API"
    override val connectionsSubtitle = "بدون وابستگی به سرویس‌دهنده ثابت — هر نقطه پایانی سازگار را متصل کنید."
    override val addConnection = "اتصال جدید"
    override val editConnection = "ویرایش اتصال"
    override val duplicate = "تکثیر"
    override val testConnection = "تست واقعی اتصال"
    override val testingConnection = "در حال ارسال درخواست تست..."
    override val connectionName = "نام اتصال"
    override val providerLabel = "برچسب سرویس‌دهنده (اختیاری)"
    override val baseUrl = "نشانی پایه (Base URL)"
    override val baseUrlHint = "https://api.example.com"
    override val apiKey = "کلید API"
    override val apiKeyHint = "کلید محرمانه شما (ذخیره رمزنگاری‌شده در دستگاه)"
    override val revealKey = "نمایش کلید"
    override val hideKey = "مخفی‌کردن کلید"
    override val clearKey = "پاک‌کردن کلید"
    override val protocol = "پروتکل API"
    override val authMethod = "روش احراز هویت"
    override val customAuthHeaderName = "نام هدر احراز هویت"
    override val customAuthQueryParamName = "نام پارامتر کوئری"
    override val defaultModelId = "شناسه مدل پیش‌فرض (Model ID)"
    override val defaultModelDisplayName = "نام نمایشی مدل"
    override val customEndpointPath = "مسیر نقطه پایانی سفارشی (Endpoint Path)"
    override val customModelsPath = "مسیر دریافت مدل‌ها (اختیاری)"
    override val resolvedEndpointPreview = "نقطه پایانی نهایی:"
    override val apiVersion = "نسخه API (اختیاری)"
    override val connectionDescription = "توضیحات"
    override val customHeaders = "هدرهای HTTP سفارشی"
    override val addHeader = "افزودن هدر"
    override val headerName = "نام هدر"
    override val headerValue = "مقدار هدر"
    override val importHeadersJson = "ورود هدرها از JSON"
    override val customParametersJson = "پارامترهای درخواست (JSON)"
    override val quickParams = "تنظیم سریع پارامترها"
    override val temperature = "دما (Temperature)"
    override val topP = "Top P"
    override val maxTokens = "حداکثر توکن خروجی"
    override val jsonValid = "ساختار JSON معتبر است"
    override val jsonInvalid = "خطای JSON: %s"
    override val enabledLabel = "فعال"
    override val optionalTemplatesTitle = "الگوهای آماده (اختیاری — کاملاً قابل ویرایش)"
    override val templateCustomUniversal = "اتصال سفارشی آزاد"
    override val templateOpenAiCompat = "OpenAI-Compatible"
    override val templateAnthropic = "Anthropic Messages"
    override val templateGemini = "Google Gemini"
    override val templateLocalGateway = "درگاه محلی (Ollama / LM Studio)"
    override val noConnectionsTitle = "اتصالی ثبت نشده است"
    override val noConnectionsSubtitle = "برای اتصال به OpenRouter، DeepSeek، Groq، سرورهای شخصی، Ollama یا هر API دیگر، یک اتصال بسازید."
    override val availableModelsTitle = "مدل‌های در دسترس"
    override val autoFetchHint = "پس از وارد کردن نشانی پایه و کلید API، مدل‌های در دسترس به‌صورت خودکار دریافت و نمایش داده می‌شوند."
    override val fetchModelsNow = "دریافت مدل‌ها"
    override val noModelsReturned = "مدلی از این مسیر دریافت نشد؛ می‌توانید شناسه مدل را دستی بنویسید."
    override val selectDiscoveredModelHint = "برای انتخاب مدل پیش‌فرض روی یکی از %d مدل زیر بزنید:"
    override val modelsTitle = "مدیریت مدل‌ها"
    override val modelsSubtitle = "افزودن دستی یا کشف خودکار مدل‌ها و تنظیم دقیق قابلیت‌ها."
    override val fetchModels = "دریافت فهرست مدل‌ها"
    override val fetchingModels = "در حال دریافت مدل‌ها..."
    override val addModelManually = "افزودن دستی مدل"
    override val editModel = "ویرایش مدل"
    override val searchModelsPlaceholder = "جستجوی شناسه یا نام مدل..."
    override val filterAll = "همه"
    override val filterFavorites = "برگزیده"
    override val filterRecent = "اخیر"
    override val filterVision = "تصویری"
    override val modelIdLabel = "شناسه مدل (Model ID)"
    override val displayNameLabel = "نام نمایشی"
    override val associatedConnectionLabel = "اتصال مرتبط"
    override val contextWindowLabel = "پنجره زمینه (Context Window)"
    override val maxOutputTokensLabel = "حداکثر توکن خروجی"
    override val setAsDefault = "تنظیم به عنوان پیش‌فرض"
    override val defaultBadge = "پیش‌فرض"
    override val capabilitiesTitle = "قابلیت‌های مدل"
    override val capVision = "تصویر (Vision)"
    override val capFiles = "سند و فایل"
    override val capStreaming = "جریان لحظه‌ای (Stream)"
    override val capTools = "فراخوانی ابزار"
    override val capReasoning = "استدلال"
    override val capAudio = "صوت"
    override val capTemperature = "پشتیبانی Temperature"
    override val capSupported = "پشتیبانی می‌شود"
    override val capUnsupported = "ندارد"
    override val capUnknown = "نامشخص"
    override val noModelsTitle = "مدلی یافت نشد"
    override val noModelsSubtitle = "می‌توانید مدل‌ها را از نقطه پایانی دریافت کنید یا با شناسه دلخواه به صورت دستی اضافه کنید."
    override val settingsTitle = "تنظیمات هما"
    override val settingsGeneral = "عمومی"
    override val settingsPersonalization = "شخصی‌سازی و دستورالعمل‌ها"
    override val settingsAppearance = "ظاهر و نمایش"
    override val settingsPrivacyVault = "حریم خصوصی و گاوصندوق کلید"
    override val settingsAbout = "درباره هما"
    override val languageLabel = "زبان برنامه"
    override val persianLabel = "فارسی (راست‌به‌چپ)"
    override val englishLabel = "English (LTR)"
    override val themeModeLabel = "حالت رنگ"
    override val themeDark = "تیره (پیش‌فرض)"
    override val themeLight = "روشن"
    override val themeSystem = "هماهنگ با سیستم"
    override val accentColorLabel = "رنگ تاکیدی"
    override val fontSizeLabel = "اندازه فونت"
    override val fontSmall = "کوچک"
    override val fontMedium = "متوسط"
    override val fontLarge = "بزرگ"
    override val densityLabel = "تراکم رابط کاربری"
    override val densityComfortable = "راحت"
    override val densityCompact = "فشرده"
    override val streamByDefaultLabel = "پخش جریانی (Streaming) پیش‌فرض"
    override val autoTitleLabel = "ساخت خودکار عنوان گفتگو"
    override val openLastChatLabel = "باز کردن آخرین گفتگو در شروع"
    override val globalSystemPromptLabel = "دستورالعمل سیستم سراسری (Global System Prompt)"
    override val preferredLanguageLabel = "زبان ترجیحی پاسخ هوش مصنوعی"
    override val responseStyleLabel = "سبک پاسخ‌گویی"
    override val styleBalanced = "متعادل"
    override val styleConcise = "خلاصه و دقیق"
    override val styleDetailed = "جامع و تشریحی"
    override val styleTechnical = "فنی و مهندسی"
    override val personasTitle = "پرسوناهای آماده"
    override val resetPersonalization = "بازنشانی به پیش‌فرض"
    override val vaultStatusTitle = "گاوصندوق محلی کلیدهای API"
    override val vaultLockedStatus = "قفل است — برای استفاده از کلیدها رمز عبور را وارد کنید"
    override val vaultUnlockedStatus = "باز است — کلیدها با رمز عبور و AES-256-GCM محافظت می‌شوند"
    override val vaultKeystoreOnlyStatus = "فعال با کلید دستگاه (Android Keystore) — برای امنیت بیشتر رمز عبور بگذارید"
    override val vaultSetPassphrase = "تنظیم رمز گاوصندوق"
    override val vaultChangePassphrase = "تغییر رمز گاوصندوق"
    override val vaultRemovePassphrase = "حذف رمز عبور"
    override val vaultLockNow = "قفل فوری گاوصندوق"
    override val vaultUnlockTitle = "بازگشایی گاوصندوق هما"
    override val vaultPassphraseInput = "رمز عبور گاوصندوق"
    override val vaultConfirmPassphrase = "تکرار رمز عبور"
    override val vaultWrongPassphrase = "رمز عبور نادرست است."
    override val vaultMismatchPassphrase = "رمزهای عبور با هم مطابقت ندارند."
    override val vaultSecurityNote = "داده‌های شما در پایگاه‌داده محلی دستگاه (Room/SQLite) نگهداری می‌شوند و به هیچ سرور واسط یا تحلیل‌گر ثالث ارسال نمی‌شوند. کلیدهای API در خروجی گفتگوها هرگز قرار نمی‌گیرند. توجه: امنیت کامل در برابر دسترسی ریشه‌ای دستگاه قابل تضمین نیست؛ استفاده از رمز عبور گاوصندوق توصیه می‌شود."
    override val exportConversationsBtn = "خروجی گرفتن از گفتگوها (JSON)"
    override val importConversationsBtn = "بازیابی گفتگوها (JSON)"
    override val exportSettingsBtn = "خروجی تنظیمات و اتصالات (بدون کلید)"
    override val importSettingsBtn = "ورود تنظیمات و اتصالات"
    override val clearApiKeysBtn = "پاک‌کردن همه کلیدهای API"
    override val clearAllDataBtn = "پاک‌کردن کامل داده‌های برنامه"
    override val clearAllDataConfirm = "آیا مطمئن هستید؟ تمام گفتگوها، پوشه‌ها، اتصالات، مدل‌ها و کلیدهای API حذف می‌شوند."
    override val clearApiKeysConfirm = "همه کلیدهای API از اتصالات ذخیره شده پاک شوند؟"
    override val storageStatsLabel = "آمار ذخیره‌سازی محلی: %d اتصال، %d مدل، %d گفتگو"
    override val aboutVersionLabel = "نسخه ۱.۰.۰"
    override val aboutDescription = "هما (HOMA) یک محیط کاربری بومی، مستقل و محلی‌محور برای ارتباط مستقیم با هر سرویس یا درگاه هوش مصنوعی است."
    override val aboutProtocolsTitle = "پروتکل‌های پشتیبانی‌شده"
    override val aboutLimitationsTitle = "محدودیت‌های فنی شفاف"
    override val aboutLimitationsBody = "• فایل‌های PDF اسکن‌شده بدون لایه متن نیاز به OCR دارند و به‌صورت محلی پردازش نمی‌شوند.\n• اتصال به سرورهای محلی (مانند Ollama) مستلزم دسترسی شبکه از دستگاه به نشانی IP سرور است.\n• قابلیت‌های مدل‌ها در صورت ناشناخته‌بودن در API به‌صورت «نامشخص» ثبت می‌شوند و قابل ویرایش دستی هستند."
    override val latencyMsLabel = "%d میلی‌ثانیه"
    override val httpStatusLabel = "وضعیت HTTP %d"
    override val chatModeLabel = "گفتگو"
    override val agenticModeLabel = "ایجنتیک"
    override val agenticTagline = "برنامه‌ریزی خودکار چندمرحله‌ای با جستجوی وب، محاسبه دقیق و اتوماسیون گوشی"
    override val agenticPlaceholder = "هدف یا کار گوشی را به ایجنت بسپارید..."
    override val agenticToolsTitle = "ابزارهای ایجنت"
    override val agenticMaxStepsLabel = "حداکثر گام‌ها: %d"
    override val agenticStepsCompleted = "%d گام ایجنتیک"
    override val agenticRunning = "ایجنت در حال اجرا و بررسی گام‌ها..."
    override val toolWebSearch = "جستجوی وب"
    override val toolFetchWebpage = "تحلیل صفحه وب"
    override val toolCalculator = "ماشین‌حساب دقیق"
    override val toolDateTime = "زمان و تقویم"
    override val toolChatMemory = "حافظه گفتگوها"
    override val toolDeviceAutomation = "اتوماسیون گوشی"
    override val automationActiveLabel = "سرویس اتوماسیون فعال و آماده است"
    override val automationNeedsPermissionLabel = "برای کنترل اپ‌ها، سرویس دسترسی‌پذیری هما را فعال کنید"
    override val automationEnableAction = "فعال‌سازی اتوماسیون"
    override val automationDisclosureTitle = "دسترسی به سرویس اتوماسیون گوشی"
    override val automationDisclosureBody = "هما برای اجرای دستورهای شما در برنامه‌های دیگر (مانند باز کردن اپ‌ها، خواندن عناصر صفحه، لمس دکمه‌ها و نوشتن متن پیام) از سرویس Accessibility اندروید استفاده می‌کند.\n\n• این دسترسی فقط هنگام اجرای دستورات ایجنتیک شما استفاده می‌شود.\n• اطلاعات صفحه روی دستگاه پردازش می‌شوند و برای انجام کار به مدل انتخابی شما نمایش داده می‌شوند."
    override val automationDisclosureContinue = "باز کردن تنظیمات دسترسی‌پذیری"
    override val attachMore = "پیوست"
    override val minimalWelcomeHint = "چطور می‌توانم کمکتان کنم؟"
}

val EnglishStrings: HomaStrings = object : HomaStrings {
    override val isRtl = false
    override val appName = "HOMA — هما"
    override val slogan = "All AI models. One workspace."
    override val brandTagline = "Independent Universal AI Workspace"
    override val navChat = "Chat"
    override val navConnections = "Connections"
    override val navModels = "Models"
    override val navSettings = "Settings"
    override val newChat = "New Chat"
    override val searchChatsPlaceholder = "Search conversation titles & messages..."
    override val pinnedChats = "Pinned"
    override val recentChats = "Conversations"
    override val archivedChats = "Archived"
    override val showArchived = "Show archived"
    override val folders = "Folders"
    override val newFolder = "New Folder"
    override val folderName = "Folder name"
    override val allChats = "All Chats"
    override val noChatsYet = "Welcome to HOMA"
    override val noChatsSubtitle = "Configure any AI API connection with your own Base URL, key, and model ID to work from one unified workspace."
    override val selectConnectionAndModel = "Select connection & model"
    override val noConnectionConfiguredTitle = "No API connections configured"
    override val noConnectionConfiguredSubtitle = "Create your first universal API connection to start chatting with any compatible AI model."
    override val addConnectionAction = "Create Connection"
    override val composerPlaceholder = "Ask anything..."
    override val send = "Send"
    override val stop = "Stop"
    override val attachImage = "Attach Image"
    override val attachFile = "Attach Document / File"
    override val pasteFromClipboard = "Paste from Clipboard"
    override val visionUnsupportedWarning = "The selected model is marked as not supporting Vision. Sending images may fail."
    override val visionUnknownWarning = "Vision support for this model is unknown. Image transmission depends on the endpoint."
    override val sendingToProviderNotice = "Messages and attached context will be sent directly to \"%s\"."
    override val copy = "Copy"
    override val copied = "Copied"
    override val copyCode = "Copy Code"
    override val downloadCode = "Save Code"
    override val regenerate = "Regenerate"
    override val editMessage = "Edit"
    override val retry = "Retry"
    override val branchConversation = "Branch"
    override val delete = "Delete"
    override val rename = "Rename"
    override val archive = "Archive"
    override val restore = "Restore"
    override val pin = "Pin"
    override val unpin = "Unpin"
    override val moveToFolder = "Move to Folder"
    override val exportMarkdown = "Export Markdown"
    override val exportJson = "Export JSON"
    override val showMore = "Show more"
    override val showLess = "Collapse"
    override val reasoningProcess = "Reasoning"
    override val interruptedLabel = "Stopped by user"
    override val streamingLabel = "Streaming response..."
    override val youLabel = "You"
    override val systemPromptForChat = "Conversation System Prompt"
    override val systemPromptPlaceholder = "Custom instructions for this conversation..."
    override val save = "Save"
    override val cancel = "Cancel"
    override val reset = "Reset"
    override val close = "Close"
    override val confirm = "Confirm"
    override val sidebarEmptyLabel = "No conversations found"
    override val emptyThreadPrompt = "Send a message below to continue this conversation."
    override val pagesCountLabel = "%d pages"
    override val ocrRequiredWarning = "This PDF contains no extractable text layer (likely scanned images). Local OCR is not available; no text could be extracted."
    override val extractionFailedLabel = "Extraction error"
    override val truncatedNotice = "Document text exceeded safe context budget and was truncated."
    override val previewExtractedText = "Preview Extracted Text"
    override val fileTooLargeError = "File exceeds the 15 MB size limit."
    override val noClipboardContent = "No text or image found in clipboard."
    override val voiceChat = "Voice Chat"
    override val voiceNoteMode = "Voice Note"
    override val liveSpeechMode = "Live Dictation"
    override val recordingVoice = "Recording voice..."
    override val listeningSpeech = "Listening..."
    override val attachVoice = "Attach Voice"
    override val sendVoiceNow = "Send Voice"
    override val micPermissionRequired = "Microphone permission is required for voice chat."
    override val transcribingVoice = "Transcribing voice for the model..."
    override val voiceTranscriptLabel = "Transcript:"
    override val voiceTranscriptionFailed = "Server could not transcribe voice audio; use Live Dictation or an audio-capable model."
    override val voiceTooShort = "Recording was too short."
    override val readAloud = "Read aloud"
    override val stopReading = "Stop reading"
    override val playVoice = "Play voice"
    override val pauseVoice = "Pause voice"
    override val connectionsTitle = "API Connections"
    override val connectionsSubtitle = "Provider-independent — connect any custom Base URL, protocol, and authentication scheme."
    override val addConnection = "New Connection"
    override val editConnection = "Edit Connection"
    override val duplicate = "Duplicate"
    override val testConnection = "Test Connection"
    override val testingConnection = "Testing real endpoint..."
    override val connectionName = "Connection Name"
    override val providerLabel = "Provider Label (Optional)"
    override val baseUrl = "Base URL"
    override val baseUrlHint = "https://api.example.com"
    override val apiKey = "API Key"
    override val apiKeyHint = "Stored encrypted locally in device vault"
    override val revealKey = "Reveal key"
    override val hideKey = "Hide key"
    override val clearKey = "Clear key"
    override val protocol = "API Protocol"
    override val authMethod = "Authentication Method"
    override val customAuthHeaderName = "Auth Header Name"
    override val customAuthQueryParamName = "Auth Query Param Name"
    override val defaultModelId = "Default Model ID"
    override val defaultModelDisplayName = "Model Display Name"
    override val customEndpointPath = "Custom Endpoint Path"
    override val customModelsPath = "Custom Models Path (Optional)"
    override val resolvedEndpointPreview = "Resolved endpoint:"
    override val apiVersion = "API Version (Optional)"
    override val connectionDescription = "Description"
    override val customHeaders = "Custom HTTP Headers"
    override val addHeader = "Add Header"
    override val headerName = "Header Name"
    override val headerValue = "Header Value"
    override val importHeadersJson = "Import Headers JSON"
    override val customParametersJson = "Request Parameters (JSON)"
    override val quickParams = "Quick Parameters"
    override val temperature = "Temperature"
    override val topP = "Top P"
    override val maxTokens = "Max Output Tokens"
    override val jsonValid = "Valid JSON"
    override val jsonInvalid = "JSON Error: %s"
    override val enabledLabel = "Enabled"
    override val optionalTemplatesTitle = "Optional Starter Presets (Fully Editable)"
    override val templateCustomUniversal = "Blank Custom Connection"
    override val templateOpenAiCompat = "OpenAI-Compatible"
    override val templateAnthropic = "Anthropic Messages"
    override val templateGemini = "Google Gemini"
    override val templateLocalGateway = "Local Gateway (Ollama / LM Studio)"
    override val noConnectionsTitle = "No connections yet"
    override val noConnectionsSubtitle = "Connect OpenRouter, DeepSeek, Groq, self-hosted gateways, Ollama, or any custom AI API."
    override val availableModelsTitle = "Available Models"
    override val autoFetchHint = "Available models will be fetched automatically once Base URL and API Key are entered."
    override val fetchModelsNow = "Fetch Models"
    override val noModelsReturned = "No models were returned by this endpoint; you can still type a Model ID manually."
    override val selectDiscoveredModelHint = "Tap a model to select it as default (%d available):"
    override val modelsTitle = "Models"
    override val modelsSubtitle = "Discover endpoint models or configure custom Model IDs and capabilities manually."
    override val fetchModels = "Discover Models"
    override val fetchingModels = "Fetching models..."
    override val addModelManually = "Add Model Manually"
    override val editModel = "Edit Model"
    override val searchModelsPlaceholder = "Search model ID or name..."
    override val filterAll = "All"
    override val filterFavorites = "Favorites"
    override val filterRecent = "Recent"
    override val filterVision = "Vision"
    override val modelIdLabel = "Model ID"
    override val displayNameLabel = "Display Name"
    override val associatedConnectionLabel = "Connection"
    override val contextWindowLabel = "Context Window"
    override val maxOutputTokensLabel = "Max Output Tokens"
    override val setAsDefault = "Set as Default"
    override val defaultBadge = "Default"
    override val capabilitiesTitle = "Capabilities"
    override val capVision = "Vision"
    override val capFiles = "File Input"
    override val capStreaming = "Streaming"
    override val capTools = "Tool Calling"
    override val capReasoning = "Reasoning"
    override val capAudio = "Audio"
    override val capTemperature = "Temperature"
    override val capSupported = "Supported"
    override val capUnsupported = "Unsupported"
    override val capUnknown = "Unknown"
    override val noModelsTitle = "No models configured"
    override val noModelsSubtitle = "Fetch models from a connection or manually add any Model ID."
    override val settingsTitle = "Settings"
    override val settingsGeneral = "General"
    override val settingsPersonalization = "Personalization & Prompts"
    override val settingsAppearance = "Appearance"
    override val settingsPrivacyVault = "Privacy & Credential Vault"
    override val settingsAbout = "About HOMA"
    override val languageLabel = "Language"
    override val persianLabel = "فارسی (RTL)"
    override val englishLabel = "English (LTR)"
    override val themeModeLabel = "Theme"
    override val themeDark = "Dark (Default)"
    override val themeLight = "Light"
    override val themeSystem = "System"
    override val accentColorLabel = "Accent Color"
    override val fontSizeLabel = "Font Size"
    override val fontSmall = "Small"
    override val fontMedium = "Medium"
    override val fontLarge = "Large"
    override val densityLabel = "Interface Density"
    override val densityComfortable = "Comfortable"
    override val densityCompact = "Compact"
    override val streamByDefaultLabel = "Stream responses by default"
    override val autoTitleLabel = "Auto-generate conversation titles"
    override val openLastChatLabel = "Open last conversation on launch"
    override val globalSystemPromptLabel = "Global System Prompt"
    override val preferredLanguageLabel = "Preferred AI Response Language"
    override val responseStyleLabel = "Response Style"
    override val styleBalanced = "Balanced"
    override val styleConcise = "Concise"
    override val styleDetailed = "Detailed"
    override val styleTechnical = "Technical"
    override val personasTitle = "Starter Personas"
    override val resetPersonalization = "Reset to Default"
    override val vaultStatusTitle = "Local API Key Vault"
    override val vaultLockedStatus = "Locked — enter your passphrase to decrypt API keys"
    override val vaultUnlockedStatus = "Unlocked — API keys protected with passphrase + AES-256-GCM"
    override val vaultKeystoreOnlyStatus = "Protected via Android Keystore — set a passphrase for extra protection"
    override val vaultSetPassphrase = "Set Vault Passphrase"
    override val vaultChangePassphrase = "Change Passphrase"
    override val vaultRemovePassphrase = "Remove Passphrase"
    override val vaultLockNow = "Lock Vault Now"
    override val vaultUnlockTitle = "Unlock HOMA Vault"
    override val vaultPassphraseInput = "Vault Passphrase"
    override val vaultConfirmPassphrase = "Confirm Passphrase"
    override val vaultWrongPassphrase = "Incorrect passphrase."
    override val vaultMismatchPassphrase = "Passphrases do not match."
    override val vaultSecurityNote = "All conversations, connections, and keys stay locally on your device in Room/SQLite with zero developer telemetry or intermediate servers. API keys are never included in conversation exports. Local storage cannot defend against a compromised rooted device; using a vault passphrase is recommended."
    override val exportConversationsBtn = "Export Conversations (JSON)"
    override val importConversationsBtn = "Import Conversations (JSON)"
    override val exportSettingsBtn = "Export Settings & Connections (Keys Excluded)"
    override val importSettingsBtn = "Import Settings & Connections"
    override val clearApiKeysBtn = "Delete All API Keys"
    override val clearAllDataBtn = "Clear All App Data"
    override val clearAllDataConfirm = "Are you sure? This permanently deletes all conversations, folders, connections, models, and API keys."
    override val clearApiKeysConfirm = "Remove all stored API keys from every connection?"
    override val storageStatsLabel = "Local storage: %d connections, %d models, %d conversations"
    override val aboutVersionLabel = "Version 1.0.0"
    override val aboutDescription = "HOMA is a local-first, independent native AI client built for universal API connectivity across any compatible service or self-hosted gateway."
    override val aboutProtocolsTitle = "Supported Protocols"
    override val aboutLimitationsTitle = "Transparent Limitations"
    override val aboutLimitationsBody = "• Scanned image-only PDFs without an embedded text layer require OCR and cannot be extracted locally.\n• Local gateways (e.g., Ollama, LM Studio) must be reachable from the Android device over LAN/loopback.\n• Model capabilities default to Unknown unless explicitly returned or manually configured."
    override val latencyMsLabel = "%d ms"
    override val httpStatusLabel = "HTTP %d"
    override val chatModeLabel = "Chat"
    override val agenticModeLabel = "Agentic"
    override val agenticTagline = "Autonomous multi-step planning with live web search, exact math, and phone automation"
    override val agenticPlaceholder = "Assign a goal or phone automation task..."
    override val agenticToolsTitle = "Agent Tools"
    override val agenticMaxStepsLabel = "Max steps: %d"
    override val agenticStepsCompleted = "%d agent steps"
    override val agenticRunning = "Agent is planning & executing tools..."
    override val toolWebSearch = "Web Search"
    override val toolFetchWebpage = "Fetch Webpage"
    override val toolCalculator = "Exact Math"
    override val toolDateTime = "Date & Time"
    override val toolChatMemory = "Chat Memory"
    override val toolDeviceAutomation = "Phone Automation"
    override val automationActiveLabel = "Automation service active"
    override val automationNeedsPermissionLabel = "Enable HOMA Accessibility Service to control apps"
    override val automationEnableAction = "Enable Automation"
    override val automationDisclosureTitle = "Phone Automation Permission"
    override val automationDisclosureBody = "To automate tasks across your apps (opening apps, reading visible screen elements, tapping buttons, and typing text), HOMA uses Android Accessibility Service.\n\n• Screen elements are read only while executing your requested agentic task.\n• Visible UI summaries are sent only to the AI connection you selected to decide the next step."
    override val automationDisclosureContinue = "Open Accessibility Settings"
    override val attachMore = "Attach"
    override val minimalWelcomeHint = "How can I help today?"
}

fun stringsFor(language: AppLanguage): HomaStrings = when (language) {
    AppLanguage.PERSIAN -> PersianStrings
    AppLanguage.ENGLISH -> EnglishStrings
}

val LocalStrings = staticCompositionLocalOf<HomaStrings> { PersianStrings }
