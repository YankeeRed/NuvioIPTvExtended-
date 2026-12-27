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
- **Clearer names in sagas.** Long names now start with the part that differs, like "Season 3" or "Legend of Crimson", so the rows of a saga no longer look the same.
  - Only names too long for the list are changed. Tap a title in a saga to see its full name.
  - Later seasons no longer show the year the show began.
- **Create with Gemini gives up less easily.** If Gemini's first model is too slow, the app now tries another one. If it still fails, it shows what went wrong.
  - It used to stop at the first connection problem and always say that Gemini couldn't be reached.
  - Invisible characters that came along when copying the key are removed. They could make every request fail.
- **Suggestions when you create a saga.** Type a name and matching films and shows appear with their posters. Tap one to fill in its full name.
  - They come from your add-ons, or TMDB when those find nothing. You can ignore them: a franchise name that is no title itself works too.
- **Gemini key check.** When you save a Gemini key, the app asks Google right away if it works, and tells you.
  - A key Google refuses isn't saved. If Google can't be reached, the key is saved and the app says it couldn't be checked.
  - The check only asks for Google's list of models. Nothing about you or your sagas is sent.
- **Private Viewing.** A switch in Settings > Tracking. While it is on, nothing you play is saved: no progress, no Continue Watching, no watched marks, no history, and trackers aren't told.
  - It is off at first, for one profile on one device, and stays on until you turn it off. A short message reminds you each time you start a video.
  - Because episodes aren't marked as watched, Remove after watching and Smart downloads don't react to them either.
  - Live TV's own list of recent channels is not covered.
- **AniList.** Connect it in Settings > Tracking and each anime episode you finish moves the show forward on your AniList.
  - It needs your own app entry on AniList, once. The card explains how. No new build is needed for it.
  - AniList keeps every season, and often half of one, apart. The app finds the right one by the day an episode aired. If that isn't clear, it changes nothing and says so on the card.
  - It only goes one way and only forward. Finished titles on your list are left alone, and episodes you mark as watched by hand are not sent.
