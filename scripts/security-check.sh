#!/usr/bin/env bash
# Проверка безопасности MedAnalytics одной командой из корня клона Git:
#   chmod +x scripts/security-check.sh
#   ./scripts/security-check.sh 2>&1 | tee docs/security/security-check.txt

set -euo pipefail

echo "=== 1. Проверка окружения ==="
if [ ! -d ".git" ]; then
  echo "ОШИБКА: запускайте скрипт из корня клона Git (должна быть папка .git), иначе Gitleaks проверит 0 коммитов."
  exit 1
fi

BACKEND_IMAGE="${BACKEND_IMAGE:-medanalytics-back-backend:latest}"

echo "=== 2. Подъём системы в Docker Compose ==="
docker compose up -d --wait db backend

echo "=== 3. Автотесты доступа (Newman / Postman) ==="
docker compose --profile test run --rm access-tests

echo "=== 4. Сканирование Docker-образа сервера (Trivy: CRITICAL, HIGH) ==="
docker run --rm \
  -v /var/run/docker.sock:/var/run/docker.sock \
  aquasec/trivy image \
  --severity CRITICAL,HIGH \
  --exit-code 1 \
  "$BACKEND_IMAGE"

echo "=== 5. Сканирование секретов в истории Git (Gitleaks) ==="
docker run --rm \
  -v "$PWD":/repo \
  zricethezav/gitleaks detect \
  --source /repo \
  --verbose \
  --exit-code 1

echo "=== Готово: критичных/высоких проблем и падений тестов не обнаружено ==="
