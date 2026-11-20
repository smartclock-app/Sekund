#!/usr/bin/env bash
# Makes the .deb register Sekund as the handler for sekund:// links (docs/deep-links.md).
#
# jpackage writes the menu entry /opt/sekund/lib/sekund-Sekund.desktop, and the package's postinst
# installs it with xdg-desktop-menu. Compose doesn't let us give jpackage our own .desktop file, so this
# edits the finished package instead: the entry gains `MimeType=x-scheme-handler/sekund;` and its Exec
# line `%u` (so the link is passed to Sekund, which hands it to the running copy).
#
# Usage: scripts/add-deb-url-handler.sh path/to/sekund_<version>_<arch>.deb
# Needs dpkg-deb (Debian, Ubuntu, Raspberry Pi OS). Run by :app:desktopApp:packageDeb on Linux.
set -euo pipefail

deb="${1:?usage: $0 <file.deb>}"
entry="opt/sekund/lib/sekund-Sekund.desktop"

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

dpkg-deb -R "$deb" "$work/root"
file="$work/root/$entry"
if [ ! -f "$file" ]; then
    echo "add-deb-url-handler: $entry isn't in $deb" >&2
    exit 1
fi

if grep -q 'x-scheme-handler/sekund' "$file"; then
    echo "add-deb-url-handler: $deb already handles sekund:// links"
    exit 0
fi

# Exec=/opt/sekund/bin/Sekund → Exec=/opt/sekund/bin/Sekund %u (unless it already takes an argument).
sed -i -E '/^Exec=/{/%[uUfF]/!s/$/ %u/}' "$file"
if grep -q '^MimeType=' "$file"; then
    sed -i -E 's/^MimeType=(.*)$/MimeType=\1;x-scheme-handler\/sekund;/; s/;;/;/g; s/=;/=/' "$file"
else
    echo 'MimeType=x-scheme-handler/sekund;' >> "$file"
fi

# The package lists a checksum for every file; update this one's.
sums="$work/root/DEBIAN/md5sums"
if [ -f "$sums" ]; then
    new_sum="$(cd "$work/root" && md5sum "$entry")"
    grep -v "  $entry\$" "$sums" > "$sums.new" || true
    echo "$new_sum" >> "$sums.new"
    mv "$sums.new" "$sums"
fi

dpkg-deb --root-owner-group -b "$work/root" "$work/out.deb" > /dev/null
mv "$work/out.deb" "$deb"
echo "add-deb-url-handler: $deb now opens sekund:// links"
