"""Situation-aware, respectful conversation policy for Mitra's offline fallback.

This is deliberately conservative: it reacts to explicit language cues and never
pretends to infer a person's internal state with certainty.
"""
import re


def conversational_reply(text: str, user_name: str = "Anji") -> tuple[str, str] | None:
    value = " ".join(text.strip().split())
    if not value:
        return None
    lower = value.casefold()

    distress = re.search(
        r"\b(stressed|upset|sad|depressed|anxious|worried|tired|exhausted|frustrated|"
        r"bad day|not okay|not ok|need help)\b|"
        r"(బాధగా|అలసిపోయా|టెన్షన్|కష్టంగా|బాగోలేదు)",
        lower,
    )
    if distress:
        if re.search(r"\b(tired|exhausted)\b|అలసిపోయా", lower):
            return "supportive", f"Sounds like you may be worn out, {user_name}. Want to take it easy for a moment?"
        return "supportive", f"I'm here with you, {user_name}. Tell me what happened; we can take it one step at a time."

    explicit_play = re.search(
        r"\b(tease me|roast me lightly|make me laugh|joke with me|just kidding|kidding)\b|"
        r"(ఆటపట్టించు|సరదాగా మాట్లాడు|నవ్వించు)|"
        r"(😂|🤣)",
        lower,
    )
    if explicit_play:
        return "playful", f"అయ్యో {user_name}, సరదా mode ON అంటావా! సరే, కానీ overactionకి extra charge ఉంటుంది 😄"

    greeting = re.fullmatch(
        r"(hi|hello|hey|hii+|namaste|నమస్తే|హాయ్|హలో|ఏమిటి మిత్రమా)[!. ]*",
        lower,
    )
    if greeting:
        return "friendly_greeting", f"Hey {user_name}! Cheppu, em sangathulu?"

    return None
