#!/bin/sh
set -eu

project_root=$(CDPATH='' cd "$(dirname "$0")" && pwd)
lib_dir="$project_root/libs"
upstream_url='https://raw.githubusercontent.com/Sudzzy/FBasics/6a5397f752becd90ad86dc58067475761a57ae7e/libs'

if command -v sha256sum >/dev/null 2>&1; then
    checksum() { sha256sum "$1"; }
else
    checksum() { shasum -a 256 "$1"; }
fi

mkdir -p "$lib_dir"
download_dir=$(mktemp -d "$lib_dir/.download.XXXXXX")
trap 'rm -rf "$download_dir"' EXIT
trap 'exit 1' HUP INT TERM

prepare_jar() {
    jar_name="$1"
    expected="$2"
    target="$lib_dir/$jar_name"

    if [ -f "$target" ]; then
        jar_file="$target"
    else
        jar_file="$download_dir/$jar_name"
        curl --fail --location --silent --show-error --retry 2 \
            --proto '=https' --proto-redir '=https' \
            "$upstream_url/$jar_name" --output "$jar_file"
    fi

    actual=$(checksum "$jar_file")
    if [ "${actual%% *}" != "$expected" ]; then
        printf 'SHA-256 mismatch for %s\n' "$jar_file" >&2
        exit 1
    fi
    if [ "$jar_file" != "$target" ]; then
        mv "$jar_file" "$target"
    fi
}

prepare_jar Factions-1.6.jar 3f6e86d588a7d773218c730d90d67e8f81c8197fd335c29eb3023532be951dae
prepare_jar Factions-1.8.jar 28ea2c6eaabdb1599e8fc4d1cb6e2528b2bf064f49d42e4177fc773b69cc479d
prepare_jar Factions-2.6.jar 88dddd1819c35db84b0764d4d3c9ef3ec571842647b1d6d3be2fc0528941e441
prepare_jar Factions-2.7.jar 798c7045a36c11a7f06027e08c6c144a5de8c5230403e824ce1ea72c813c6c0b
prepare_jar MassiveCore-2.7.jar 92c7e804bbb4d7d02bb7f0e236828a29d613f9bbdf483551a2d39b4204decabb
prepare_jar MassiveCore-7.4.jar 3309faef306e6388f5f2a254a08445e56e039028371fee5297f6a47e6742e531

printf '%s\n' 'Verified the six legacy compile dependencies.'
