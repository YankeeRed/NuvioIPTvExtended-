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
- **Sagas with posters and logos.** The cards in the Sagas row now show posters, starting with your next stop, and the franchise's logo where there is one. The logo is also at the top of a saga's page.
  - Posters come from your add-ons or TMDB and appear as you scroll to a card. After that they are remembered.
  - There is no single logo for some franchises, like Marvel or James Bond. Those keep their sign and name.
- **More Like This in more places.** A saga's page now ends with recommendations. On films and shows, the row no longer goes missing when Trakt or Simkl has nothing: TMDB's recommendations are shown instead.
  - For a saga, recommendations for titles from its beginning, middle and end are mixed, without the titles of the saga itself.
  - TMDB has to be turned on in Settings, with its own More Like This switch, for it to step in.
