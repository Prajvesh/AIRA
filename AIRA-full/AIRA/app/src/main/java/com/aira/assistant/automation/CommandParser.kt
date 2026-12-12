package com.aira.assistant.automation

/**
 * Rule-based command recognition for English, Telugu and Hindi.
 * Returns null when the text is not a phone command, so it goes to the AI instead.
 * Pure Kotlin (no Android classes) so it can be unit-tested on a normal JVM.
 */
object CommandParser {

    private val I = RegexOption.IGNORE_CASE

    fun parse(raw: String): Command? {
        val s = raw.trim()
            .replace('’', '\'')
            .replace("a.m.", "am", ignoreCase = true)
            .replace("p.m.", "pm", ignoreCase = true)
            .trimEnd('.', '!', '?', '।', ' ')
        if (s.isEmpty()) return null
        val lc = s.lowercase()

        parseRemember(s)?.let { return it }
        parseFlashlight(lc)?.let { return it }
        parseMedia(s)?.let { return it }
        parseDateTime(lc)?.let { return it }
        parseReminder(s)?.let { return it }
        parseNavigate(s)?.let { return it }
        parseWhatsApp(s)?.let { return it }
        parseCall(s)?.let { return it }
        parseOpen(lc)?.let { return it }
        return null
    }

    // ---- remember --------------------------------------------------------

    private val rememberPatterns = listOf(
        Regex("""^(?:please )?remember (?:that )?(.+)$""", I),
        Regex("""^(?:याद रखो|याद रखना|याद रखिए) (.+)$"""),
        Regex("""^(.+?) (?:याद रखो|याद रखना|याद रखिए)$"""),
        Regex("""^(.+?) (?:గుర్తుంచుకో|గుర్తుపెట్టుకో|గుర్తుంచుకోండి)$""")
    )

    private fun parseRemember(s: String): Command? =
        first(rememberPatterns, s)?.let { Command.Remember(it) }

    // ---- flashlight ------------------------------------------------------

    private val torchWords = listOf(
        "flashlight", "flash light", "torch",
        "టార్చ్", "ఫ్లాష్‌లైట్", "ఫ్లాష్లైట్",
        "फ्लैशलाइट", "फ़्लैशलाइट", "टॉर्च", "टार्च"
    )
    private val offWords = listOf("off", "ఆఫ్", "बंद", "बन्द", "band")

    private fun parseFlashlight(lc: String): Command? {
        if (torchWords.none { lc.contains(it) }) return null
        val off = offWords.any { lc.contains(it) }
        return Command.Flashlight(on = !off)
    }

    // ---- media -----------------------------------------------------------

    private val pausePattern = Regex("""^(?:pause|stop)(?: the)?(?: (?:music|song|media|video|playback))?$""", I)
    private val playPattern = Regex("""^(?:play|resume)(?: the)?(?: (?:music|song|media|video|playback))?$""", I)
    private val nextPattern = Regex("""^(?:next|skip)(?: (?:song|track|music))?$""", I)
    private val prevPattern = Regex("""^(?:previous|last) (?:song|track)$|^previous$""", I)

    private fun parseMedia(s: String): Command? = when {
        pausePattern.matches(s) -> Command.Media(MediaAction.Pause)
        playPattern.matches(s) -> Command.Media(MediaAction.Play)
        nextPattern.matches(s) -> Command.Media(MediaAction.Next)
        prevPattern.matches(s) -> Command.Media(MediaAction.Previous)
        else -> null
    }

    // ---- date and time ---------------------------------------------------

    private val dateTimePattern = Regex(
        """\b(?:what(?:'s|s| is) the time|what time is it|current time|time now|tell me the time|time please|""" +
            """what(?:'s|s| is)(?: the)? (?:date|day)|today'?s date|date today|what day is it)\b""", I
    )
    private val dateTimeWords = listOf(
        "ఎన్ని గంటలు", "టైమ్ ఎంత", "సమయం ఎంత", "తేదీ ఎంత", "ఈ రోజు తేదీ",
        "कितने बजे", "टाइम क्या", "समय क्या", "आज की तारीख", "आज कौन सा दिन"
    )

    private fun parseDateTime(lc: String): Command? =
        if (dateTimePattern.containsMatchIn(lc) || dateTimeWords.any { lc.contains(it) }) Command.DateTime else null

    // ---- reminders, timers, alarms ---------------------------------------

    private val remindIn = Regex("""^remind me (?:to )?(.+?) in (\d+) (second|sec|minute|min|hour|hr)s?$""", I)
    private val timer = Regex("""^(?:set )?(?:a |an )?timer (?:for )?(\d+) (second|sec|minute|min|hour|hr)s?$""", I)
    private val alarm = Regex("""^(?:set )?(?:a |an )?alarm (?:for|at) (\d{1,2})(?::(\d{2}))? ?(am|pm)?$""", I)
    private val remindAt = Regex("""^remind me (?:to )?(.+?) at (\d{1,2})(?::(\d{2}))? ?(am|pm)?$""", I)

    private fun unitSeconds(u: String) = when (u.lowercase()) {
        "second", "sec" -> 1
        "minute", "min" -> 60
        else -> 3600
    }

