#!/usr/bin/env bash
# Lets the .deb install Sekund's own updates without a password (docs/desktop.md, "Updates").
#
# Adds two files to the finished package, both owned by root:
# - /opt/sekund/lib/install-update (packaging/linux/install-update): installs a downloaded sekund .deb
# - /etc/sudoers.d/sekund-update (packaging/linux/sekund-update.sudoers): lets the user "sekund" run only that
#   script as root
# jpackage can't be given extra files outside the app folder, so, like add-deb-url-handler.sh, this edits
# the finished package.
#
# Usage: scripts/add-deb-update-helper.sh path/to/sekund_<version>_<arch>.deb
# Needs dpkg-deb (Debian, Ubuntu, Raspberry Pi OS). Run by :app:desktopApp:packageDeb on Linux.
set -euo pipefail

deb="${1:?usage: $0 <file.deb>}"
repo="$(cd "$(dirname "$0")/.." && pwd)"
script_entry="opt/sekund/lib/install-update"
sudoers_entry="etc/sudoers.d/sekund-update"

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

dpkg-deb -R "$deb" "$work/root"
root="$work/root"

install -D -m 0755 "$repo/packaging/linux/install-update" "$root/$script_entry"
# sudo ignores files in sudoers.d that others can write, and needs them read-only.
install -D -m 0440 "$repo/packaging/linux/sekund-update.sudoers" "$root/$sudoers_entry"
# The script needs these when it runs (getent and realpath come with every Debian system).
chmod 0755 "$root/etc" "$root/etc/sudoers.d"

# Check the rule the way sudo will read it, when visudo is here to do it.
if command -v visudo > /dev/null; then
    visudo -c -q -f "$root/$sudoers_entry"
fi

# Files under /etc are the admin's to change: list it as a conffile so upgrades keep their edits.
conffiles="$root/DEBIAN/conffiles"
if ! grep -qx "/$sudoers_entry" "$conffiles" 2> /dev/null; then
    echo "/$sudoers_entry" >> "$conffiles"
fi
chmod 0644 "$conffiles"

# The package lists a checksum for every file; add both of ours.
sums="$root/DEBIAN/md5sums"
if [ -f "$sums" ]; then
    grep -v -e "  $script_entry\$" -e "  $sudoers_entry\$" "$sums" > "$sums.new" || true
    (cd "$root" && md5sum "$script_entry" "$sudoers_entry") >> "$sums.new"
    mv "$sums.new" "$sums"
    chmod 0644 "$sums"
fi

# The sudo rule only works with sudo installed; Raspberry Pi OS and Ubuntu have it, minimal Debian may not.
control="$root/DEBIAN/control"
if ! grep -q '^Suggests:' "$control"; then
    sed -i '/^Depends:/a Suggests: sudo' "$control"
fi

dpkg-deb --root-owner-group -b "$root" "$work/out.deb" > /dev/null
mv "$work/out.deb" "$deb"
echo "add-deb-update-helper: $deb now installs its own updates (/$script_entry)"
