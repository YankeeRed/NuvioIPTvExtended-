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
- **See how much data the app uses.** Settings has a new Data usage page. It shows how much went to downloads, videos, music and YouTube, each split into Wi-Fi and mobile data, for today, 7 days, this month, last month or all time.
  - Bars show each day of the week or month; tap one to see that day. Start counting again sets everything back to zero.
  - Downloads are everything saved to the phone, songs, YouTube videos and recordings too. Videos are movies, shows, trailers, torrents and Live TV. Music videos played in Music count as Music.
  - Each player and download counts the data it really loads, so a song or part of a video already kept on the phone adds nothing. With the MPV player it is worked out from its measured speed, so it can be slightly off.
  - Everything else is what Android counted for the app on top of that: posters, searches, uploads, updates, and videos from Usenet providers set up in the app. Android can be a few minutes behind.
  - Counting starts with this update. The numbers are for the whole phone, not per profile, stay on the phone, and never say what you watched. Casting and other player apps are not counted.