    private fun parseReminder(s: String): Command? {
        remindIn.matchEntire(s)?.let {
            val n = it.groupValues[2].toIntOrNull() ?: return null
            return Command.Timer(n * unitSeconds(it.groupValues[3]), it.groupValues[1])
        }
        timer.matchEntire(s)?.let {
            val n = it.groupValues[1].toIntOrNull() ?: return null
            return Command.Timer(n * unitSeconds(it.groupValues[2]), "AIRA timer")
        }
        alarm.matchEntire(s)?.let { return buildAlarm(it, 1, 2, 3, "AIRA alarm") }
        remindAt.matchEntire(s)?.let { return buildAlarm(it, 2, 3, 4, it.groupValues[1]) }
        return null
    }

    private fun buildAlarm(m: MatchResult, hIdx: Int, minIdx: Int, apIdx: Int, label: String): Command? {
        var h = m.groupValues[hIdx].toIntOrNull() ?: return null
        val min = m.groupValues[minIdx].ifEmpty { "0" }.toIntOrNull() ?: return null
        val ap = m.groupValues[apIdx].lowercase()
        if (min !in 0..59) return null
        if (ap.isNotEmpty()) {
            if (h !in 1..12) return null
            h = h % 12 + if (ap == "pm") 12 else 0
        } else if (h !in 0..23) return null
        return Command.Alarm(h, min, label)
    }

    // ---- navigation ------------------------------------------------------

    private val navPattern = Regex(
        """^(?:navigate(?: me)?(?: to)?|(?:get )?directions? to|take me to|drive to) (.+)$""", I
    )

    private fun parseNavigate(s: String): Command? =
        navPattern.matchEntire(s)?.let { Command.Navigate(it.groupValues[1].trim()) }

    // ---- WhatsApp message ------------------------------------------------

    private val waWithBody = listOf(
        Regex("""^(?:send|prepare|write)(?: a)?(?: whatsapp)? message to (.+?) (?:saying|that says|that|with) (.+)$""", I),
        Regex("""^whatsapp (.+?) (?:saying|that says) (.+)$""", I),
        Regex("""^message (.+?) (?:saying|that says) (.+)$""", I)
    )
    private val waNoBody = listOf(
        Regex("""^(?:send|prepare|write)(?: a)?(?: whatsapp)? message to (.+)$""", I),
        Regex("""^(?:send|prepare)(?: a)? whatsapp to (.+)$""", I)
    )

    private fun parseWhatsApp(s: String): Command? {
        for (p in waWithBody) p.matchEntire(s)?.let {
            return Command.WhatsAppMessage(it.groupValues[1].trim(), it.groupValues[2].trim())
        }
        first(waNoBody, s)?.let { return Command.WhatsAppMessage(it.trim(), null) }
        return null
    }

    // ---- call ------------------------------------------------------------

    private val callPatterns = listOf(
        Regex("""^(?:call|dial|phone|ring) (.+)$""", I),
        Regex("""^(.+?) (?:को )?(?:कॉल|फोन|फ़ोन) (?:करो|कर दो|करें|कीजिए|लगाओ)$"""),
        Regex("""^(.+?) ?కి (?:కాల్|ఫోన్) (?:చేయి|చెయ్యి|చేయండి)$""")
    )

    private fun parseCall(s: String): Command? =
        first(callPatterns, s)?.let { Command.Call(it.trim()) }

    // ---- open app --------------------------------------------------------

    private val englishOpen = Regex("""\b(?:open|launch|start)\b""")
    private val indicOpen = listOf("ఓపెన్", "తెరువు", "తెరవండి", "తెరవు", "खोलो", "खोलिए", "खोल")

    private val appWords: List<Pair<List<String>, Command>> = listOf(
        listOf("whatsapp", "whats app", "వాట్సాప్", "వాట్సప్", "व्हाट्सएप", "व्हाट्सऐप", "वॉट्सऐप", "वाट्सएप")
            to Command.OpenApp(AppTarget.WhatsApp),
        listOf("youtube", "you tube", "యూట్యూబ్", "यूट्यूब")
            to Command.OpenApp(AppTarget.YouTube),
        listOf("instagram", "insta gram", "ఇన్‌స్టాగ్రామ్", "ఇన్స్టాగ్రామ్", "इंस्टाग्राम")
            to Command.OpenApp(AppTarget.Instagram),
        listOf("settings", "సెట్టింగ్స్", "సెట్టింగ్‌లు", "सेटिंग्स", "सेटिंग")
            to Command.OpenSettings,
        listOf("camera", "కెమెరా", "कैमरा")
            to Command.OpenCamera,
        listOf("phone", "dialer", "ఫోన్", "फोन", "फ़ोन")
            to Command.OpenPhone
    )

    private fun parseOpen(lc: String): Command? {
        val hasOpen = englishOpen.containsMatchIn(lc) || indicOpen.any { lc.contains(it) }
        if (!hasOpen) return null
        return appWords.firstOrNull { (words, _) -> words.any { lc.contains(it) } }?.second
    }

    // ---- helper ----------------------------------------------------------

    private fun first(patterns: List<Regex>, s: String): String? {
        for (p in patterns) {
            val m = p.matchEntire(s) ?: continue
            return m.groupValues[1]
        }
        return null
    }
}
