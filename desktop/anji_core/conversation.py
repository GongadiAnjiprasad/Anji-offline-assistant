"""Situation-aware, respectful conversation policy for Mitra's offline fallback.

This deterministic layer handles clear cues and short follow-ups. Rich open-ended
conversation still depends on an imported local language model; it never claims to
read a user's mood with certainty.
"""
import re


_DISTRESS = re.compile(
    r"\b(stressed|upset|sad|depressed|anxious|worried|tired|exhausted|frustrated|"
    r"bad day|not okay|not ok|need help)\b|"
    r"(బాధగా|అలసిపోయా|టెన్షన్|కష్టంగా|బాగోలేదు|బాధగా ఉంది|నాకు టెన్షన్|నాకు బాధగా|ఆందోళనగా|badha ga|baadhaga|tension ga undi|naaku tension|baagoledu|kastanga undi|ibbandiga undi|alisipoya|alasipoya|chala tired)",
    re.I,
)
_TIRED = re.compile(r"\b(tired|exhausted)\b|అలసిపోయా|అలసిపోయాను|alisipoya|alasipoya|chala tired", re.I)
_PLAY_REQUEST = re.compile(
    r"\b(tease me|roast me lightly|make me laugh|joke with me)\b|"
    r"(ఆటపట్టించు|సరదాగా మాట్లాడు|నవ్వించు|ఆట పట్టించు|aatapattinchu|saradaga matladu|navvinchu|navvu teppinchu)",
    re.I,
)
_PLAYFUL_CUE = re.compile(r"\b(that was funny|haha|lol|good one)\b|😄|😆|🤣", re.I)
_CONTINUE = re.compile(r"^(inka cheppu|ఇంకా చెప్పు|continue|go on|tell me more)[!. ]*$", re.I)
_GREETING = re.compile(
    r"(hi|hello|hey|hii+|namaste|నమస్తే|హాయ్|హలో|ఏమిటి మిత్రమా)[!. ]*",
    re.I,
)


def conversational_reply(
    text: str,
    user_name: str = "Anji",
    previous_intent: str | None = None,
) -> tuple[str, str] | None:
    value = " ".join(text.strip().split())
    if not value:
        return None

    # Safety/emotional cues outrank laughter or playful language in the same turn.
    if _DISTRESS.search(value):
        if _TIRED.search(value):
            return "supportive", f"{user_name}, sounds like you may be worn out. Let's take it easy for a moment."
        return "supportive", f"I'm here with you, {user_name}. Tell me what happened; we can take it one step at a time."

    if _PLAY_REQUEST.search(value):
        return "playful", f"అయ్యో {user_name}, సరదా mode ON అంటావా! సరే, కానీ overactionకి extra charge ఉంటుంది 😄"

    if _CONTINUE.fullmatch(value):
        if previous_intent == "playful":
            return "playful", f"ఇంకా కావాలా {user_name}? నీకు నవ్వు తెప్పించడం easy… కానీ ఆపమంటే మాత్రం వెంటనే ఆపేస్తా 😄"
        if previous_intent == "supportive":
            return "supportive", f"చెప్పు {user_name}, నేను వింటున్నాను. తొందరేమీ లేదు."
        return None

    if _PLAYFUL_CUE.search(value):
        return "friendly", f"హా హా, బాగుంది {user_name}! ఇలాగే సరదాగా మాట్లాడుకుందాం 😄"

    if _GREETING.fullmatch(value):
        return "friendly_greeting", f"Hey {user_name}! Cheppu, em sangathulu?"

    return None
