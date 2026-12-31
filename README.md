# Cassidy Budget App

**Monthly budget you can edit, redo, and export to PDF or Word — with
smart offline help and AI help included, no key needed.**

Presupuesto mensual editable que puedes rehacer y exportar a PDF o Word,
con ayuda inteligente sin internet y ayuda con IA incluida.

Built by [DeWitt Digital & Creative Services](https://github.com/dewittinfl1-create).
Free on GitHub; $4.99 on Gumroad/itch; free in Cassidy Home.

## Features

- Monthly budget form: income, bills, food, transport, insurance, debt, fun
- Live summary: income, expenses, left over, 50/30/20 guide, over-spending warning
- Save many budgets, reopen and redo any of them anytime
- Export PDF or Word (.docx), or share the PDF
- AI help included — no key or account needed; just tap AI help and type your question
- Smart offline tips; Ask Cassidy button
- Advanced settings (optional): use your own free Gemini key, with plain
  step-by-step instructions in the app for where to find it in Google AI
  Studio, how to copy, paste, save, test, and remove it
- English / Spanish with one tap

## Privacy

No ads. Very minimal battery drain — the app only works while you have it
open. Internet is only for AI help. Typing, editing, saving and exporting
work fully offline, and your budget numbers stay on your phone. If you tap
AI help, it connects only then and only the help text you type in that box
leaves your phone. Included AI help is free with daily limits; if the free
limit is used up, smart offline tips still work. Advanced own-key use is
optional: your key stays only on your phone, never share it with anyone.

Educational budgeting tool only — not financial advice.

## Requirements

- Android 12 (API 31) or newer.
- Package `com.dewitt.cassidybudget`, version 1.1.1 (versionCode 3).
- Release APK SHA-256:
  `eabfbba6ad0181b79397585bf7991dc5959bbaf17f158154216e38474048d4cc`

## Building

Framework-only Java — no Gradle, no AndroidX, no third-party dependencies.
`manual-build/build.sh` builds and signs with your own keystore supplied
through environment variables (`ANDROID_SDK`, `KS_FILE`, `KS_PASS`,
`KS_ALIAS`).

## Support

Questions: dewitt3089@hotmail.com — or open an issue in this repository.
Never post passwords, payment or private info.

## License

Apache License 2.0 — see [LICENSE](LICENSE).
