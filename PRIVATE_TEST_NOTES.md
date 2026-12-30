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
- **Backups to your own server.** What was only on your phone is now saved to your Nuvio server by itself: sagas, watch history and stats, Curio ratings, music likes and playlists, download rules, source filters and torrent sites. Look in Settings, Backup.
  - It needs you to be signed in to your own server; the server itself needs no update. It saves about once a day while you use the app, when something changed, or right away with Back up now.
  - Each phone keeps three copies of the last days and two that are at least a week apart, so a bad backup does not replace the last good one.
  - Tap a copy to restore it. That adds what is missing and deletes nothing. A phone with nothing on it yet offers to restore the newest copy by itself.
  - API keys, your Live TV setup and VPN profiles are left out until you turn them on. They are then locked with a password you choose before they leave the phone. Nobody can recover that password.
  - A restored VPN starts switched off, because a WireGuard file works on one device at a time. Live TV and VPN profiles only come back on a phone that has none.
  - Downloaded files and sign-ins such as YouTube are not saved.
- **Backup to a file.** Settings, Backup can also save all of this to a file, for a copy that does not depend on your server.
  - It replaces Back up watch history in Settings, Advanced. Files made with that one can still be restored here.
