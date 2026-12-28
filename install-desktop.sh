#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"

PREFIX="${PREFIX:-$HOME/.local}"
APP_DIR="$PREFIX/share/kobapp"
BIN_DIR="$PREFIX/bin"
DESKTOP_DIR="$PREFIX/share/applications"

# Run from an extracted release tarball, the app is already built next to this script.
if [[ -x kobapp/kobapp ]]; then
    BUILT="kobapp"
else
    ./gradlew :composeApp:createGraalvmNativeDistributable --console=plain
    BUILT="composeApp/build/compose/binaries/main/graalvm-app/kobapp"
fi
if [[ ! -x "$BUILT/kobapp" ]]; then
    echo "error: gradle did not produce $BUILT" >&2
    exit 1
fi

mkdir -p "$APP_DIR" "$BIN_DIR" "$DESKTOP_DIR"
rsync -a --delete "$BUILT/" "$APP_DIR/"

ln -sf "$APP_DIR/kobapp" "$BIN_DIR/kobapp"

cat > "$DESKTOP_DIR/kobapp.desktop" <<EOF
[Desktop Entry]
Type=Application
Name=Kobbler
Comment=Self-hosted media library client
Exec=$APP_DIR/kobapp
Icon=$APP_DIR/kobapp.png
Categories=AudioVideo;Player;
Terminal=false
StartupWMClass=Kobbler
EOF

if command -v update-desktop-database >/dev/null 2>&1; then
    update-desktop-database "$DESKTOP_DIR" >/dev/null 2>&1 || true
fi

echo
echo "kobapp installed to $APP_DIR"
echo "  launcher: $BIN_DIR/kobapp"
echo "  desktop entry: $DESKTOP_DIR/kobapp.desktop"
echo "re-run this script to update."
