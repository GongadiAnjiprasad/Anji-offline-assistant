"""Mitra local desktop assistant; optional Windows offline voice mode."""
import argparse
import time

from anji_core.assistant import MitraAssistant
from anji_core.windows_voice import WindowsSpeech, WindowsSpeechUnavailable


def _reply(assistant: MitraAssistant, text: str, speech: WindowsSpeech | None = None) -> bool:
    result = assistant.handle(text)
    print(f"Mitra> {result.response}")
    if speech is not None and assistant.speech_enabled:
        try:
            speech.speak(result.response)
        except WindowsSpeechUnavailable as exc:
            print(f"[Speech output unavailable: {exc}]")
    return text.strip().lower() in {"exit", "quit", "stop listening", "stop hands free"}


def main() -> None:
    parser = argparse.ArgumentParser(description="Mitra local-first desktop assistant")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--voice", action="store_true", help="one-shot offline Windows speech input/output")
    mode.add_argument("--hands-free", action="store_true", help="listen locally for 'Hey Mitra', then capture one command")
    args = parser.parse_args()

    assistant = MitraAssistant()
    print("Mitra — local mode (type 'exit' to quit; use mode normal|fast|focus|driving|learning|silent)")
    print("Your saved notes stay in your local user profile.")

    if args.voice or args.hands_free:
        try:
            speech = WindowsSpeech()
        except WindowsSpeechUnavailable as exc:
            parser.error(str(exc))
        if args.voice:
            print("Speak after the prompt. Press Ctrl+C to stop.")
            try:
                heard = speech.listen_once()
                if heard:
                    print(f"You> {heard}")
                    _reply(assistant, heard, speech)
                else:
                    print("Mitra> I didn't hear speech. Check the installed Windows speech language and microphone.")
            except (KeyboardInterrupt, EOFError):
                pass
            except WindowsSpeechUnavailable as exc:
                print(f"Mitra> Offline voice unavailable: {exc}")
            return

        print("Hands-free mode: say 'Hey Mitra'. Say 'stop listening' to exit.")
        try:
            while True:
                wake = speech.listen_once(timeout_seconds=3.0)
                if "hey mitra" not in wake.casefold():
                    continue
                print("Mitra> Yes, Anji? I'm listening.")
                speech.speak("Yes, Anji? I'm listening.")
                command = speech.listen_once(timeout_seconds=12.0)
                if not command:
                    speech.speak("I didn't catch that. Say Hey Mitra to try again.")
                    continue
                print(f"You> {command}")
                if _reply(assistant, command, speech):
                    break
        except (KeyboardInterrupt, EOFError):
            print()
        except WindowsSpeechUnavailable as exc:
            print(f"Mitra> Offline voice unavailable: {exc}")
        return

    while True:
        try:
            value = input("Anji> ")
        except (EOFError, KeyboardInterrupt):
            print()
            break
        if _reply(assistant, value):
            break


if __name__ == "__main__":
    main()
