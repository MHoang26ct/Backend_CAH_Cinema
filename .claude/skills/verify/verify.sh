#!/usr/bin/env bash
# Chạy app thật với Postgres + Redis tạm, schema thật cah_cinema.sql và dữ liệu thử.
# Dùng: verify.sh up | smoke | token <khach-a|khach-b|nhan-vien|admin> | sql "<câu lệnh>" | logs [số dòng] | down
# App chạy trong build/verify với .env giả, nên không nạp .env thật ở thư mục gốc.
set -euo pipefail
cd "$(dirname "$0")/../../.."
here=.claude/skills/verify
work=build/verify
port="${VERIFY_PORT:-18080}"
db=cinema-verify-db
redis=cinema-verify-redis
mark=cinema.verify=true # để down chỉ tắt đúng app do script này bật

run_sql() { docker exec -i "$db" psql -v ON_ERROR_STOP=1 -q -U verify "$@"; }
host_port() { docker port "$1" "$2/tcp" | head -n 1 | sed 's/.*://'; }
running() { pgrep -f -- "-D$mark" >/dev/null; }

down() {
  # App dùng một lần nên tắt thẳng; đóng êm mất hơn 10 giây và giữ cổng suốt lúc đó
  pkill -KILL -f -- "-D$mark" || true
  for _ in $(seq 25); do running || break; sleep 0.2; done
  docker rm -f "$db" "$redis" >/dev/null 2>&1 || true
}

start_app() {
  # main() nạp .env ở thư mục đang đứng. Ghi một .env giả để cấu hình đi đúng đường như bản thật: thiếu biến là lộ ngay.
  cat >"$work/.env" <<EOF
DB_URL=jdbc:postgresql://127.0.0.1:$(host_port "$db" 5432)/verify
DB_USER=verify
DB_PASSWORD=verify
REDIS_PORT=$(host_port "$redis" 6379)
JWT_SECRET=verify-only-verify-only-verify-only-verify-only-verify-only-verify-only
GOOGLE_CLIENT_ID=verify
GOOGLE_CLIENT_SECRET=verify
GMAIL_USERNAME=verify@localhost
GG_APP_PASSWORD=verify
VNPAY_TMN_CODE=VERIFY
VNPAY_HASH_SECRET=verify-only
VNPAY_PAY_URL=http://127.0.0.1:1/pay
VNPAY_API_URL=http://127.0.0.1:1
VNPAY_RETURN_URL=http://127.0.0.1:1
VNPAY_IPN_URL=http://127.0.0.1:1
MOMO_PARTNER_CODE=VERIFY
MOMO_ACCESS_KEY=verify
MOMO_SECRET_KEY=verify
MOMO_ENDPOINT=http://127.0.0.1:1
MOMO_REDIRECT_URL=http://127.0.0.1:1
MOMO_IPN_URL=http://127.0.0.1:1
EOF
  rm -f "$work/entities.sql"
  # - env -i: không để biến thật trong shell của bạn lọt vào app
  # - tắt outbox, mail trỏ về cổng chết: không gửi mail cho ai
  # - schema-generation: Hibernate không đụng DB, chỉ ghi ra entities.sql các bảng mà entity cần
  # - exec và chuyển hướng cả khối: nếu không, "verify.sh up | tail" sẽ treo
  (cd "$work" && exec nohup env -i PATH="$PATH" HOME="$HOME" JAVA_HOME="${JAVA_HOME:-}" \
    java -Xmx512m "-D$mark" -jar "$PWD"/../libs/*.jar \
    --server.port="$port" --spring.output.ansi.enabled=never \
    --outbox.worker.enabled=false --spring.mail.host=127.0.0.1 --spring.mail.port=1 \
    --spring.jpa.properties.jakarta.persistence.schema-generation.scripts.action=create \
    --spring.jpa.properties.jakarta.persistence.schema-generation.scripts.create-target=entities.sql
  ) >"$work/app.log" 2>&1 </dev/null &
}

# Test để Hibernate tự tạo bảng nên không thấy entity lệch schema thật. Ở đây so từng cột.
check_schema() {
  local cols missing
  cols="SELECT table_name || '.' || column_name FROM information_schema.columns WHERE table_schema = 'public'"
  docker exec "$db" createdb -U verify entities
  run_sql -d entities <"$work/entities.sql" >/dev/null
  run_sql -d entities -At -c "$cols" >"$work/entity-columns.txt"
  run_sql -At -c "$cols" >"$work/schema-columns.txt"
  if [ ! -s "$work/entity-columns.txt" ]; then
    echo "Không lấy được danh sách cột của entity, nên chưa so được schema." >&2
    exit 1
  fi
  missing="$(grep -vxFf "$work/schema-columns.txt" "$work/entity-columns.txt" || true)"
  if [ -n "$missing" ]; then
    echo "Entity cần các cột mà cah_cinema.sql không có:" >&2
    echo "$missing" >&2
    exit 1
  fi
  echo "Schema: cah_cinema.sql có đủ $(wc -l <"$work/entity-columns.txt" | tr -d ' ') cột mà entity cần."
}

up() {
  down
  if (exec 3<>"/dev/tcp/127.0.0.1/$port") 2>/dev/null; then
    echo "Cổng $port đang bận. Chạy lại với VERIFY_PORT=<cổng khác>." >&2; exit 1
  fi
  rm -f build/libs/*.jar # để chắc chắn chạy đúng bản vừa build
  sh ./gradlew -q bootJar
  mkdir -p "$work"
  docker run -d --name "$db" -p 127.0.0.1::5432 --tmpfs /var/lib/postgresql/data \
    -e POSTGRES_USER=verify -e POSTGRES_PASSWORD=verify postgres:15-alpine >/dev/null
  docker run -d --name "$redis" -p 127.0.0.1::6379 redis:7-alpine >/dev/null
  # -h: chỉ tính là sẵn sàng khi đã nhận TCP, tránh lần khởi động tạm của image postgres
  for _ in $(seq 60); do docker exec "$db" pg_isready -q -h 127.0.0.1 -U verify && break; sleep 0.5; done
  run_sql <cah_cinema.sql >/dev/null
  run_sql <seed_background_data.sql >/dev/null
  run_sql <"$here/test-data.sql" >/dev/null

  start_app
  for _ in $(seq 90); do
    sleep 1
    if curl -fs -o /dev/null "http://127.0.0.1:$port/v3/api-docs"; then
      echo "App đang chạy ở http://127.0.0.1:$port (log: $work/app.log)"
      check_schema
      return
    fi
    running || break
  done
  echo "App không khởi động được. Nguyên nhân (đầy đủ trong $work/app.log):" >&2
  grep -a 'Caused by:' "$work/app.log" | tail -n 1 | cut -c1-600 >&2 || tail -n 20 "$work/app.log" >&2
  exit 1
}

case "${1:-}" in
  up) up ;;
  smoke) python3 "$here/smoke.py" "http://127.0.0.1:$port" "$(run_sql -At -c 'SELECT max(showtime_id) FROM showtimes')" "$work/app.log" ;;
  token) curl -fsS "http://127.0.0.1:$port/api/v1/auth/login" -H 'Content-Type: application/json' \
    -d "{\"email\":\"$2@verify.test\",\"password\":\"verify-123\"}" | sed -E 's/.*"accessToken":"([^"]+)".*/\1/' ;;
  sql) run_sql -c "$2" ;;
  logs) tail -n "${2:-80}" "$work/app.log" ;;
  down) down; echo "Đã tắt app và xóa DB, Redis tạm." ;;
  *) sed -n '3p' "$0" | cut -c3- >&2; exit 64 ;;
esac
