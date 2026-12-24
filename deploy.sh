#!/bin/bash
# Build từ mã hiện tại và deploy lên server. Chỉ báo thành công khi bản mới đã trả lời HTTP 200;
# nếu bản mới không lên được thì tự quay lại bản cũ và thoát với mã lỗi.
set -euo pipefail
cd "$(dirname "$0")"

# 1. Load cấu hình
if [ ! -f deploy.env ]; then
    echo "❌ Lỗi: Không tìm thấy file deploy.env!"
    exit 1
fi
source deploy.env
TARGET="$DEPLOY_USER@$DEPLOY_IP"
HEALTH_URL="${HEALTH_URL:-http://localhost:8080/api/v1/public/movies}" # gọi từ chính server

echo "🚀 Bắt đầu quy trình Deploy lên Server..."

# 2. Build file JAR
echo "📦 Đang build project (skip tests)..."
./gradlew build -x test

# 3. Đẩy file lên bằng tên tạm. Không ghi đè file JAR app đang chạy: JVM đọc class từ file đó,
#    kể cả lúc tắt, nên ghi đè sẽ làm app cũ treo giữa chừng.
echo "🚚 Đang đẩy file $JAR_NAME lên server $DEPLOY_IP..."
scp "build/libs/$JAR_NAME" "$TARGET:$DEPLOY_PATH$JAR_NAME.new"

# 4. Tắt bản cũ, thay file, chạy bản mới trong tmux rồi chờ app sẵn sàng
echo "🔄 Đang restart ứng dụng trên Server..."
# DEPLOY_PATH để trần cho shell trên server mở rộng dấu ~
ssh "$TARGET" "bash -s -- $DEPLOY_PATH '$JAR_NAME' '$TMUX_SESSION' '$HEALTH_URL'" <<'EOF'
set -uo pipefail
cd "$1" || exit 1
JAR=$2 SESSION=$3 HEALTH_URL=$4

app_pids() { pgrep -u "$(id -u)" -f "^([^ ]*/)?java -jar $JAR\$"; }
http_code() { curl -s -m 5 -o /dev/null -w '%{http_code}' "$HEALTH_URL"; }

stop_app() {
    local pids
    pids=$(app_pids) || return 0
    kill -TERM $pids
    # Spring chờ request đang xử lý tối đa 30 giây
    for _ in $(seq 40); do app_pids >/dev/null || return 0; sleep 1; done
    echo "⚠️  App không tắt sau 40 giây, buộc dừng."
    kill -KILL $(app_pids) 2>/dev/null
    sleep 1
    ! app_pids >/dev/null
}

start_app() {
    tmux has-session -t "$SESSION" 2>/dev/null || tmux new-session -d -s "$SESSION"
    tmux send-keys -t "$SESSION" "cd '$PWD' && java -jar $JAR" Enter
    for i in $(seq 60); do
        sleep 2
        # Sau 10 giây mà không có tiến trình nghĩa là app đã thoát vì lỗi
        if ! app_pids >/dev/null; then [ "$i" -lt 5 ] && continue; return 1; fi
        [ "$(http_code)" = 200 ] && return 0
    done
    return 1
}

if ! stop_app; then
    echo "❌ Không dừng được app cũ, giữ nguyên file JAR hiện tại."
    exit 1
fi
# Vẫn có phản hồi nghĩa là một tiến trình khác đang giữ cổng: bản mới sẽ không lên được
if [ "$(http_code)" != 000 ]; then
    echo "❌ App đã tắt nhưng $HEALTH_URL vẫn có phản hồi, giữ nguyên file JAR hiện tại."
    exit 1
fi
[ -f "$JAR" ] && mv -f "$JAR" "$JAR.previous"
mv -f "$JAR.new" "$JAR"

if start_app; then
    echo "✅ Bản mới đang chạy (PID $(app_pids | head -1)). Bản cũ lưu ở $JAR.previous"
    exit 0
fi

echo "❌ Bản mới không khởi động được. Log cuối:"
tmux capture-pane -p -t "$SESSION" -S -40
[ -f "$JAR.previous" ] || exit 1
echo "↩️  Đang quay lại bản cũ..."
stop_app
mv -f "$JAR" "$JAR.failed"
mv -f "$JAR.previous" "$JAR"
if start_app; then echo "↩️  Đã chạy lại bản cũ."; else echo "❌ Bản cũ cũng không chạy được, cần kiểm tra thủ công."; fi
exit 1
EOF

echo "✅ Deploy thành công!"
