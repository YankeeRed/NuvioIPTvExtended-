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
- **Sagas: the release order goes by the real dates.** In My Hero Academia, the Survival Training specials now come before season 5, the Memories specials before season 7, and Vigilantes season 1 before season 8.
  - The app now sorts the release order by the days your add-ons list, instead of trusting Gemini with it. A title that only has a year stays where Gemini put it, as far as the years allow.
  - In the story order, a special isn't placed behind a season that came out after it anymore, unless Gemini names the episode it belongs behind. Movies stay where Gemini puts them.
  - If you tell Gemini something extra about the order, the app doesn't sort. A saga you've already made keeps its order until you make it again.
