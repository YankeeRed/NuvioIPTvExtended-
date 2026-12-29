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
- **"Buffering…" that never ends, and sound that plays on after closing the player.** A video could be playing behind the opening screen while that kept saying "Buffering…". Going back then closed the player, but the sound carried on with nothing to stop it. Both should be gone.
  - Some sources bring links to extra subtitles. The player (libmpv, used for anime) fetched them on the one thread it does everything on, so a subtitle server that didn't answer held up everything else: the message that the video is playing, the floating player, and closing.
  - Subtitles are now fetched next to the video, and closing the player stops the sound first, whatever else it is waiting for.
  - Slow subtitles show up a little after the video starts instead of holding it up.
- **Saved episodes are found when a show is opened from somewhere else.** An episode you downloaded now also plays from your phone, with its Downloaded badge, when you open the show from a search, a catalog or a saga that lists it under another id.
  - Before, only the page the episode was downloaded from (or one with the same id) knew about it, and the others went looking for a source.
  - It goes by the name of the show, season and episode number, and the episode's name, so a remake with the same name isn't mixed up.
  - "Play manually" still always shows the list of sources.
- **Sagas show which episode you're on.** Each series on a saga's page has a count on the right, like 1/59, then 2/59. When a series is split, the next part counts on: 60/157, 61/157.
  - The first number is your next episode that isn't watched, and the second is the last episode of that part. A part you've finished shows 59/59. "Episode 158 and later" ends at the newest episode that's out, and a season counts from its own first episode.
  - The count replaces the old text like "3 of 59 watched". It shows up as soon as the app knows the episodes of the series.
