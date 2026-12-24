#!/usr/bin/env bash
# Freno de tamaño (ARCHITECTURE.md §2): ningún fichero de las apps pasa de 600 líneas.
# Los que YA se pasaban están en config/oversized-baseline.txt con su tamaño de hoy: pueden ENCOGER, nunca crecer.
# Cuando uno baja del límite hay que quitarlo de la lista (el script lo exige), así la lista solo se acorta.
# Uso: scripts/check-file-sizes.sh            (comprueba)
#      scripts/check-file-sizes.sh --shrink   (tras partir: quita los que ya cumplen y baja los topes)
#      scripts/check-file-sizes.sh --list     (enseña los que se pasan, para rehacer la lista)
set -euo pipefail
cd "$(dirname "$0")/.."
LIMIT=600
BASELINE=config/oversized-baseline.txt

files() { git ls-files 'app/src/main/*.kt' 'core/*/src/*.kt' 'feature/*/src/*.kt' 'build-logic/*.kt' 'shared/src/*.kt' 'iosApp/*.swift'; }
count() { wc -l < "$1" | tr -d ' '; }
# "líneas fichero" de todos, de una vez: con un proceso por fichero tardaba más de 40 s en Windows. Los borrados sin commit no cuentan.
counts() { files | while IFS= read -r f; do [[ -f "$f" ]] && printf '%s\0' "$f"; done | xargs -0 awk 'FNR == 1 && NR > 1 { print n, f } { n = FNR; f = FILENAME } END { if (f) print n, f }'; }

# --shrink: reescribe la lista con lo que queda por encima de 600 y su tamaño ACTUAL (solo puede bajar; no añade nada nuevo).
if [[ "${1:-}" == "--shrink" ]]; then
  tmp=$(mktemp)
  grep "^#" "$BASELINE" > "$tmp"
  while read -r n f; do
    [[ -z "${n:-}" || "$n" == \#* || ! -f "$f" ]] && continue
    c=$(count "$f"); (( c > LIMIT )) && echo "$(( c < n ? c : n )) $f" >> "$tmp"
  done < "$BASELINE"
  mv "$tmp" "$BASELINE"; echo "Lista actualizada: $(grep -vc "^#" "$BASELINE") ficheros por partir."; exit 0
fi

if [[ "${1:-}" == "--list" ]]; then
  counts | awk -v limit="$LIMIT" '$1 > limit' | sort -rn
  exit 0
fi

declare -A allowed=()
while read -r n f; do [[ -z "${n:-}" || "$n" == \#* ]] && continue; allowed["$f"]=$n; done < "$BASELINE"

fail=0
while read -r n f; do
  if [[ -n "${allowed[$f]:-}" ]]; then
    if (( n > allowed[$f] )); then
      echo "❌ $f ha CRECIDO: $n líneas (antes ${allowed[$f]}). Pártelo en vez de añadirle más."; fail=1
    elif (( n <= LIMIT )); then
      echo "❌ $f ya baja del límite ($n). Quítalo de $BASELINE para que no vuelva a crecer."; fail=1
    fi
  elif (( n > LIMIT )); then
    echo "❌ $f tiene $n líneas (límite $LIMIT). Pártelo por responsabilidades (ARCHITECTURE.md §2)."; fail=1
  fi
done < <(counts)

for f in "${!allowed[@]}"; do
  [[ -f "$f" ]] || { echo "❌ $f ya no existe: quítalo de $BASELINE."; fail=1; }
done

(( fail == 0 )) && echo "✅ Tamaños bien: nada nuevo por encima de $LIMIT líneas y nada ha crecido (${#allowed[@]} pendientes de partir)."
exit $fail
