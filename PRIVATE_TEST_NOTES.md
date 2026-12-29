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
- **Sagas: movies go in the middle of a series again.** For Black Clover, the story order has episodes 1–157, then Sword of the Wizard King, then episode 158 onward.
  - Gemini now has to say behind which episode each movie and OVA goes, and the app splits the series there itself. Before, Gemini often left the story order out, and then there was only the release order.
  - It's still one question to Gemini. The release order stays by date. A saga you've already made has to be made again, or sorted with Gemini.
- **Sagas: no double for OVAs that were shown together in theaters.** KonoSuba 3: Bonus Stage isn't added anymore, because it's just Red Stream Explosion and Watch Out for Impostors! in one.
  - The app leaves out a title called something like "Bonus", "OVA" or "Specials" when two or more OVAs from the same year are already on the list. In a saga you've already made, take it out with the X. If one is missing that you want, use Add a title.
