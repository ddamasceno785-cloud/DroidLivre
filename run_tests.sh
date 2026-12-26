#!/usr/bin/env bash
# Testes simulados na JVM: parser do indice real, versoes, hash.
set -euo pipefail
cd "$(dirname "$0")"
TOOLCHAIN="${TOOLCHAIN:-$HOME/workspace/android-toolchain}"
export JAVA_HOME="${JAVA_HOME:-$TOOLCHAIN/jdk-17}"
export PATH="$JAVA_HOME/bin:$PATH"
mkdir -p build/test-classes
javac -encoding UTF-8 -d build/test-classes \
  src/dev/davi/lojalivre/AppEntry.java \
  src/dev/davi/lojalivre/MiniJson.java \
  src/dev/davi/lojalivre/IndexParser.java \
  src/dev/davi/lojalivre/RepoUrl.java \
  src/dev/davi/lojalivre/GithubSource.java \
  src/dev/davi/lojalivre/Recommender.java \
  src/dev/davi/lojalivre/SearchEngine.java \
  src/dev/davi/lojalivre/ImageMath.java \
  src/dev/davi/lojalivre/SelfUpdate.java \
  src/dev/davi/lojalivre/Installers.java \
  test/TestParser.java
java -Xmx512m -cp build/test-classes TestParser "$@"
