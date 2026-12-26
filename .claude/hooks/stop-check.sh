#!/usr/bin/env bash
# Khi Claude dừng: chạy check nhanh nếu code đã đổi. Lỗi thì trả về cho Claude sửa (exit 2).
# Mỗi trạng thái code chỉ kiểm tra một lần. Sau 3 lần sửa vẫn lỗi thì để Claude dừng và báo cho bạn.
set -u
input="$(cat)"
cd "${CLAUDE_PROJECT_DIR:-.}" || exit 0
git rev-parse --git-dir >/dev/null 2>&1 || exit 0

# Cây sạch và commit đã có trên remote: không có gì mới, phần còn lại CI lo.
if [ -z "$(git status --porcelain 2>/dev/null)" ] && [ -n "$(git branch -r --contains HEAD 2>/dev/null)" ]; then
  exit 0
fi

untracked() {
  git ls-files -o --exclude-standard -z | while IFS= read -r -d '' f; do
    if [ -f "$f" ]; then printf '%s\0' "$f"; fi
  done
}
fingerprint() {
  {
    git rev-parse HEAD
    git diff HEAD --binary || git diff --cached --binary
    untracked
    untracked | xargs -0 git hash-object --
  } 2>/dev/null | git hash-object --stdin
}
tell_user() { printf '{"systemMessage": "%s"}\n' "$1"; exit 0; }

# File trạng thái: <dấu vết code> <mã kết quả> <số lần đã trả lại Claude trong lượt này>
state="$(git rev-parse --git-path review-kit-last-check)"
last="" last_code=0 tries=0
read -r last last_code tries 2>/dev/null < "$state"
case "$input" in *'"stop_hook_active":true'* | *'"stop_hook_active": true'*) ;; *) tries=0 ;; esac

if [ "$(fingerprint)" = "$last" ]; then
  [ "$last_code" = 0 ] && exit 0
  tell_user "scripts/check.sh quick đang lỗi và code chưa đổi từ lần kiểm tra trước."
fi

out="$(bash scripts/check.sh quick 2>&1 </dev/null)"
code=$?
if [ "$code" -eq 0 ]; then
  echo "$(fingerprint) 0 0" > "$state"
  exit 0
fi

tries=$((tries + 1))
echo "$(fingerprint) $code $tries" > "$state"
if [ "$tries" -gt 3 ]; then
  tell_user "scripts/check.sh quick vẫn lỗi sau 3 lần Claude sửa. Cần bạn xem."
fi

{
  echo "scripts/check.sh quick thất bại. Sửa lỗi do thay đổi của bạn gây ra; nếu lỗi có sẵn từ trước hoặc do môi trường thì báo người dùng, đừng sửa lan hay nới lỏng kiểm tra."
  printf '%s\n' "$out" | tail -n 40
} >&2
exit 2
