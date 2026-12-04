#!/bin/sh
# Starts BondForge as a non-root user that can write the result files.
#
# /output is usually a folder mounted from the host. Java runs with the user id that owns it, so
# the result files belong to you. If root owns it (Docker created the folder), the folder is handed
# to the unprivileged "app" user instead. Java never runs as root.
set -e

run_java="java -XX:MaxRAMPercentage=75 -jar /app/app.jar"

if [ "$(id -u)" != "0" ]; then
    exec $run_java "$@"
fi

mkdir -p /output
uid=$(stat -c %u /output)
gid=$(stat -c %g /output)
if [ "$uid" = "0" ]; then
    uid=10001
    gid=10001
    # Some mounted file systems (Docker Desktop) do not allow chown; they are writable anyway.
    chown "$uid:$gid" /output 2>/dev/null || true
fi

exec setpriv --reuid="$uid" --regid="$gid" --clear-groups $run_java "$@"
