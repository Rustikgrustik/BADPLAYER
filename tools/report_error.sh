#!/usr/bin/env bash
# Использование: tail -n 120 build.log | ./tools/report_error.sh "что делали"
set -euo pipefail

OUT="ERROR_REPORT.md"
DESC="${1:-без описания}"
LOG="$(cat)"

{
  echo "# Отчёт об ошибке"
  echo "Дата: $(date '+%Y-%m-%d %H:%M')"
  echo "Что делали: $DESC"
  echo
  echo '```'
  echo "$LOG"
  echo '```'
  echo
  echo "Вопрос: найди первую ошибку, её причину и предложи, что изменить. Ничего не выдумывай."
} > "$OUT"

echo "Отчёт сохранён в $OUT"

# Если телефон подключён по adb, кладём отчёт в Загрузки
if command -v adb >/dev/null 2>&1 && adb get-state >/dev/null 2>&1; then
  adb push "$OUT" /sdcard/Download/ERROR_REPORT.md >/dev/null && \
    echo "Отправлено на телефон: Download/ERROR_REPORT.md"
fi
