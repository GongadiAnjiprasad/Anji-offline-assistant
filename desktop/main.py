"""Minimal desktop smoke-test shell for the shared offline core."""
from anji_core.commands import handle_text

def main() -> None:
    print("Anji Offline Assistant — local text mode (type 'exit' to quit)")
    while True:
        try:
            value = input("You> ")
        except (EOFError, KeyboardInterrupt):
            print()
            break
        if value.strip().lower() in {"exit", "quit"}:
            break
        result = handle_text(value)
        print(f"Assistant> {result.response}")

if __name__ == "__main__":
    main()
