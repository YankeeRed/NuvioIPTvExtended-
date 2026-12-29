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
- **Sagas: no double for a season that started in theaters.** Black Clover: Spade Kingdom Raid Arc isn't added as a movie anymore, because it's the story of season 2, which is already in the saga.
  - The app leaves out a movie when its name starts with the show's name and ends in "Arc", and a later season of that show on the list began in the same year. Movies like Chainsaw Man's Reze Arc stay, because no season began that year. The weekly saga check doesn't suggest these doubles either.
  - In a saga you've already made, take it out with the X. If one is missing that you want, use Add a title.
