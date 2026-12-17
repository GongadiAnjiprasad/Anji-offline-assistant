"""Mitra local text shell for Windows and other desktop platforms."""
from anji_core.assistant import MitraAssistant


def main() -> None:
    assistant = MitraAssistant()
    print("Mitra — local text mode (type 'exit' to quit)")
    print("Your saved notes stay in your local user profile.")
    while True:
        try:
            value = input("Anji> ")
        except (EOFError, KeyboardInterrupt):
            print()
            break
        if value.strip().lower() in {"exit", "quit"}:
            break
        result = assistant.handle(value)
        print(f"Mitra> {result.response}")


if __name__ == "__main__":
    main()
