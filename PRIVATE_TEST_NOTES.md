# Private test build notes

<!--
Private test notes: what's changed on dev since the last private test build (Build Private Test
App). Every change gets the same line here AND in TEST_NOTES.md. When the "What changed" box is
left empty, the private test build uses this list (headings with nothing under them are left out)
and then removes the lines it used, so the next one only shows what's new since. Typing in the box
uses the box instead and leaves this file alone.

How to write a change (the app shows it with a Simple / Advanced choice):
- **Short title.** What it means for the person using the app, in plain English.
  - Indented lines are the Advanced part: how it works, limits, what caused a bug.
Keep every item on one line.
-->

## Live TV

## Recordings

## Faster and lighter

## Sports

## Other
- **Music and NuTube have a new look.** Bigger text, more room for covers and videos, rounder tabs and search boxes, and helpful messages on empty pages. A video, song or channel now has a ⋮ button next to its name that opens a clear list of what you can do with it.
  - NuTube's menu is a list with icons in place of loose buttons, and the ⋮ no longer covers the picture. While a page loads you see grey shapes where the videos will be. Search has a ✕ to clear it and shows suggestions one per line.
  - Account, Party and playlist pages were redone too. A playlist shows its covers, with rename and delete at the top. Removing a song from a playlist is now in the song's ⋮ menu.
- **New queue page in Music.** See what plays now and what comes next, drag songs into the order you want, take songs out with ✕ and set the sleep timer.
  - Open it from the player's queue button or a song's ⋮ menu. Songs already played are listed at the bottom, and a tap plays one again.
- **Play next.** A song's ⋮ menu can put it right after the one that's playing.
- **One broken song no longer stops the music.** Music now skips a song that can't be played and goes on with the next one.
  - After five failed songs in a row it stops and shows the error. A YouTube link that went bad is looked up again first.
- **Music carries on after a lost connection.** When the internet drops, the song waits and continues where it was. If a downloaded song is further on in the queue, that one plays instead.
  - It waits up to five minutes. Switching between Wi-Fi and mobile data should no longer end the music.
- **Music keeps going with the screen off.** The phone is now kept awake while the next song is looked up, which is where the music could stop.
  - If your phone still closes the app in the background, allow it to run in the background in the phone's battery settings.
- **Next and Previous on the lock screen.** The music controls there now show both buttons, also on newer Android versions, and they move through your queue.
- **Autoplay no longer gets stuck loading.** When the queue ends, similar songs are added after it and play on. If none are found, the music stops with a message.
  - It used to replace the queue and could begin with the song you just heard.
- **Paused song downloads are no longer damaged.** Pausing a download, or losing the connection, could leave a part of the song in the file twice. If a downloaded song skips or repeats, remove it and download it again.
  - The app can't tell which older downloads have this problem.
- **Song downloads wait for the internet.** Losing the connection no longer makes the rest of the list fail. Each download waits and goes on where it stopped.
- **NuTube no longer breaks song downloads.** Opening NuTube while songs were downloading could make them fail.
  - Music still pauses when you open NuTube.
- **Try again works on a NuTube video that stopped.** It now gets a fresh link in place of trying the dead one again.
- **The screen stays on during NuTube videos.** It can turn off again once you pause.
