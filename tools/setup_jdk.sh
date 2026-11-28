#!/usr/bin/env bash
#
# 在没有预装 JDK 的 Linux 主机上准备一个可供 Gradle 使用的 JDK。
#
# 背景：部分精简发行版只装 JRE（没有 javac），Gradle / AGP 无法构建。
#       本脚本用「下载 RPM → rpm2cpio 解包到用户目录」的方式取一份完整 JDK，
#       不需要 root，也不会改动系统包数据库。
#
# 用法：
#   ./tools/setup_jdk.sh            # 默认 Fedora 的 java-25-openjdk-devel
#   ./tools/setup_jdk.sh 21         # 指定大版本
#
# 结束后把输出的 JAVA_HOME 导出即可：
#   export JAVA_HOME=/tmp/jdk25root/usr/lib/jvm/java-25-openjdk
#
set -euo pipefail

MAJOR="${1:-25}"
ROOT="${OBACK_JDK_ROOT:-/tmp/jdk25root}"
DL="${OBACK_JDK_DL:-/tmp/jdkdl}"

if command -v javac >/dev/null 2>&1; then
    echo "==> 系统已自带 javac：$(javac -version 2>&1)"
    echo "    直接使用即可，无需执行本脚本。"
    exit 0
fi

mkdir -p "$DL" "$ROOT"

echo "==> 下载 java-${MAJOR}-openjdk-devel RPM"
if command -v dnf >/dev/null 2>&1; then
    dnf download "java-${MAJOR}-openjdk-devel" --destdir="$DL"
elif command -v dnf5 >/dev/null 2>&1; then
    dnf5 download "java-${MAJOR}-openjdk-devel" --destdir="$DL"
else
    echo "!! 未找到 dnf/dnf5，请手动下载 java-${MAJOR}-openjdk-devel RPM 到 $DL" >&2
    exit 1
fi

RPM="$(ls -1 "$DL"/java-${MAJOR}-openjdk-devel-*.rpm | head -1)"
echo "==> 解包 $RPM"
rm -rf "$ROOT"
mkdir -p "$ROOT"
rpm2cpio "$RPM" | (cd "$ROOT" && cpio -idm --quiet)

# devel 包只含模块定义，真正的文件在 JRE 包里；两者合并后才是完整 JDK。
JRE_DIR="${ROOT}/usr/lib/jvm/java-${MAJOR}-openjdk"
if [ -d "/usr/lib/jvm/java-${MAJOR}-openjdk" ]; then
    cp -a /usr/lib/jvm/java-${MAJOR}-openjdk/. "$JRE_DIR/"
fi

echo "==> 校验"
"${JRE_DIR}/bin/javac" -version
"${JRE_DIR}/bin/java" -version 2>&1 | head -1

cat <<EOF

完成。构建 OBack：

    export JAVA_HOME=${JRE_DIR}
    export ANDROID_HOME=\${ANDROID_HOME:-\$HOME/android-sdk}
    ./gradlew :app:assembleRelease
EOF
