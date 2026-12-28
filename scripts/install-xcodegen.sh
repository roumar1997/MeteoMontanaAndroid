#!/usr/bin/env bash
# XcodeGen del binario oficial, con versión y huella fijas. En los Mac Intel de la CI, Homebrew lo compila desde cero (8 minutos
# cada vez). Si la descarga falla o no arranca, se vuelve a Homebrew. Para subir de versión, cambiar las dos líneas de abajo.
set -euo pipefail
VERSION=2.49.1
SHA256=85a9fc411a8d0c1679093b9cd56f6cc4d6b360758eb8a0819cc730e10730f63b

dir="${RUNNER_TEMP:-$(mktemp -d)}/xcodegen-$VERSION"
zip="$dir.zip"
if curl -fsSL --retry 3 -o "$zip" "https://github.com/yonaskolb/XcodeGen/releases/download/$VERSION/xcodegen.zip" \
  && echo "$SHA256  $zip" | shasum -a 256 -c - && unzip -q -o "$zip" -d "$dir" \
  && "$dir/xcodegen/bin/xcodegen" --version; then
  echo "$dir/xcodegen/bin" >> "$GITHUB_PATH"
else
  echo "::warning::XcodeGen $VERSION no se ha podido instalar del binario oficial: se usa Homebrew"
  brew install xcodegen
fi
