#!/usr/bin/env bash
# Một nguồn duy nhất cho mọi kiểm tra; máy bạn, hook và CI cùng gọi file này.
# Dùng: scripts/check.sh [install|quick|full]   (mặc định: full)
# Tự nhận Node (npm/pnpm/yarn/bun), Maven, Gradle. Dự án khác: thêm lệnh vào cuối file.
set -euo pipefail
cd "$(dirname "$0")/.."

mode="${1:-full}"
case "$mode" in install|quick|full) ;; *) echo "Dùng: $0 [install|quick|full]" >&2; exit 64 ;; esac
ran=0
run() { echo "==> $*"; ran=1; "$@"; }

# --- Node ---
if [ -f package.json ]; then
  pm="$(node -p '(require("./package.json").packageManager || "").split("@")[0]')"
  if [ -z "$pm" ]; then
    if [ -f bun.lock ] || [ -f bun.lockb ]; then pm=bun
    elif [ -f pnpm-lock.yaml ]; then pm=pnpm
    elif [ -f yarn.lock ]; then pm=yarn
    else pm=npm; fi
  fi
  # Có script này và không phải mẫu "no test specified" của npm init
  has() { S="$1" node -e 'const s=(require("./package.json").scripts||{})[process.env.S];process.exit(s&&!s.includes("no test specified")?0:1)'; }
  script() { if has "$1"; then run "$pm" run "$1"; fi; }

  if [ "$mode" = install ]; then
    if [ "$pm" = npm ] && [ -f package-lock.json ]; then run npm ci
    elif [ "$pm" = npm ]; then run npm install
    elif [ "$pm" = yarn ]; then run yarn install
    else run "$pm" install --frozen-lockfile; fi
  elif [ ! -d node_modules ] && [ "$mode" = quick ]; then
    echo "Chưa có node_modules, bỏ qua kiểm tra Node. Chạy: scripts/check.sh install"
  else
    script lint
    script typecheck
    if [ "$mode" = full ]; then script test; script build; fi
  fi
fi

# --- Java ---
if [ -f pom.xml ]; then
  mvn_cmd=mvn; [ -f mvnw ] && mvn_cmd="sh ./mvnw"
  case "$mode" in
    quick) run $mvn_cmd -q -B test-compile ;;
    full) run $mvn_cmd -B verify ;;
  esac
elif [ -f build.gradle ] || [ -f build.gradle.kts ]; then
  gradle_cmd=gradle; [ -f gradlew ] && gradle_cmd="sh ./gradlew"
  case "$mode" in
    quick) run $gradle_cmd -q testClasses ;;
    full) run $gradle_cmd build ;;
  esac
fi

# --- Kiểm tra riêng của dự án ---
# Unit test chỉ mất vài giây và không cần Docker, nên hook chạy luôn để bắt cả lỗi logic.
if [ "$mode" = quick ]; then
  run sh ./gradlew test --tests '*.unit_test.*'
fi

# Migration đã lên origin/main có thể đã chạy trên DB thật: chỉ thêm file mới, không sửa, đổi tên hay xóa.
migrations_untouched() {
  local base changed
  base="$(git merge-base origin/main HEAD 2>/dev/null || true)"
  if [ -z "$base" ]; then
    if [ -n "${CI:-}" ]; then echo "Thiếu lịch sử git để so migration: đặt fetch-depth: 0 cho actions/checkout." >&2; return 1; fi
    echo "Không có origin/main để so, bỏ qua."
    return 0
  fi
  changed="$(git diff --name-only --diff-filter=a "$base" -- migrations/)"
  if [ -n "$changed" ]; then
    echo "Migration đã phát hành thì không sửa, đổi tên hay xóa; hãy thêm file mới. Đang bị đổi:" >&2
    echo "$changed" >&2
    return 1
  fi
}
if [ "$mode" != install ]; then run migrations_untouched; fi

# CI xanh mà không kiểm tra gì thì tệ hơn CI đỏ.
if [ "$mode" = full ] && [ "$ran" = 0 ]; then
  echo "Không tìm thấy kiểm tra nào để chạy. Thêm lệnh vào scripts/check.sh." >&2
  exit 1
fi
