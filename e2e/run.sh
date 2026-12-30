#!/usr/bin/env bash
# Puts the built plugin in a real NetBeans, types and clicks in it on a virtual screen, and takes pictures.
# usage: e2e/run.sh <NetBeans release, like 32>
set -eu
release=$1
here=$(cd "$(dirname "$0")" && pwd)
work=$(mktemp -d)
mkdir -p pictures "$work/docs" "$work/user"

ide="$HOME/ide/netbeans-$release.zip" # kept by the workflow: the archive of Apache is slow
mkdir -p "$HOME/ide"
[ -f "$ide" ] || curl -fsSL --retry 3 "https://archive.apache.org/dist/netbeans/netbeans/$release/netbeans-$release-bin.zip" -o "$ide"
unzip -q "$ide" -d "$work"
unzip -q "$here"/../target/*.nbm 'netbeans/*' -d "$work/nbm"
cp -r "$work/nbm/netbeans/." "$work/user/"

python3 "$here/stand_in.py" > pictures/requests.log &
trap 'kill $(jobs -p) || true' EXIT
printf 'Desk notes\n\nThe office needs three standing desks for people of different heights.\n' > "$work/docs/desk-notes.txt"

shot() { import -window root "pictures/$1.png"; }
open_ide() {
  "$work/netbeans/bin/netbeans" --nosplash --userdir "$work/user" --cachedir "$work/cache" --jdkhome "$JAVA_HOME" \
    -J-Dautomatio.api.url=http://127.0.0.1:8765 -J-Dplugin.manager.check.updates=false --open "$work/docs/desk-notes.txt" > pictures/netbeans.log 2>&1 &
  for _ in $(seq 1 60); do
    xdotool search --name 'NetBeans IDE' > /dev/null 2>&1 && break
    sleep 3
  done
  sleep 40
  xdotool search --name 'NetBeans IDE' windowactivate --sync windowsize 1400 900 windowmove 0 0 || true
  sleep 4
}
command_() { # finds a command with the quick search, and takes the first in the list or the one with the number in $3
  xdotool key --clearmodifiers ctrl+i; sleep 2
  xdotool type --delay 40 "$1"; sleep 5
  shot "find-$2"
  for _ in $(seq 2 "${3:-1}"); do xdotool key Down; done
  xdotool key Return; sleep 4
}

open_first_task() { # from the field for the task, over its two buttons, to the list
  xdotool key --delay 200 Tab Tab Tab Down; sleep 1
  xdotool key Return; sleep 6
}

open_ide; shot 1-open
command_ 'Set Automatio API Key' key
xdotool type --delay 40 'test-key'; shot 2-key; xdotool key Return; sleep 8
shot 3-key-saved
xdotool key Return; sleep 3
command_ 'Run Automatio Task' run
xdotool type --delay 20 'Compare the prices and heights of three standing desks'; sleep 2
shot 4-typed
xdotool key ctrl+Return; sleep 5
shot 5-working
sleep 18
shot 6-done
open_first_task
shot 7-result
grep -q 'three standing desks' pictures/requests.log

xdotool key ctrl+w; sleep 2 # closes the result, so that the notes are in front
xdotool mousemove 900 270 click 1; sleep 1; xdotool key ctrl+a; sleep 1
command_ 'Task with Selection' selection
shot 8-ask
xdotool type --delay 20 'Suggest a buying plan'; xdotool key Return; sleep 6
shot 9-second-task
grep -q 'from the file desk-notes.txt' pictures/requests.log

xdotool key --clearmodifiers alt+F4; sleep 12 # close the IDE and open it again
shot 10-closed
cp "$work/user/var/log/messages.log" pictures/messages-1.log
open_ide; shot 11-again
command_ 'Run Automatio Task' run-again 2 # the first is the one that was used last
open_first_task
shot 12-result-again
cp "$work/user/var/log/messages.log" pictures/messages-2.log
test "$(ls "$work/cache/automatio" | wc -l)" = 2 || { echo "A result did not open"; exit 1; }
if grep -E -A 12 'SEVERE|Exception' pictures/messages-*.log | grep 'ai\.automatio'; then echo 'The plugin threw an error'; exit 1; fi
