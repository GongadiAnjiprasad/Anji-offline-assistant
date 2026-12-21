package com.anji.offlineassistant

/**
 * Small deterministic conversation fallback shared in intent with the desktop policy.
 * It handles clear emotional/playful cues only; open-ended conversation remains the
 * responsibility of an imported local language model.
 */
data class ConversationReply(val intent: String, val text: String)

object ConversationPolicy {
    private val distress = Regex(
        """\b(stressed|upset|sad|depressed|anxious|worried|tired|exhausted|frustrated|bad day|not okay|not ok|need help)\b|బాధగా|అలసిపోయా|టెన్షన్|కష్టంగా|బాగోలేదు|బాధగా ఉంది|నాకు టెన్షన్|ఆందోళనగా|badha ga|baadhaga|tension ga undi|naaku tension|baagoledu|kastanga undi|ibbandiga undi|alisipoya|alasipoya|chala tired""",
        RegexOption.IGNORE_CASE
    )
    private val tired = Regex("""\b(tired|exhausted)\b|అలసిపోయా|అలసిపోయాను|alisipoya|alasipoya|chala tired""", RegexOption.IGNORE_CASE)
    private val playfulRequest = Regex(
        """\b(tease me|roast me lightly|make me laugh|joke with me)\b|ఆటపట్టించు|సరదాగా మాట్లాడు|నవ్వించు|ఆట పట్టించు|aatapattinchu|saradaga matladu|navvinchu|navvu teppinchu""",
        RegexOption.IGNORE_CASE
    )
    private val playfulCue = Regex("""\b(that was funny|haha|lol|good one)\b|😄|😆|🤣""", RegexOption.IGNORE_CASE)
    private val continueCue = Regex("""^(inka cheppu|ఇంకా చెప్పు|continue|go on|tell me more)[!. ]*$""", RegexOption.IGNORE_CASE)
    private val greeting = Regex("""^(hi|hello|hey|hii+|namaste|నమస్తే|హాయ్|హలో)[!. ]*$""", RegexOption.IGNORE_CASE)

    fun reply(raw: String, previousIntent: String?, userName: String = "Anji", recentContext: List<String> = emptyList()): ConversationReply? {
        val value = raw.trim().replace(Regex("\\s+"), " ")
        if (value.isEmpty()) return null

        // Emotional distress always wins over laughter or a playful cue in the same message.
        if (distress.containsMatchIn(value)) {
            return if (tired.containsMatchIn(value)) {
                ConversationReply("supportive", "$userName, sounds like you may be worn out. Let's take it easy for a moment.")
            } else {
                ConversationReply("supportive", "I'm here with you, $userName. Tell me what happened; we can take it one step at a time.")
            }
        }
        if (playfulRequest.containsMatchIn(value)) {
            return ConversationReply("playful", "అయ్యో $userName, సరదా mode ON అంటావా! సరే, కానీ overactionకి extra charge ఉంటుంది 😄")
        }
        if (continueCue.matches(value)) {
            return when (previousIntent) {
                "playful" -> ConversationReply("playful", "ఇంకా కావాలా $userName? నవ్వుకి ఇంకో round ఇస్తా… ఆపమంటే వెంటనే ఆపేస్తా 😄")
                "supportive" -> ConversationReply("supportive", "చెప్పు $userName, నేను వింటున్నాను. తొందరేమీ లేదు.")
                else -> null
            }
        }
        if (playfulCue.containsMatchIn(value)) {
            return ConversationReply("friendly", "హా హా, బాగుంది $userName! ఇలాగే సరదాగా మాట్లాడుకుందాం 😄")
        }
        if (greeting.matches(value)) {
            return ConversationReply("friendly_greeting", "Hey $userName! Cheppu, em sangathulu?")
        }
        return null
    }
}
