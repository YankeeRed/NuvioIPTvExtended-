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
- **Make a saga from the page of a film or show.** Open a title and press "Make a saga" under the Play button. Gemini starts looking for everything that belongs to it right away.
  - If the title is already part of a saga, a button there opens it. When it is only in a built-in saga you can still make your own. The buttons are hidden while Sagas on Home is off, and a Gemini key is needed; without one the page asks for it first.
- **The Fate saga is complete, with an order without spoilers.** It now has the spin-offs too, like Apocrypha, strange Fake, Prisma Illya, Grand Order and Lord El-Melloi II. "No spoilers" puts Fate/Zero after the main story, because it gives the big twists away.
  - Release order and Story order are still there to pick at the top of the saga. An order you picked before stays picked. Titles your add-ons or TMDB don't know aren't counted.
- **Making a saga from one title finds the whole franchise.** Typing only "Unlimited Blade Works" used to list just that show. Gemini is now asked for everything around it, spin-offs included.
  - Write "main story only" or "without spin-offs" under Wishes for a shorter list. Gemini may also add a "No spoilers" order when fans recommend one, and should leave out small extras that no database lists on their own.
- **Sagas look for new titles by themselves.** Every saga you keep on Home is checked once a week. When a new season is out, or a title is missing from a saga you made, you get a notification and a "New" sign on the saga.
  - The sagas take turns, a few each day the app is open, so a whole round takes a week and then starts again. Gemini is only asked about sagas you made, once a week each. New seasons come from your add-ons or TMDB, without Gemini.
  - Nothing is added on its own: open the saga and choose Add or Ignore. Ignored titles don't come back. The first round only remembers what is already out. The lists of the built-in sagas still only change with an app update.
  - Turn it off in Choose sagas, next to Create your own.
