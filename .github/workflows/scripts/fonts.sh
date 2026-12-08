#!/usr/bin/env bash
# Free (OFL/Apache) alternatives to the 8 iOS clock styles → res/font. Never fails the build.
DEST="$1/app/src/main/res/font"; mkdir -p "$DEST"
BASE="https://raw.githubusercontent.com/google/fonts/main"
ok_font() { local s m; s=$(stat -c%s "$1" 2>/dev/null || echo 0); m=$(head -c4 "$1" | od -An -tx1 | tr -d ' \n');
  [ "$s" -gt 10000 ] && { [ "$m" = "00010000" ] || [ "$m" = "4f54544f" ] || [ "$m" = "74727565" ]; }; }
get() { local out="$1"; shift
  for p in "$@"; do curl -fsSL --retry 2 -o "$DEST/$out" "$BASE/$p" && ok_font "$DEST/$out" && { echo "OK $out"; return 0; }; done
  rm -f "$DEST/$out"; echo "MISSING $out -> system fallback"; }
get clock_flex.ttf "ofl/robotoflex/RobotoFlex%5BGRAD%2CXOPQ%2CXTRA%2CYOPQ%2CYTAS%2CYTDE%2CYTFI%2CYTLC%2CYTUC%2Copsz%2Cslnt%2Cwdth%2Cwght%5D.ttf"
get clock_rounded.ttf "ofl/nunito/Nunito%5Bwght%5D.ttf"
get clock_stencil.ttf "ofl/sairastencilone/SairaStencilOne-Regular.ttf"
get clock_serif.ttf "ofl/playfairdisplay/PlayfairDisplay%5Bwght%5D.ttf"
get clock_slab.ttf "apache/robotoslab/RobotoSlab%5Bwght%5D.ttf" "ofl/robotoslab/RobotoSlab%5Bwght%5D.ttf"
ls -la "$DEST"
exit 0
