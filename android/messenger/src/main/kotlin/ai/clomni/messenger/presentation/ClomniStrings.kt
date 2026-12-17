package ai.clomni.messenger.presentation

import ai.clomni.messenger.protocol.MessageContent
import ai.clomni.messenger.protocol.MessengerConfig
import ai.clomni.messenger.protocol.Sender
import ai.clomni.messenger.protocol.SenderType
import ai.clomni.messenger.protocol.speaks
import java.util.Locale

/**
 * The texts of the messenger. The config's `strings` (set in the panel, in the user's language) come first; the SDK
 * carries az, en and ru for every key, so a minimal config still reads well. The same keys and texts as iOS.
 */
internal class ClomniStrings(language: String?, private val overrides: Map<String, String> = emptyMap()) {

    enum class Key(val wire: String) {
        TODAY("today"),
        YESTERDAY("yesterday"),
        TOMORROW("tomorrow"),
        SEND("send"),
        SEND_CARD_TITLE("send_card_title"),
        GREETING_LINE1("greeting_line1"),
        GREETING_LINE1_ANONYMOUS("greeting_line1_anonymous"),
        GREETING_LINE2("greeting_line2"),
        RECENT_MESSAGE("recent_message"),
        FOLLOW_US("follow_us"),
        MESSAGES_TITLE("messages_title"),
        NEWS_TITLE("news_title"),

        /** The attachment sheet's rows and the × on a picked file. */
        PICK_MEDIA("pick_media"),
        PICK_CAMERA("pick_camera"),
        PICK_VIDEO("pick_video"),
        PICK_FILE("pick_file"),

        /** The camera's permission was refused. */
        CAMERA_DENIED("camera_denied"),
        REMOVE_ATTACHMENT("remove_attachment"),
        EMPTY_LIST("empty_list"),
        ERROR("error"),

        /** TalkBack's name of the loading indicator. */
        LOADING("loading"),
        RETRY("retry"),
        OFFLINE("offline"),
        CONNECTED("connected"),
        NOW("now"),
        YOU("you"),
        CLOSE("close"),
        UNREAD("unread"),
        EMAIL("email"),
        PHONE("phone"),
        UNREAD_MESSAGES("unread_messages"),
        MINUTES_SHORT("minutes_short"),
        HOURS_SHORT("hours_short"),
        DAYS_SHORT("days_short"),

        // The conversation (CM-073).
        HEADER_SUBTITLE("header_subtitle"),
        ONLINE("online"),
        AWAY("away"),
        AWAY_UNTIL("away_until"),
        COMPOSER_PLACEHOLDER("composer_placeholder"),
        CHOOSE_ABOVE("choose_above"),
        SENDING("sending"),
        SENT("sent"),
        READ("read"),
        FAILED("failed"),
        CLOSED("closed"),
        START_NEW_CONVERSATION("start_new_conversation"),
        BACK("back"),
        GO_BACK("go_back"),
        BOT("bot"),
        TYPING("typing"),
        ATTACH("attach"),
        EMOJI("emoji"),
        IMAGE("image"),
        FILE("file"),
        FIELD_REQUIRED("field_required"),

        /** TalkBack, after a form field's name: "Ad, soyad, məcburi" (the screen shows "*"). */
        REQUIRED("required"),

        /** After an optional form field's label: "E-poçt (istəyə görə)"; a required one has nothing. */
        OPTIONAL("optional"),
        INVALID_EMAIL("invalid_email"),
        INVALID_PHONE("invalid_phone"),
        INVALID_NUMBER("invalid_number"),
        TOO_LONG("too_long"),
        CHOOSE_OPTION("choose_option"),
        FILE_TOO_LARGE("file_too_large"),

        // Push (CM-075): the Android notification channel's name.
        SUPPORT_MESSAGES("support_messages"),

        // Replies (DESIGN-PASS-3 F2): the long-press menu, and a quote whose message is gone.
        REPLY("reply"),
        COPY("copy"),
        QUOTE_DELETED("quote_deleted"),

