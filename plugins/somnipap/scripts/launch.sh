#!/bin/sh
# 夜息(SomniPAP)MCP 启动包装脚本。
# 职责:确保运行 jar 就位(首次从 GitHub Release 下载)、探测 JDK 21+、exec 启动。
# stdout 是 stdio MCP 通道,本脚本不得向它输出任何内容;诊断一律走 stderr。
#
# 环境变量(均可省):
#   SOMNIPAP_JAVA  指定 java 可执行文件,跳过自动探测
#   SOMNIPAP_JAR   指定已就位的 jar,跳过下载
#
# 版本升级:同步修改本文件的 SOMNIPAP_VERSION、plugin.json 与仓库根 marketplace.json。
set -eu

SOMNIPAP_VERSION='0.1.0'
GITHUB_REPO='chuckiefan/somnipap'

log() { printf '[somnipap] %s\n' "$*" >&2; }

# ---- 定位 jar:缓存目录 macOS 用 ~/Library/Caches,其余平台遵循 XDG ----
case "$(uname)" in
  Darwin) CACHE_DIR="${HOME}/Library/Caches/somnipap" ;;
  *) CACHE_DIR="${XDG_CACHE_HOME:-${HOME}/.cache}/somnipap" ;;
esac
JAR_PATH="${SOMNIPAP_JAR:-${CACHE_DIR}/somnipap-${SOMNIPAP_VERSION}-all.jar}"

fetch_to() {
  if command -v curl >/dev/null 2>&1; then
    curl -fsSL -o "$1" "$2"
  else
    wget -q -O "$1" "$2"
  fi
}

if [ ! -f "$JAR_PATH" ]; then
  URL="https://github.com/${GITHUB_REPO}/releases/download/v${SOMNIPAP_VERSION}/somnipap-${SOMNIPAP_VERSION}-all.jar"
  log "首次运行:下载 ${URL}"
  mkdir -p "$(dirname "$JAR_PATH")"
  TMP_JAR="${JAR_PATH}.tmp.$$"
  if ! command -v curl >/dev/null 2>&1 && ! command -v wget >/dev/null 2>&1; then
    log "未找到 curl 或 wget,无法自动下载。"
    log "hint: 手动下载 ${URL},再用环境变量 SOMNIPAP_JAR 指向该文件后重试。"
    exit 1
  fi
  if ! fetch_to "$TMP_JAR" "$URL"; then
    rm -f "$TMP_JAR"
    log "下载失败:${URL}"
    log "hint: 手动下载该 URL,再用环境变量 SOMNIPAP_JAR 指向该文件后重试。"
    exit 1
  fi
  mv "$TMP_JAR" "$JAR_PATH"
  log "已缓存到 ${JAR_PATH}"
fi

# ---- 探测 JDK 21+:按显式指定、JAVA_HOME、macOS java_home、PATH 依次尝试 ----
java_major() {
  "$1" -version 2>&1 | sed -n '1s/.*version "\([0-9][0-9]*\)[."].*/\1/p'
}

candidate_javas() {
  if [ -n "${SOMNIPAP_JAVA:-}" ]; then
    printf '%s\n' "$SOMNIPAP_JAVA"
  fi
  if [ -n "${JAVA_HOME:-}" ] && [ -x "${JAVA_HOME}/bin/java" ]; then
    printf '%s\n' "${JAVA_HOME}/bin/java"
  fi
  if [ "$(uname)" = 'Darwin' ] && [ -x /usr/libexec/java_home ]; then
    JH="$(/usr/libexec/java_home -v 21 2>/dev/null || true)"
    if [ -n "$JH" ] && [ -x "${JH}/bin/java" ]; then
      printf '%s\n' "${JH}/bin/java"
    fi
  fi
  command -v java 2>/dev/null || true
}

JAVA_BIN=''
while IFS= read -r CAND; do
  [ -n "$CAND" ] || continue
  MAJOR="$(java_major "$CAND" || true)"
  case "$MAJOR" in
    '' | *[!0-9]*) MAJOR=0 ;;
  esac
  if [ "$MAJOR" -ge 21 ]; then
    JAVA_BIN="$CAND"
    break
  fi
done <<EOF
$(candidate_javas)
EOF

if [ -z "$JAVA_BIN" ]; then
  log "未找到 JDK 21+(运行 jar 必需)。"
  log "hint: 安装 JDK 21(macOS 可 brew install openjdk@21),或设置 JAVA_HOME / SOMNIPAP_JAVA 指向已有安装。"
  exit 1
fi

exec "$JAVA_BIN" -jar "$JAR_PATH" "$@"