        // H2: the capsule over the transcript's end while the user reads further up.
        NEW_MESSAGE("new_message"),

        // A rating (CSAT): TalkBack's names of the five faces and of a star, the comment field, the thanks.
        RATING_1("rating_1"),
        RATING_2("rating_2"),
        RATING_3("rating_3"),
        RATING_4("rating_4"),
        RATING_5("rating_5"),
        RATING_STARS("rating_stars"),
        RATING_COMMENT("rating_comment"),
        RATING_THANKS("rating_thanks"),

        // Voice messages (CM-130): the recorder and the player.
        VOICE_RECORD("voice_record"),
        VOICE_HOLD_TO_RECORD("voice_hold_to_record"),
        VOICE_SLIDE_TO_CANCEL("voice_slide_to_cancel"),
        VOICE_RECORDING("voice_recording"),
        VOICE_LOCKED("voice_locked"),
        VOICE_STOP("voice_stop"),
        VOICE_DELETE("voice_delete"),
        VOICE_MESSAGE("voice_message"),
        VOICE_PLAY("voice_play"),
        VOICE_PAUSE("voice_pause"),
        VOICE_SPEED("voice_speed"),
        VOICE_MIC_DENIED("voice_mic_denied"),
        VOICE_OPEN_SETTINGS("voice_open_settings"),
        VOICE_UNAVAILABLE("voice_unavailable"),
        VOICE_MAX_LENGTH("voice_max_length"),

        // SDK 1.0.7 (CM-341): deleting one's own message, the tab bar, Home's "see all", the questions (FAQ).
        DELETE("delete"),
        CANCEL("cancel"),
        DELETE_CONFIRM_TITLE("delete_confirm_title"),
        DELETE_CONFIRM_BODY("delete_confirm_body"),
        DELETE_CLOSED("delete_closed"),
        MESSAGE_DELETED("message_deleted"),
        TAB_HOME("tab_home"),
        TAB_MESSAGES("tab_messages"),
        TAB_NEWS("tab_news"),
        TAB_FAQ("tab_faq"),
        SEE_ALL("see_all"),
        FAQ_TITLE("faq_title"),
        FAQ_SEARCH("faq_search"),
        FAQ_EMPTY("faq_empty"),

        /** A FAQ search that finds nothing. */
        FAQ_NO_RESULTS("faq_no_results"),

        /** SDK 1.0.8: a voice message the server refused because the panel turned voice messages off. */
        VOICE_DISABLED("voice_disabled"),

        // SDK 1.0.8: sending where the user is. The sheet's row and the word under the user's own map, the sheet that
        // shows the place before it goes, what it says when there is none, the server's refusal, an operator's place.
        LOCATION_ROW("location_row"),
        LOCATION_TITLE("location_title"),
        LOCATION_FINDING("location_finding"),
        LOCATION_ACCURACY("location_accuracy"),
        LOCATION_ROUGH("location_rough"),
        LOCATION_AGAIN("location_again"),
        LOCATION_SEND("location_send"),
        LOCATION_DENIED("location_denied"),
        LOCATION_OFF("location_off"),
        LOCATION_FAILED("location_failed"),
        LOCATION_DISABLED("location_disabled"),
        LOCATION_MESSAGE("location_message"),
        LOCATION_ASK("location_ask"),
    }

    /** az, en or ru; anything else reads as az. */
    val language: String = (language ?: "az").lowercase(Locale.ROOT).take(2).takeIf { it in FALLBACKS } ?: "az"

    operator fun get(key: Key): String =
        overrides[key.wire]?.takeIf { it.isNotEmpty() } ?: FALLBACKS.getValue(language)[key] ?: key.wire

    /**
     * Home's first line: greeting_line1 with `{name}` (the user's name) and `{first_name}`, or
     * greeting_line1_anonymous when nobody with a name is logged in.
     */
    fun greeting(name: String?): String {
        val full = name?.trim()?.takeIf { it.isNotEmpty() } ?: return get(Key.GREETING_LINE1_ANONYMOUS)
        val first = full.split(Regex("\\s+")).first()
        return get(Key.GREETING_LINE1).replace("{name}", full).replace("{first_name}", first)
    }

    /** A text with one number in it ("%d dəq"). */
    fun format(key: Key, number: Int): String = get(key).replace("%d", number.toString())

    /** A text with one word in it ("Növbəti iş saatı: %@"; protocol/strings.json's placeholder). */
    fun format(key: Key, text: String): String = get(key).replace("%@", text)

    /** What a location is called: the user's own «Məkanım», an operator's place by its name, or «Məkan» (SDK 1.0.8). */
    fun place(location: MessageContent.Location, sender: Sender): String =
        if (sender.type == SenderType.USER) get(Key.LOCATION_ROW) else location.label ?: get(Key.LOCATION_MESSAGE)

    /**
     * TalkBack for a flow button: "Azərbaycan dili, 1-ci, cəmi 3". The button role is read by the system itself, in
     * the system's language, so the text does not say "Düymə" again.
     */
    fun buttonPosition(title: String, index: Int, count: Int): String = when (language) {
        "en" -> "$title, $index of $count"
        "ru" -> "$title, $index из $count"
        else -> "$title, $index-${azerbaijaniOrdinalSuffix(index)}, cəmi $count"
    }

    /** Month names as they stand before or after a day ("1 oktyabr", "1 октября", "October 1"). */
    val months: List<String> get() = MONTHS.getValue(language)

    companion object {
        /**
         * The texts the messenger shows with [config]: the language it speaks ([speaks]: the host's, the phone's, the
         * panel's default) and the panel's own texts when the config holds them in that language.
         */
        fun of(config: MessengerConfig?, host: String?): ClomniStrings {
            val language = config.speaks(host)
            return ClomniStrings(language, config?.strings(language).orEmpty())
        }

        /** The suffix follows the vowel of the number's last word: 1-ci, 3-cü, 6-cı, 9-cu, 10-cu, 40-cı. */
        fun azerbaijaniOrdinalSuffix(number: Int): String {
            val ones = listOf("", "ci", "ci", "cü", "cü", "ci", "cı", "ci", "ci", "cu")
            val tens = listOf("", "cu", "ci", "cu", "cı", "ci", "cı", "ci", "ci", "cı")
            val value = Math.abs(number) % 100
            return when {
                value % 10 != 0 -> ones[value % 10]
                value != 0 -> tens[value / 10]
                Math.abs(number) % 1000 == 0 -> "ci"
                else -> "cü"
            }
        }

        private val MONTHS = mapOf(
            "az" to listOf(
                "yanvar", "fevral", "mart", "aprel", "may", "iyun", "iyul", "avqust", "sentyabr", "oktyabr", "noyabr",
                "dekabr",
            ),
            "en" to listOf(
                "January", "February", "March", "April", "May", "June", "July", "August", "September", "October",
                "November", "December",
            ),
            "ru" to listOf(
                "января", "февраля", "марта", "апреля", "мая", "июня", "июля", "августа", "сентября", "октября",
                "ноября", "декабря",
            ),
        )

        val FALLBACKS: Map<String, Map<Key, String>> = mapOf(
            "az" to mapOf(
                Key.TODAY to "Bu gün", Key.YESTERDAY to "Dünən", Key.TOMORROW to "sabah", Key.SEND to "Göndər",
                Key.SEND_CARD_TITLE to "Bizə mesaj göndərin", Key.GREETING_LINE1 to "Salam, {first_name}", Key.GREETING_LINE1_ANONYMOUS to "Salam",
                Key.GREETING_LINE2 to "Necə kömək edə bilərik?", Key.RECENT_MESSAGE to "Ən son mesaj",
                Key.FOLLOW_US to "Bizi izləyin", Key.MESSAGES_TITLE to "Mesajlar", Key.NEWS_TITLE to "Xəbərlər", Key.PICK_MEDIA to "Şəkil və ya video", Key.PICK_CAMERA to "Kamera", Key.PICK_VIDEO to "Video çək", Key.PICK_FILE to "Fayl", Key.CAMERA_DENIED to "Kameraya icazə yoxdur", Key.REMOVE_ATTACHMENT to "Sil",
                Key.EMPTY_LIST to "Hələ söhbət yoxdur", Key.ERROR to "Nəsə səhv getdi", Key.LOADING to "Yüklənir",
                Key.RETRY to "Yenidən cəhd et", Key.OFFLINE to "İnternet yoxdur", Key.CONNECTED to "Qoşuldu",
                Key.NOW to "indi", Key.YOU to "Siz", Key.CLOSE to "Bağla", Key.UNREAD to "Oxunmamış",
                Key.UNREAD_MESSAGES to "Oxunmamış mesaj var", Key.MINUTES_SHORT to "%d dəq",
                Key.HOURS_SHORT to "%d saat", Key.DAYS_SHORT to "%d gün", Key.EMAIL to "E-poçt", Key.PHONE to "Telefon",
                Key.HEADER_SUBTITLE to "Adətən bir neçə dəqiqəyə cavab veririk", Key.ONLINE to "onlayn",
                Key.AWAY to "Hazırda iş saatı deyil", Key.AWAY_UNTIL to "Növbəti iş saatı: %@",
                Key.COMPOSER_PLACEHOLDER to "Mesaj yazın…", Key.CHOOSE_ABOVE to "Yuxarıdan birini seçin",
                Key.SENDING to "Göndərilir", Key.SENT to "Göndərildi", Key.READ to "Oxundu", Key.FAILED to "Göndərilmədi",
                Key.CLOSED to "Söhbət bağlanıb", Key.START_NEW_CONVERSATION to "Yeni söhbət başlat",
                Key.BACK to "← Geri", Key.GO_BACK to "Geri", Key.BOT to "Bot", Key.TYPING to "yazır",
                Key.ATTACH to "Fayl əlavə et", Key.EMOJI to "Emoji", Key.IMAGE to "Şəkil", Key.FILE to "Fayl",
                Key.FIELD_REQUIRED to "Bu sahəni doldurun", Key.REQUIRED to "məcburi", Key.INVALID_EMAIL to "E-poçt düzgün deyil",
                Key.INVALID_PHONE to "Telefon nömrəsi düzgün deyil", Key.INVALID_NUMBER to "Rəqəm yazın",
                Key.TOO_LONG to "Ən çox %d simvol", Key.CHOOSE_OPTION to "Variantlardan birini seçin",
                Key.FILE_TOO_LARGE to "Fayl çox böyükdür (maks. %d MB)", Key.SUPPORT_MESSAGES to "Dəstək mesajları",
                Key.REPLY to "Cavabla", Key.COPY to "Kopyala", Key.QUOTE_DELETED to "Mesaj silinib",
                Key.NEW_MESSAGE to "Yeni mesaj",
                Key.RATING_1 to "Çox pis", Key.RATING_2 to "Pis", Key.RATING_3 to "Orta", Key.RATING_4 to "Yaxşı",
                Key.RATING_5 to "Əla", Key.RATING_STARS to "%d ulduz", Key.RATING_COMMENT to "Şərh",
                Key.RATING_THANKS to "Rəyiniz üçün təşəkkür edirik",
                Key.OPTIONAL to "(istəyə görə)",
                Key.VOICE_RECORD to "Səsli mesaj yaz",
                Key.VOICE_HOLD_TO_RECORD to "Yazmaq üçün basıb saxlayın",
                Key.VOICE_SLIDE_TO_CANCEL to "Ləğv etmək üçün sürüşdürün",
                Key.VOICE_RECORDING to "Səs yazılır",
                Key.VOICE_LOCKED to "Yazma kilidləndi",
                Key.VOICE_STOP to "Dayandır",
                Key.VOICE_DELETE to "Sil",
                Key.VOICE_MESSAGE to "Səsli mesaj",
                Key.VOICE_PLAY to "Oynat",
                Key.VOICE_PAUSE to "Pauza",
                Key.VOICE_SPEED to "Sürət",
                Key.VOICE_MIC_DENIED to "Səsli mesaj üçün mikrofona icazə verin",
                Key.VOICE_OPEN_SETTINGS to "Ayarlara keç",
                Key.VOICE_UNAVAILABLE to "Səsi oynatmaq olmadı",
                Key.VOICE_MAX_LENGTH to "Ən çox %d dəqiqə",
                Key.DELETE to "Sil",
                Key.CANCEL to "Ləğv et",
                Key.DELETE_CONFIRM_TITLE to "Mesaj silinsin?",
                Key.DELETE_CONFIRM_BODY to "Mesaj hər kəs üçün silinəcək.",
                Key.DELETE_CLOSED to "Söhbət bağlanıb, mesaj silinmir.",
                Key.MESSAGE_DELETED to "Bu mesaj silindi",
                Key.TAB_HOME to "Əsas səhifə",
                Key.TAB_MESSAGES to "Söhbətlər",
                Key.TAB_NEWS to "Xəbərlər",
                Key.TAB_FAQ to "Suallar",
                Key.SEE_ALL to "Hamısı",
                Key.FAQ_TITLE to "Tez-tez verilən suallar",
                Key.FAQ_SEARCH to "Sual axtarın",
                Key.FAQ_EMPTY to "Hələ sual yoxdur",
                Key.FAQ_NO_RESULTS to "Heç nə tapılmadı",
                Key.VOICE_DISABLED to "Səsli mesaj göndərmək bu tətbiqdə bağlıdır",
                Key.LOCATION_ROW to "Məkanım",
                Key.LOCATION_TITLE to "Məkanınız",
                Key.LOCATION_FINDING to "Məkan müəyyən edilir…",
                Key.LOCATION_ACCURACY to "Dəqiqlik təxminən %d metr",
                Key.LOCATION_ROUGH to "Məkan təxminidir. Açıq yerdə yenidən yoxlayın.",
                Key.LOCATION_AGAIN to "Yenidən yoxla",
                Key.LOCATION_SEND to "Məkanı göndər",
                Key.LOCATION_DENIED to "Məkana icazə verilməyib. Telefonun ayarlarından icazə verin.",
                Key.LOCATION_OFF to "Telefonda məkan söndürülüb. Ayarlardan açın.",
                Key.LOCATION_FAILED to "Məkan müəyyən olunmadı. Yenidən yoxlayın.",
                Key.LOCATION_DISABLED to "Məkan göndərmək bu tətbiqdə bağlıdır",
                Key.LOCATION_MESSAGE to "Məkan",
                Key.LOCATION_ASK to "Məkanımı göndər",
            ),
            "en" to mapOf(
                Key.TODAY to "Today", Key.YESTERDAY to "Yesterday", Key.TOMORROW to "tomorrow", Key.SEND to "Send",
                Key.SEND_CARD_TITLE to "Send us a message", Key.GREETING_LINE1 to "Hi, {first_name}", Key.GREETING_LINE1_ANONYMOUS to "Hi",
                Key.GREETING_LINE2 to "How can we help?", Key.RECENT_MESSAGE to "Recent message",
                Key.FOLLOW_US to "Follow us", Key.MESSAGES_TITLE to "Messages", Key.NEWS_TITLE to "News", Key.PICK_MEDIA to "Photo or video", Key.PICK_CAMERA to "Camera", Key.PICK_VIDEO to "Record video", Key.PICK_FILE to "File", Key.CAMERA_DENIED to "No access to the camera", Key.REMOVE_ATTACHMENT to "Remove",
                Key.EMPTY_LIST to "No conversations yet", Key.ERROR to "Something went wrong", Key.LOADING to "Loading",
                Key.RETRY to "Try again",
                Key.OFFLINE to "No internet connection",
                Key.CONNECTED to "Connected",
                Key.NOW to "now", Key.YOU to "You", Key.CLOSE to "Close", Key.UNREAD to "Unread",
                Key.UNREAD_MESSAGES to "Unread messages", Key.MINUTES_SHORT to "%d min", Key.HOURS_SHORT to "%d h",
                Key.DAYS_SHORT to "%d d", Key.EMAIL to "Email", Key.PHONE to "Phone",
                Key.HEADER_SUBTITLE to "Typically replies in a few minutes", Key.ONLINE to "online",
                Key.AWAY to "Outside working hours", Key.AWAY_UNTIL to "Next working hours: %@",
                Key.COMPOSER_PLACEHOLDER to "Write a message…", Key.CHOOSE_ABOVE to "Choose an option above",
                Key.SENDING to "Sending", Key.SENT to "Sent", Key.READ to "Read", Key.FAILED to "Not sent",
                Key.CLOSED to "Conversation closed", Key.START_NEW_CONVERSATION to "Start a new conversation",
                Key.BACK to "← Back", Key.GO_BACK to "Back", Key.BOT to "Bot",
                Key.TYPING to "is typing", Key.ATTACH to "Attach a file", Key.EMOJI to "Emoji", Key.IMAGE to "Image",
                Key.FILE to "File", Key.FIELD_REQUIRED to "Fill in this field", Key.REQUIRED to "required",
                Key.INVALID_EMAIL to "Enter a valid email",
                Key.INVALID_PHONE to "Enter a valid phone number", Key.INVALID_NUMBER to "Enter a number",
                Key.TOO_LONG to "At most %d characters", Key.CHOOSE_OPTION to "Choose one of the options",
                Key.FILE_TOO_LARGE to "The file is too large (max %d MB)", Key.SUPPORT_MESSAGES to "Support messages",
                Key.REPLY to "Reply", Key.COPY to "Copy", Key.QUOTE_DELETED to "Message deleted",
                Key.NEW_MESSAGE to "New message",
                Key.RATING_1 to "Terrible", Key.RATING_2 to "Bad", Key.RATING_3 to "Okay", Key.RATING_4 to "Good",
                Key.RATING_5 to "Great", Key.RATING_STARS to "%d out of 5", Key.RATING_COMMENT to "Comment",
                Key.RATING_THANKS to "Thanks for your feedback",
                Key.OPTIONAL to "(optional)",
                Key.VOICE_RECORD to "Record a voice message",
                Key.VOICE_HOLD_TO_RECORD to "Hold to record",
                Key.VOICE_SLIDE_TO_CANCEL to "Slide to cancel",
                Key.VOICE_RECORDING to "Recording",
                Key.VOICE_LOCKED to "Recording locked",
                Key.VOICE_STOP to "Stop",
                Key.VOICE_DELETE to "Delete",
                Key.VOICE_MESSAGE to "Voice message",
                Key.VOICE_PLAY to "Play",
                Key.VOICE_PAUSE to "Pause",
                Key.VOICE_SPEED to "Speed",
                Key.VOICE_MIC_DENIED to "Allow microphone access to send voice messages",
                Key.VOICE_OPEN_SETTINGS to "Open Settings",
                Key.VOICE_UNAVAILABLE to "Couldn't play this audio",
                Key.VOICE_MAX_LENGTH to "Up to %d min",
                Key.DELETE to "Delete",
                Key.CANCEL to "Cancel",
                Key.DELETE_CONFIRM_TITLE to "Delete message?",
                Key.DELETE_CONFIRM_BODY to "The message will be deleted for everyone.",
                Key.DELETE_CLOSED to "The conversation is closed, the message cannot be deleted.",
                Key.MESSAGE_DELETED to "This message was deleted",
                Key.TAB_HOME to "Home",
                Key.TAB_MESSAGES to "Chats",
                Key.TAB_NEWS to "News",
                Key.TAB_FAQ to "FAQ",
                Key.SEE_ALL to "See all",
                Key.FAQ_TITLE to "Frequently asked questions",
                Key.FAQ_SEARCH to "Search questions",
                Key.FAQ_EMPTY to "No questions yet",
                Key.FAQ_NO_RESULTS to "Nothing found",
                Key.VOICE_DISABLED to "Voice messages are turned off in this app",
                Key.LOCATION_ROW to "My location",
                Key.LOCATION_TITLE to "Your location",
                Key.LOCATION_FINDING to "Finding your location…",
                Key.LOCATION_ACCURACY to "Accurate to about %d metres",
                Key.LOCATION_ROUGH to "The location is approximate. Try again outdoors.",
                Key.LOCATION_AGAIN to "Try again",
                Key.LOCATION_SEND to "Send location",
                Key.LOCATION_DENIED to "Location access is off for this app. Allow it in Settings.",
                Key.LOCATION_OFF to "Location is turned off on the phone. Turn it on in Settings.",
                Key.LOCATION_FAILED to "Your location was not found. Try again.",
                Key.LOCATION_DISABLED to "Sending a location is turned off in this app",
                Key.LOCATION_MESSAGE to "Location",
                Key.LOCATION_ASK to "Send my location",
            ),
            "ru" to mapOf(
                Key.TODAY to "Сегодня", Key.YESTERDAY to "Вчера", Key.TOMORROW to "завтра", Key.SEND to "Отправить",
                Key.SEND_CARD_TITLE to "Напишите нам", Key.GREETING_LINE1 to "Здравствуйте, {first_name}", Key.GREETING_LINE1_ANONYMOUS to "Здравствуйте",
                Key.GREETING_LINE2 to "Чем можем помочь?", Key.RECENT_MESSAGE to "Последнее сообщение",
                Key.FOLLOW_US to "Мы в соцсетях", Key.MESSAGES_TITLE to "Сообщения", Key.NEWS_TITLE to "Новости", Key.PICK_MEDIA to "Фото или видео", Key.PICK_CAMERA to "Камера", Key.PICK_VIDEO to "Снять видео", Key.PICK_FILE to "Файл", Key.CAMERA_DENIED to "Нет доступа к камере", Key.REMOVE_ATTACHMENT to "Удалить",
                Key.EMPTY_LIST to "Пока нет переписки", Key.ERROR to "Что-то пошло не так", Key.LOADING to "Загрузка",
                Key.RETRY to "Повторить", Key.OFFLINE to "Нет подключения к интернету", Key.CONNECTED to "Подключено",
                Key.NOW to "сейчас", Key.YOU to "Вы", Key.CLOSE to "Закрыть", Key.UNREAD to "Не прочитано",
                Key.UNREAD_MESSAGES to "Есть непрочитанные сообщения", Key.MINUTES_SHORT to "%d мин",
                Key.HOURS_SHORT to "%d ч", Key.DAYS_SHORT to "%d дн", Key.EMAIL to "Почта", Key.PHONE to "Телефон",
                Key.HEADER_SUBTITLE to "Обычно отвечаем в течение нескольких минут", Key.ONLINE to "в сети",
                Key.AWAY to "Сейчас нерабочее время", Key.AWAY_UNTIL to "Следующее рабочее время: %@",
                Key.COMPOSER_PLACEHOLDER to "Напишите сообщение…", Key.CHOOSE_ABOVE to "Выберите вариант выше",
                Key.SENDING to "Отправляется", Key.SENT to "Отправлено", Key.READ to "Прочитано",
                Key.FAILED to "Не отправлено", Key.CLOSED to "Диалог закрыт",
                Key.START_NEW_CONVERSATION to "Начать новый диалог", Key.BACK to "← Назад", Key.GO_BACK to "Назад",
                Key.BOT to "Бот", Key.TYPING to "печатает", Key.ATTACH to "Прикрепить файл",
                Key.EMOJI to "Эмодзи", Key.IMAGE to "Изображение", Key.FILE to "Файл",
                Key.FIELD_REQUIRED to "Заполните это поле", Key.REQUIRED to "обязательно", Key.INVALID_EMAIL to "Неверный email",
                Key.INVALID_PHONE to "Неверный номер телефона", Key.INVALID_NUMBER to "Введите число",
                Key.TOO_LONG to "Не больше %d символов", Key.CHOOSE_OPTION to "Выберите вариант",
                Key.FILE_TOO_LARGE to "Файл слишком большой (макс. %d МБ)", Key.SUPPORT_MESSAGES to "Сообщения поддержки",
                Key.REPLY to "Ответить", Key.COPY to "Копировать", Key.QUOTE_DELETED to "Сообщение удалено",
                Key.NEW_MESSAGE to "Новое сообщение",
                Key.RATING_1 to "Очень плохо", Key.RATING_2 to "Плохо", Key.RATING_3 to "Нормально", Key.RATING_4 to "Хорошо",
                Key.RATING_5 to "Отлично", Key.RATING_STARS to "%d из 5", Key.RATING_COMMENT to "Комментарий",
                Key.RATING_THANKS to "Спасибо за отзыв",
                Key.OPTIONAL to "(необязательно)",
                Key.VOICE_RECORD to "Записать голосовое сообщение",
                Key.VOICE_HOLD_TO_RECORD to "Удерживайте для записи",
                Key.VOICE_SLIDE_TO_CANCEL to "Проведите для отмены",
                Key.VOICE_RECORDING to "Идёт запись",
                Key.VOICE_LOCKED to "Запись закреплена",
                Key.VOICE_STOP to "Остановить",
                Key.VOICE_DELETE to "Удалить",
                Key.VOICE_MESSAGE to "Голосовое сообщение",
                Key.VOICE_PLAY to "Воспроизвести",
                Key.VOICE_PAUSE to "Пауза",
                Key.VOICE_SPEED to "Скорость",
                Key.VOICE_MIC_DENIED to "Разрешите доступ к микрофону, чтобы отправлять голосовые сообщения",
                Key.VOICE_OPEN_SETTINGS to "Открыть настройки",
                Key.VOICE_UNAVAILABLE to "Не удалось воспроизвести",
                Key.VOICE_MAX_LENGTH to "Не больше %d мин",
                Key.DELETE to "Удалить",
                Key.CANCEL to "Отмена",
                Key.DELETE_CONFIRM_TITLE to "Удалить сообщение?",
                Key.DELETE_CONFIRM_BODY to "Сообщение будет удалено для всех.",
                Key.DELETE_CLOSED to "Диалог закрыт, сообщение нельзя удалить.",
                Key.MESSAGE_DELETED to "Сообщение удалено",
                Key.TAB_HOME to "Главная",
                Key.TAB_MESSAGES to "Чаты",
                Key.TAB_NEWS to "Новости",
                Key.TAB_FAQ to "Вопросы",
                Key.SEE_ALL to "Все",
                Key.FAQ_TITLE to "Частые вопросы",
                Key.FAQ_SEARCH to "Поиск по вопросам",
                Key.FAQ_EMPTY to "Пока нет вопросов",
                Key.FAQ_NO_RESULTS to "Ничего не найдено",
                Key.VOICE_DISABLED to "Голосовые сообщения в этом приложении отключены",
                Key.LOCATION_ROW to "Моё местоположение",
                Key.LOCATION_TITLE to "Ваше местоположение",
                Key.LOCATION_FINDING to "Определяем местоположение…",
                Key.LOCATION_ACCURACY to "Точность примерно %d м",
                Key.LOCATION_ROUGH to "Местоположение приблизительное. Попробуйте ещё раз на улице.",
                Key.LOCATION_AGAIN to "Проверить ещё раз",
                Key.LOCATION_SEND to "Отправить местоположение",
                Key.LOCATION_DENIED to "Нет доступа к местоположению. Разрешите его в настройках.",
                Key.LOCATION_OFF to "Геолокация на телефоне выключена. Включите её в настройках.",
                Key.LOCATION_FAILED to "Не удалось определить местоположение. Попробуйте ещё раз.",
                Key.LOCATION_DISABLED to "Отправка местоположения в этом приложении отключена",
                Key.LOCATION_MESSAGE to "Местоположение",
                Key.LOCATION_ASK to "Отправить моё местоположение",
            ),
        )
    }
}
